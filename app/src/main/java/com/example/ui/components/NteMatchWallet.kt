package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

// Display only. A null balance is unknown/unavailable, never a fabricated zero.
internal fun matchWalletAmount(value: Long?, compact: Boolean = false): String {
    if (value == null || value < 0) return "—"
    if (compact && value >= 1_000_000L) {
        val (divisor, suffix) = when {
            value >= 1_000_000_000_000L -> 1_000_000_000_000L to "T"
            value >= 1_000_000_000L -> 1_000_000_000L to "B"
            else -> 1_000_000L to "M"
        }
        val whole = value / divisor
        val tenth = (value % divisor) / (divisor / 10)
        return if (tenth == 0L) "$whole$suffix" else "$whole,$tenth$suffix"
    }
    return NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-PT")).format(value)
}

internal const val WALLET_SUPPORT_PHONE = "+351 936 924 849"
internal enum class WalletResource(val label: String, val requested: String) {
    CHIPS("Fichas virtuais", "fichas virtuais"),
    DIAMONDS("Diamantes", "diamantes de teste"),
    HATS("Chapéus", "chapéus de teste")
}

// Show the request button only for a known, exact zero. Missing/invalid
// balances must not be interpreted as a request to obtain more credits.
internal fun walletCanRequest(value: Long?): Boolean = value == 0L

internal fun walletSupportLink(resource: WalletResource): String {
    val message = if (resource == WalletResource.CHIPS)
        "Olá! Gostaria de solicitar fichas virtuais para o jogo Não te errites."
    else "Olá! Gostaria de solicitar ${resource.requested} para o desafio Tempo é dinheiro."
    val encoded = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
    return "https://wa.me/351936924849?text=$encoded"
}

private val walletGold = Color(0xFFF3CF73)
private val walletCream = Color(0xFFF5F1E8)
private val walletMuted = Color(0xFFB4BCCA)

/** Displays real balances and offers manual support for a known zero. */
@Composable
fun NteMatchWallet(
    chips: Long?,
    diamonds: Int? = null,
    hats: Int? = null,
    challengePowers: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showDetails by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf<WalletResource?>(null) }
    val shape = RoundedCornerShape(12.dp)
    val hasZero = walletCanRequest(chips) || (challengePowers &&
        (walletCanRequest(diamonds?.toLong()) || walletCanRequest(hats?.toLong())))
    Row(
        modifier = modifier.fillMaxWidth()
            .background(Color(0xE61B2330), shape)
            .border(1.dp, Color(0x667F704E), shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WalletItem(if (challengePowers) "Fichas" else "Fichas virtuais", chips, 0,
            Modifier.weight(if (challengePowers) 1.25f else 1f), walletGold, hasZero,
            onDetails = { showDetails = true }, onRequest = { requested = WalletResource.CHIPS })
        if (challengePowers) {
            WalletItem("Diamantes", diamonds?.toLong(), 1, Modifier.weight(1f),
                Color(0xFF70DEF1), hasZero, onDetails = { showDetails = true },
                onRequest = { requested = WalletResource.DIAMONDS })
            WalletItem("Chapéus", hats?.toLong(), 2, Modifier.weight(1f),
                Color(0xFFB5EF99), hasZero, onDetails = { showDetails = true },
                onRequest = { requested = WalletResource.HATS })
        } else {
            Text("Ver carteira", color = walletMuted, fontSize = 12.sp,
                modifier = Modifier.clickable { showDetails = true }.padding(8.dp))
        }
    }

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            containerColor = Color(0xFF1B2330),
            titleContentColor = walletCream,
            textContentColor = walletCream,
            title = { Text("Carteira e poderes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Fichas virtuais: ${matchWalletAmount(chips)}", color = walletGold)
                    if (chips == null) Text("Saldo ainda indisponível.", color = walletMuted)
                    if (walletCanRequest(chips)) {
                        TextButton(onClick = { showDetails = false; requested = WalletResource.CHIPS }) {
                            Text("+ Solicitar fichas", color = walletGold)
                        }
                    }
                    if (challengePowers) {
                        Text("Diamantes de teste: ${matchWalletAmount(diamonds?.toLong())}")
                        if (walletCanRequest(diamonds?.toLong())) {
                            TextButton(onClick = { showDetails = false; requested = WalletResource.DIAMONDS }) {
                                Text("+ Solicitar diamantes", color = walletGold)
                            }
                        }
                        Text("Chapéus de teste: ${matchWalletAmount(hats?.toLong())}")
                        if (walletCanRequest(hats?.toLong())) {
                            TextButton(onClick = { showDetails = false; requested = WalletResource.HATS }) {
                                Text("+ Solicitar chapéus", color = walletGold)
                            }
                        }
                        Text("Poderes temporários desta partida, sem valor monetário.", color = walletMuted, fontSize = 12.sp)
                    } else {
                        Text("Diamantes e chapéus: disponíveis apenas no desafio «Tempo é dinheiro».", color = walletMuted)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDetails = false }) { Text("Fechar", color = walletGold) } }
        )
    }

    requested?.let { resource ->
        AlertDialog(
            onDismissRequest = { requested = null },
            containerColor = Color(0xFF1B2330),
            titleContentColor = walletCream,
            textContentColor = walletCream,
            title = { Text("Obter ${resource.requested}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Para obter ${resource.requested}, deverá contactar o administrador pelo WhatsApp:")
                    Text(WALLET_SUPPORT_PHONE, color = walletGold, fontWeight = FontWeight.Bold)
                    if (resource != WalletResource.CHIPS) {
                        Text("Poderes temporários de teste. A atribuição depende do administrador.", color = walletMuted, fontSize = 12.sp)
                    }
                    Text("Deseja continuar?")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    requested = null
                    // No credit, payment or message is sent by the game. WhatsApp
                    // opens a draft only after the user explicitly confirms.
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(walletSupportLink(resource)))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        Toast.makeText(context,
                            "Não foi possível abrir o WhatsApp. Contacta $WALLET_SUPPORT_PHONE.",
                            Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.testTag("wallet_contact_yes")) { Text("Sim", color = walletGold) }
            },
            dismissButton = {
                TextButton(onClick = { requested = null }, modifier = Modifier.testTag("wallet_contact_no")) {
                    Text("Não", color = walletCream)
                }
            }
        )
    }
}

@Composable
private fun WalletItem(
    label: String,
    value: Long?,
    kind: Int,
    modifier: Modifier,
    accent: Color,
    alignZero: Boolean,
    onDetails: () -> Unit,
    onRequest: () -> Unit
) {
    // Separate the plus action from the balance-details action; label stays
    // above the count so three counters can fit a narrow portrait display.
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Ver carteira") { onDetails() },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WalletSymbol(kind, value != null && value >= 0)
            Text(label, color = walletMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = if (alignZero) 48.dp else 24.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(matchWalletAmount(value, compact = true),
                modifier = Modifier.weight(1f)
                    .semantics { contentDescription = "$label: ${value?.takeIf { it >= 0 } ?: "indisponível"}" }
                    .clickable(onClickLabel = "Ver saldo") { onDetails() },
                color = if (value != null && value >= 0) accent else walletMuted,
                fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (walletCanRequest(value)) {
                IconButton(onClick = onRequest, modifier = Modifier.size(48.dp).testTag("wallet_add_$kind")) {
                    Box(Modifier.size(28.dp).background(Color(0xFF265F46), CircleShape)
                        .border(1.dp, Color(0xFF83D49F), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "Obter $label", tint = Color.White,
                            modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletSymbol(kind: Int, available: Boolean) {
    Canvas(Modifier.size(19.dp)) {
        fun c(hex: Long) = Color(hex).copy(alpha = if (available) 1f else 0.43f)
        val w = size.width
        val h = size.height
        fun polygon(vararg points: Pair<Float, Float>): Path = Path().apply {
            moveTo(points[0].first * w, points[0].second * h)
            for (p in points.drop(1)) lineTo(p.first * w, p.second * h)
            close()
        }
        when (kind) {
            0 -> {
                drawCircle(c(0xFFAD752C), radius = w * 0.46f, center = Offset(w * 0.50f, h * 0.54f))
                drawCircle(c(0xFFF7D475), radius = w * 0.42f, center = Offset(w * 0.50f, h * 0.46f))
                drawCircle(c(0xFFC6892F), radius = w * 0.29f, center = Offset(w * 0.50f, h * 0.46f), style = Stroke(w * 0.06f))
                drawCircle(c(0xFFFFEBAE), radius = w * 0.10f, center = Offset(w * 0.40f, h * 0.32f))
            }
            1 -> {
                drawPath(polygon(0.10f to 0.35f, 0.30f to 0.10f, 0.70f to 0.10f, 0.90f to 0.35f, 0.50f to 0.93f), c(0xFF42B4D1))
                drawPath(polygon(0.30f to 0.10f, 0.70f to 0.10f, 0.85f to 0.35f, 0.15f to 0.35f), c(0xFFB9F7FF))
                drawPath(polygon(0.15f to 0.35f, 0.50f to 0.35f, 0.50f to 0.93f), c(0xFF76DAEE))
                drawPath(polygon(0.50f to 0.35f, 0.85f to 0.35f, 0.50f to 0.93f), c(0xFF16849E))
            }
            else -> {
                drawOval(c(0xFF62D887).copy(alpha = if (available) 0.36f else 0.14f),
                    topLeft = Offset(w * 0.01f, h * 0.48f), size = androidx.compose.ui.geometry.Size(w * 0.98f, h * 0.46f))
                drawPath(polygon(0.10f to 0.78f, 0.30f to 0.68f, 0.44f to 0.19f, 0.69f to 0.05f,
                    0.60f to 0.36f, 0.79f to 0.70f, 0.96f to 0.85f, 0.50f to 0.91f), c(0xFF7650BC))
                drawPath(polygon(0.30f to 0.68f, 0.33f to 0.56f, 0.72f to 0.59f, 0.79f to 0.70f), c(0xFFBCF28B))
                drawPath(polygon(0.10f to 0.78f, 0.50f to 0.84f, 0.96f to 0.85f, 0.50f to 0.96f), c(0xFF4B2D81))
            }
        }
    }
}
