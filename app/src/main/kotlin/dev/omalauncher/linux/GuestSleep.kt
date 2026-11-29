package dev.omalauncher.linux

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.omalauncher.storage.LauncherData
import dev.omalauncher.system.registerNotExported
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "guest-sleep"

/**
 * Phone build: Linux sleeps while the screen is off, so its daemons stop keeping the phone and its mobile radio
 * awake. A minute after the screen goes off every guest process is stopped (SIGSTOP), unless Linux is busy: a job
 * of the launcher's runs ([Proot.jobs]), [keepAwake] says so (sound playing), or the guest used more than
 * [BUSY_TICKS] of CPU per minute the phone was awake, as an agent at work or a build does. Busy, it looks again
 * each minute. The minute is the clock's, not the CPU's: a phone that suspends right after the screen goes off
 * would otherwise give Linux every wake-up of the night until a minute of them added up.
 * The phone unlocked wakes it (SIGCONT), not the screen lighting on the lock screen for a notification, and so
 * does the launcher asking Linux for something ([needed]), which sleeps again a minute later if the screen is
 * still off. The Linux screen can turn it off ([enabled]).
 */
class GuestSleep(
    private val context: Context,
    private val proot: Proot,
    private val scope: CoroutineScope,
    private val keepAwake: () -> Boolean,
) {
    private val lock = Any()

    /** The screen on and unlocked: someone is using the phone. */
    private var screenOn = true
    private var running = false
    private var check: Job? = null

    @Volatile
    private var asleep = false

    /** Phone build: [asleep], readable as Compose state, for what rests while Linux sleeps (ComputerLink's watch). */
    var sleeping by mutableStateOf(false)
        private set

    private val packageName = context.packageName
    private val self = Os.getpid()

    private var registered = false

    private val prefs = LauncherData.prefs(context)

    /** On unless the user turned it off on the Linux screen, for an agent that should go on overnight. */
    var enabled by mutableStateOf(prefs.getBoolean(ENABLED, true))
        private set

    fun changeEnabled(on: Boolean) {
        synchronized(lock) {
            enabled = on
            prefs.edit().putBoolean(ENABLED, on).apply()
            if (on && running && !screenOn) {
                schedule()
            } else if (!on) {
                cancel()
                wake()
            }
        }
    }

    /** Linux started or stopped: it may only sleep while it runs. */
    fun linux(on: Boolean) {
        synchronized(lock) {
            if (!registered) {
                registered = true
                screenOn = context.getSystemService(PowerManager::class.java).isInteractive && !locked()
                val filter =
                    IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                        addAction(Intent.ACTION_SCREEN_ON)
                        addAction(Intent.ACTION_USER_PRESENT)
                    }
                context.registerNotExported(filter) {
                    when (it.action) {
                        Intent.ACTION_SCREEN_OFF -> screen(false)
                        // Lit on the lock screen (a notification, lifting the phone): still asleep, until it's unlocked.
                        Intent.ACTION_SCREEN_ON -> if (!locked()) screen(true)
                        Intent.ACTION_USER_PRESENT -> screen(true)
                    }
                }
            }
            running = on
            if (on && !screenOn && enabled) {
                schedule()
            } else if (!on) {
                cancel()
                wake()
            }
        }
    }

    private fun locked() = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun screen(on: Boolean) =
        synchronized(lock) {
            if (on == screenOn) return@synchronized
            screenOn = on
            if (on) {
                cancel()
                wake()
            } else if (running && enabled) {
                schedule()
            }
        }

    /** The launcher is about to use Linux: awake for it, and asleep again a minute later while the screen is off. */
    fun needed() {
        if (!asleep) return
        synchronized(lock) {
            if (!asleep) return
            wake()
            if (running && !screenOn && enabled) schedule()
        }
    }

    private fun cancel() {
        check?.cancel()
        check = null
    }

    private fun schedule() {
        cancel()
        check =
            scope.launch(Dispatchers.IO) {
                var before = cpu()
                var since = SystemClock.elapsedRealtime()
                var awakeSince = SystemClock.uptimeMillis()
                while (true) {
                    // delay() counts only while the CPU runs; short steps notice the first wake-up after the minute.
                    while (SystemClock.elapsedRealtime() - since < CHECK_MS) delay(STEP_MS)
                    val now = cpu()
                    val used = now.entries.sumOf { (pid, ticks) -> ticks - (before[pid] ?: 0L) }
                    // What Linux could use is the time the phone was awake, a minute at most; at least a quarter of one, so
                    // catching up after a long suspend (timers that came due meanwhile) doesn't count as busy.
                    val awake = (SystemClock.uptimeMillis() - awakeSince).coerceIn(CHECK_MS / 4, CHECK_MS)
                    before = now
                    since = SystemClock.elapsedRealtime()
                    awakeSince = SystemClock.uptimeMillis()
                    val slept =
                        synchronized(lock) {
                            if (!running || screenOn || asleep || !enabled) return@launch
                            val busy = proot.jobs.get() > 0 || keepAwake() || used > BUSY_TICKS * awake / CHECK_MS
                            if (!busy) sleep()
                            !busy
                        }
                    if (slept) return@launch
                    Log.i(TAG, "busy (${used * 10} ms of CPU in ${awake / 1000} s awake); looking again in a minute")
                }
            }
    }

    /** proot first: a guest process stopped while its proot still runs would be let go by it. */
    private fun sleep() {
        val guest = guest()
        guest.filter { it.second }.forEach { (pid, _) -> signal(pid, OsConstants.SIGSTOP) }
        guest.filterNot { it.second }.forEach { (pid, _) -> signal(pid, OsConstants.SIGSTOP) }
        asleep = true
        sleeping = true
        Log.i(TAG, "asleep: ${guest.size} processes stopped")
    }

    /**
     * Guest processes first, which drops a SIGSTOP one hasn't taken yet, then proot. One that did take it, proot
     * passes on once it runs again and the process stops anew, so they're all continued twice more after it.
     */
    private fun wake() {
        if (!asleep) return
        asleep = false
        sleeping = false
        resume()
        scope.launch(Dispatchers.IO) {
            for (ms in longArrayOf(200, 1500)) {
                delay(ms)
                if (asleep) return@launch
                resume()
            }
        }
        Log.i(TAG, "awake")
    }

    private fun resume() {
        val guest = guest()
        guest.filterNot { it.second }.forEach { (pid, _) -> signal(pid, OsConstants.SIGCONT) }
        guest.filter { it.second }.forEach { (pid, _) -> signal(pid, OsConstants.SIGCONT) }
    }

    private fun signal(
        pid: Int,
        sig: Int,
    ) = runCatching { Os.kill(pid, sig) }

    /**
     * Every guest process, with whether it's a proot: all of ours but the app's own processes (named after the
     * package), since proot starts everything else the launcher runs. Our own are the only ones /proc shows us.
     */
    private fun guest(): List<Pair<Int, Boolean>> {
        val prootPath = proot.prootBinary
        return File("/proc").listFiles().orEmpty().mapNotNull { dir ->
            val pid = dir.name.toIntOrNull()?.takeIf { it != self } ?: return@mapNotNull null
            val argv0 =
                runCatching { File(dir, "cmdline").readBytes().takeWhile { it != 0.toByte() }.toByteArray().decodeToString() }
                    .getOrNull() ?: return@mapNotNull null
            if (argv0.isEmpty() || argv0 == packageName || argv0.startsWith("$packageName:")) return@mapNotNull null
            pid to (argv0 == prootPath)
        }
    }

    /** CPU ticks (1/100 s) each guest process has used. */
    private fun cpu(): Map<Int, Long> =
        guest().associate { (pid, _) ->
            val fields = statFields(File("/proc/$pid"))
            pid to ((fields?.getOrNull(11)?.toLongOrNull() ?: 0L) + (fields?.getOrNull(12)?.toLongOrNull() ?: 0L))
        }

    private companion object {
        const val ENABLED = "guest_sleep"
        const val CHECK_MS = 60_000L
        const val STEP_MS = 5_000L

        /** 2 s of CPU in a minute. Idle, the guest used about 0.6 s; an agent at work uses far more. */
        const val BUSY_TICKS = 200L
    }
}
