package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ScriptEntity
import com.example.ui.theme.BlockedRose
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun ScriptsScreen(
    unlocked: Boolean,
    scripts: List<ScriptEntity>,
    lastOutput: String?,
    onUnlock: (String) -> Boolean,
    onLock: () -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onSaveScript: (ScriptEntity) -> Unit,
    onRunScript: (ScriptEntity) -> Unit
) {
    if (!unlocked) {
        var password by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Gestionnaire de scripts", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Accès réservé à l'administrateur.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
            )
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    error = false
                },
                label = { Text("Mot de passe administrateur") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (error) {
                Text(
                    text = "Mot de passe incorrect",
                    style = MaterialTheme.typography.bodySmall,
                    color = BlockedRose,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Button(
                onClick = { error = !onUnlock(password) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Déverrouiller", fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    var editing by remember { mutableStateOf<ScriptEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Scripts JS (${scripts.size})", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onLock, border = BorderStroke(1.dp, ObsidianBorder)) {
                Text("Verrouiller", color = TextPrimary)
            }
        }

        lastOutput?.let { out ->
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = out,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldPrimary,
                    modifier = Modifier.padding(12.dp),
                    maxLines = 4
                )
            }
        }

        editing?.let { current ->
            var codeText by remember(current.name) { mutableStateOf(current.code) }
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(current.name, style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = codeText,
                        onValueChange = { codeText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onSaveScript(current.copy(code = codeText))
                                editing = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg)
                        ) { Text("Enregistrer") }
                        OutlinedButton(onClick = { editing = null }) { Text("Annuler", color = TextPrimary) }
                    }
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(scripts, key = { it.name }) { script ->
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(script.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${script.phase} · ${script.targetSite}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = script.isEnabled,
                                onCheckedChange = { onToggleEnabled(script.name, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary)
                            )
                        }
                        HorizontalDivider(color = ObsidianBorder)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { editing = script },
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) { Text("Éditer", color = TextPrimary) }
                            Button(
                                onClick = { onRunScript(script) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg)
                            ) { Text("Exécuter") }
                        }
                    }
                }
            }
        }
    }
}
