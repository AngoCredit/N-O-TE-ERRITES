package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.OnlineMatchRepository
import com.example.data.PlayerDirectoryEntry
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import com.example.ui.theme.FeltEmeraldLight
import com.example.ui.theme.MutedTanText
import com.example.ui.theme.RedLight
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated
import com.example.ui.theme.WoodSurface
import com.google.firebase.Timestamp

fun formatChips(amount: Long): String {
    val absStr = kotlin.math.abs(amount).toString()
    val grouped = absStr.reversed().chunked(3).joinToString(".").reversed()
    return (if (amount < 0) "-$grouped" else grouped) + " ${NteCoinPreference.label} virt."
}

@Composable
fun VirtualChipsWalletCard(
    chips: Long,
    lastDailyBonusAt: Timestamp?,
    isBusy: Boolean,
    onClaimDailyBonus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nowSec = System.currentTimeMillis() / 1000L
    val cooldownSec = 20L * 3600L
    val elapsedSec = if (lastDailyBonusAt != null) (nowSec - lastDailyBonusAt.seconds) else cooldownSec
    val canClaim = lastDailyBonusAt == null || elapsedSec >= cooldownSec
    val remainingLabel = if (!canClaim) {
        val remMin = ((cooldownSec - elapsedSec) / 60L).coerceAtLeast(1L)
        "Em ${remMin / 60L}h ${remMin % 60L}m"
    } else {
        "+250 Grátis"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WoodCard.copy(alpha = 0.94f))
            .border(1.5.dp, BrassGold.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(BrassGold.copy(alpha = 0.18f))
                    .border(1.5.dp, BrassGold, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MonetizationOn,
                    contentDescription = "Fichas virtuais",
                    tint = BrassGold,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "${formatChips(chips)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = BrassGold,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("virtual_chips_balance")
                )
                Text(
                    text = "Moedas virtuais · sem valor monetário",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedTanText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Button(
            onClick = onClaimDailyBonus,
            enabled = canClaim && !isBusy,
            modifier = Modifier
                .height(48.dp)
                .testTag("daily_bonus_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = FeltEmerald,
                contentColor = CreamText,
                disabledContainerColor = WoodSurface,
                disabledContentColor = MutedTanText
            ),
            contentPadding = PaddingValues(horizontal = 12.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CardGiftcard,
                contentDescription = null,
                tint = if (canClaim) BrassGold else MutedTanText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = remainingLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StakeSelectorSection(
    selectedStake: Long,
    availableChips: Long,
    onSelectStake: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Entrada da Mesa (Fichas Virtuais)",
            style = MaterialTheme.typography.labelLarge,
            color = BrassGold,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OnlineMatchRepository.ALLOWED_STAKES.forEach { stake ->
                val isSelected = selectedStake == stake
                val affordable = availableChips >= stake
                val label = if (stake == 0L) "Livre" else formatChips(stake)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> BrassGold
                                affordable -> WoodCard
                                else -> WoodSurface.copy(alpha = 0.6f)
                            }
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                                isSelected -> BrassGold
                                affordable -> WoodElevated
                                else -> WoodElevated.copy(alpha = 0.4f)
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectStake(stake) }
                        .padding(horizontal = 14.dp)
                        .testTag("stake_chip_$stake"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (stake > 0L) {
                            Icon(
                                imageVector = Icons.Filled.MonetizationOn,
                                contentDescription = null,
                                tint = when {
                                    isSelected -> WoodDark
                                    affordable -> BrassGold
                                    else -> MutedTanText.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isSelected -> WoodDark
                                affordable -> CreamText
                                else -> MutedTanText.copy(alpha = 0.6f)
                            }
                        )
                    }
                }
            }
        }
        val hintText = when {
            selectedStake == 0L -> "Mesa livre: joga por diversão sem gastar fichas."
            availableChips < selectedStake -> "Saldo insuficiente ($availableChips). Precisas de $selectedStake fichas."
            else -> "Cada jogador entra com ${formatChips(selectedStake)} • O vencedor leva o pote."
        }
        Text(
            text = hintText,
            style = MaterialTheme.typography.labelSmall,
            color = if (selectedStake > availableChips) RedLight else MutedTanText
        )
    }
}

@Composable
fun AdminChipsDialog(
    searchQuery: String,
    players: List<PlayerDirectoryEntry>,
    isBusy: Boolean,
    socialNotice: String?,
    errorMessage: String?,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAdjustChips: (PlayerDirectoryEntry, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var customAmountText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WoodCard,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .border(1.5.dp, BrassGold, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = BrassGold,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Gestão de Fichas (Admin)",
                                style = MaterialTheme.typography.titleLarge,
                                color = BrassGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Atribuir fichas virtuais aos jogadores",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedTanText
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isBusy,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Atualizar lista", tint = BrassGold)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("admin_dialog_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = CreamText)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = BrassGold)
                    },
                    placeholder = {
                        Text("Pesquisar nome ou código (6 chars)", color = MutedTanText.copy(alpha = 0.7f))
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = CreamText,
                        unfocusedTextColor = CreamText,
                        focusedBorderColor = BrassGold,
                        unfocusedBorderColor = WoodElevated,
                        cursorColor = BrassGold
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_search_input")
                )

                OutlinedTextField(
                    value = customAmountText,
                    onValueChange = { raw ->
                        customAmountText = raw.filter { it.isDigit() }.take(7)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    placeholder = {
                        Text("Valor personalizado opcional (ex: 2500)", color = MutedTanText.copy(alpha = 0.7f))
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = CreamText,
                        unfocusedTextColor = CreamText,
                        focusedBorderColor = FeltEmeraldLight,
                        unfocusedBorderColor = WoodElevated,
                        cursorColor = BrassGold
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_custom_amount_input")
                )

                socialNotice?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = FeltEmeraldLight
                    )
                }
                errorMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = RedLight
                    )
                }

                if (isBusy && players.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BrassGold)
                    }
                } else if (players.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum jogador encontrado.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedTanText
                        )
                    }
                } else {
                    val customVal = customAmountText.toLongOrNull()?.takeIf { it > 0L }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(players, key = { it.userId }) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(WoodSurface)
                                    .border(1.dp, WoodElevated, RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        PlayerAvatar(
                                            photoUrl = entry.photoUrl,
                                            displayName = entry.displayName,
                                            size = 38.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = CreamText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Cód: ${entry.friendCode} • ${formatChips(entry.chips)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrassGold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(100L, 500L, 1000L, 5000L).forEach { delta ->
                                        Button(
                                            onClick = { onAdjustChips(entry, delta) },
                                            enabled = !isBusy,
                                            modifier = Modifier.height(48.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = FeltEmerald,
                                                contentColor = CreamText
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("+${formatChips(delta)}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    if (customVal != null) {
                                        Button(
                                            onClick = { onAdjustChips(entry, customVal) },
                                            enabled = !isBusy,
                                            modifier = Modifier.height(48.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = BrassGold,
                                                contentColor = WoodDark
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("+${formatChips(customVal)}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onAdjustChips(entry, -100L) },
                                        enabled = !isBusy && entry.chips > 0L,
                                        modifier = Modifier.height(48.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("-100", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
