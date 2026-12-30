package com.example.browser

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import com.example.ui.theme.ObsidianElevated
import android.webkit.CookieManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.view.ViewGroup
import com.example.domain.DomainWhitelist
import com.example.domain.SiteTarget
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@Composable
fun AccountLoginModal(
    target: SiteTarget,
    factory: RestrictedWebViewFactory,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var detected by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(target.baseUrl) }

    val loginWebView = remember(target) {
        factory.createIsolatedLoginWebView(context, target, onRendererGone = onDismiss) { resolvedUrl ->
            currentUrl = resolvedUrl
            detected = true
        }
    }

    DisposableEffect(loginWebView) {
        onDispose {
            CookieManager.getInstance().flush()
            loginWebView.stopLoading()
            (loginWebView.parent as? ViewGroup)?.removeView(loginWebView)
            loginWebView.destroy()
        }
    }

    LaunchedEffect(target) {
        while (!detected) {
            delay(1800)
            val url = runCatching { loginWebView.url }.getOrNull() ?: target.baseUrl
            currentUrl = url
            val cookies = CookieManager.getInstance().getCookie(url)
            if (DomainWhitelist.detectSessionFromCookies(target, cookies, url)) {
                detected = true
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                // Pas de clip() autour du WebView : fond arrondi uniquement
                .background(ObsidianSurface, RoundedCornerShape(28.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connexion ${target.label}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Text(
                        text = if (detected) "Cookie de session détecté automatiquement" else currentUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (detected) EmeraldPrimary else TextMuted,
                        maxLines = 1
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ObsidianElevated)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer", tint = TextPrimary)
                }
            }

            HorizontalDivider(color = ObsidianBorder)

            AndroidView(
                factory = { loginWebView },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(ObsidianBg)
            )

            HorizontalDivider(color = ObsidianBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        CookieManager.getInstance().flush()
                        onConfirmed()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (detected) EmeraldPrimary else ObsidianBg,
                        contentColor = if (detected) ObsidianBg else TextPrimary
                    )
                ) {
                    Text(
                        text = if (detected) "Valider la session ${target.label}" else "Confirmer manuellement la connexion",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
