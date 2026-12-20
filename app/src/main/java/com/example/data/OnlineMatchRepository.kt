package com.example.data

import com.example.BuildConfig

import android.content.Context
import com.example.R
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import kotlin.random.Random

class OnlineMatchRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("É necessário iniciar sessão antes de jogar online.")
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            val safeName = (user.displayName ?: user.email?.substringBefore("@") ?: "Jogador")
                .trim()
                .ifBlank { "Jogador" }
                .take(40)
            val providerId = user.providerData.firstOrNull { it.providerId != "firebase" }?.providerId ?: "google.com"
            val authPhoto = user.photoUrl?.toString()?.take(500)

            var existingWins = 0L
            var existingMatches = 0L
            var effectivePhoto = authPhoto

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to safeName,
                    "photoUrl" to effectivePhoto,
                    "provider" to providerId,
                    "chips" to STARTER_CHIPS,
                    "wins" to 0L,
                    "matchesPlayed" to 0L,
                    "captures" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                existingWins = snap.getLong("wins") ?: 0L
                existingMatches = snap.getLong("matchesPlayed") ?: 0L
                val existingPhoto = snap.getString("photoUrl")
                if (!existingPhoto.isNullOrBlank() && (existingPhoto.startsWith("data:image/") || authPhoto == null)) {
                    effectivePhoto = existingPhoto
                }
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "provider" to providerId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (effectivePhoto != null) updates["photoUrl"] = effectivePhoto
                docRef.update(updates).await()
            }

            syncPublicPlayerProfile(
                uid = user.uid,
                safeName = safeName,
                photo = effectivePhoto,
                wins = existingWins,
                matchesPlayed = existingMatches
            )

            if (snap.exists() && !snap.contains("chips")) {
                backfillLegacyChips(user.uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun backfillLegacyChips(uid: String) {
        val batch = db.batch()
        val now = FieldValue.serverTimestamp()
        batch.update(
            db.collection("users").document(uid),
            mapOf("chips" to STARTER_CHIPS, "updatedAt" to now)
        )
        val publicSnap = db.collection("playerProfiles").document(uid).get().await()
        if (publicSnap.exists()) {
            batch.update(
                db.collection("playerProfiles").document(uid),
                mapOf("chips" to STARTER_CHIPS, "updatedAt" to now)
            )
        }
        batch.commit().await()
    }

    private suspend fun syncPublicPlayerProfile(
        uid: String,
        safeName: String,
        photo: String?,
        wins: Long,
        matchesPlayed: Long
    ) {
        val publicPath = "playerProfiles/$uid"
        try {
            val publicRef = db.collection("playerProfiles").document(uid)
            val publicSnap = publicRef.get().await()
            val nameLower = safeName.lowercase().ifBlank { "jogador" }
            if (!publicSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "displayNameLower" to nameLower,
                    "friendCode" to friendCodeForUid(uid),
                    "photoUrl" to photo,
                    "chips" to STARTER_CHIPS,
                    "wins" to wins.coerceAtLeast(0L),
                    "matchesPlayed" to matchesPlayed.coerceAtLeast(0L),
                    "onlineNow" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                publicRef.set(payload).await()
            } else {
                val existingPublicPhoto = publicSnap.getString("photoUrl")
                // Prefer the user's current saved photo, rather than keeping an older public custom photo.
                val resolvedPhoto = photo?.takeIf { it.isNotBlank() } ?: existingPublicPhoto

                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "displayNameLower" to nameLower,
                    "wins" to wins.coerceAtLeast(0L),
                    "matchesPlayed" to matchesPlayed.coerceAtLeast(0L),
                    "onlineNow" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (resolvedPhoto != null) updates["photoUrl"] = resolvedPhoto
                publicRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, publicPath)
        }
    }

    suspend fun updateProfilePhoto(photoDataUrl: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("É necessário iniciar sessão."))
        return try {
            require(photoDataUrl.length <= 64500) { "Imagem demasiado grande." }
            // Atomic private + public profile update. Do not report success on a partial write.
            val batch = db.batch()
            val fields = mapOf("photoUrl" to photoDataUrl, "updatedAt" to FieldValue.serverTimestamp())
            batch.update(db.collection("users").document(uid), fields)
            batch.update(db.collection("playerProfiles").document(uid), fields)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun sendPresenceHeartbeat(onlineNow: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("playerProfiles").document(uid).update(
                mapOf(
                    "onlineNow" to onlineNow,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "playerProfiles/$uid")
        }
    }

    fun observeOnlinePlayersCount(): Flow<Int> =
        db.collection("playerProfiles")
            .orderBy("lastSeenAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snap ->
                val nowSec = System.currentTimeMillis() / 1000L
                val entries = snap.toObjects(
                    PlayerDirectoryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val activeCount = entries.count { entry ->
                    val lastSec = entry.lastSeenAt?.seconds ?: entry.updatedAt?.seconds ?: 0L
                    entry.onlineNow && (nowSec - lastSec) <= 150L
                }
                activeCount.coerceAtLeast(1)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "playerProfiles")
                throw error
            }

    suspend fun getPlayerProfilesMap(uids: List<String>): Map<String, PlayerDirectoryEntry> {
        val cleanUids = uids.filter { it.isNotBlank() }.distinct().take(20)
        if (cleanUids.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, PlayerDirectoryEntry>()
        for (uid in cleanUids) {
            try {
                val snap = db.collection("playerProfiles").document(uid).get().await()
                val entry = snap.toObject(
                    PlayerDirectoryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (entry != null && entry.userId.isNotBlank()) {
                    result[entry.userId] = entry
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Non-fatal fallback to initials avatar
            }
        }
        return result
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, "users/$uid")
                throw error
            }

    fun observeMyPlayerProfile(uid: String): Flow<PlayerDirectoryEntry?> =
        db.collection("playerProfiles").document(uid)
            .snapshots()
            .map { snap ->
                snap.toObject(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, "playerProfiles/$uid")
                throw error
            }

    fun observeRecentPlayers(myUid: String): Flow<List<PlayerDirectoryEntry>> =
        db.collection("playerProfiles")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { snap ->
                snap.toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId.isNotBlank() && it.userId != myUid }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "playerProfiles")
                throw error
            }

    suspend fun searchPlayers(query: String, myUid: String): Result<List<PlayerDirectoryEntry>> {
        val clean = query.trim()
        return try {
            requireUserId()
            if (clean.isBlank()) {
                val recent = db.collection("playerProfiles")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(15)
                    .get()
                    .await()
                    .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId.isNotBlank() && it.userId != myUid }
                return Result.success(recent)
            }

            val byIdOrCode = if (clean.length == 6 && clean.all { it.isLetterOrDigit() }) {
                db.collection("playerProfiles")
                    .whereEqualTo("friendCode", clean.uppercase())
                    .limit(5)
                    .get()
                    .await()
                    .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                emptyList()
            }

            val lower = clean.lowercase().take(40)
            val byName = db.collection("playerProfiles")
                .orderBy("displayNameLower")
                .startAt(lower)
                .endAt(lower + "\uf8ff")
                .limit(15)
                .get()
                .await()
                .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val merged = (byIdOrCode + byName)
                .filter { it.userId.isNotBlank() && it.userId != myUid }
                .distinctBy { it.userId }
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "playerProfiles")
            Result.failure(e)
        }
    }

    fun observeFriendships(uid: String): Flow<List<Friendship>> =
        db.collection("friendships")
            .whereArrayContains("userIds", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "friendships")
                throw error
            }

    suspend fun sendFriendRequest(target: PlayerDirectoryEntry, myName: String): Result<Unit> {
        var docPath = "friendships"
        return try {
            val uid = requireUserId()
            require(target.userId.isNotBlank() && target.userId != uid) { "Jogador inválido." }
            val sorted = listOf(uid, target.userId).sorted()
            val pairId = "${sorted[0]}_${sorted[1]}"
            docPath = "friendships/$pairId"
            val docRef = db.collection("friendships").document(pairId)
            val existing = docRef.get().await()

            val safeMyName = myName.trim().ifBlank { "Jogador" }.take(40)
            val safeTargetName = target.displayName.trim().ifBlank { "Jogador" }.take(40)

            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userIds" to sorted,
                        "requesterUid" to uid,
                        "requesterName" to safeMyName,
                        "recipientUid" to target.userId,
                        "recipientName" to safeTargetName,
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val status = existing.getString("status") ?: "PENDING"
                if (status == "DECLINED") {
                    docRef.update(
                        mapOf(
                            "requesterUid" to uid,
                            "requesterName" to safeMyName,
                            "recipientUid" to target.userId,
                            "recipientName" to safeTargetName,
                            "status" to "PENDING",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        friendship: Friendship,
        accept: Boolean,
        myName: String
    ): Result<Unit> {
        val docPath = "friendships/${friendship.id}"
        return try {
            val uid = requireUserId()
            require(friendship.recipientUid == uid) { "Apenas o destinatário pode responder." }
            require(friendship.status == "PENDING") { "Esta solicitação já foi respondida." }
            val safeMyName = myName.trim().ifBlank { "Jogador" }.take(40)
            db.collection("friendships").document(friendship.id).update(
                mapOf(
                    "status" to if (accept) "ACCEPTED" else "DECLINED",
                    "recipientName" to safeMyName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFriendship(pairId: String): Result<Unit> {
        val docPath = "friendships/$pairId"
        return try {
            requireUserId()
            db.collection("friendships").document(pairId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeIncomingGameInvites(uid: String): Flow<List<GameInvite>> =
        db.collection("gameInvites")
            .whereEqualTo("toUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GameInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "PENDING" }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "gameInvites")
                throw error
            }

    fun observeSentGameInvites(uid: String): Flow<List<GameInvite>> =
        db.collection("gameInvites")
            .whereEqualTo("fromUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GameInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "gameInvites")
                throw error
            }

    suspend fun sendGameInvite(
        match: OnlineMatch,
        friendUid: String,
        friendName: String,
        myName: String
    ): Result<Unit> {
        var docPath = "gameInvites"
        return try {
            val uid = requireUserId()
            require(match.status == "WAITING") { "Só é possível convidar enquanto a sala aguarda jogadores." }
            require(uid in match.memberUids) { "Precisas estar na sala para enviar convites." }
            require(friendUid != uid && friendUid !in match.memberUids) { "Este jogador já está na sala." }
            require(match.memberUids.size < 4) { "A sala já tem 4 jogadores humanos." }

            val inviteId = "${match.id}_${friendUid}"
            docPath = "gameInvites/$inviteId"
            val docRef = db.collection("gameInvites").document(inviteId)
            val existing = docRef.get().await()

            val safeMyName = myName.trim().ifBlank { "Jogador" }.take(40)
            val safeFriendName = friendName.trim().ifBlank { "Jogador" }.take(40)

            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "matchId" to match.id,
                        "inviteCode" to match.inviteCode,
                        "fromUid" to uid,
                        "fromName" to safeMyName,
                        "toUid" to friendUid,
                        "toName" to safeFriendName,
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val status = existing.getString("status") ?: "PENDING"
                if (status == "DECLINED") {
                    docRef.update(
                        mapOf(
                            "status" to "PENDING",
                            "fromName" to safeMyName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun respondToGameInvite(
        invite: GameInvite,
        accept: Boolean,
        myName: String
    ): Result<String?> {
        val docPath = "gameInvites/${invite.id}"
        return try {
            val uid = requireUserId()
            require(invite.toUid == uid) { "Convite inválido." }
            val safeMyName = myName.trim().ifBlank { "Jogador" }.take(40)
            val inviteRef = db.collection("gameInvites").document(invite.id)

            if (!accept) {
                inviteRef.update(
                    mapOf(
                        "status" to "DECLINED",
                        "toName" to safeMyName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(null)
            }

            val matchSnap = db.collection("matches").document(invite.matchId).get().await()
            val match = if (matchSnap.exists()) {
                matchSnap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            if (match == null || (match.status != "WAITING" && uid !in match.memberUids)) {
                inviteRef.update(
                    mapOf(
                        "status" to "DECLINED",
                        "toName" to safeMyName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.failure(IllegalStateException("Esta sala já começou ou foi encerrada."))
            }

            val joinResult = joinMatch(match, uid, safeMyName)
            if (joinResult.isFailure) {
                return Result.failure(
                    joinResult.exceptionOrNull() ?: IllegalStateException("Não foi possível entrar na sala.")
                )
            }

            inviteRef.update(
                mapOf(
                    "status" to "ACCEPTED",
                    "toName" to safeMyName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(match.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeWaitingPublicRooms(): Flow<List<OnlineMatch>> =
        db.collection("matches")
            .whereEqualTo("status", "WAITING")
            .whereEqualTo("publicRoom", true)
            .snapshots()
            .map { snap ->
                snap.toObjects(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeMyMatches(uid: String): Flow<List<OnlineMatch>> =
        db.collection("matches")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    fun observeMatch(matchId: String): Flow<OnlineMatch?> =
        db.collection("matches").document(matchId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun getMatchOnce(matchId: String): OnlineMatch? =
        try {
            val snap = db.collection("matches").document(matchId).get().await()
            if (snap.exists()) snap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "matches/$matchId")
            null
        }

    suspend fun claimDailyFreeChips(): Result<Long> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("É necessário iniciar sessão."))
        val path = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            var snap = userRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Perfil ainda a inicializar. Tenta novamente."))
            }
            if (!snap.contains("chips")) {
                backfillLegacyChips(uid)
                snap = userRef.get().await()
            }
            val lastBonus = snap.getTimestamp("lastDailyBonusAt")
            if (lastBonus != null) {
                val elapsedSec = (System.currentTimeMillis() / 1000L) - lastBonus.seconds
                val cooldownSec = 20L * 3600L
                if (elapsedSec < cooldownSec) {
                    val remainingMin = ((cooldownSec - elapsedSec) / 60L).coerceAtLeast(1L)
                    val hrs = remainingMin / 60L
                    val mins = remainingMin % 60L
                    return Result.failure(
                        IllegalStateException("Bónus diário já reclamado. Próximo disponível em ${hrs}h ${mins}m.")
                    )
                }
            }
            val currentChips = snap.getLong("chips") ?: STARTER_CHIPS
            val newChips = (currentChips + DAILY_BONUS_CHIPS).coerceAtMost(MAX_CHIPS)
            val now = FieldValue.serverTimestamp()
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "chips" to newChips,
                    "lastDailyBonusAt" to now,
                    "updatedAt" to now
                )
            )
            val publicRef = db.collection("playerProfiles").document(uid)
            if (publicRef.get().await().exists()) {
                batch.update(
                    publicRef,
                    mapOf(
                        "chips" to newChips,
                        "updatedAt" to now
                    )
                )
            }
            batch.commit().await()
            Result.success(DAILY_BONUS_CHIPS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createMatchRoom(
        hostName: String,
        publicRoom: Boolean,
        rules: GameRules,
        stakeChips: Long = 0L,
        duel: Boolean = false,
        hostColor: PlayerColor = PlayerColor.RED
    ): Result<String> {
        var docPath = "matches"
        return try {
            val uid = requireUserId()
            require(if (duel) stakeChips in 0L..MAX_CHIPS else stakeChips in ALLOWED_STAKES) { "Valor de moedas inválido." }
            val docRef = db.collection("matches").document()
            docPath = docRef.path
            if (BuildConfig.ROOM_LIFECYCLE_PILOT && !publicRoom && stakeChips == 0L) {
                val user = requireNotNull(auth.currentUser)
                return Result.success(RoomLifecycleClient.create(user, docRef.id, duel, hostColor, rules))
            }
            val safeName = hostName.trim().ifBlank { "Jogador" }.take(14)
            val inviteCode = generateInviteCode()

            val slots = if (duel) newDuelSlots(uid, safeName, hostColor) else listOf(
                OnlineSlot(PlayerColor.RED.name, uid, safeName, PlayerControl.HUMAN.name).toMap(),
                OnlineSlot(PlayerColor.PURPLE.name, "", "Vago", PlayerControl.OFF.name).toMap(),
                OnlineSlot(PlayerColor.GREEN.name, "", "Bot Verde", PlayerControl.BOT.name).toMap(),
                OnlineSlot(PlayerColor.BLUE.name, "", "Vago", PlayerControl.OFF.name).toMap()
            )
            val rulesMap = mapOf(
                "exitOnlyOnSix" to rules.exitOnlyOnSix,
                "bonusOnCapture" to rules.bonusOnCapture,
                "safeStarsEnabled" to rules.safeStarsEnabled,
                "diceCupMode" to rules.diceCupMode
            ) + if (duel) mapOf("mode" to "DUEL", "duelHostColor" to hostColor.name) else emptyMap()

            val paidUids = if (stakeChips > 0L) listOf(uid) else emptyList()
            val banner = if (stakeChips > 0L) {
                "Sala $inviteCode ($stakeChips fichas) pronta!"
            } else {
                "Sala $inviteCode pronta! Convida os teus amigos."
            }

            val payload = mapOf(
                "hostUid" to uid,
                "inviteCode" to inviteCode,
                "publicRoom" to publicRoom,
                "status" to "WAITING",
                "stakeChips" to stakeChips,
                "potChips" to stakeChips,
                "stakePaidUids" to paidUids,
                "memberUids" to listOf(uid),
                "slots" to slots,
                "rules" to rulesMap,
                "currentTurnIndex" to 0L,
                "phase" to TurnPhase.WAITING_FOR_ROLL.name,
                "diceValue" to 6L,
                "diceValue2" to 6L,
                "remainingDieIndices" to emptyList<Long>(),
                "selectedDieIndex" to 0L,
                "pendingBonusTurn" to false,
                "pendingBonusSteps" to emptyList<Long>(),
                "consecutiveSixes" to 0L,
                "pawns" to List(16) { -1L },
                "finishedColors" to emptyList<String>(),
                "bannerMessage" to banner,
                "bannerColor" to PlayerColor.RED.name,
                "bannerIsCapture" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ) + if (duel) mapOf("duelReadyUids" to listOf(uid)) else emptyMap()

            if (duel) {
                db.createDuelAtomic(docRef, payload, uid, stakeChips)
            } else if (stakeChips > 0L) {
                val userRef = db.collection("users").document(uid)
                var userSnap = userRef.get().await()
                if (userSnap.exists() && !userSnap.contains("chips")) {
                    backfillLegacyChips(uid)
                    userSnap = userRef.get().await()
                }
                val currentChips = userSnap.getLong("chips") ?: 0L
                if (currentChips < stakeChips) {
                    return Result.failure(
                        IllegalStateException("Fichas insuficientes ($currentChips). Precisas de $stakeChips fichas para abrir esta mesa.")
                    )
                }
                val newChips = currentChips - stakeChips
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                batch.set(docRef, payload)
                batch.update(userRef, mapOf("chips" to newChips, "updatedAt" to now))
                val publicRef = db.collection("playerProfiles").document(uid)
                if (publicRef.get().await().exists()) {
                    batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
                }
                batch.commit().await()
            } else {
                docRef.set(payload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinByInviteCode(inviteCode: String, playerName: String): Result<String> {
        val cleanCode = inviteCode.trim().uppercase()
        return try {
            val uid = requireUserId()
            require(cleanCode.length == 6) { "O código deve ter 6 caracteres." }
            val query = db.collection("matches")
                .whereEqualTo("status", "WAITING")
                .whereEqualTo("inviteCode", cleanCode)
                .get()
                .await()
            val match = query.documents.firstOrNull()
                ?.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Nenhuma sala aberta encontrada com o código $cleanCode."))
            joinMatch(match, uid, playerName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "matches")
            Result.failure(e)
        }
    }

    suspend fun joinPublicMatch(match: OnlineMatch, playerName: String): Result<String> {
        return try {
            val uid = requireUserId()
            joinMatch(match, uid, playerName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun joinMatch(match: OnlineMatch, uid: String, playerName: String): Result<String> {
        val docPath = "matches/${match.id}"
        return try {
            val freshSnap = db.collection("matches").document(match.id).get().await()
            val currentMatch = if (freshSnap.exists()) {
                freshSnap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: match
            } else {
                return Result.failure(IllegalStateException("Esta sala já não existe."))
            }

            if (currentMatch.serverManagedRoom) return Result.success(RoomLifecycleClient.join(requireNotNull(auth.currentUser), currentMatch))
            if (currentMatch.isDuel) return Result.success(db.joinDuelAtomic(currentMatch.id, uid, playerName))
            if (uid in currentMatch.memberUids) return Result.success(currentMatch.id)
            if (currentMatch.status != "WAITING") {
                return Result.failure(IllegalStateException("Esta partida já começou."))
            }
            if (currentMatch.memberUids.size >= 4) {
                return Result.failure(IllegalStateException("Esta sala já está cheia."))
            }

            val parsed = currentMatch.parsedSlots().toMutableList()
            // Prefer an OFF seat first, otherwise replace a BOT seat
            var targetIdx = parsed.indexOfFirst { it.control == PlayerControl.OFF }
            if (targetIdx < 0) {
                targetIdx = parsed.indexOfFirst { it.control == PlayerControl.BOT }
            }
            if (targetIdx < 0) {
                return Result.failure(IllegalStateException("Não há lugares disponíveis nesta sala."))
            }

            val safeName = playerName.trim().ifBlank { "Jogador" }.take(14)
            val assignedColor = parsed[targetIdx].color
            parsed[targetIdx] = PlayerConfig(assignedColor, safeName, PlayerControl.HUMAN, uid)

            val newSlots = parsed.map {
                OnlineSlot(it.color.name, it.uid, it.name, it.control.name).toMap()
            }
            val newMembers = currentMatch.memberUids + uid
            val stake = currentMatch.stakeChips
            val matchRef = db.collection("matches").document(currentMatch.id)

            if (stake > 0L) {
                require(stake in ALLOWED_STAKES) { "Valor de mesa inválido." }
                val userRef = db.collection("users").document(uid)
                var userSnap = userRef.get().await()
                if (userSnap.exists() && !userSnap.contains("chips")) {
                    backfillLegacyChips(uid)
                    userSnap = userRef.get().await()
                }
                val currentChips = userSnap.getLong("chips") ?: 0L
                if (currentChips < stake) {
                    return Result.failure(
                        IllegalStateException("Fichas insuficientes ($currentChips). Precisas de $stake fichas para entrar nesta mesa.")
                    )
                }
                val newChips = currentChips - stake
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                batch.update(
                    matchRef,
                    mapOf(
                        "memberUids" to newMembers,
                        "slots" to newSlots,
                        "potChips" to (currentMatch.potChips + stake),
                        "stakePaidUids" to (currentMatch.stakePaidUids + uid).distinct(),
                        "bannerMessage" to "$safeName entrou na mesa!",
                        "bannerColor" to assignedColor.name,
                        "bannerIsCapture" to false,
                        "updatedAt" to now
                    )
                )
                batch.update(userRef, mapOf("chips" to newChips, "updatedAt" to now))
                val publicRef = db.collection("playerProfiles").document(uid)
                if (publicRef.get().await().exists()) {
                    batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
                }
                batch.commit().await()
            } else {
                matchRef.update(
                    mapOf(
                        "memberUids" to newMembers,
                        "slots" to newSlots,
                        "bannerMessage" to "$safeName entrou na mesa!",
                        "bannerColor" to assignedColor.name,
                        "bannerIsCapture" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(currentMatch.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleSeatBotOrOff(match: OnlineMatch, color: PlayerColor): Result<Unit> {
        val docPath = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            if (match.serverManagedRoom) {
                RoomLifecycleClient.seat(requireNotNull(auth.currentUser), match.id, color)
                return Result.success(Unit)
            }
            if (match.isDuel) {
                db.selectDuelColor(match.id, uid, color)
                return Result.success(Unit)
            }
            check(match.hostUid == uid) { "Apenas o anfitrião pode configurar lugares." }
            val parsed = match.parsedSlots().toMutableList()
            val idx = parsed.indexOfFirst { it.color == color }
            if (idx < 0 || parsed[idx].control == PlayerControl.HUMAN) return Result.success(Unit)
            val nextCtrl = if (parsed[idx].control == PlayerControl.BOT) PlayerControl.OFF else PlayerControl.BOT
            val nextName = if (nextCtrl == PlayerControl.BOT) "Bot ${color.defaultName}" else "Vago"
            parsed[idx] = PlayerConfig(color, nextName, nextCtrl, "")

            db.collection("matches").document(match.id).update(
                mapOf(
                    "slots" to parsed.map { OnlineSlot(it.color.name, it.uid, it.name, it.control.name).toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun startOnlineMatch(match: OnlineMatch): Result<Unit> {
        val docPath = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            if (match.serverManagedRoom) {
                RoomLifecycleClient.start(requireNotNull(auth.currentUser), match.id)
                return Result.success(Unit)
            }
            check(match.hostUid == uid) { "Apenas o anfitrião pode iniciar a partida." }
            val activeCount = match.parsedSlots().count { it.control != PlayerControl.OFF }
            require(activeCount >= 2) { "Ativa pelo menos 2 jogadores ou bots para começar." }
            if (match.isDuel) require(match.memberUids.size == 2 && match.duelReadyUids.toSet() == match.memberUids.toSet()) { "Aguarda que o adversário confirme a cor." }

            db.collection("matches").document(match.id).update(
                mapOf(
                    "status" to "PLAYING",
                    "pawns" to List(16) { -1L },
                    "currentTurnIndex" to if (match.isDuel) match.parsedSlots().filter { it.control == PlayerControl.HUMAN }.indexOfFirst { it.uid == uid }.coerceAtLeast(0).toLong() else 0L,
                    "phase" to TurnPhase.WAITING_FOR_ROLL.name,
                    "diceValue" to 6L,
                    "diceValue2" to 6L,
                    "remainingDieIndices" to emptyList<Long>(),
                    "selectedDieIndex" to 0L,
                    "pendingBonusTurn" to false,
                    "pendingBonusSteps" to emptyList<Long>(),
                    "consecutiveSixes" to 0L,
                    "finishedColors" to emptyList<String>(),
                    "bannerMessage" to "Partida online iniciada! Boa sorte!",
                    "bannerColor" to match.parsedSlots().first { it.control != PlayerControl.OFF }.color.name,
                    "bannerIsCapture" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncGameState(
        matchId: String,
        newState: GameState,
        winnerUid: String?,
        expectedMatch: OnlineMatch? = null
    ): Result<Unit> {
        val docPath = "matches/$matchId"
        return try {
            requireUserId()
            val isOver = newState.phase == TurnPhase.GAME_OVER
            val payload = mutableMapOf<String, Any>(
                "status" to if (isOver) "FINISHED" else "PLAYING",
                "pawns" to OnlineMatch.encodePawns(newState.pawns).map { it.toLong() },
                "currentTurnIndex" to newState.currentTurnIndex.toLong(),
                "phase" to newState.phase.name,
                "diceValue" to newState.diceValue.toLong(),
                "diceValue2" to newState.diceValue2.toLong(),
                "remainingDieIndices" to newState.remainingDieIndices.map { it.toLong() },
                "selectedDieIndex" to newState.selectedDieIndex.toLong(),
                "pendingBonusTurn" to newState.pendingBonusTurn,
                "pendingBonusSteps" to newState.pendingBonusSteps.map { it.toLong() },
                "consecutiveSixes" to newState.consecutiveSixes.toLong(),
                "finishedColors" to newState.finishedOrder.map { it.name },
                "bannerMessage" to (newState.eventBanner?.message?.take(200) ?: ""),
                "bannerColor" to (newState.eventBanner?.accentColor?.name ?: PlayerColor.RED.name),
                "bannerIsCapture" to (newState.eventBanner?.isCapture ?: false),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (winnerUid != null) {
                payload["winnerUid"] = winnerUid
            }
            val ref = db.collection("matches").document(matchId)
            if (expectedMatch == null) {
                ref.update(payload).await()
            } else {
                // Prevent two submissions from the same stale board snapshot.
                // This is concurrency control, not a substitute for server-side game authority.
                db.runTransaction { tx ->
                    val fresh = tx.get(ref).toObject(OnlineMatch::class.java)
                        ?: error("Partida não encontrada.")
                    if (fresh != expectedMatch) error("O estado da partida mudou. Tenta novamente.")
                    tx.update(ref, payload)
                    Unit
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun requestOrJoinRematch(finishedMatch: OnlineMatch, playerName: String): Result<String> {
        if (finishedMatch.serverManagedRoom) return Result.failure(IllegalStateException("No piloto, cria uma nova mesa privada para a revanche."))
        val finishedRef = db.collection("matches").document(finishedMatch.id)
        return try {
            val uid = requireUserId()
            val freshSnap = finishedRef.get().await()
            val fresh = freshSnap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: finishedMatch

            val existingRematchId = fresh.rematchMatchId
            if (!existingRematchId.isNullOrBlank()) {
                val rematchSnap = db.collection("matches").document(existingRematchId).get().await()
                val rematch = rematchSnap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (rematch == null) {
                    return Result.failure(IllegalStateException("A sala da revanche já foi encerrada."))
                }
                if (uid in rematch.memberUids) {
                    return Result.success(rematch.id)
                }
                return joinMatch(rematch, uid, playerName)
            }

            val safeName = playerName.trim().ifBlank { "Jogador" }.take(14)
            val stake = if (fresh.isDuel) fresh.stakeChips else fresh.stakeChips.takeIf { it in ALLOWED_STAKES } ?: 0L
            val previousSlots = fresh.parsedSlots()
            val requesterColor = previousSlots.firstOrNull { it.uid == uid }?.color ?: PlayerColor.RED

            val rematchSlots = previousSlots.map { seat ->
                when {
                    seat.color == requesterColor ->
                        OnlineSlot(seat.color.name, uid, safeName, PlayerControl.HUMAN.name).toMap()
                    seat.control == PlayerControl.BOT ->
                        OnlineSlot(seat.color.name, "", seat.name, PlayerControl.BOT.name).toMap()
                    else ->
                        OnlineSlot(seat.color.name, "", "Vago", PlayerControl.OFF.name).toMap()
                }
            }

            val rematchRef = db.collection("matches").document()
            val inviteCode = generateInviteCode()
            val now = FieldValue.serverTimestamp()
            val rematchPayload = mapOf(
                "hostUid" to uid,
                "inviteCode" to inviteCode,
                "publicRoom" to fresh.publicRoom,
                "status" to "WAITING",
                "stakeChips" to stake,
                "potChips" to stake,
                "stakePaidUids" to if (stake > 0L) listOf(uid) else emptyList<String>(),
                "memberUids" to listOf(uid),
                "slots" to rematchSlots,
                "rules" to mapOf(
                    "exitOnlyOnSix" to (fresh.rules["exitOnlyOnSix"] as? Boolean ?: true),
                    "bonusOnCapture" to (fresh.rules["bonusOnCapture"] as? Boolean ?: true),
                    "safeStarsEnabled" to (fresh.rules["safeStarsEnabled"] as? Boolean ?: true),
                    "diceCupMode" to (fresh.rules["diceCupMode"] as? Boolean ?: true)
                ) + if (fresh.isDuel) mapOf("mode" to "DUEL", "duelHostColor" to requesterColor.name) else emptyMap(),
                "currentTurnIndex" to 0L,
                "phase" to TurnPhase.WAITING_FOR_ROLL.name,
                "diceValue" to 6L,
                "diceValue2" to 6L,
                "remainingDieIndices" to emptyList<Long>(),
                "selectedDieIndex" to 0L,
                "pendingBonusTurn" to false,
                "pendingBonusSteps" to emptyList<Long>(),
                "consecutiveSixes" to 0L,
                "pawns" to List(16) { -1L },
                "finishedColors" to emptyList<String>(),
                "bannerMessage" to "Revanche aberta por $safeName! Partilha o código $inviteCode.",
                "bannerColor" to requesterColor.name,
                "bannerIsCapture" to false,
                "createdAt" to now,
                "updatedAt" to now
            ) + if (fresh.isDuel) mapOf("duelReadyUids" to listOf(uid)) else emptyMap()

            val batch = db.batch()
            if (stake > 0L) {
                val userRef = db.collection("users").document(uid)
                var userSnap = userRef.get().await()
                if (userSnap.exists() && !userSnap.contains("chips")) {
                    backfillLegacyChips(uid)
                    userSnap = userRef.get().await()
                }
                val currentChips = userSnap.getLong("chips") ?: 0L
                if (currentChips < stake) {
                    return Result.failure(
                        IllegalStateException("Fichas insuficientes ($currentChips). Precisas de $stake fichas para a revanche.")
                    )
                }
                val newChips = currentChips - stake
                batch.update(userRef, mapOf("chips" to newChips, "updatedAt" to now) + if (fresh.isDuel) mapOf("lastStakeMatchId" to rematchRef.id) else emptyMap())
                val publicRef = db.collection("playerProfiles").document(uid)
                if (publicRef.get().await().exists()) {
                    batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
                }
            }
            batch.set(rematchRef, rematchPayload)
            batch.update(finishedRef, mapOf("rematchMatchId" to rematchRef.id, "updatedAt" to now))
            batch.commit().await()
            Result.success(rematchRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Handle concurrent rematch creation race cleanly by checking if another player linked first
            val uid = auth.currentUser?.uid
            val raceMatchId = runCatching {
                finishedRef.get().await().getString("rematchMatchId")
            }.getOrNull()
            if (uid != null && !raceMatchId.isNullOrBlank()) {
                val raceSnap = runCatching { db.collection("matches").document(raceMatchId).get().await() }.getOrNull()
                val raceMatch = raceSnap?.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (raceMatch != null) {
                    return if (uid in raceMatch.memberUids) Result.success(raceMatch.id)
                    else joinMatch(raceMatch, uid, playerName)
                }
            }
            handleFirestoreError(e, OperationType.WRITE, "matches/${finishedMatch.id}")
            Result.failure(e)
        }
    }

    suspend fun leaveOrCancelWaitingMatch(match: OnlineMatch): Result<Unit> {
        val docPath = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document(match.id)
            val freshSnap = matchRef.get().await()
            if (!freshSnap.exists()) return Result.success(Unit)
            val fresh = freshSnap.toObject(OnlineMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: match

            if (fresh.serverManagedRoom && uid in fresh.memberUids) {
                // Offline exit cannot block leaving the screen. The durable timer
                // still expires the last confirmed lease even if this request fails.
                try { RoomLifecycleClient.leave(requireNotNull(auth.currentUser),fresh.id) }
                catch(e: CancellationException) { throw e } catch(_: Exception) { }
                return Result.success(Unit)
            }
            if (fresh.status == "PLAYING" && fresh.isDuel && uid in fresh.memberUids) {
                db.refreshDuelPresence(fresh.id, uid, leave = true)
                return Result.success(Unit)
            }
            if (fresh.status == "WAITING" && fresh.hostUid == uid) {
                if (fresh.stakeChips > 0L && fresh.memberUids.size > 1) {
                    return Result.failure(
                        IllegalStateException("Já há outros jogadores na mesa. Podes voltar ao lobby sem encerrar a sala.")
                    )
                }
                if (fresh.stakeChips > 0L && uid in fresh.stakePaidUids) {
                    val userRef = db.collection("users").document(uid)
                    val userSnap = userRef.get().await()
                    val currentChips = userSnap.getLong("chips") ?: 0L
                    val newChips = currentChips + fresh.stakeChips
                    val now = FieldValue.serverTimestamp()
                    val batch = db.batch()
                    batch.delete(matchRef)
                    batch.update(
                        userRef,
                        mapOf(
                            "chips" to newChips,
                            "lastRefundMatchId" to fresh.id,
                            "updatedAt" to now
                        )
                    )
                    val publicRef = db.collection("playerProfiles").document(uid)
                    if (publicRef.get().await().exists()) {
                        batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
                    }
                    batch.commit().await()
                } else {
                    matchRef.delete().await()
                }
            } else if (fresh.status == "WAITING" && uid in fresh.memberUids) {
                val updatedSlots = fresh.parsedSlots().map {
                    if (it.uid == uid) PlayerConfig(it.color, "Vago", PlayerControl.OFF, "") else it
                }
                val newMembers = fresh.memberUids.filter { it != uid }
                val newSlotsMap = updatedSlots.map { OnlineSlot(it.color.name, it.uid, it.name, it.control.name).toMap() }
                if (fresh.stakeChips > 0L && uid in fresh.stakePaidUids) {
                    val userRef = db.collection("users").document(uid)
                    val userSnap = userRef.get().await()
                    val currentChips = userSnap.getLong("chips") ?: 0L
                    val newChips = currentChips + fresh.stakeChips
                    val now = FieldValue.serverTimestamp()
                    val batch = db.batch()
                    batch.update(
                        matchRef,
                        mapOf(
                            "memberUids" to newMembers,
                            "slots" to newSlotsMap,
                            "stakePaidUids" to fresh.stakePaidUids.filter { it != uid },
                            "potChips" to (fresh.potChips - fresh.stakeChips).coerceAtLeast(0L),
                            "bannerMessage" to "Um jogador saiu da sala.",
                            "bannerColor" to PlayerColor.RED.name,
                            "bannerIsCapture" to false,
                            "updatedAt" to now
                        ) + if (fresh.isDuel) mapOf("duelReadyUids" to listOf(fresh.hostUid)) else emptyMap()
                    )
                    batch.update(
                        userRef,
                        mapOf(
                            "chips" to newChips,
                            "lastRefundMatchId" to fresh.id,
                            "updatedAt" to now
                        )
                    )
                    val publicRef = db.collection("playerProfiles").document(uid)
                    if (publicRef.get().await().exists()) {
                        batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
                    }
                    batch.commit().await()
                } else {
                    matchRef.update(
                        mapOf(
                            "memberUids" to newMembers,
                            "slots" to newSlotsMap,
                            "bannerMessage" to "Um jogador saiu da sala.",
                            "bannerColor" to PlayerColor.RED.name,
                            "bannerIsCapture" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ) + if (fresh.isDuel) mapOf("duelReadyUids" to listOf(fresh.hostUid)) else emptyMap()
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun claimFinishedMatchPot(match: OnlineMatch): Result<Long> {
        val uid = auth.currentUser?.uid ?: return Result.success(0L)
        if (match.status != "FINISHED" || match.winnerUid != uid || match.potChips <= 0L) {
            return Result.success(0L)
        }
        val path = "users/$uid/claimedMatches/${match.id}"
        return try {
            val claimedRef = db.collection("users").document(uid)
                .collection("claimedMatches").document(match.id)
            if (claimedRef.get().await().exists()) {
                return Result.success(0L)
            }
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val currentChips = userSnap.getLong("chips") ?: 0L
            val newChips = currentChips + match.potChips
            require(newChips <= MAX_CHIPS) { "Limite técnico do saldo atingido; prémio ainda não reclamado." }
            val now = FieldValue.serverTimestamp()
            val batch = db.batch()
            batch.set(
                claimedRef,
                mapOf(
                    "matchId" to match.id,
                    "potChips" to match.potChips,
                    "createdAt" to now
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "chips" to newChips,
                    "lastRewardMatchId" to match.id,
                    "updatedAt" to now
                )
            )
            val publicRef = db.collection("playerProfiles").document(uid)
            if (publicRef.get().await().exists()) {
                batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
            }
            batch.commit().await()
            Result.success(match.potChips)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSearchPlayers(query: String): Result<List<PlayerDirectoryEntry>> {
        val clean = query.trim()
        return try {
            requireUserId()
            val user = auth.currentUser
            require(
                user?.email.equals(ADMIN_EMAIL, ignoreCase = true) && user?.isEmailVerified == true
            ) { "Apenas o administrador verificado pode gerir fichas." }

            if (clean.isBlank()) {
                val recent = db.collection("playerProfiles")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(25)
                    .get()
                    .await()
                    .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId.isNotBlank() }
                return Result.success(recent)
            }

            val byCode = if (clean.length == 6 && clean.all { it.isLetterOrDigit() }) {
                db.collection("playerProfiles")
                    .whereEqualTo("friendCode", clean.uppercase())
                    .limit(5)
                    .get()
                    .await()
                    .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                emptyList()
            }

            val lower = clean.lowercase().take(40)
            val byName = db.collection("playerProfiles")
                .orderBy("displayNameLower")
                .startAt(lower)
                .endAt(lower + "\uf8ff")
                .limit(20)
                .get()
                .await()
                .toObjects(PlayerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val merged = (byCode + byName)
                .filter { it.userId.isNotBlank() }
                .distinctBy { it.userId }
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "playerProfiles")
            Result.failure(e)
        }
    }

    suspend fun adminAdjustPlayerChips(targetUid: String, delta: Long): Result<Long> {
        val docPath = "users/$targetUid"
        return try {
            requireUserId()
            val user = auth.currentUser
            require(
                user?.email.equals(ADMIN_EMAIL, ignoreCase = true) && user?.isEmailVerified == true
            ) { "Apenas o administrador verificado pode atribuir fichas." }
            require(targetUid.isNotBlank()) { "Jogador inválido." }
            require(delta != 0L) { "Indica um valor diferente de zero." }

            val userRef = db.collection("users").document(targetUid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                return Result.failure(IllegalStateException("Conta do jogador não encontrada."))
            }
            val currentChips = userSnap.getLong("chips") ?: 0L
            val newChips = (currentChips + delta).coerceIn(0L, MAX_CHIPS)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(userRef, mapOf("chips" to newChips, "updatedAt" to now))
            val publicRef = db.collection("playerProfiles").document(targetUid)
            if (publicRef.get().await().exists()) {
                batch.update(publicRef, mapOf("chips" to newChips, "updatedAt" to now))
            }
            batch.commit().await()
            Result.success(newChips)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordOnlineOutcome(won: Boolean, capturesMade: Int): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val docPath = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "matchesPlayed" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (won) updates["wins"] = FieldValue.increment(1L)
            if (capturesMade > 0) updates["captures"] = FieldValue.increment(capturesMade.toLong())
            db.collection("users").document(uid).update(updates).await()

            val publicUpdates = mutableMapOf<String, Any>(
                "matchesPlayed" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (won) publicUpdates["wins"] = FieldValue.increment(1L)
            runCatching { db.collection("playerProfiles").document(uid).update(publicUpdates).await() }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeRoomMessages(matchId: String, uid: String): Flow<List<RoomChatMessage>> =
        db.collection("matches").document(matchId)
            .collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    RoomChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareBy<RoomChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "matches/$matchId/messages")
                throw error
            }

    suspend fun sendRoomMessage(
        match: OnlineMatch,
        senderName: String,
        senderColor: PlayerColor,
        text: String
    ): Result<Unit> {
        val docPath = "matches/${match.id}/messages"
        return try {
            val uid = requireUserId()
            require(uid in match.memberUids) { "Precisas estar na sala para enviar mensagens." }
            val cleanText = text.trim().take(300)
            require(cleanText.isNotEmpty()) { "Escreve uma mensagem." }
            val safeName = senderName.trim().ifBlank { "Jogador" }.take(40)
            val members = (match.memberUids + uid).distinct().take(4)

            db.collection("matches").document(match.id)
                .collection("messages")
                .add(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to safeName,
                        "senderColor" to senderColor.name,
                        "text" to cleanText,
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeRoomVoiceClips(matchId: String, uid: String): Flow<List<RoomVoiceClip>> =
        db.collection("matches").document(matchId)
            .collection("voiceClips")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    RoomVoiceClip::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareBy<RoomVoiceClip> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "matches/$matchId/voiceClips")
                throw error
            }

    suspend fun sendRoomVoiceClip(
        match: OnlineMatch,
        senderName: String,
        audioBase64: String,
        durationMs: Long
    ): Result<Unit> {
        val docPath = "matches/${match.id}/voiceClips"
        return try {
            val uid = requireUserId()
            require(uid in match.memberUids) { "Precisas estar na sala para falar." }
            require(audioBase64.length in 10..150000) { "Áudio inválido." }
            val safeDuration = durationMs.coerceIn(150L, 15000L)
            val safeName = senderName.trim().ifBlank { "Jogador" }.take(40)
            val members = (match.memberUids + uid).distinct().take(4)

            db.collection("matches").document(match.id)
                .collection("voiceClips")
                .add(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to safeName,
                        "audioBase64" to audioBase64,
                        "durationMs" to safeDuration,
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeRoomReactions(matchId: String, uid: String): Flow<List<RoomEmojiReaction>> =
        db.collection("matches").document(matchId)
            .collection("reactions")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    RoomEmojiReaction::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareBy<RoomEmojiReaction> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "matches/$matchId/reactions")
                throw error
            }

    suspend fun sendRoomReaction(
        match: OnlineMatch,
        senderName: String,
        senderColor: PlayerColor,
        emojiId: String
    ): Result<Unit> {
        val docPath = "matches/${match.id}/reactions"
        return try {
            val uid = requireUserId()
            require(uid in match.memberUids) { "Precisas estar na sala para enviar reações." }
            val safeName = senderName.trim().ifBlank { "Jogador" }.take(40)
            val members = (match.memberUids + uid).distinct().take(4)

            db.collection("matches").document(match.id)
                .collection("reactions")
                .add(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to safeName,
                        "senderColor" to senderColor.name,
                        "emojiId" to emojiId,
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    companion object {
        const val ADMIN_EMAIL = "bytekwanza@gmail.com"
        const val STARTER_CHIPS = 1000L
        const val DAILY_BONUS_CHIPS = 250L
        const val MAX_CHIPS = 1_000_000_000_000L
        val ALLOWED_STAKES = listOf(0L, 50L, 100L, 250L, 500L)

        fun friendCodeForUid(uid: String): String {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray())
            return (0 until 6).joinToString("") { idx ->
                val unsigned = digest[idx].toInt() and 0xFF
                chars[unsigned % chars.length].toString()
            }
        }
    }
}
