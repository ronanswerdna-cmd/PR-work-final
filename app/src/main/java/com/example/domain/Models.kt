package com.example.domain

enum class SiteTarget(val baseUrl: String, val label: String) {
    PR_SOCIAL("https://pr.social", "PR.SOCIAL"),
    INSTAGRAM("https://instagram.com", "Instagram"),
    TIKTOK("https://tiktok.com", "TikTok"); // désactivé, conservé pour la compatibilité

    companion object {
        val available: List<SiteTarget> get() = entries.filter { it != TIKTOK }
    }
}

enum class TaskMode(val code: String, val label: String) {
    AUTO_IG_THEN_TIKTOK("auto_ig_tiktok", "Auto : Instagram puis TikTok"),
    INSTAGRAM_ONLY("instagram_only", "Instagram uniquement"),
    TIKTOK_ONLY("tiktok_only", "TikTok uniquement"),
    FOLLOWS_ONLY("follows", "Abonnements uniquement"),
    LIKES_ONLY("likes", "J'aime uniquement");

    companion object {
        val available: List<TaskMode> get() = entries.filter { it != AUTO_IG_THEN_TIKTOK && it != TIKTOK_ONLY }
    }
}

enum class AppTab(val index: Int, val label: String) {
    BROWSER(0, "Navigateur"),
    UPDATES(1, "Mises à jour")
}

data class LicenseStatus(
    val isValid: Boolean = false,
    val code: String = "",
    val expiresAt: String = "",
    val daysLeft: Int = 0,
    val message: String = ""
)

data class AppAnnouncement(
    val id: String,
    val title: String,
    val message: String,
    val versionName: String,
    val apkDownloadUrl: String?,
    val isMandatory: Boolean,
    val createdAt: String
)

data class AppFeedPayload(
    val announcements: List<AppAnnouncement> = emptyList(),
    val contactLabel: String = "Contacter Crypto MG sur Facebook",
    val contactUrl: String = "https://www.facebook.com/share/1Ftfi5hdXM/?mibextid=wwXIfr"
)

data class PaymentOffer(
    val id: String,
    val title: String,
    val durationDays: Int,
    val amountAriary: Int,
    val formattedPrice: String
)

enum class BotPhase(val label: String) {
    IDLE("En veille"),
    CHECKING_ACCOUNTS("Vérification des comptes"),
    FETCHING_STATS("Lecture des statistiques"),
    SELECTING_TASK("Sélection d'une tâche"),
    OPENING_PANEL("Ouverture de la fiche"),
    EXTRACTING_LINK("Extraction du lien cible"),
    RUNNING_IG_ACTION("Action sur Instagram"),
    RUNNING_TT_ACTION("Action sur TikTok"),
    VERIFYING_TASK("Vérification sur PR.SOCIAL"),
    BATCH_COOLDOWN("Pause anti-ban & échauffement"),
    PAUSED_OBSTACLE("Pause obstacle / protection"),
    STOPPED("Arrêté")
}

enum class LogLevel(val label: String) {
    INFO("INFO"),
    SUCCESS("OK"),
    WARN("WARN"),
    ERROR("ERR"),
    JS("JS")
}

data class AccountSessionState(
    val prSocialConnected: Boolean = false,
    val instagramConnected: Boolean = false,
    val tiktokConnected: Boolean = false,
    val instagramUsername: String? = null,
    val tiktokUsername: String? = null,
    val prSocialVerifiedAt: Long? = null,
    val instagramVerifiedAt: Long? = null,
    val tiktokVerifiedAt: Long? = null
) {
    val connectedCount: Int
        get() = (if (prSocialConnected) 1 else 0) +
            (if (instagramConnected) 1 else 0)

    val allConnected: Boolean
        get() = prSocialConnected && instagramConnected
}

data class PermissionStatus(
    val notificationsGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val batteryIgnored: Boolean = false
)

data class StatsSnapshot(
    val r: String = "none",
    val source: String = "tasks",
    val balance: Double? = null,
    val gain: Double? = null,
    val count: Int? = null,
    val verifying: Int? = null,
    val rejected: Int? = null,
    val validated: Int? = null,
    val paidTotal: Double? = null,
    val updatedAt: Long = 0L
) {
    val formattedBalance: String
        get() = balance?.let { String.format(java.util.Locale.US, "$%.2f", it) } ?: "—"

    val formattedGain: String
        get() = gain?.let { String.format(java.util.Locale.US, "$%.2f", it) } ?: "—"
}

data class EngineConfig(
    val taskMode: TaskMode = TaskMode.INSTAGRAM_ONLY,
    val dataSaverEnabled: Boolean = true,
    val useSoftwareRendering: Boolean = false,
    val batchTaskLimit: Int = BATCH_TASK_LIMIT,
    val batchCooldownSeconds: Int = BATCH_COOLDOWN_SECONDS,
    val statsIntervalTasks: Int = STATS_INTERVAL_TASKS,
    val warmupMaxLikes: Int = WARMUP_MAX_LIKES
) {
    companion object {
        const val BATCH_TASK_LIMIT = 40
        const val BATCH_COOLDOWN_SECONDS = 900
        const val STATS_INTERVAL_TASKS = 10
        const val WARMUP_MAX_LIKES = 3
    }
}

data class EngineSnapshot(
    val isRunning: Boolean = false,
    val phase: BotPhase = BotPhase.IDLE,
    val currentTaskId: String? = null,
    val currentTaskType: String? = null,
    val currentMessage: String = "Prêt",
    val batchCompleted: Int = 0,
    val totalSessionCompleted: Int = 0,
    val cooldownRemainingSeconds: Int = 0,
    val warmupLikesUsed: Int = 0,
    val activeSite: SiteTarget = SiteTarget.PR_SOCIAL,
    val stats: StatsSnapshot = StatsSnapshot(),
    val lastInstagramHandle: String? = null,
    val lastTikTokHandle: String? = null
)

data class WhoAmIResult(
    val r: String = "none",
    val username: String = "",
    val loginRequired: Boolean = false
)

data class SelectResult(
    val r: String = "none",
    val platform: String = "instagram",
    val kind: String = "follow",
    val key: String = "",
    val label: String = "",
    val isNew: Boolean = false,
    val pauseSeconds: Int = 0,
    val scope: String = "all",
    val hint: String = "",
    val msg: String = ""
)

data class PanelResult(
    val r: String = "none",
    val platform: String = "instagram",
    val kind: String = "follow",
    val hasStart: Boolean = false,
    val hasCheck: Boolean = false,
    val expired: Boolean = false,
    val text: String = "",
    val msg: String = ""
)

data class StartResult(
    val r: String = "none",
    val msg: String = ""
)

data class LinkResult(
    val r: String = "none",
    val url: String = "",
    val msg: String = ""
)

data class IgFollowResult(
    val r: String = "notfound",
    val rateLimited: Boolean = false,
    val cx: Float? = null,
    val cy: Float? = null,
    val vw: Float? = null,
    val vh: Float? = null,
    val msg: String = ""
)

data class IgLikeResult(
    val r: String = "notfound",
    val rateLimited: Boolean = false,
    val cx: Float? = null,
    val cy: Float? = null,
    val vw: Float? = null,
    val vh: Float? = null,
    val msg: String = ""
)

data class IgStateResult(
    val r: String = "unknown",
    val rateLimited: Boolean = false
)

data class VerifyResult(
    val r: String = "none",
    val kind: String = "follow",
    val obstacle: String = "none",
    val waitSeconds: Int = 0,
    val hasCheck: Boolean = false,
    val hasCountdown: Boolean = false,
    val verifyingInFlight: Boolean = false,
    val hasContinue: Boolean = false,
    val hasClose: Boolean = false,
    val hasNextTask: Boolean = false,
    val hasPopup: Boolean = false,
    val hint: String = "",
    val msg: String = ""
)

data class WarmupResult(
    val r: String = "scrolled",
    val rateLimited: Boolean = false,
    val scrollY: Int = 0,
    val delta: Int = 0,
    val msg: String = ""
)
