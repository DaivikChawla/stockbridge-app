package com.teamterra.stockbridge.feature.counter

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.onboarding.SpeechEngineChoice
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.MicStart
import com.teamterra.stockbridge.feature.counter.speech.EngineLabel
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/**
 * The counter's foreground service, type `microphone` (prompt 20). Started only from the visible Counter screen
 * (Android's while-in-use rule), and only with Auto mode, the owner's live microphone consent saved on the server and
 * Android's mic permission. It stops itself the moment any of those goes away. Pause frees the mic and the socket but
 * keeps the service; Stop ends it, and only the Counter screen can start it again. Never restarted by the system.
 * Audio stays in memory and is never written anywhere.
 */
@AndroidEntryPoint
class CounterService : Service() {
    @Inject lateinit var repository: CounterRepository

    @Inject lateinit var consents: ConsentRepository

    @Inject lateinit var store: OnboardingStore

    @Inject lateinit var engines: SpeechEngines

    @Inject lateinit var tokens: TokenStore

    /** The signed-in session, kept current for the recognizer's synchronous check before each start. */
    @Volatile private var signedIn: StoredSession? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var gates: Job? = null

    /**
     * Start and Resume both go through here: the live server consent is confirmed, then the engine runs, in one job.
     * There is no other way to the engine.
     */
    private val mic =
        MicGate(
            scope,
            check = {
                when (val r = repository.micStart(hasMic())) {
                    is MicStart.Allowed -> {
                        checked = r.ticket
                        null
                    }

                    is MicStart.Blocked -> r.reason
                }
            },
            blocked = ::stop,
            listen = {
                val ticket = checked
                val prefs = store.prefs.first()
                when {
                    // The engine starts only for the session and shop the server's yes was for.
                    ticket == null || !repository.isCurrent(ticket) -> stop(StopReason.SignedOut)

                    // The owner switched to Manual while the server was asked, even if back to Auto since: the mic
                    // never opens for that Start (#80 review).
                    prefs.counterMode != CounterMode.Auto || repository.modeChanges != startedInMode -> stop(null)

                    else -> {
                        watchGates()
                        run(prefs.speechEngine, ticket)
                    }
                }
            }
        )

    /** [CounterRepository.modeChanges] when this Start was asked for. */
    private var startedInMode = 0

    /** The session and shop of the last server yes for the mic. */
    private var checked: AlertTicket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START ->
                // The owner's Stop holds: only their Start (which clears it first) may start listening again.
                if (repository.stoppedByOwner.value) {
                    if (mic.phase == MicGate.Phase.Off) stopSelf()
                } else if (promote()) {
                    // The gate asks first (Android's permission, then the server's consent now); a check that fails or
                    // can't complete means no start (fail closed).
                    resume()
                }

            ACTION_PAUSE -> if (mic.phase != MicGate.Phase.Off) pause()

            // Resume asks the server again, through the same gate.
            ACTION_RESUME -> if (mic.phase == MicGate.Phase.Paused && !repository.stoppedByOwner.value) resume()

            ACTION_STOP -> {
                // The owner's Stop, from the screen or the drawer: nothing restarts listening until they press Start.
                repository.stoppedByOwner.value = true
                stop(null)
            }

            else -> stop(null)
        }
        return START_NOT_STICKY
    }

    /** Foreground first, with the microphone type, before the mic is opened. */
    private fun promote(): Boolean {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(paused = false), type)
            true
        } catch (e: SecurityException) {
            stop(StopReason.NoPermission)
            false
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (Android 12+) is an IllegalStateException.
            val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                StopReason.StartNotAllowed
            } else {
                StopReason.Failing
            }
            stop(reason)
            false
        }
    }

    /** Consent off, Manual mode, sign-out or a lost permission: stop at once. */
    private fun watchGates() {
        if (gates?.isActive == true) return
        gates =
            scope.launch {
                launch { consentTimer() }
                // Sign-out or any new sign-in (even the same owner): capture stops at once (task 24).
                launch {
                    tokens.session.collect { s ->
                        signedIn = s
                        val ticket = checked
                        if (ticket != null && mic.phase != MicGate.Phase.Off && (s == null || AlertTicket.of(s) != ticket)) {
                            stop(StopReason.SignedOut)
                        }
                    }
                }
                // A new speech engine in Settings restarts listening on it. Launched before the gate collector below,
                // which never returns: placed after it, this switch never ran.
                launch {
                    store.prefs.map { it.speechEngine }.distinctUntilChanged().drop(1).collect {
                        if (mic.phase == MicGate.Phase.Open && !repository.stoppedByOwner.value) {
                            resume()
                        }
                    }
                }
                combine(consents.state, store.prefs, repository.state) { c, p, s ->
                    gateEnd(s.shopId, c, p.counterMode, hasMic(), paused = mic.phase == MicGate.Phase.Paused)
                }
                    .distinctUntilChanged()
                    .collect { why -> if (why != null) end(why) }
            }
    }

    /**
     * The live stream that carries consent changes stops in the background: while listening, check with the server
     * on a timer, and fail closed if it can't be checked for longer than the grace window.
     */
    private suspend fun consentTimer() {
        while (true) {
            delay(CONSENT_CHECK_MS)
            if (mic.phase != MicGate.Phase.Open) continue
            if (!repository.micVerified()) {
                val mode = store.prefs.first().counterMode
                end(
                    gateEnd(repository.state.value.shopId, consents.state.value, mode, hasMic())
                        ?: ListenStatus.Stopped(StopReason.ConsentUnverified)
                )
                return
            }
        }
    }

    private fun resume() {
        startedInMode = repository.modeChanges
        repository.listen.value = ListenStatus.Starting
        update(paused = false)
        mic.open()
    }

    private suspend fun run(choice: SpeechEngineChoice, ticket: AlertTicket) {
        var fellBack = false
        val sarvam = choice == SpeechEngineChoice.Sarvam
        signedIn = tokens.current() // before the first start; the session collector keeps it current after
        val mayListen = {
            micStillAuthorised(
                signedIn,
                ticket,
                mic.phase == MicGate.Phase.Open,
                consents.state.value.let {
                    it.shopId ==
                        ticket.shopId &&
                        it.micAllowed
                }
            )
        }
        var next = if (sarvam) engines.sarvam(ticket) else engines.device(mayListen)
        while (true) {
            var fallback = false
            var stopped: StopReason? = null
            next.events().takeWhile { e ->
                when (e) {
                    is SpeechEvent.Ready -> repository.listen.value = ListenStatus.Listening(e.label, fellBack = fellBack)

                    is SpeechEvent.Speaking -> (repository.listen.value as? ListenStatus.Listening)?.let {
                        repository.listen.value =
                            it.copy(speaking = e.on)
                    }

                    is SpeechEvent.Partial -> repository.onPartial(e.text)

                    is SpeechEvent.Final -> repository.onFinal(e.text, ticket = ticket)

                    is SpeechEvent.SocketFinal -> repository.onSocketFinal(e.text, e.utteranceId)

                    is SpeechEvent.Parsed -> repository.onSocketParsed(e.utteranceId, e.out)

                    is SpeechEvent.Fallback -> fallback = true

                    is SpeechEvent.Stopped -> stopped = e.reason
                }
                !fallback && stopped == null
            }.collect()
            stopped?.let {
                stop(it)
                return
            }
            if (!fallback || fellBack) break
            // Sarvam is not there: the phone's own recognizer takes over, and the screen says so (same session only).
            if (!repository.isCurrent(ticket)) return stop(StopReason.SignedOut)
            fellBack = true
            next = engines.device(mayListen)
        }
        // The engine ended on its own (no recognizer left to try): say so rather than look like listening.
        stop(StopReason.Failing)
    }

    private fun pause() {
        mic.pause()
        repository.onPartial(null)
        repository.listen.value = ListenStatus.Paused
        update(paused = true)
    }

    private fun stop(reason: StopReason?) = end(reason?.let { ListenStatus.Stopped(it) } ?: ListenStatus.Off)

    private fun end(status: ListenStatus) {
        mic.close()
        gates?.cancel()
        gates = null
        repository.onPartial(null)
        repository.listenEnded(status)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (repository.listen.value !is ListenStatus.Stopped) repository.listen.value = ListenStatus.Off
        super.onDestroy()
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun update(paused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            manager.notify(NOTIFICATION_ID, notification(paused))
        }
    }

    private fun notification(paused: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.counter_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
        }
        val open = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val toggle = if (paused) ACTION_RESUME else ACTION_PAUSE
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(DsR.drawable.sb_ic_mic)
            .setContentTitle(getString(if (paused) R.string.counter_note_paused else R.string.counter_note_listening))
            .setContentText(getString(R.string.counter_note_body))
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .addAction(0, getString(if (paused) R.string.counter_resume else R.string.counter_pause), action(toggle))
            .addAction(0, getString(R.string.counter_stop), action(ACTION_STOP))
            .build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this,
        name.hashCode(),
        Intent(this, CounterService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        private const val CHANNEL = "counter"
        private const val NOTIFICATION_ID = 2001
        private const val CONSENT_CHECK_MS = 30_000L
        const val ACTION_START = "com.teamterra.stockbridge.counter.START"
        const val ACTION_PAUSE = "com.teamterra.stockbridge.counter.PAUSE"
        const val ACTION_RESUME = "com.teamterra.stockbridge.counter.RESUME"
        const val ACTION_STOP = "com.teamterra.stockbridge.counter.STOP"

        /** Call only from the visible Counter screen. False if Android refused to start it (not in the foreground). */
        fun start(context: Context): Boolean = try {
            context.startForegroundService(Intent(context, CounterService::class.java).setAction(ACTION_START))
            true
        } catch (_: IllegalStateException) {
            false // ForegroundServiceStartNotAllowedException on Android 12+
        } catch (_: SecurityException) {
            false
        }

        fun send(context: Context, action: String) {
            context.startService(Intent(context, CounterService::class.java).setAction(action))
        }
    }
}

/**
 * May the device recognizer start (or restart) now? Only while the login the mic's yes was for ([ticket], by its
 * login id) is still the one signed in, the gate is open, and the consent held here is still on (task 24).
 */
internal fun micStillAuthorised(signedIn: StoredSession?, ticket: AlertTicket, gateOpen: Boolean, consentOn: Boolean): Boolean =
    gateOpen && consentOn && signedIn != null && AlertTicket.of(signedIn) == ticket
