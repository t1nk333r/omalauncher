package dev.omalauncher.linux

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import java.io.File
import kotlin.concurrent.thread

private const val TAG = "audio"
private const val RATE = 48000
private const val FRAME_BYTES = 4 // s16le stereo

/** Restarts of a crashing PulseAudio back off up to this. */
private const val MAX_BACKOFF_MS = 60_000L

/**
 * Phone build: quiet this long, sound that's still playing no longer keeps Linux awake. A minute, as GuestSleep looks
 * once a minute: a gap between tracks or a pause in an audiobook mustn't put a playlist to sleep.
 */
private const val SILENT_MS = 60_000L

/** Phone build: the loudest sample (of 32767) that still counts as silence. */
private const val QUIET = 16

/**
 * Plays guest audio: PulseAudio in the guest renders into a FIFO in the shared
 * runtime dir (module-pipe-sink) and we copy that stream into an AudioTrack.
 * Blocking AudioTrack writes pace the pipe, and so PulseAudio's clock.
 */
class AudioBridge(
    private val proot: Proot,
) {
    private val fifo = File(proot.runtimeDir, "audio.fifo")
    private val runtimeDir = Proot.GUEST_RUNTIME_DIR

    /** PulseAudio config: only the socket clients use and the pipe sink we read. */
    private val config =
        """
        load-module module-native-protocol-unix auth-anonymous=1 socket=$runtimeDir/pulse/native
        load-module module-pipe-sink file=$runtimeDir/${fifo.name} format=s16le rate=$RATE channels=2 sink_name=android sink_properties=device.description=Android
        load-module module-suspend-on-idle timeout=1
        set-default-sink android
        """.trimIndent() + "\n"

    private val lock = Object()
    private var playing = false

    /**
     * Phone build: Linux is playing sound, which keeps it awake while the screen is off ([GuestSleep]). Sound, not
     * silence: an app that keeps a stream open but quiet (a paused browser tab, a game) has PulseAudio write zeros
     * without end, which would keep Linux awake all night. Asleep, PulseAudio stops writing and the track pauses.
     */
    val sounding get() = synchronized(lock) { playing } && SystemClock.elapsedRealtime() - lastAudible < SILENT_MS

    @Volatile
    private var lastAudible = 0L

    @Volatile
    private var lastData = 0L

    private val track by lazy {
        val minBuffer = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        AudioTrack
            .Builder()
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            ).setAudioFormat(
                AudioFormat
                    .Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            ).setBufferSizeInBytes(maxOf(minBuffer, RATE * FRAME_BYTES / 10))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    /** Whether PulseAudio should run; off while Linux is being removed. Guarded by [runLock]. */
    private var running = false
    private val runLock = Object()
    private var started = false

    /** Starts the bridge, or resumes it after [stop]. */
    fun start() {
        synchronized(runLock) {
            running = true
            // Phone build: all, since the pump may wait here too, beside the PulseAudio supervisor.
            runLock.notifyAll()
        }
        if (started) return
        started = true
        proot.hostFile("/tmp/pulse.pa").writeText(config)
        File(proot.runtimeDir, "pulse").mkdirs()
        thread(name = "pulseaudio", isDaemon = true) { superviseDaemon() }
        thread(name = "audio-bridge", isDaemon = true) { pump() }
        thread(name = "audio-idle", isDaemon = true) { pauseWhenIdle() }
    }

    /** Stops restarting PulseAudio; the caller ends the running one along with the other guest processes. */
    fun stop() = synchronized(runLock) { running = false }

    /** Keeps PulseAudio running; it runs as the (fake) root under proot, which it warns about harmlessly. */
    private fun superviseDaemon() {
        var backoff = 1000L
        while (true) {
            synchronized(runLock) { while (!running) runLock.wait() }
            val started = SystemClock.elapsedRealtime()
            val code =
                runCatching {
                    proot.run("exec pulseaudio -n -F /tmp/pulse.pa --daemonize=no --use-pid-file=no --exit-idle-time=-1 --disable-shm=yes") {
                        Log.i(TAG, "[pulseaudio] $it")
                    }
                }.getOrElse { -1 }
            if (SystemClock.elapsedRealtime() - started > MAX_BACKOFF_MS) backoff = 1000L
            Log.w(TAG, "pulseaudio exited $code; restarting in ${backoff / 1000} s")
            Thread.sleep(backoff)
            backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF_MS)
        }
    }

    /** Copies the sink's FIFO into the track; PulseAudio (re)creates the FIFO when it loads the sink. */
    private fun pump() {
        val buf = ByteArray(RATE * FRAME_BYTES / 50) // 20 ms
        while (true) {
            if (!fifo.exists()) {
                // Phone build: with PulseAudio stopped (Linux removed), wait for it instead of looking twice a second.
                synchronized(runLock) { while (!running) runLock.wait() }
                Thread.sleep(500)
                continue
            }
            try {
                // Opening a FIFO for reading blocks until PulseAudio opens it for writing.
                fifo.inputStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        lastData = SystemClock.uptimeMillis()
                        if (audible(buf, n)) lastAudible = SystemClock.elapsedRealtime()
                        synchronized(lock) {
                            if (!playing) {
                                track.play()
                                playing = true
                                lock.notify()
                            }
                        }
                        track.write(buf, 0, n - n % FRAME_BYTES)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "audio pipe failed", e)
                Thread.sleep(1000)
            }
        }
    }

    /** Whether any sample is more than a whisper (s16le): dithered silence isn't quite zero. */
    private fun audible(
        buf: ByteArray,
        n: Int,
    ): Boolean {
        var i = 0
        while (i + 1 < n) {
            val sample = (buf[i].toInt() and 0xff) or (buf[i + 1].toInt() shl 8)
            if (sample > QUIET || sample < -QUIET) return true
            i += 2
        }
        return false
    }

    /** Releases the audio output when the guest goes quiet (the sink suspends and stops writing); sleeps while paused. */
    private fun pauseWhenIdle() {
        while (true) {
            synchronized(lock) { while (!playing) lock.wait() }
            Thread.sleep(500)
            synchronized(lock) {
                if (playing && SystemClock.uptimeMillis() - lastData > 1000) {
                    track.pause()
                    playing = false
                }
            }
        }
    }
}
