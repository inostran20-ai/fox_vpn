package com.fox.vpn.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.fox.vpn.MainActivity
import com.fox.vpn.R
import com.fox.vpn.model.Profile
import com.fox.vpn.store.ProfileStore
import com.fox.vpn.store.Settings
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TrafficStats(
    val uplinkBytes: Long = 0L,
    val downlinkBytes: Long = 0L,
)

sealed class VpnState {
    data object Stopped : VpnState()
    data object Starting : VpnState()
    data class Running(val profile: Profile) : VpnState()
    data class Failed(val message: String) : VpnState()
}

class FoxVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: CoreController? = null
    private var tunDescriptor: android.os.ParcelFileDescriptor? = null

    private val callback = object : CoreCallbackHandler {
        override fun onEmitStatus(level: Long, message: String?): Long {
            Log.d(TAG, "core status: $message")
            return 0L
        }

        override fun shutdown(): Long {
            Log.i(TAG, "core shutdown callback")
            return 0L
        }

        override fun startup(): Long {
            Log.i(TAG, "core startup callback")
            return 0L
        }
    }

    override fun onCreate() {
        super.onCreate()
        Seq.setContext(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            else -> {
                val profileJson = intent?.getStringExtra(EXTRA_PROFILE)
                if (profileJson == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                serviceScope.launch {
                    connect(profileJson)
                }
                return START_STICKY
            }
        }
    }

    private suspend fun connect(profileJson: String) = withContext(Dispatchers.IO) {
        if (stateFlow.value is VpnState.Running) stopCore()
        _stateFlow.value = VpnState.Starting
        try {
            val profile = decodeProfile(profileJson)
            val store = ProfileStore(applicationContext)
            val settings = store.loadSettings()
            val config = XrayConfigBuilder.build(profile, settings)

            startForegroundNotification()

            val descriptor = establishTun()
                ?: throw IllegalStateException("VPN permission missing or TUN unavailable")
            tunDescriptor = descriptor

            val newController = Libv2ray.newCoreController(callback)
            controller = newController
            newController.startLoop(config, descriptor.detachFd())

            _stateFlow.value = VpnState.Running(profile)
            startStatsLoop(newController)
        } catch (e: Exception) {
            Log.e(TAG, "connect failed", e)
            _stateFlow.value = VpnState.Failed(e.message ?: "unknown error")
            stopCore()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun decodeProfile(json: String): Profile =
        com.google.gson.Gson().fromJson(json, Profile::class.java)
            ?: throw IllegalStateException("profile decode failed")

    private fun establishTun(): android.os.ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(SESSION_NAME)
            .setMtu(TUN_MTU)
            .addAddress(TUN_ADDRESS, 24)
            .addDnsServer(TUN_DNS)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
        setDisallowOwnApp(builder)
        return builder.establish()
    }

    private fun setDisallowOwnApp(builder: Builder) {
        try {
            builder.addDisallowedApplication(packageName)
        } catch (e: Exception) {
            Log.w(TAG, "cannot disallow own package", e)
        }
    }

    private fun startStatsLoop(core: CoreController) {
        serviceScope.launch {
            var totalUp = 0L
            var totalDown = 0L
            while (isActive && stateFlow.value is VpnState.Running) {
                try {
                    val raw = core.queryAllOutboundTrafficStats()
                    val parsed = parseStats(raw)
                    if (parsed != null) {
                        totalUp += parsed.uplinkBytes
                        totalDown += parsed.downlinkBytes
                        _statsFlow.value = TrafficStats(totalUp, totalDown)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "stats poll failed", e)
                }
                delay(1000L)
            }
        }
    }

    /**
     * Stats format: "tag,direction,value;tag,direction,value;" where direction
     * is uplink/downlink and values are counters that reset on read.
     */
    private fun parseStats(raw: String?): TrafficStats? {
        if (raw.isNullOrBlank()) return null
        var up = 0L
        var down = 0L
        for (entry in raw.split(';')) {
            val parts = entry.split(',')
            if (parts.size != 3) continue
            val value = parts[2].toLongOrNull() ?: continue
            when (parts[1]) {
                "uplink" -> up += value
                "downlink" -> down += value
            }
        }
        return TrafficStats(up, down)
    }

    private fun stopVpn() {
        serviceScope.launch {
            stopCore()
            _stateFlow.value = VpnState.Stopped
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun stopCore() = withContext(Dispatchers.IO) {
        try {
            controller?.stopLoop()
        } catch (e: Exception) {
            Log.w(TAG, "stopLoop failed", e)
        } finally {
            controller = null
            runCatching { tunDescriptor?.close() }
            tunDescriptor = null
        }
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
        val intent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_connected))
            .setSmallIcon(R.drawable.ic_stat_fox)
            .setOngoing(true)
            .setContentIntent(intent)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val TAG = "FoxVpnService"
        private const val CHANNEL_ID = "fox_vpn_state"
        private const val NOTIFICATION_ID = 42
        private const val EXTRA_PROFILE = "extra_profile"
        private const val SESSION_NAME = "Fox VPN"
        private const val TUN_MTU = 1500
        private const val TUN_ADDRESS = "26.26.26.1"
        private const val TUN_DNS = "26.26.26.2"
        const val ACTION_STOP = "com.fox.vpn.ACTION_STOP"

        private val _stateFlow = MutableStateFlow<VpnState>(VpnState.Stopped)
        val stateFlow: StateFlow<VpnState> = _stateFlow

        private val _statsFlow = MutableStateFlow<TrafficStats>(TrafficStats())
        val statsFlow: StateFlow<TrafficStats> = _statsFlow

        fun start(context: Context, profile: Profile) {
            val intent = Intent(context, FoxVpnService::class.java)
            intent.putExtra(EXTRA_PROFILE, com.google.gson.Gson().toJson(profile))
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, FoxVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun setState(state: VpnState) {
            _stateFlow.value = state
        }

        fun resetStats() {
            _statsFlow.value = TrafficStats()
        }
    }
}
