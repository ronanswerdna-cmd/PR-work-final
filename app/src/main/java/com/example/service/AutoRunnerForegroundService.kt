package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PRWorkApplication
import com.example.R
import com.example.domain.AppTab
import com.example.domain.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AutoRunnerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var runnerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var overlayController: SystemOverlayBubbleController? = null

    private val app: PRWorkApplication
        get() = application as PRWorkApplication

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireLocks()
        overlayController = SystemOverlayBubbleController(
            context = this,
            onToggleRun = {
                if (app.engine.snapshot.value.isRunning) stopEngine() else startEngine()
            },
            onNavigateTab = { tab ->
                emitTabNavigation(tab)
                val openIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_TAB_INDEX, tab.index)
                }
                startActivity(openIntent)
            }
        )

        serviceScope.launch {
            app.engine.snapshot.collectLatest { state ->
                val limit = app.repository.preferences.config.value.batchTaskLimit
                updateNotification(state.phase.label, state.currentMessage)
                overlayController?.updateSummary(
                    isRunning = state.isRunning,
                    phaseLabel = state.phase.label,
                    batchCompleted = state.batchCompleted,
                    batchLimit = limit,
                    balanceText = state.stats.formattedBalance,
                    detailMessage = state.currentMessage
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe(buildNotification("PR Work actif", "Prêt pour l'exécution"))
        when (intent?.action) {
            ACTION_START -> {
                overlayController?.show()
                startEngine()
            }
            ACTION_STOP -> {
                stopEngine()
                stopSelf()
            }
            ACTION_SHOW_BUBBLE -> overlayController?.show()
            ACTION_HIDE_BUBBLE -> overlayController?.hide()
        }
        return START_STICKY
    }

    private fun startEngine() {
        if (runnerJob?.isActive == true) return
        app.repository.log(LogLevel.INFO, "Service", "Démarrage AutoRunnerForegroundService")
        runnerJob = serviceScope.launch {
            app.engine.runLoop()
        }
    }

    private fun stopEngine() {
        runnerJob?.cancel()
        runnerJob = null
        app.repository.log(LogLevel.INFO, "Service", "Arrêt demandé depuis le service ou la notification")
    }

    private fun acquireLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PRWork::AutoRunnerWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }

        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wm.createWifiLock(mode, "PRWork::AutoRunnerWifiLock").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, body: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(title, body))
    }

    private fun buildNotification(title: String, body: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getService(
            this,
            101,
            Intent(this, AutoRunnerForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("PR Work · $title")
            .setContentText(body)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.action_stop), stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        stopEngine()
        overlayController?.hide()
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "pr_work_runner_channel"
        const val NOTIFICATION_ID = 4109
        const val ACTION_START = "com.example.action.START"
        const val ACTION_STOP = "com.example.action.STOP"
        const val ACTION_SHOW_BUBBLE = "com.example.action.SHOW_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.example.action.HIDE_BUBBLE"
        const val EXTRA_TAB_INDEX = "extra_tab_index"

        private val _navigationEvents = MutableSharedFlow<AppTab>(extraBufferCapacity = 4)
        val navigationEvents: SharedFlow<AppTab> = _navigationEvents.asSharedFlow()

        fun emitTabNavigation(tab: AppTab) {
            _navigationEvents.tryEmit(tab)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, AutoRunnerForegroundService::class.java).setAction(action)
            if (action == ACTION_START || action == ACTION_SHOW_BUBBLE) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
