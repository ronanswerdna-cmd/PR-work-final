package com.example.ui

import androidx.compose.material.icons.filled.Check
import androidx.compose.animation.animateColorAsState

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.RestrictedWebViewFactory
import com.example.domain.EngineConfig
import com.example.domain.EngineSnapshot
import com.example.domain.SiteTarget
import com.example.domain.TaskMode
import com.example.ui.theme.BlockedRose
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PrOrangePrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun BrowserScreen(
    activeSite: SiteTarget,
    config: EngineConfig,
    snapshot: EngineSnapshot,
    factory: RestrictedWebViewFactory,
    onSelectSite: (SiteTarget) -> Unit,
    onToggleEngine: () -> Unit,
    onSelectMode: (TaskMode) -> Unit,
    onToggleDataSaver: (Boolean) -> Unit,
    onToggleSoftwareRendering: (Boolean) -> Unit
) {
    var modeMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Micro-barre supérieure compacte : 2 onglets (PR.SOCIAL | IG) + Choix tâche + Start/Stop
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SiteTarget.available.forEach { target ->
                        val selected = activeSite == target
                        val shortLabel = when (target) {
                            SiteTarget.PR_SOCIAL -> "PR.SOCIAL"
                            SiteTarget.INSTAGRAM -> "Instagram"
                            SiteTarget.TIKTOK -> "TikTok"
                        }
                        Surface(
                            color = animateColorAsState(
                                if (selected) PrOrangePrimary else ObsidianElevated, label = "segment"
                            ).value,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clickable { onSelectSite(target) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = shortLabel,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) ObsidianBg else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onToggleEngine,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (snapshot.isRunning) BlockedRose else PrOrangePrimary,
                            contentColor = if (snapshot.isRunning) TextPrimary else ObsidianBg
                        )
                    ) {
                        Text(
                            text = if (snapshot.isRunning) "Stop" else "Start",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                // Ligne 2 ultra-fine : Sélecteur exact des tâches que le bot doit exécuter + compteur
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.clickable { modeMenuOpen = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Mode : ${config.taskMode.label}",
                                    fontSize = 11.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = PrOrangePrimary
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = modeMenuOpen,
                            onDismissRequest = { modeMenuOpen = false },
                            containerColor = ObsidianElevated,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            TaskMode.available.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (mode == config.taskMode) FontWeight.Bold else FontWeight.Normal,
                                            color = if (mode == config.taskMode) PrOrangePrimary else TextPrimary
                                        )
                                    },
                                    trailingIcon = {
                                        if (mode == config.taskMode) {
                                            Icon(Icons.Default.Check, contentDescription = "Mode actif", tint = PrOrangePrimary)
                                        }
                                    },
                                    onClick = {
                                        onSelectMode(mode)
                                        modeMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Text(
                        text = "${snapshot.batchCompleted}/${config.batchTaskLimit} · ${snapshot.stats.formattedBalance}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted
                    )
                }
            }
        }
        // Zone WebView (PR.SOCIAL ou Instagram)
        val activeWebView = remember(activeSite) { factory.getOrCreate(activeSite) }
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { container ->
                val targetView = factory.getOrCreate(activeSite)
                if (container.childCount != 1 || container.getChildAt(0) !== targetView) {
                    container.removeAllViews()
                    (targetView.parent as? ViewGroup)?.removeView(targetView)
                    targetView.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    container.addView(targetView)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}
