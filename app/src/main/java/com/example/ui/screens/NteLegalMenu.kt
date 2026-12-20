// NTE_VISUAL_131
package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val LEGAL_BASE = "https://bytekwanzagame1admin.vercel.app"

/** These links open the public support and privacy resources in an external app/browser. */
@Composable
fun NteLegalMenu(compact: Boolean = false) {
    var showMenu by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    fun openLink(url: String) {
        try {
            uriHandler.openUri(url)
            showMenu = false
        } catch (_: Exception) {
            Toast.makeText(context, "Não foi possível abrir o link.", Toast.LENGTH_SHORT).show()
        }
    }

    if (compact) {
        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Filled.Info, contentDescription = "Privacidade, suporte e eliminação de conta",
                tint = com.example.ui.theme.BrassGold)
        }
    } else {
    TextButton(onClick = { openLink("$LEGAL_BASE/privacidade.html") },
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Text("Política de Privacidade")
    }
    TextButton(onClick = { showMenu = true },
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 8.dp)) {
        Text("Suporte e eliminação de conta")
    }

    }

    if (showMenu) {
        AlertDialog(
            onDismissRequest = { showMenu = false },
            title = { Text("Privacidade e suporte") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { openLink("$LEGAL_BASE/privacidade.html") }) {
                        Text("Política de Privacidade")
                    }
                    TextButton(onClick = { openLink("$LEGAL_BASE/suporte.html") }) {
                        Text("Contactar suporte")
                    }
                    TextButton(onClick = { openLink("https://wa.me/351936924849") }) {
                        Text("WhatsApp: +351 936 924 849")
                    }
                    TextButton(onClick = { openLink("mailto:bytekwanza@gmail.com") }) {
                        Text("Email: bytekwanza@gmail.com")
                    }
                    TextButton(onClick = { openLink("$LEGAL_BASE/eliminar-conta.html") }) {
                        Text("Eliminar conta e dados")
                    }
                }
            },
            confirmButton = { Button(onClick = { showMenu = false }) { Text("Fechar") } }
        )
    }
}
