package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.BlockedDomainEntity
import com.example.data.ExecutionLogEntity
import com.example.domain.LogLevel
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BlockedRose
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsoleScreen(
    logs: List<ExecutionLogEntity>,
    blockedDomains: List<BlockedDomainEntity>,
    onClearLogs: () -> Unit,
    onClearBlocked: () -> Unit
) {
    var showBlocked by remember { mutableStateOf(false) }
    var levelFilter by remember { mutableStateOf<String?>(null) }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val filteredLogs = remember(logs, levelFilter) {
        if (levelFilter == null) logs else logs.filter { it.level == levelFilter }
    }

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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showBlocked,
                    onClick = { showBlocked = false },
                    label = { Text("Logs (${logs.size})") }
                )
                FilterChip(
                    selected = showBlocked,
                    onClick = { showBlocked = true },
                    label = { Text("Bloqués (${blockedDomains.size})") }
                )
            }
            OutlinedButton(
                onClick = { if (showBlocked) onClearBlocked() else onClearLogs() },
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Text("Vider", color = TextPrimary)
            }
        }

        if (!showBlocked) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = levelFilter == null, onClick = { levelFilter = null }, label = { Text("Tous") })
                listOf(LogLevel.INFO, LogLevel.SUCCESS, LogLevel.WARN, LogLevel.ERROR).forEach { lvl ->
                    FilterChip(
                        selected = levelFilter == lvl.name,
                        onClick = { levelFilter = if (levelFilter == lvl.name) null else lvl.name },
                        label = { Text(lvl.label) }
                    )
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredLogs, key = { it.id }) { log ->
                    val color = when (log.level) {
                        LogLevel.SUCCESS.name -> EmeraldPrimary
                        LogLevel.ERROR.name -> BlockedRose
                        LogLevel.WARN.name -> AmberWarn
                        else -> TextMuted
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${timeFormat.format(Date(log.timestamp))} · ${log.level} · ${log.source}",
                                style = MaterialTheme.typography.labelMedium,
                                color = color
                            )
                            Text(text = log.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            log.detail?.let { detail ->
                                Text(text = detail, style = MaterialTheme.typography.labelMedium, color = TextMuted)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(blockedDomains, key = { it.id }) { item ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.domain, style = MaterialTheme.typography.labelMedium, color = BlockedRose)
                                Text(item.reason, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Text("${item.hitCount}×", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
                if (blockedDomains.isEmpty()) {
                    item {
                        HorizontalDivider(color = ObsidianBorder)
                        Text(
                            text = "Aucun domaine externe bloqué pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
