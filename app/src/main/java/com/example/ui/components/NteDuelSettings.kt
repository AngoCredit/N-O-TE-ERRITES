package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.OnlineMatch
import com.example.data.duelHistory
import com.example.game.PlayerColor
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.MutedTanText

/** Only a display preference. Amounts in Firestore remain exactly the same integer chips. */
object NteCoinPreference {
    private val values = listOf("KZ", "€", "R$", "US$", "MT")
    var label by mutableStateOf("KZ")
        private set
    fun load(context: Context) {
        label = context.getSharedPreferences("nte_virtual_display", Context.MODE_PRIVATE)
            .getString("currency_label", "KZ")?.takeIf { it in values } ?: "KZ"
    }
    fun set(context: Context, value: String) {
        if (value !in values) return
        label = value
        context.getSharedPreferences("nte_virtual_display", Context.MODE_PRIVATE)
            .edit().putString("currency_label", value).apply()
    }
    fun allowed() = values
}

@Composable
fun NteCoinSettings() {
    val context = LocalContext.current
    LaunchedEffect(context) { NteCoinPreference.load(context) }
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) {
        Text("Definições · Moeda virtual: ${NteCoinPreference.label}", color = BrassGold)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Moeda virtual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Muda apenas o símbolo. As moedas não têm valor monetário e não podem ser convertidas, compradas ou levantadas.")
                NteCoinPreference.allowed().zip(listOf("Kwanza", "Euro", "Real brasileiro", "Dólar dos EUA", "Metical")).forEach { (symbol, name) ->
                    FilterChip(
                        selected = NteCoinPreference.label == symbol,
                        onClick = { NteCoinPreference.set(context, symbol) },
                        label = { Text("$symbol · $name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Concluir") } }
    )
}

@Composable
fun NteDuelSelector(duel: Boolean, color: PlayerColor, onDuel: (Boolean) -> Unit, onColor: (PlayerColor) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = duel, onClick = { onDuel(true) }, label = { Text("2 jogadores · Duelo") })
            FilterChip(selected = !duel, onClick = { onDuel(false) }, label = { Text("Mesa clássica") })
        }
        if (duel) {
            Text("Escolhe a tua cor", color = BrassGold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerColor.entries.forEach { candidate ->
                    FilterChip(
                        selected = color == candidate,
                        onClick = { onColor(candidate) },
                        label = { Text(candidate.defaultName, color = candidate.lightColor) }
                    )
                }
            }
            Text("O adversário escolhe outra cor na sala. Sem bots.", color = MutedTanText)
        }
    }
}

@Composable
fun NteDuelHistory(match: OnlineMatch, myUid: String, matches: List<OnlineMatch>?) {
    val opponent = match.parsedSlots().firstOrNull { it.uid.isNotBlank() && it.uid != myUid } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Frente a frente · ${opponent.name}", color = BrassGold)
        if (matches == null) {
            Text("A consultar o histórico…", color = MutedTanText)
        } else {
            val result = duelHistory(matches, myUid, opponent.uid)
            Text("${result.games} partidas · Tu: ${result.wins} vitórias · ${opponent.name}: ${result.losses} vitórias", color = CreamText)
        }
    }
}

@Composable
fun NteDuelStakeField(balance: Long, value: String, onChange: (String) -> Unit) {
    val parsed = value.toLongOrNull()
    val valid = parsed != null && parsed >= 0L && parsed <= balance
    OutlinedTextField(
        value = value, onValueChange = { input -> if (input.length <= 13 && input.all { it.isDigit() }) onChange(input) },
        label = { Text("Entrada por jogador (${NteCoinPreference.label} virtual)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !valid, singleLine = true, modifier = Modifier.fillMaxWidth()
    )
    Text(
        if (valid) "Saldo: ${formatChips(balance)} · Pote: ${formatChips(parsed!! * 2L)}"
        else "Indica um valor entre zero e o teu saldo: ${formatChips(balance)}.",
        color = MutedTanText
    )
}

@Composable
fun NteDuelColorPicker(match: OnlineMatch, uid: String, onPick: (PlayerColor) -> Unit, enabled: Boolean) {
    if (uid == match.hostUid || uid !in match.memberUids) return
    val host = match.parsedSlots().firstOrNull { it.uid == match.hostUid }?.color ?: return
    val own = match.parsedSlots().firstOrNull { it.uid == uid }?.color
    Text(if (uid in match.duelReadyUids) "Cor confirmada" else "Escolhe e confirma a tua cor", color = BrassGold)
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PlayerColor.entries.filter { it != host }.forEach { color ->
            FilterChip(selected = uid in match.duelReadyUids && color == own,
                onClick = { onPick(color) }, enabled = enabled,
                label = { Text(color.defaultName, color = color.lightColor) })
        }
    }
}
