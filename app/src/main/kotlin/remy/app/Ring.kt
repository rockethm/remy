package remy.app

import android.app.KeyguardManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings as AndroidSettings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import remy.core.Book
import remy.core.Dose
import remy.core.Reminder
import remy.core.Settings

private const val NOTE_ID = 1

/** The doses that are ringing right now. The service and the alarm screen both follow it. */
object Ring {
    private val _ids = MutableStateFlow(emptyList<Long>())
    val ids: StateFlow<List<Long>> = _ids

    fun rows(book: Book?): List<Pair<Reminder, Dose>> = ids.value.mapNotNull { id ->
        val d = book?.doses?.firstOrNull { it.id == id } ?: return@mapNotNull null
        book.reminder(d.reminderId)?.let { it to d }
    }

    fun start(context: Context, new: List<Long>) {
        hushed.value = false
        _ids.update { (it + new).distinct() }
        try {
            context.startForegroundService(Intent(context, RingService::class.java))
        } catch (e: IllegalStateException) {
            // Android refused the service. The alarm still arrives as a normal notification with sound.
            Log.e("remy", "Could not start ringing", e)
            leaveNotes(context, silent = false)
        }
    }

    fun drop(gone: Collection<Long>) = _ids.update { l -> l.filterNot { it in gone } }
    fun clear() { _ids.value = emptyList() }

    /** Set the moment a button is pressed, so the sound stops before the closing animation. */
    val hushed = MutableStateFlow(false)

    fun reshow(context: Context) {
        val rows = rows(context.store.book.value)
        if (rows.isNotEmpty()) Notifier(context).run { post(null, NOTE_ID, alarm(rows, TimeZoneContext.System.currentTimeZone(), context.store.settings.value.hideNames, quiet = AlarmActivity.visible)) }
    }

    /** Stops ringing, and leaves a notification for each unanswered dose. */
    fun leaveNotes(context: Context, silent: Boolean = true) {
        val store = context.store
        val zone = TimeZoneContext.System.currentTimeZone()
        rows(store.book.value).forEach { (r, d) -> Notifier(context).show(r, d, zone, store.settings.value.hideNames, silent) }
        clear()
    }
}

class RingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var limit: Job? = null
    private var sound: Sound? = null
    private var hush: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val rows = Ring.rows(store.book.value)
        val hide = store.settings.value.hideNames
        // Android only fills the screen by itself when the phone is locked. While it is in use the app has to
        // open the alarm, which needs the person's permission, and stays out of the way of a phone call.
        val open = rows.isNotEmpty() && !AlarmActivity.visible && AndroidSettings.canDrawOverlays(this) && !getSystemService(AudioManager::class.java).inCall
        val quiet = AlarmActivity.visible || (open && inUse())
        // Android insists on this call even when there is nothing left to ring.
        val note = if (rows.isEmpty()) Notifier(this).idle() else Notifier(this).alarm(rows, TimeZoneContext.System.currentTimeZone(), hide, quiet)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(NOTE_ID, note)
        if (rows.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (open) {
            try {
                startActivity(alarmScreen(this))
            } catch (e: RuntimeException) {
                Log.e("remy", "Could not open the alarm", e)
            }
            // If the phone blocked it after all, the notification pops up instead.
            if (quiet) scope.launch {
                delay(2000)
                if (!AlarmActivity.visible) Ring.reshow(this@RingService)
            }
        }
        if (sound == null) {
            sound = Sound(this, store.settings.value, store.tones.file, scope).also { it.start() }
            scope.launch {
                var before = Ring.ids.value
                Ring.ids.collect { ids ->
                    if (ids.isEmpty()) stopSelf() else if (ids != before) Ring.reshow(this@RingService)
                    before = ids
                }
            }
        }
        if (hush == null) hush = scope.launch { Ring.hushed.collect { if (it) sound?.stop() } }
        limit?.cancel()
        limit = scope.launch {
            delay(store.settings.value.ringFor * 60_000L)
            Ring.leaveNotes(this@RingService)
        }
        return START_NOT_STICKY
    }

    private fun inUse() = getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    override fun onDestroy() {
        sound?.stop()
        scope.cancel()
        super.onDestroy()
    }
}

private val AudioManager.inCall get() = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION

/** The ringing itself: the sound that was [picked] or else the phone's own alarm sound, on the alarm volume, plus vibration. */
class Sound(private val context: Context, private val settings: Settings, private val picked: Uri?, private val scope: CoroutineScope) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build()
    private val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "remy:ring")
    private var player: MediaPlayer? = null
    private var ramp: Job? = null

    fun start() {
        awake.acquire((settings.ringFor + 1) * 60_000L)
        val muted = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        if (settings.ringInSilent || audio.ringerMode != AudioManager.RINGER_MODE_SILENT) vibrate()
        if ((muted && !settings.ringInSilent) || audio.inCall) return
        audio.requestAudioFocus(focus)
        // The phone's own sound can't always be read before the first unlock, so the app carries a spare.
        val choices = listOf(picked, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), Uri.parse("android.resource://${context.packageName}/${R.raw.chime}"))
        player = choices.firstNotNullOfOrNull { it?.let(::play) } ?: return
        if (settings.louder) ramp = scope.launch {
            for (step in 1..30) {
                val v = 0.08f + 0.92f * step / 30 * step / 30
                player?.setVolume(v, v)
                delay(1000)
            }
        }
    }

    private fun play(uri: Uri): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(attributes)
            p.setDataSource(context, uri)
            p.isLooping = true
            if (settings.louder) p.setVolume(0.08f, 0.08f)
            p.prepare()
            p.start()
            p
        } catch (e: Exception) {
            Log.w("remy", "Can't play $uri", e)
            p.release()
            null
        }
    }

    private fun vibrate() {
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 500, 700), 0)
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, attributes)
    }

    fun stop() {
        ramp?.cancel()
        vibrator.cancel()
        player?.runCatching { stop(); release() }
        player = null
        audio.abandonAudioFocusRequest(focus)
        if (awake.isHeld) awake.release()
    }
}
