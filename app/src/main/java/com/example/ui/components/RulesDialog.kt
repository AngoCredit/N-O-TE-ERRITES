package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import com.example.ui.theme.MutedTanText
import com.example.ui.theme.RedPrimary
import com.example.ui.theme.WoodCard
import com.example.ui.theme.WoodDark
import com.example.ui.theme.WoodElevated

@Composable
fun RulesDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WoodCard,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.rules_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = BrassGold
                )

                RuleGuideItem(
                    icon = Icons.Filled.Casino,
                    accent = BrassGold,
                    title = "1. Dois Dados e Saída da Base",
                    description = "Lança dois dados, toca no peão e escolhe um dos valores legais. Usa depois o outro dado no mesmo peão ou noutro. Tira 6 (ou 1 no modo rápido) para sair da base. As duplas dão jogada extra; à terceira dupla consecutiva perdes a vez e, se ainda tiveres três peões na base, o peão avançado regressa à base."
                )
                RuleGuideItem(
                    icon = Icons.Filled.FlashOn,
                    accent = RedPrimary,
                    title = "2. Eliminar Adversários (+20 casas)",
                    description = "Avança em sentido anti-horário pelas casas 1 a 19. Ao eliminares um peão adversário numa casa normal, escolhes um dos teus peões para avançar 20 casas!"
                )
                RuleGuideItem(
                    icon = Icons.Filled.Star,
                    accent = FeltEmerald,
                    title = "3. Limite nas casas F e FICHA",
                    description = "Na FICHA nunca se elimina. Nas casas F e FICHA só podem ficar dois peões no total, de qualquer cor. A regra de passagem mantém-se: dois peões da mesma cor formam uma barreira contra os adversários."
                )
                RuleGuideItem(
                    icon = Icons.Filled.EmojiEvents,
                    accent = BrassGold,
                    title = "4. Corredor I a IX e Centro (+10 casas)",
                    description = "Sobe pelo corredor romano (I até IX) e entra no Centro com o número exato. Ao entrar no Centro, escolhes outro peão teu para avançar 10 casas!"
                )

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_rules_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrassGold,
                        contentColor = WoodDark
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.close),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleGuideItem(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(WoodElevated)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = CreamText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedTanText
            )
        }
    }
}
