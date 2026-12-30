package com.example.domain

import android.net.Uri
import java.util.Locale

object DomainWhitelist {

    private val allowedHostSuffixes = listOf(
        "pr.social",
        "instagram.com",
        "cdninstagram.com",
        "tiktok.com",
        "tiktokcdn.com",
        "tiktokv.com",
        "musical.ly",
        "byteoversea.com",
        "fbcdn.net",
        "facebook.com",
        "m.me",
        "fbsbx.com",
        "gstatic.com",
        "google.com",
        "recaptcha.net",
        "hcaptcha.com",
        "https://cloudflare.com"
    )

    private val telemetryHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "connect.facebook.net",
        "https://instagram.com",
        "https://instagram.com",
        "sentry.io",
        "hotjar.com",
        "amplitude.com",
        "mixpanel.com",
        "mc.yandex.ru"
    )

    private val igSessionKeys = listOf("sessionid", "ds_user_id")
    private val ttSessionKeys = listOf("sessionid", "sid_tt", "uid_tt")
    private val prSessionKeys = listOf("session", "phpsessid", "remember", "auth", "token", "jwt", "user_id", "pr_session")

    fun isHostAllowed(host: String?): Boolean {
        val clean = host?.lowercase(Locale.ROOT)?.trim() ?: return false
        if (clean.isEmpty()) return false
        return allowedHostSuffixes.any { suffix ->
            clean == suffix || clean.endsWith(".$suffix")
        }
    }

    fun isTelemetryHost(host: String?): Boolean {
        val clean = host?.lowercase(Locale.ROOT)?.trim() ?: return false
        return telemetryHosts.any { suffix ->
            clean == suffix || clean.endsWith(".$suffix")
        }
    }

    fun isAuthOrCaptchaUrl(url: String?): Boolean {
        val u = url?.lowercase(Locale.ROOT) ?: return false
        return listOf(
            "/login",
            "/signin",
            "/auth",
            "/accounts/login",
            "/challenge",
            "/checkpoint",
            "/two_factor",
            "/captcha",
            "recaptcha",
            "hcaptcha",
            "turnstile"
        ).any { u.contains(it) }
    }

    fun detectSessionFromCookies(
        target: SiteTarget,
        rawCookies: String?,
        currentUrl: String?
    ): Boolean {
        if (rawCookies.isNullOrBlank()) return false
        if (isAuthOrCaptchaUrl(currentUrl)) return false

        val parsed = rawCookies
            .split(";")
            .mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0) null
                else entry.substring(0, idx).trim().lowercase(Locale.ROOT) to entry.substring(idx + 1).trim()
            }
            .toMap()

        return when (target) {
            SiteTarget.INSTAGRAM -> {
                igSessionKeys.all { key ->
                    val value = parsed[key]
                    !value.isNullOrBlank() && value != "deleted" && value != "\"\""
                }
            }
            SiteTarget.TIKTOK -> {
                ttSessionKeys.any { key ->
                    val value = parsed[key]
                    !value.isNullOrBlank() && value != "deleted" && value != "\"\""
                }
            }
            SiteTarget.PR_SOCIAL -> {
                val hasStrongCookie = prSessionKeys.any { key ->
                    parsed.entries.any { (k, v) ->
                        k.contains(key) && v.length >= 6 && v != "deleted"
                    }
                }
                val hostMatches = runCatching { Uri.parse(currentUrl).host?.contains("pr.social") == true }.getOrDefault(false)
                val awayFromLanding = currentUrl != null && !currentUrl.trimEnd('/').equals("https://pr.social", ignoreCase = true)
                hasStrongCookie && (hostMatches || awayFromLanding)
            }
        }
    }

    fun resolveExternalIntentToHttps(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val uri = Uri.parse(trimmed)
            val host = uri.host ?: return null
            return if (isHostAllowed(host)) trimmed else null
        }

        if (lower.startsWith("instagram://")) {
            val uri = Uri.parse(trimmed)
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            val username = uri.getQueryParameter("username")
            val shortcode = uri.getQueryParameter("id") ?: uri.getQueryParameter("shortcode")
            return when {
                host == "user" && !username.isNullOrBlank() -> "https://instagram.com{Uri.encode(username)}/"
                host == "media" && !shortcode.isNullOrBlank() -> "https://instagram.com{Uri.encode(shortcode)}/"
                else -> "https://instagram.com"
            }
        }

        if (lower.startsWith("tiktok://") || lower.startsWith("snssdk1233://")) {
            val uri = Uri.parse(trimmed)
            val path = uri.path.orEmpty()
            return if (path.isNotBlank()) "https://tiktok.com$path" else "https://tiktok.com"
        }

        if (lower.startsWith("intent://")) {
            val fallbackRegex = Regex("S\\.browser_fallback_url=([^;]+)")
            val fallback = fallbackRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let(Uri::decode)
            if (!fallback.isNullOrBlank() && fallback.startsWith("http")) {
                return resolveExternalIntentToHttps(fallback)
            }
            val cleaned = trimmed.removePrefix("intent://").substringBefore("#Intent")
            val candidate = when {
                cleaned.contains("tiktok.com") -> "https://$cleaned"
                cleaned.contains("instagram.com") -> "https://$cleaned"
                else -> "https://instagram.com"
            }
            val host = Uri.parse(candidate).host
            return if (isHostAllowed(host)) candidate else null
        }

        return null
    }
}
