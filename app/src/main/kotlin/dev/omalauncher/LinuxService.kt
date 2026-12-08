package dev.omalauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.os.IBinder
import dev.omalauncher.linux.LinuxState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LinuxService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun getResources(): Resources = application?.resources ?: super.getResources()

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            (application as App).runtime.stopLinux()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.linux_notification_channel), NotificationManager.IMPORTANCE_LOW))
        val state = (application as App).runtime.bootstrap.state
        startForeground(1, notification(state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        pending = (pending - 1).coerceAtLeast(0)
        if (!wanted) {
            if (pending == 0) stopSelf()
            return START_NOT_STICKY
        }
        if (watch == null) {
            watch =
                scope.launch {
                    state.collect { nm.notify(1, build(it)) }
                }
        }
        // Android 12+ may refuse startForeground() in a restart from the background.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(state: LinuxState) = build(state)

    private fun text(state: LinuxState): String =
        when (state) {
            is LinuxState.Installing ->
                state.progress?.let { getString(R.string.linux_notification_installing_percent, (it * 100).toInt(), getString(state.stage.label)) }
                    ?: getString(R.string.linux_notification_installing, getString(state.stage.label))
            is LinuxState.Failed -> getString(R.string.linux_notification_failed)
            LinuxState.Removing -> getString(R.string.linux_notification_removing)
            else -> getString(R.string.linux_notification_running)
        }

    private fun build(state: LinuxState): Notification =
        Notification
            .Builder(this, CHANNEL)
            .setContentTitle(text(state))
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                // End the session from the notification, like Termux's exit. Only while it runs:
                // there is nothing to stop during an install or after Linux was removed.
                if (state == LinuxState.Installed) {
                    addAction(
                        0,
                        "Stop",
                        PendingIntent.getService(
                            this@LinuxService,
                            0,
                            Intent(this@LinuxService, LinuxService::class.java).setAction(ACTION_STOP),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }
            .build()

    companion object {
        private const val CHANNEL = "session"

        /** Ends the Linux session (see [Runtime.stopLinux]) without removing it. */
        const val ACTION_STOP = "dev.omalauncher.action.STOP_SESSION"
        // Main thread only, like onStartCommand.
        private var wanted = false

        private var pending = 0

        /** Android kills the app when a service started with startForegroundService() is stopped before it calls startForeground(). */
        fun set(
            context: Context,
            on: Boolean,
        ) {
            wanted = on
            val intent = Intent(context, LinuxService::class.java)
            if (on) {
                context.startForegroundService(intent)
                pending++
            } else if (pending == 0) {
                context.stopService(intent)
            }
        }
    }
}
