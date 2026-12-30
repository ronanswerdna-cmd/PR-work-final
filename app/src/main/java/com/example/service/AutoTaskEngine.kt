package com.example.service

import com.example.browser.RestrictedWebViewFactory
import com.example.data.AppRepository
import com.example.domain.BotPhase
import com.example.domain.EngineSnapshot
import com.example.domain.IgFollowResult
import com.example.domain.IgLikeResult
import com.example.domain.IgStateResult
import com.example.domain.LinkResult
import com.example.domain.LogLevel
import com.example.domain.PanelResult
import com.example.domain.SelectResult
import com.example.domain.SiteTarget
import com.example.domain.StartResult
import com.example.domain.StatsSnapshot
import com.example.domain.TaskMode
import com.example.domain.VerifyResult
import com.example.domain.WarmupResult
import com.example.domain.WhoAmIResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import org.json.JSONObject
import kotlin.random.Random

class AutoTaskEngine(
    private val webViewFactory: RestrictedWebViewFactory,
    private val scriptLoader: ScriptAssetLoader,
    private val repository: AppRepository
) {
    private val _snapshot = MutableStateFlow(EngineSnapshot())
    val snapshot: StateFlow<EngineSnapshot> = _snapshot.asStateFlow()

    private var igFollowBlockedUntilMs: Long = 0L

    suspend fun runLoop() {
        var batchCount = 0
        var sessionTotal = 0
        var tasksSinceStats = repository.preferences.config.value.statsIntervalTasks
        var lastPlatform = "instagram"
        var lastKind = "follow"
        var lastTaskKey = ""

        updateSnapshot {
            it.copy(
                isRunning = true,
                phase = BotPhase.CHECKING_ACCOUNTS,
                currentMessage = "Vérification des comptes...",
                batchCompleted = 0
            )
        }

        try {
            val whoAmI = runWhoAmI()
            if (whoAmI.r == "ok" && whoAmI.username.isNotBlank()) {
                repository.saveSession(SiteTarget.INSTAGRAM, true, whoAmI.username)
                updateSnapshot { it.copy(lastInstagramHandle = whoAmI.username) }
            }

            val ttWho = runTikTokWhoAmI()
            if (ttWho.r == "ok" && ttWho.username.isNotBlank()) {
                repository.saveSession(SiteTarget.TIKTOK, true, ttWho.username)
                updateSnapshot { it.copy(lastTikTokHandle = ttWho.username) }
            }
            while (currentCoroutineContext().isActive) {
                val cfg = repository.preferences.config.value
                val flags = resolveModeFlags(cfg.taskMode)
                val igFollowStillSafe = System.currentTimeMillis() > igFollowBlockedUntilMs

                if (batchCount >= cfg.batchTaskLimit) {
                    runCooldownWithWarmup(cfg.batchCooldownSeconds, cfg.warmupMaxLikes)
                    batchCount = 0
                    tasksSinceStats = cfg.statsIntervalTasks
                    continue
                }

                if (tasksSinceStats >= cfg.statsIntervalTasks) {
                    updateSnapshot {
                        it.copy(
                            phase = BotPhase.FETCHING_STATS,
                            activeSite = SiteTarget.PR_SOCIAL,
                            currentMessage = "Lecture des statistiques PR.SOCIAL"
                        )
                    }
                    val stats = runStats()
                    if (stats.r == "ok") {
                        updateSnapshot { it.copy(stats = stats) }
                    }
                    tasksSinceStats = 0
                }

                updateSnapshot {
                    it.copy(
                        phase = BotPhase.SELECTING_TASK,
                        activeSite = SiteTarget.PR_SOCIAL,
                        currentMessage = "Recherche de tâche (${cfg.taskMode.label})"
                    )
                }

                val effectiveAllowFollow = flags.allowFollow && (igFollowStillSafe || flags.allowTikTok)
                val select = runSelect(
                    allowFollow = effectiveAllowFollow,
                    allowLike = flags.allowLike,
                    allowIg = flags.allowInstagram,
                    allowTt = flags.allowTikTok,
                    skipContinue = false,
                    waitInProgress = false
                )

                when (select.r) {
                    "login" -> {
                        updateSnapshot { it.copy(phase = BotPhase.PAUSED_OBSTACLE, currentMessage = "Connexion PR.SOCIAL requise") }
                        return
                    }
                    "pr_pause" -> {
                        val waitSec = select.pauseSeconds.coerceIn(30, 1800)
                        updateSnapshot { it.copy(phase = BotPhase.PAUSED_OBSTACLE, currentMessage = "Pause PR.SOCIAL (${waitSec}s)") }
                        interruptibleDelaySeconds(waitSec)
                        continue
                    }
                    "pending_verify" -> {
                        lastKind = select.kind
                        val verified = runVerifyLoop(lastKind)
                        if (verified) {
                            batchCount += 1; sessionTotal += 1; tasksSinceStats += 1
                            updateSnapshot { it.copy(batchCompleted = batchCount, totalSessionCompleted = sessionTotal) }
                        }
                        continue
                    }
                    "scrolled", "next", "next_task", "closed" -> {
                        delay(randomJitter(1100L, 1800L))
                        continue
                    }
                    "inprogress_alert" -> {
                        delay(randomJitter(1500L, 2400L))
                        continue
                    }
                    "none" -> {
                        updateSnapshot { it.copy(currentMessage = "Aucune tâche disponible, nouveau scan...") }
                        delay(randomJitter(4000L, 7000L))
                        webViewFactory.loadUrlAndWait(SiteTarget.PR_SOCIAL, "${SiteTarget.PR_SOCIAL.baseUrl}/tasks")
                        continue
                    }
                    "error" -> {
                        delay(2500L)
                        continue
                    }
                    "clicked", "continue", "open_panel" -> {
                        lastPlatform = select.platform.ifBlank { "instagram" }
                        lastKind = select.kind.ifBlank { "follow" }
                        lastTaskKey = select.key.ifBlank { "$lastPlatform:$lastKind" }
                        updateSnapshot {
                            it.copy(
                                currentTaskId = lastTaskKey.take(40),
                                currentTaskType = "${lastPlatform.uppercase()} · ${lastKind.uppercase()}",
                                currentMessage = "Tâche : ${lastPlatform.uppercase()} (${lastKind})"
                            )
                        }
                    }
                }

                delay(randomJitter(900L, 1500L))
                updateSnapshot { it.copy(phase = BotPhase.OPENING_PANEL, currentMessage = "Ouverture de la fiche") }
                val panel = runPanel(effectiveAllowFollow, flags.allowLike, forceCancel = false)
                when (panel.r) {
                    "inprogress" -> {
                        val verified = runVerifyLoop(panel.kind.ifBlank { lastKind })
                        if (verified) {
                            batchCount += 1; sessionTotal += 1; tasksSinceStats += 1
                            updateSnapshot { it.copy(batchCompleted = batchCount, totalSessionCompleted = sessionTotal) }
                        }
                        continue
                    }
                    "skipped", "next_task", "cancelled", "closed", "inprogress_alert" -> {
                        delay(1200L)
                        continue
                    }
                    "start" -> {
                        lastKind = panel.kind.ifBlank { lastKind }
                        val startRes = runStart()
                        if (startRes.r == "next_task" || startRes.r == "none") {
                            delay(1200L)
                            continue
                        }
                        delay(randomJitter(1200L, 2000L))
                    }
                    "error" -> {
                        delay(1800L)
                        continue
                    }
                }

                updateSnapshot { it.copy(phase = BotPhase.EXTRACTING_LINK, currentMessage = "Extraction du lien cible") }
                val link = runLink(effectiveAllowFollow, flags.allowLike)
                if (link.r != "link" || link.url.isBlank()) {
                    if (link.r == "waiting") delay(1500L)
                    continue
                }

                val isTikTok = link.url.contains("tiktok.com", ignoreCase = true) || lastPlatform.equals("tiktok", ignoreCase = true)
                val isLike = lastKind.equals("like", ignoreCase = true)

                val actionOk = if (isTikTok) {
                    updateSnapshot {
                        it.copy(
                            phase = BotPhase.RUNNING_TT_ACTION,
                            activeSite = SiteTarget.TIKTOK,
                            currentMessage = if (isLike) "J'aime sur TikTok..." else "Abonnement sur TikTok..."
                        )
                    }
                    webViewFactory.loadUrlAndWait(SiteTarget.TIKTOK, link.url)
                    delay(randomJitter(2200L, 3400L))
                    if (isLike) performTikTokLike() else performTikTokFollow()
                } else {
                    updateSnapshot {
                        it.copy(
                            phase = BotPhase.RUNNING_IG_ACTION,
                            activeSite = SiteTarget.INSTAGRAM,
                            currentMessage = if (isLike) "J'aime sur Instagram..." else "Abonnement sur Instagram..."
                        )
                    }
                    webViewFactory.loadUrlAndWait(SiteTarget.INSTAGRAM, link.url)
                    delay(randomJitter(1800L, 3000L))
                    execRawScript(SiteTarget.INSTAGRAM, "stealth.js")
                    if (isLike) performInstagramLike() else performInstagramFollow()
                }

                if (!actionOk) {
                    webViewFactory.evaluateJs(SiteTarget.PR_SOCIAL, "window.__pbForceCancel = true;")
                    runPanel(effectiveAllowFollow, flags.allowLike, forceCancel = true)
                    webViewFactory.evaluateJs(SiteTarget.PR_SOCIAL, "window.__pbForceCancel = false;")
                    delay(1500L)
                    continue
                }

                updateSnapshot {
                    it.copy(
                        phase = BotPhase.VERIFYING_TASK,
                        activeSite = SiteTarget.PR_SOCIAL,
                        currentMessage = "Validation sur PR.SOCIAL..."
                    )
                }
                delay(randomJitter(1200L, 2000L))
                val verified = runVerifyLoop(lastKind)
                if (verified) {
                    batchCount += 1
                    sessionTotal += 1
                    tasksSinceStats += 1
                    updateSnapshot {
                        it.copy(
                            batchCompleted = batchCount,
                            totalSessionCompleted = sessionTotal,
                            currentMessage = "Validée ($batchCount/${cfg.batchTaskLimit})"
                        )
                    }
                }

                delay(randomJitter(2800L, 5200L))
            }
        } catch (_: CancellationException) {
            repository.log(LogLevel.INFO, "Engine", "Arrêt demandé")
        } catch (t: Throwable) {
            repository.log(LogLevel.ERROR, "Engine", "Erreur : ${t.message ?: t::class.simpleName}")
        } finally {
            updateSnapshot {
                it.copy(
                    isRunning = false,
                    phase = BotPhase.STOPPED,
                    currentMessage = "Arrêté",
                    cooldownRemainingSeconds = 0
                )
            }
        }
    }
    private suspend fun performInstagramFollow(): Boolean {
        repeat(2) { attempt ->
            val res = runIgFollow()
            if (res.rateLimited) {
                handleInstagramRateLimit()
                return false
            }
            when (res.r) {
                "clicked", "already" -> {
                    delay(randomJitter(2400L, 3200L))
                    val state = runIgFollowState()
                    if (state.rateLimited) {
                        handleInstagramRateLimit()
                        return false
                    }
                    if (res.r == "clicked" && state.r != "following") {
                        igFollowBlockedUntilMs = System.currentTimeMillis() + 30 * 60 * 1000L
                        repository.log(LogLevel.WARN, "AntiPause", "Abonnement Instagram annulé par IG : bascule sur Likes/TikTok pendant 30 min")
                        return false
                    }
                    return state.r == "following" || res.r == "already"
                }
                "dismissed" -> {
                    delay(1000L)
                    if (attempt == 1) return false
                }
                "login", "unavailable", "notfound", "error" -> return false
            }
        }
        return false
    }

    private suspend fun performInstagramLike(): Boolean {
        repeat(2) { attempt ->
            val res = runIgLike(locateOnly = false)
            if (res.rateLimited) {
                handleInstagramRateLimit()
                return false
            }
            when (res.r) {
                "already" -> return true
                "located", "clicked" -> {
                    if (res.r == "located" && res.cx != null && res.cy != null && res.vw != null && res.vh != null) {
                        webViewFactory.tapViewport(SiteTarget.INSTAGRAM, res.cx, res.cy, res.vw, res.vh)
                    }
                    delay(randomJitter(1800L, 2600L))
                    var state = runIgLikeState()
                    if (state.r != "liked" && res.cx != null && res.cy != null && res.vw != null && res.vh != null) {
                        webViewFactory.tapViewport(SiteTarget.INSTAGRAM, res.cx, res.cy, res.vw, res.vh)
                        delay(randomJitter(1600L, 2400L))
                        state = runIgLikeState()
                    }
                    return state.r == "liked"
                }
                "dismissed" -> {
                    delay(1000L)
                    if (attempt == 1) return false
                }
                "login", "unavailable", "notfound", "error" -> return false
            }
        }
        return false
    }

    private suspend fun performTikTokFollow(): Boolean {
        val res = runTikTokFollow()
        if (res.rateLimited) {
            updateSnapshot { it.copy(phase = BotPhase.PAUSED_OBSTACLE, currentMessage = "Limite TikTok détectée (5 min)") }
            interruptibleDelaySeconds(300)
            return false
        }
        if (res.r == "already") return true
        if (res.r == "clicked") {
            delay(randomJitter(2200L, 3000L))
            var state = runTikTokState()
            if (state.r != "done" && res.cx != null && res.cy != null && res.vw != null && res.vh != null) {
                webViewFactory.tapViewport(SiteTarget.TIKTOK, res.cx, res.cy, res.vw, res.vh)
                delay(randomJitter(1800L, 2500L))
                state = runTikTokState()
            }
            return state.r == "done"
        }
        return false
    }

    private suspend fun performTikTokLike(): Boolean {
        val res = runTikTokLike()
        if (res.rateLimited) {
            updateSnapshot { it.copy(phase = BotPhase.PAUSED_OBSTACLE, currentMessage = "Limite TikTok détectée (5 min)") }
            interruptibleDelaySeconds(300)
            return false
        }
        if (res.r == "already") return true
        if (res.r == "clicked") {
            delay(randomJitter(2000L, 2800L))
            var state = runTikTokState()
            if (state.r != "done" && res.cx != null && res.cy != null && res.vw != null && res.vh != null) {
                webViewFactory.tapViewport(SiteTarget.TIKTOK, res.cx, res.cy, res.vw, res.vh)
                delay(randomJitter(1800L, 2400L))
                state = runTikTokState()
            }
            return state.r == "done"
        }
        return false
    }
    private suspend fun runVerifyLoop(taskKind: String): Boolean {
        repeat(6) {
            val clickRes = runVerify(mode = "click", forceCancel = false)
            when (clickRes.r) {
                "wait_countdown" -> {
                    val waitSec = clickRes.waitSeconds.coerceIn(1, 30)
                    interruptibleDelaySeconds(waitSec)
                }
                "kept_task", "resumed" -> delay(1000L)
                "clicked_verify" -> {
                    delay(randomJitter(1600L, 2500L))
                    val checkRes = runVerify(mode = "check_only", forceCancel = false)
                    if (checkRes.r == "confirmed") return true
                    if (checkRes.waitSeconds > 0) {
                        interruptibleDelaySeconds(checkRes.waitSeconds.coerceIn(1, 30))
                    } else if (checkRes.obstacle == "not_done" || checkRes.obstacle == "expired") {
                        return false
                    }
                }
                "obstacle" -> {
                    if (clickRes.obstacle == "rate") interruptibleDelaySeconds(180)
                    return false
                }
                "none" -> {
                    if (clickRes.hasNextTask) runVerify(mode = "next_task", forceCancel = false)
                    return false
                }
                "error" -> return false
            }
        }
        return false
    }

    private suspend fun handleInstagramRateLimit() {
        igFollowBlockedUntilMs = System.currentTimeMillis() + 30 * 60 * 1000L
        updateSnapshot { it.copy(phase = BotPhase.PAUSED_OBSTACLE, currentMessage = "Limite Instagram : bascule TikTok") }
        delay(2000L)
    }

    private suspend fun runCooldownWithWarmup(seconds: Int, maxLikes: Int) {
        var likesUsed = 0
        val likeMarks = listOf((seconds * 0.22).toInt(), (seconds * 0.52).toInt(), (seconds * 0.78).toInt())
        webViewFactory.loadUrlAndWait(SiteTarget.INSTAGRAM, SiteTarget.INSTAGRAM.baseUrl)
        delay(2000L)
        execRawScript(SiteTarget.INSTAGRAM, "stealth.js")

        for (remaining in seconds downTo 1) {
            if (!currentCoroutineContext().isActive) break
            val elapsed = seconds - remaining
            updateSnapshot {
                it.copy(
                    phase = BotPhase.BATCH_COOLDOWN,
                    activeSite = SiteTarget.INSTAGRAM,
                    cooldownRemainingSeconds = remaining,
                    warmupLikesUsed = likesUsed,
                    currentMessage = "Pause anti-ban ${remaining / 60}m${(remaining % 60).toString().padStart(2, '0')}s"
                )
            }
            if (elapsed > 0 && elapsed % 18 == 0) {
                val allowLikeNow = likesUsed < maxLikes && likeMarks.any { elapsed in it..(it + 18) }
                val warmup = runWarmup(allowLikeNow)
                if (warmup.r == "liked") likesUsed += 1
            }
            delay(1000L)
        }
        updateSnapshot { it.copy(cooldownRemainingSeconds = 0, warmupLikesUsed = 0) }
    }

    suspend fun runManualScript(scriptName: String, target: SiteTarget): String {
        val code = scriptLoader.loadScriptCode(scriptName)
            ?: return """{"error":"Script désactivé ou introuvable"}"""
        return webViewFactory.evaluateJs(target, code)
    }

    private suspend fun interruptibleDelaySeconds(seconds: Int) {
        for (i in seconds downTo 1) {
            if (!currentCoroutineContext().isActive) break
            updateSnapshot { it.copy(cooldownRemainingSeconds = i) }
            delay(1000L)
        }
        updateSnapshot { it.copy(cooldownRemainingSeconds = 0) }
    }

    private data class ModeFlags(
        val allowFollow: Boolean,
        val allowLike: Boolean,
        val allowInstagram: Boolean,
        val allowTikTok: Boolean
    )

    private fun resolveModeFlags(mode: TaskMode): ModeFlags = when (mode) {
        TaskMode.AUTO_IG_THEN_TIKTOK -> ModeFlags(allowFollow = true, allowLike = true, allowInstagram = true, allowTikTok = true)
        TaskMode.INSTAGRAM_ONLY -> ModeFlags(allowFollow = true, allowLike = true, allowInstagram = true, allowTikTok = false)
        TaskMode.TIKTOK_ONLY -> ModeFlags(allowFollow = true, allowLike = true, allowInstagram = false, allowTikTok = true)
        TaskMode.FOLLOWS_ONLY -> ModeFlags(allowFollow = true, allowLike = false, allowInstagram = true, allowTikTok = true)
        TaskMode.LIKES_ONLY -> ModeFlags(allowFollow = false, allowLike = true, allowInstagram = true, allowTikTok = true)
    }

    private suspend fun runWhoAmI(): WhoAmIResult {
        val j = execScriptJson(SiteTarget.INSTAGRAM, "ig_whoami.js")
        return WhoAmIResult(j.optString("r", "none"), j.optString("u", ""), j.optBoolean("login", false))
    }

    private suspend fun runTikTokWhoAmI(): WhoAmIResult {
        val j = execScriptJson(SiteTarget.TIKTOK, "tiktok_whoami.js")
        return WhoAmIResult(j.optString("r", "none"), j.optString("username", ""), j.optBoolean("loginRequired", false))
    }

    private suspend fun runStats(): StatsSnapshot {
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_stats.js")
        return StatsSnapshot(
            r = j.optString("r", "none"),
            source = j.optString("source", "tasks"),
            balance = if (j.has("balance")) j.optDouble("balance") else null,
            gain = if (j.has("gain")) j.optDouble("gain") else null,
            count = if (j.has("count")) j.optInt("count") else null,
            verifying = if (j.has("verifying")) j.optInt("verifying") else null,
            rejected = if (j.has("rejected")) j.optInt("rejected") else null,
            validated = if (j.has("validated")) j.optInt("validated") else null,
            paidTotal = if (j.has("paid_total")) j.optDouble("paid_total") else null,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun runSelect(
        allowFollow: Boolean,
        allowLike: Boolean,
        allowIg: Boolean,
        allowTt: Boolean,
        skipContinue: Boolean,
        waitInProgress: Boolean
    ): SelectResult {
        val preamble = "window.__pbAllowFollow = $allowFollow; window.__pbAllowLike = $allowLike; " +
            "window.__pbAllowIg = $allowIg; window.__pbAllowTt = $allowTt; " +
            "window.__pbSkipContinue = $skipContinue; window.__pbWaitInProgress = $waitInProgress; "
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_select.js", preamble)
        return SelectResult(
            r = j.optString("r", "none"),
            platform = j.optString("p", "instagram"),
            kind = j.optString("k", "follow"),
            key = j.optString("key", ""),
            label = j.optString("t", ""),
            isNew = j.optBoolean("isNew", false),
            pauseSeconds = j.optInt("pauseSeconds", 0),
            scope = j.optString("scope", "all"),
            hint = j.optString("hint", ""),
            msg = j.optString("msg", "")
        )
    }
    private suspend fun runPanel(allowFollow: Boolean, allowLike: Boolean, forceCancel: Boolean): PanelResult {
        val preamble = "window.__pbAllowFollow = $allowFollow; window.__pbAllowLike = $allowLike; window.__pbForceCancel = $forceCancel; "
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_panel.js", preamble)
        return PanelResult(
            r = j.optString("r", "none"),
            platform = j.optString("p", "instagram"),
            kind = j.optString("k", "follow"),
            hasStart = j.optBoolean("start", false),
            hasCheck = j.optBoolean("check", false),
            expired = j.optBoolean("expired", false),
            text = j.optString("text", ""),
            msg = j.optString("msg", "")
        )
    }

    private suspend fun runStart(): StartResult {
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_start.js")
        return StartResult(r = j.optString("r", "none"), msg = j.optString("msg", ""))
    }

    private suspend fun runLink(allowFollow: Boolean, allowLike: Boolean): LinkResult {
        val preamble = "window.__pbAllowFollow = $allowFollow; window.__pbAllowLike = $allowLike; "
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_link.js", preamble)
        return LinkResult(r = j.optString("r", "none"), url = j.optString("u", ""), msg = j.optString("msg", ""))
    }

    private suspend fun runIgFollow(): IgFollowResult {
        val j = execScriptJson(SiteTarget.INSTAGRAM, "auto_ig_follow.js")
        return IgFollowResult(r = j.optString("r", "notfound"), rateLimited = j.optBoolean("rate", false), msg = j.optString("msg", ""))
    }

    private suspend fun runIgFollowState(): IgStateResult {
        val j = execScriptJson(SiteTarget.INSTAGRAM, "auto_ig_state.js")
        return IgStateResult(r = j.optString("r", "unknown"), rateLimited = j.optBoolean("rate", false))
    }

    private suspend fun runIgLike(locateOnly: Boolean): IgLikeResult {
        val preamble = "window.__pbLocateOnly = $locateOnly; "
        val j = execScriptJson(SiteTarget.INSTAGRAM, "ig_like.js", preamble)
        return IgLikeResult(
            r = j.optString("r", "notfound"),
            rateLimited = j.optBoolean("rate", false),
            cx = if (j.has("cx")) j.optDouble("cx").toFloat() else null,
            cy = if (j.has("cy")) j.optDouble("cy").toFloat() else null,
            vw = if (j.has("vw")) j.optDouble("vw").toFloat() else null,
            vh = if (j.has("vh")) j.optDouble("vh").toFloat() else null,
            msg = j.optString("msg", "")
        )
    }

    private suspend fun runIgLikeState(): IgStateResult {
        val j = execScriptJson(SiteTarget.INSTAGRAM, "ig_like_state.js")
        return IgStateResult(r = j.optString("r", "unknown"), rateLimited = j.optBoolean("rate", false))
    }

    private suspend fun runTikTokFollow(): IgFollowResult {
        val j = execScriptJson(SiteTarget.TIKTOK, "auto_tiktok_follow.js")
        return IgFollowResult(
            r = j.optString("r", "notfound"),
            rateLimited = j.optBoolean("rateLimited", false),
            cx = if (j.has("cx")) j.optDouble("cx").toFloat() else null,
            cy = if (j.has("cy")) j.optDouble("cy").toFloat() else null,
            vw = if (j.has("vw")) j.optDouble("vw").toFloat() else null,
            vh = if (j.has("vh")) j.optDouble("vh").toFloat() else null,
            msg = j.optString("msg", "")
        )
    }

    private suspend fun runTikTokLike(): IgLikeResult {
        val j = execScriptJson(SiteTarget.TIKTOK, "auto_tiktok_like.js")
        return IgLikeResult(
            r = j.optString("r", "notfound"),
            rateLimited = j.optBoolean("rateLimited", false),
            cx = if (j.has("cx")) j.optDouble("cx").toFloat() else null,
            cy = if (j.has("cy")) j.optDouble("cy").toFloat() else null,
            vw = if (j.has("vw")) j.optDouble("vw").toFloat() else null,
            vh = if (j.has("vh")) j.optDouble("vh").toFloat() else null,
            msg = j.optString("msg", "")
        )
    }

    private suspend fun runTikTokState(): IgStateResult {
        val j = execScriptJson(SiteTarget.TIKTOK, "auto_tiktok_state.js")
        return IgStateResult(r = j.optString("r", "unknown"), rateLimited = j.optBoolean("rateLimited", false))
    }

    private suspend fun runVerify(mode: String, forceCancel: Boolean): VerifyResult {
        val preamble = "window.__pbVerifyMode = '$mode'; window.__pbForceCancel = $forceCancel; "
        val j = execScriptJson(SiteTarget.PR_SOCIAL, "auto_verify.js", preamble)
        return VerifyResult(
            r = j.optString("r", "none"),
            kind = j.optString("k", "follow"),
            obstacle = j.optString("obstacle", "none"),
            waitSeconds = j.optInt("waitSeconds", 0),
            hasCheck = j.optBoolean("hasCheck", false),
            hasCountdown = j.optBoolean("hasCountdown", false),
            verifyingInFlight = j.optBoolean("verifyingInFlight", false),
            hasContinue = j.optBoolean("hasContinue", false),
            hasClose = j.optBoolean("hasClose", false),
            hasNextTask = j.optBoolean("hasNextTask", false),
            hasPopup = j.optBoolean("hasPopup", false),
            hint = j.optString("hint", ""),
            msg = j.optString("msg", "")
        )
    }

    private suspend fun runWarmup(allowLike: Boolean): WarmupResult {
        val preamble = "window.__pbWarmupAllowLike = $allowLike; "
        val j = execScriptJson(SiteTarget.INSTAGRAM, "auto_ig_warmup.js", preamble)
        return WarmupResult(
            r = j.optString("r", "scrolled"),
            rateLimited = j.optBoolean("rate", false),
            scrollY = j.optInt("scrollY", 0),
            delta = j.optInt("delta", 0),
            msg = j.optString("msg", "")
        )
    }

    private suspend fun execRawScript(target: SiteTarget, scriptName: String) {
        val code = scriptLoader.loadScriptCode(scriptName) ?: return
        webViewFactory.evaluateJs(target, code)
    }

    private suspend fun execScriptJson(target: SiteTarget, scriptName: String, preamble: String = ""): JSONObject {
        val code = scriptLoader.loadScriptCode(scriptName) ?: return JSONObject()
        val raw = webViewFactory.evaluateJs(target, "$preamble\n$code")
        return scriptLoader.decodeJsonResult(raw)
    }

    private fun updateSnapshot(reducer: (EngineSnapshot) -> EngineSnapshot) {
        _snapshot.value = reducer(_snapshot.value)
    }

    private fun randomJitter(minMs: Long, maxMs: Long): Long = Random.nextLong(minMs, maxMs + 1L)
}
