package com.example.ui

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PRWorkApplication
import com.example.data.CryptoMGBackendClient
import com.example.domain.AccountSessionState
import com.example.domain.AppAnnouncement
import com.example.domain.AppFeedPayload
import com.example.domain.AppTab
import com.example.domain.EngineConfig
import com.example.domain.EngineSnapshot
import com.example.domain.LicenseStatus
import com.example.domain.LogLevel
import com.example.domain.PermissionStatus
import com.example.domain.SiteTarget
import com.example.domain.TaskMode
import com.example.service.AutoRunnerForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PRWorkApplication
    private val repo = app.repository
    private val backendClient = CryptoMGBackendClient(application)
    val webViewFactory = app.webViewFactory

    val sessionState: StateFlow<AccountSessionState> = repo.sessionState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountSessionState())

    val config: StateFlow<EngineConfig> = repo.preferences.config
    val engineSnapshot: StateFlow<EngineSnapshot> = app.engine.snapshot

    private val _licenseStatus = MutableStateFlow(backendClient.getCachedLicenseStatus())
    val licenseStatus: StateFlow<LicenseStatus> = _licenseStatus.asStateFlow()

    private val _isCheckingLicense = MutableStateFlow(false)
    val isCheckingLicense: StateFlow<Boolean> = _isCheckingLicense.asStateFlow()

    private val _appFeed = MutableStateFlow(AppFeedPayload())
    val appFeed: StateFlow<AppFeedPayload> = _appFeed.asStateFlow()

    // Notification affichée à l'entrée à chaque ouverture de l'application
    private val _entryNotification = MutableStateFlow<AppAnnouncement?>(null)
    val entryNotification: StateFlow<AppAnnouncement?> = _entryNotification.asStateFlow()

    private val _hasUnreadUpdates = MutableStateFlow(true)
    val hasUnreadUpdates: StateFlow<Boolean> = _hasUnreadUpdates.asStateFlow()

    private val _isBrowserUnlocked = MutableStateFlow(false)
    val isBrowserUnlocked: StateFlow<Boolean> = _isBrowserUnlocked.asStateFlow()

    private val _activeTab = MutableStateFlow(AppTab.BROWSER)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _activeSite = MutableStateFlow(SiteTarget.PR_SOCIAL)
    val activeSite: StateFlow<SiteTarget> = _activeSite.asStateFlow()

    private val _permissions = MutableStateFlow(checkPermissions())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    init {
        // TikTok désactivé : migre l'ancien mode et efface l'ancienne session
        if (config.value.taskMode !in TaskMode.available) {
            repo.preferences.updateTaskMode(TaskMode.INSTAGRAM_ONLY)
        }
        clearTikTokCookies()
        viewModelScope.launch {
            repo.saveSession(SiteTarget.TIKTOK, false, null)
        }

        viewModelScope.launch {
            AutoRunnerForegroundService.navigationEvents.collect { tab ->
                if (_isBrowserUnlocked.value) {
                    _activeTab.value = tab
                }
            }
        }

        // Vérifie la clé mémorisée et récupère les nouveautés à chaque ouverture
        viewModelScope.launch {
            val savedCode = backendClient.getSavedKeyCode()
            if (savedCode.isNotBlank()) {
                _isCheckingLicense.value = true
                _licenseStatus.value = backendClient.verifyAccessKey(savedCode)
                _isCheckingLicense.value = false
            }
            refreshUpdates(showPopupOnEntry = true)
        }
    }

    // Expire uniquement les cookies TikTok (Instagram et PR.SOCIAL ne sont pas touchés)
    private fun clearTikTokCookies() {
        val cookies = CookieManager.getInstance()
        listOf("https://tiktok.com", "https://www.tiktok.com").forEach { url ->
            cookies.getCookie(url)?.split(";")?.forEach { pair ->
                val name = pair.substringBefore("=").trim()
                if (name.isNotEmpty()) {
                    val expired = "$name=; Max-Age=0; Path=/; Secure"
                    cookies.setCookie(url, expired)
                    cookies.setCookie(url, "$expired; Domain=.tiktok.com")
                }
            }
        }
        cookies.flush()
    }

    fun activateAccessKey(code: String) {
        viewModelScope.launch {
            _isCheckingLicense.value = true
            val result = backendClient.verifyAccessKey(code)
            _licenseStatus.value = result
            _isCheckingLicense.value = false
        }
    }

    fun resetAccessKey() {
        backendClient.clearLicenseCache()
        _licenseStatus.value = LicenseStatus(isValid = false)
        _isBrowserUnlocked.value = false
    }

    fun refreshUpdates(showPopupOnEntry: Boolean = false) {
        viewModelScope.launch {
            val feed = backendClient.fetchAppFeed()
            _appFeed.value = feed
            val latest = feed.announcements.firstOrNull()
            if (latest != null) {
                _hasUnreadUpdates.value = true
                if (showPopupOnEntry) {
                    _entryNotification.value = latest
                }
            }
        }
    }

    fun dismissEntryNotification() {
        _entryNotification.value = null
    }

    fun refreshPermissions() {
        _permissions.value = checkPermissions()
    }

    private fun checkPermissions(): PermissionStatus {
        val ctx = getApplication<Application>()
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        val overlayOk = Settings.canDrawOverlays(ctx)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(ctx.packageName)

        return PermissionStatus(
            notificationsGranted = notifOk,
            overlayGranted = overlayOk,
            batteryIgnored = batteryOk
        )
    }

    fun confirmAccount(target: SiteTarget) {
        if (target !in SiteTarget.available) return
        viewModelScope.launch {
            repo.saveSession(target, true, null)
            repo.log(LogLevel.SUCCESS, "Gate", "Compte ${target.label} validé")
        }
    }

    fun resetAccount(target: SiteTarget) {
        viewModelScope.launch {
            repo.saveSession(target, false, null)
            _isBrowserUnlocked.value = false
            repo.log(LogLevel.WARN, "Gate", "Session ${target.label} réinitialisée")
        }
    }

    fun unlockBrowser() {
        if (!sessionState.value.allConnected || !licenseStatus.value.isValid) return
        _isBrowserUnlocked.value = true
        _activeTab.value = AppTab.BROWSER
        AutoRunnerForegroundService.sendAction(getApplication(), AutoRunnerForegroundService.ACTION_SHOW_BUBBLE)
    }

    fun startFromGate() {
        if (!sessionState.value.allConnected || !licenseStatus.value.isValid) return
        _isBrowserUnlocked.value = true
        _activeTab.value = AppTab.BROWSER
        AutoRunnerForegroundService.sendAction(getApplication(), AutoRunnerForegroundService.ACTION_START)
    }

    fun toggleEngine() {
        val action = if (engineSnapshot.value.isRunning) {
            AutoRunnerForegroundService.ACTION_STOP
        } else {
            AutoRunnerForegroundService.ACTION_START
        }
        AutoRunnerForegroundService.sendAction(getApplication(), action)
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
        if (tab == AppTab.UPDATES) {
            _hasUnreadUpdates.value = false
        }
    }

    fun selectSite(site: SiteTarget) {
        if (site !in SiteTarget.available) return
        _activeSite.value = site
    }

    fun setTaskMode(mode: TaskMode) {
        if (mode !in TaskMode.available) return
        repo.preferences.updateTaskMode(mode)
    }

    fun setDataSaver(enabled: Boolean) {
        repo.preferences.setDataSaverEnabled(enabled)
    }

    fun setSoftwareRendering(enabled: Boolean) {
        repo.preferences.setUseSoftwareRendering(enabled)
        webViewFactory.applySoftwareRenderingToAll(enabled)
    }
}
