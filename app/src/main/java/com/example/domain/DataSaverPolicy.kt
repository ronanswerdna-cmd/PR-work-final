package com.example.domain

import android.net.Uri
import android.webkit.WebResourceRequest
import java.util.Locale

data class ResourceDecision(
    val blocked: Boolean,
    val reason: String? = null
)

class DataSaverPolicy {

    private val blockedExtensions = listOf(
        ".mp4", ".m4v", ".m3u8", ".ts", ".webm", ".mov", ".avi",
        ".mp3", ".m4a", ".aac", ".ogg",
        ".woff", ".woff2", ".ttf", ".otf"
    )

    private val heavyImageExtensions = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif")

    private val videoPathHints = listOf(
        "/video/",
        "/videos/",
        "/reels/",
        "/dash/",
        "bytestart=",
        "byteend=",
        "mime=video"
    )

    fun evaluate(
        request: WebResourceRequest,
        pageUrl: String?,
        dataSaverEnabled: Boolean
    ): ResourceDecision {
        val uri: Uri = request.url ?: return ResourceDecision(false)
        val url = uri.toString().lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()

        // Toujours laisser passer la navigation principale
        if (request.isForMainFrame) {
            return if (DomainWhitelist.isHostAllowed(host)) {
                ResourceDecision(false)
            } else {
                ResourceDecision(true, "domaine_externe_principal")
            }
        }

        // Bloquer systématiquement la télémétrie
        if (DomainWhitelist.isTelemetryHost(host)) {
            return ResourceDecision(true, "telemetrie")
        }

        // Ne jamais casser les pages de connexion ou captchas
        if (DomainWhitelist.isAuthOrCaptchaUrl(pageUrl) || DomainWhitelist.isAuthOrCaptchaUrl(url)) {
            return ResourceDecision(false)
        }

        // Bloquer les domaines hors whitelist
        if (host.isNotEmpty() && !DomainWhitelist.isHostAllowed(host)) {
            return ResourceDecision(true, "domaine_non_autorise")
        }

        if (!dataSaverEnabled) {
            return ResourceDecision(false)
        }

        // Bloquer vidéos, reels et polices distantes
        if (blockedExtensions.any { path.endsWith(it) }) {
            return ResourceDecision(true, "media_lourd")
        }

        if (videoPathHints.any { url.contains(it) }) {
            return ResourceDecision(true, "flux_video")
        }

        // Bloquer images CDN lourdes (avatars, carrousels) hors pages auth/captcha
        val isCdnHost = host.contains("cdninstagram.com") || host.contains("fbcdn.net")
        if (isCdnHost && heavyImageExtensions.any { path.endsWith(it) }) {
            return ResourceDecision(true, "image_cdn")
        }

        return ResourceDecision(false)
    }
}
