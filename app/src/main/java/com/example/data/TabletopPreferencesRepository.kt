package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.GameRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nao_te_errites_prefs")

data class PersistentOverview(
    val rules: GameRules = GameRules(),
    val soundEnabled: Boolean = true,
    val matchesPlayed: Int = 0,
    val totalWins: Int = 0,
    val totalCaptures: Int = 0,
    val totalSixes: Int = 0
)

class TabletopPreferencesRepository(private val context: Context) {

    private object Keys {
        val EXIT_ONLY_ON_SIX = booleanPreferencesKey("exit_only_on_six")
        val BONUS_ON_CAPTURE = booleanPreferencesKey("bonus_on_capture")
        val SAFE_STARS_ENABLED = booleanPreferencesKey("safe_stars_enabled")
        val DICE_CUP_MODE = booleanPreferencesKey("dice_cup_mode")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val MATCHES_PLAYED = intPreferencesKey("matches_played")
        val TOTAL_WINS = intPreferencesKey("total_wins")
        val TOTAL_CAPTURES = intPreferencesKey("total_captures")
        val TOTAL_SIXES = intPreferencesKey("total_sixes")
        val PROMO_SEEN_UIDS = stringSetPreferencesKey("promo_seen_uids")
    }

    val promoSeenUidsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.PROMO_SEEN_UIDS] ?: emptySet()
    }

    val overviewFlow: Flow<PersistentOverview> = context.dataStore.data.map { prefs ->
        PersistentOverview(
            rules = GameRules(
                exitOnlyOnSix = prefs[Keys.EXIT_ONLY_ON_SIX] ?: true,
                bonusOnCapture = prefs[Keys.BONUS_ON_CAPTURE] ?: true,
                safeStarsEnabled = prefs[Keys.SAFE_STARS_ENABLED] ?: true,
                diceCupMode = prefs[Keys.DICE_CUP_MODE] ?: true
            ),
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            matchesPlayed = prefs[Keys.MATCHES_PLAYED] ?: 0,
            totalWins = prefs[Keys.TOTAL_WINS] ?: 0,
            totalCaptures = prefs[Keys.TOTAL_CAPTURES] ?: 0,
            totalSixes = prefs[Keys.TOTAL_SIXES] ?: 0
        )
    }

    suspend fun updateRules(rules: GameRules) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EXIT_ONLY_ON_SIX] = rules.exitOnlyOnSix
            prefs[Keys.BONUS_ON_CAPTURE] = rules.bonusOnCapture
            prefs[Keys.SAFE_STARS_ENABLED] = rules.safeStarsEnabled
            prefs[Keys.DICE_CUP_MODE] = rules.diceCupMode
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SOUND_ENABLED] = enabled
        }
    }

    suspend fun recordSix() {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_SIXES] = (prefs[Keys.TOTAL_SIXES] ?: 0) + 1
        }
    }

    suspend fun recordCapture(count: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_CAPTURES] = (prefs[Keys.TOTAL_CAPTURES] ?: 0) + count
        }
    }

    suspend fun recordMatchCompleted(humanWon: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MATCHES_PLAYED] = (prefs[Keys.MATCHES_PLAYED] ?: 0) + 1
            if (humanWon) {
                prefs[Keys.TOTAL_WINS] = (prefs[Keys.TOTAL_WINS] ?: 0) + 1
            }
        }
    }

    suspend fun markPromoSeen(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.PROMO_SEEN_UIDS] ?: emptySet()
            if (uid !in current) {
                prefs[Keys.PROMO_SEEN_UIDS] = current + uid
            }
        }
    }
}
