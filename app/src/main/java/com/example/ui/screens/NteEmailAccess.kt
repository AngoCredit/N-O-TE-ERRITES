package com.example.ui.screens

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.MutedTanText
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import android.os.SystemClock

private enum class AccessMode { LOGIN, REGISTER, RESET }

private fun authMessage(error: Exception): String = when ((error as? FirebaseAuthException)?.errorCode) {
    "ERROR_NETWORK_REQUEST_FAILED" -> "Sem ligação. Verifica a internet e tenta novamente."
    "ERROR_TOO_MANY_REQUESTS" -> "Demasiadas tentativas. Aguarda alguns minutos."
    "ERROR_OPERATION_NOT_ALLOWED" -> "O acesso por email ainda não está disponível. Tenta com Google."
    "ERROR_WEAK_PASSWORD", "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS" ->
        "A senha não cumpre os requisitos de segurança."
    "ERROR_REQUIRES_RECENT_LOGIN" -> "Por segurança, é necessário voltar a autenticar a conta. Contacta o suporte se já não conseguires entrar."
    else -> "Não foi possível concluir. Confirma os dados ou utiliza a opção de recuperar senha."
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    tag: String
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 256) onChange(it) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().testTag(tag),
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { visible = !visible }, enabled = enabled) {
                Text(if (visible) "Ocultar" else "Mostrar")
            }
        }
    )
}

/** Firebase Auth owns credentials; no password is saved in app preferences or Firestore. */
@Composable
fun NteEmailAccessForm(enabled: Boolean, onBusyChange: (Boolean) -> Unit) {
    val auth = Firebase.auth
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(AccessMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var resetAt by remember { mutableStateOf<Long?>(null) }
    val editable = enabled && !busy

    fun changeMode(next: AccessMode) {
        mode = next
        password = ""
        confirm = ""
        notice = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = when (mode) {
                AccessMode.LOGIN -> "Entrar com email"
                AccessMode.REGISTER -> "Criar conta"
                AccessMode.RESET -> "Recuperar senha"
            },
            style = MaterialTheme.typography.titleMedium,
            color = BrassGold
        )
        OutlinedTextField(
            value = email,
            onValueChange = { if (it.length <= 254) email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth().testTag("nte_email"),
            enabled = editable,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        if (mode != AccessMode.RESET) {
            PasswordField(password, { password = it }, "Senha", editable, "nte_password")
        }
        if (mode == AccessMode.REGISTER) {
            PasswordField(confirm, { confirm = it }, "Confirmar senha", editable, "nte_confirm_password")
            Text("Utiliza pelo menos 8 caracteres. Terás de confirmar o endereço de email.", color = MutedTanText)
        }
        Button(
            enabled = editable,
            modifier = Modifier.fillMaxWidth().testTag("nte_email_submit"),
            onClick = {
                val address = email.trim()
                val action = mode
                if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                    notice = "Introduz um endereço de email válido."
                } else if (action == AccessMode.REGISTER && (password.length < 8 || password != confirm)) {
                    notice = "A senha deve ter pelo menos 8 caracteres e coincidir com a confirmação."
                } else if (action == AccessMode.LOGIN && password.isEmpty()) {
                    notice = "Introduz a senha."
                } else if (action == AccessMode.RESET && resetAt?.let { SystemClock.elapsedRealtime() - it < 60_000L } == true) {
                    notice = "Aguarda um minuto antes de voltar a pedir a recuperação."
                } else {
                    val secret = password
                    busy = true
                    onBusyChange(true)
                    notice = ""
                    scope.launch {
                        try {
                            when (action) {
                                AccessMode.REGISTER -> auth.createUserWithEmailAndPassword(address, secret).await()
                                AccessMode.LOGIN -> auth.signInWithEmailAndPassword(address, secret).await()
                                AccessMode.RESET -> {
                                    resetAt = SystemClock.elapsedRealtime()
                                    auth.setLanguageCode("pt")
                                    auth.sendPasswordResetEmail(address).await()
                                    notice = "Se existir uma conta elegível, receberás instruções de recuperação por email."
                                }
                            }
                            password = ""
                            confirm = ""
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            notice = if (action == AccessMode.RESET &&
                                (e as? FirebaseAuthException)?.errorCode == "ERROR_USER_NOT_FOUND") {
                                "Se existir uma conta elegível, receberás instruções de recuperação por email."
                            } else authMessage(e)
                        } finally {
                            busy = false
                            onBusyChange(false)
                        }
                    }
                }
            }
        ) {
            Text(if (busy) "Aguarda..." else when (mode) {
                AccessMode.LOGIN -> "Entrar"
                AccessMode.REGISTER -> "Criar conta"
                AccessMode.RESET -> "Enviar email de recuperação"
            })
        }
        if (mode == AccessMode.LOGIN) {
            OutlinedButton(
                onClick = { changeMode(AccessMode.REGISTER) },
                enabled = editable,
                modifier = Modifier.fillMaxWidth().testTag("nte_create_account")
            ) { Text("Criar nova conta") }
            TextButton(onClick = { changeMode(AccessMode.RESET) }, enabled = editable) {
                Text("Esqueceste a senha?")
            }
        } else {
            TextButton(onClick = { changeMode(AccessMode.LOGIN) }, enabled = editable) {
                Text("Voltar a entrar")
            }
        }
        if (notice.isNotBlank()) Text(notice, color = CreamText)
        Text(
            "Já jogavas com outro método? Utiliza a conta original ou contacta bytekwanza@gmail.com para recuperar o progresso.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedTanText
        )
    }
}

/** Protects the normal lobby and all of its profile/notification side effects. */
@Composable
fun NteAccountGate(user: FirebaseUser, content: @Composable (FirebaseUser) -> Unit) {
    var checked by remember(user.uid) { mutableStateOf(0) }
    var skipMigration by remember(user.uid) { mutableStateOf(false) }
    // A counter forces evaluation of the same FirebaseUser instance after reload/link.
    val state = remember(user.uid, checked, user.isEmailVerified, skipMigration) {
        val current = Firebase.auth.currentUser?.takeIf { it.uid == user.uid } ?: user
        val providers = current.providerData.map { it.providerId }.toSet()
        when {
            "password" in providers && !current.isEmailVerified -> 1
            "facebook.com" in providers && "password" !in providers &&
                "google.com" !in providers && !skipMigration -> 2
            "password" in providers && current.displayName.isNullOrBlank() -> 3
            else -> 0
        }
    }
    val current = Firebase.auth.currentUser?.takeIf { it.uid == user.uid } ?: user
    when (state) {
        1 -> EmailVerificationPanel(current) { checked++ }
        2 -> LegacyAccessPanel(current, onLinked = { checked++ }, onSkip = { skipMigration = true })
        3 -> PlayerNamePanel(current) { checked++ }
        else -> content(current)
    }
}

@Composable
private fun AccountPanel(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
            NteLegalMenu()
        }
    }
}

@Composable
private fun EmailVerificationPanel(user: FirebaseUser, onVerified: () -> Unit) {
    val auth = Firebase.auth
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var sentAt by remember { mutableStateOf<Long?>(null) }
    AccountPanel {
        Text("Confirma o teu email", style = MaterialTheme.typography.headlineSmall, color = BrassGold)
        Text("Envia o link para ${user.email.orEmpty()}, abre-o na caixa de correio e volta ao jogo.", color = CreamText)
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().testTag("nte_send_verification"),
            onClick = {
                if (sentAt?.let { SystemClock.elapsedRealtime() - it < 60_000L } == true) {
                    notice = "Aguarda um minuto antes de reenviar."
                } else {
                    busy = true
                    sentAt = SystemClock.elapsedRealtime()
                    scope.launch {
                        try {
                            check(auth.currentUser?.uid == user.uid)
                            auth.setLanguageCode("pt")
                            user.sendEmailVerification().await()
                            notice = "Link enviado. Verifica também a pasta de spam."
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { notice = authMessage(e) }
                        finally { busy = false }
                    }
                }
            }
        ) { Text("Enviar link de confirmação") }
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().testTag("nte_verify_email"),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        check(auth.currentUser?.uid == user.uid)
                        user.reload().await()
                        val refreshed = auth.currentUser
                        if (refreshed != null && refreshed.uid == user.uid && refreshed.isEmailVerified) {
                            val token = refreshed.getIdToken(true).await()
                            if (token.claims["email_verified"] == true) onVerified()
                            else notice = "A confirmação ainda não está disponível. Tenta novamente."
                        } else notice = "Email ainda não confirmado."
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { notice = authMessage(e) }
                    finally { busy = false }
                }
            }
        ) { Text("Já confirmei o email") }
        if (notice.isNotBlank()) Text(notice, color = CreamText)
        TextButton(onClick = { auth.signOut() }, enabled = !busy) { Text("Sair / utilizar outra conta") }
    }
}

/** Existing signed-in legacy accounts may link a password without replacing their UID. */
@Composable
private fun LegacyAccessPanel(user: FirebaseUser, onLinked: () -> Unit, onSkip: () -> Unit) {
    val auth = Firebase.auth
    val scope = rememberCoroutineScope()
    val address = user.email.orEmpty()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AccountPanel {
        Text("Actualiza o teu acesso", style = MaterialTheme.typography.headlineSmall, color = BrassGold)
        Text("O antigo método de entrada foi retirado. Define uma senha para continuar a usar a mesma conta, fichas e histórico.", color = CreamText)
        if (address.isNotBlank()) {
            Text(address, color = CreamText)
            PasswordField(password, { password = it }, "Nova senha", !busy, "nte_legacy_password")
            PasswordField(confirm, { confirm = it }, "Confirmar senha", !busy, "nte_legacy_confirm")
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (password.length < 8 || password != confirm) {
                        notice = "Utiliza pelo menos 8 caracteres e confirma a senha."
                    } else {
                        val secret = password
                        busy = true
                        scope.launch {
                            try {
                                check(auth.currentUser?.uid == user.uid)
                                val result = user.linkWithCredential(EmailAuthProvider.getCredential(address, secret)).await()
                                check(result.user?.uid == user.uid && auth.currentUser?.uid == user.uid)
                                user.reload().await()
                                password = ""
                                confirm = ""
                                onLinked()
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) {
                                notice = "Não foi possível associar a senha sem alterar a conta. Contacta bytekwanza@gmail.com para obter ajuda."
                            } finally { busy = false }
                        }
                    }
                }
            ) { Text("Associar senha à minha conta") }
        } else {
            Text("A conta não tem email disponível. Contacta bytekwanza@gmail.com antes de terminar a sessão.", color = CreamText)
        }
        if (notice.isNotBlank()) Text(notice, color = CreamText)
        TextButton(enabled = !busy, onClick = onSkip) { Text("Continuar com a sessão actual") }
    }
}

/** Avoid exposing the email prefix as the public in-game nickname. */
@Composable
private fun PlayerNamePanel(user: FirebaseUser, onSaved: () -> Unit) {
    val auth = Firebase.auth
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    AccountPanel {
        Text("Nome de jogador", style = MaterialTheme.typography.headlineSmall, color = BrassGold)
        Text("Escolhe o nome que os outros jogadores poderão ver.", color = CreamText)
        OutlinedTextField(
            value = name, onValueChange = { if (it.length <= 14) name = it },
            label = { Text("Nome (até 14 caracteres)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy
        )
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val nickname = name.trim()
                if (nickname.length < 2 || "@" in nickname || nickname.any { Character.isISOControl(it) }) {
                    notice = "Escolhe um nome de 2 a 14 caracteres, sem indicar o teu email."
                } else {
                    busy = true
                    scope.launch {
                        try {
                            check(auth.currentUser?.uid == user.uid)
                            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(nickname).build()).await()
                            user.reload().await()
                            onSaved()
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { notice = "Não foi possível guardar o nome. Tenta novamente." }
                        finally { busy = false }
                    }
                }
            }
        ) { Text("Começar a jogar") }
        if (notice.isNotBlank()) Text(notice, color = CreamText)
        TextButton(onClick = { auth.signOut() }, enabled = !busy) { Text("Sair") }
    }
}
