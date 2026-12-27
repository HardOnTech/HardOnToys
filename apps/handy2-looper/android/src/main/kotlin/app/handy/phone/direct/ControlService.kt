package app.handy.phone.direct

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.ArrayList
import java.util.Random
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ControlService : Service() {
    enum class Phase {
        Offline,
        Connecting,
        Preparing,
        Ready,
        Recording,
        Playing,
        Stopping,
        Paused,
        Fault,
    }

    fun interface Listener {
        fun update(
            phase: Phase,
            alert: String,
            connected: Boolean,
            armed: Boolean,
            playbackActive: Boolean,
            speedPercent: Int,
            speedRamp: Boolean,
            history: StrokeHistory,
            battery: Rpc.Battery?,
            motorC: Double,
            slots: BooleanArray,
            readySlots: BooleanArray,
            random: Boolean,
            currentSlot: Int,
        )
    }

    inner class LocalBinder : Binder() {
        fun service(): ControlService {
            return this@ControlService
        }
    }

    private val binder: LocalBinder = LocalBinder()
    private val worker: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val smoothingWorker: ExecutorService = Executors.newSingleThreadExecutor()
    private val motion: MotionEngine = MotionEngine()
    private val strokeRange: StrokeRange = StrokeRange()
    private val slowdown = Slowdown()
    private val speedRamp: LoopSpeedRamp = LoopSpeedRamp(Random())
    private var loops: LoopLibrary = LoopLibrary()
    private val preparedLoops: MutableList<List<MotionEngine.Point>?> =
        ArrayList(java.util.Collections.nCopies(LoopLibrary.CAPACITY, null))
    private lateinit var loopStore: LoopStore
    private val random: Random = Random()
    @Volatile private var randomPlayback: Boolean = false
    @Volatile private var currentSlot: Int = -1
        set(value) {
            field = value
            if (value >= 0) preferences.edit().putInt("lastSlot", value).apply()
        }

    private fun preferredSlot() = loops.preferredSlot(preferences.getInt("lastSlot", -1))
    private var pendingRecording: List<MotionEngine.Point>? = null
    private var pausedLoop: MotionEngine.LoopSnapshot? = null
    private var pausedRandom: Boolean = false
    private val preferences by lazy { getSharedPreferences("playback", MODE_PRIVATE) }
    private var smoothingStrength: Int = 100
    @Volatile private var destroyed: Boolean = false
    private val reducer: BlePointReducer = BlePointReducer()
    @Volatile private var bluetoothGap: Int = PlaybackSettings.DEFAULT_INTERVAL
    private val timing: BleQueueTiming = BleQueueTiming()
    @Volatile private var ble: BleTransport? = null
    private val transport: BleTransport
        get() = checkNotNull(ble) { "Bluetooth is not connected" }

    private lateinit var wakeLock: PowerManager.WakeLock
    @Volatile private var firmware: String = ""
    @Volatile private var slideProfile: String = ""
    @Volatile private var scriptSpeed: Boolean = false
    @Volatile private var jitterFilter: Boolean = false
    @Volatile private var updatingOptions: Boolean = false
    @Volatile private var optionError: String = ""
    @Volatile private var showMeasurements: Boolean = false
    @Volatile private var visible: Boolean = false
    @Volatile private var measurementFailed: Boolean = false
    private var nextMeasurement: Long = 0L
    private var measurementCount: Int = 0
    @Volatile private var motorC: Double = Double.NaN
    @Volatile private var lastTemperature: Long = 0L
    private var clockOrigin: Long = 0L
    @Volatile private var listener: Listener? = null
    @Volatile private var armed: Boolean = false
    @Volatile private var connected: Boolean = false
    @Volatile private var stopping: Boolean = false
    @Volatile private var busy: Boolean = false
    @Volatile private var autoPrepare: Boolean = false
    @Volatile private var disconnecting: Boolean = false
    private val safety = MotionSafety()
    @Volatile private var faultReason: String = ""
    private val generation: AtomicInteger = AtomicInteger()
    val playbackGeneration: Int get() = generation.get()
    @Volatile private var status: String = "Connect a FW4 Handy2"
    @Volatile private var playing: Boolean = false
    @Volatile private var playBase: Long = 0L
    private val history: StrokeHistory = StrokeHistory()
    @Volatile private var deviceStorageFailure: String = ""
    private var lastSentTime: Int = 0
    private var minimumLead: Int = Integer.MAX_VALUE
    private var reportAt: Long = 0L
    private var tail: Int = 0
    private var index: Int = 0

    override fun onCreate() {
        super.onCreate()
        val saved = PlaybackSettings(preferences.all)
        bluetoothGap = saved.interval
        strokeRange.setPercent(saved.range)
        strokeRange.setTop(saved.top)
        motion.setMinimumSpeed(saved.minimumSpeed, saved.range)
        motion.setReduction(saved.reduction)
        smoothingStrength = saved.smoothing
        motion.setSmoothingPercent(saved.smoothing)
        showMeasurements = saved.measured
        val now = SystemClock.elapsedRealtime()
        speedRamp.setEnabled(saved.auto, now)
        motion.setLoopSpeedPercent(speedRamp.connect(saved.speed))
        loopStore = LoopStore(File(getFilesDir(), "loops.dat").toPath())
        try {
            loops = STORAGE_WORKER.submit<LoopLibrary> { loopStore.load() }.get()
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            storageFailure =
                "Loop storage could not be loaded; existing data was preserved: " + error.message
            Log.e("HandyDirect", "Loop storage load failed", error)
        } catch (error: ExecutionException) {
            val cause = error.cause ?: error
            storageFailure =
                "Loop storage could not be loaded; existing data was preserved: " + cause.message
            Log.e("HandyDirect", "Loop storage load failed", cause)
        }
        var occupied: BooleanArray = loops.occupied()
        for (slot in 0 until occupied.size) {
            if (occupied[slot]) {
                prepareLoop(slot, loops.get(slot), null)
            }
        }
        val notifications: NotificationManager = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel("control", "Bluetooth control", NotificationManager.IMPORTANCE_LOW)
        )
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HandyDirect:Playback")
        wakeLock.setReferenceCounted(false)
        worker.scheduleWithFixedDelay(this::tick, 20L, 20L, TimeUnit.MILLISECONDS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification())
        if (intent != null && "stop".equals(intent.getAction())) {
            stopMotion()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    private fun notification(): Notification {
        val open: PendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                (PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        val stop: PendingIntent =
            PendingIntent.getService(
                this,
                1,
                Intent(this, ControlService::class.java).setAction("stop"),
                (PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        return Notification.Builder(this, "control")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(applicationInfo.loadLabel(packageManager))
            .setContentText(displayStatus())
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop", stop).build()
            )
            .build()
    }

    fun listen(value: Listener?) {
        listener = value
        publish()
    }

    data class DeviceOptions(
        val firmware: String,
        val profile: String,
        val script: Boolean,
        val jitter: Boolean,
        val editable: Boolean,
        val error: String,
        val overlay: Boolean,
        val unavailable: Boolean,
    )

    fun deviceOptions(): DeviceOptions {
        return DeviceOptions(
            firmware,
            slideProfile,
            scriptSpeed,
            jitterFilter,
            connected &&
                armed &&
                !stopping &&
                !updatingOptions &&
                !playing &&
                !motion.active() &&
                Rpc.supportsHspOptions(firmware),
            optionError,
            showMeasurements,
            measurementFailed,
        )
    }

    fun setVisible(value: Boolean) {
        visible = value
    }

    fun setOverlay(value: Boolean) {
        showMeasurements = value
        preferences.edit().putBoolean("measured", value).apply()
        measurementFailed = false
        if (!value) {
            history.clearMeasurements()
        }
        publish()
    }

    // Only the serialized Bluetooth worker may write session settings.
    @Synchronized
    fun setHspOption(script: Boolean, enabled: Boolean) {
        if (!deviceOptions().editable) {
            publish()
            return
        }
        updatingOptions = true
        val operation: Int = generation.get()
        worker.execute({
            try {
                if (
                    operation == generation.get() &&
                        armed &&
                        !playing &&
                        !motion.active() &&
                        !stopping
                ) {
                    optionError = ""
                    applyOption(script, enabled)
                }
            } finally {
                updatingOptions = false
                publish()
            }
        })
    }

    private fun applyOption(script: Boolean, enabled: Boolean) {
        val method: Int = (if (script) 874 else 873)
        try {
            val actual: Boolean =
                Rpc.optionEnabled(
                    transport.call(method, Rpc.integer(1, ((if (enabled) 1 else 0)).toLong())),
                    method,
                )
            if (script) {
                scriptSpeed = actual
            } else {
                jitterFilter = actual
            }
            if (actual == enabled) {
                preferences.edit().putBoolean(if (script) "script" else "jitter", actual).apply()
            } else {
                optionError = "Device did not apply the requested setting."
            }
        } catch (error: Exception) {
            optionError =
                ((if (script) "Script speed" else "Jitter filter")) + " could not be confirmed."
            Log.w("HandyDirect", optionError, error)
        }
    }

    @Synchronized
    internal fun availableForSimulation() =
        !connected && !armed && !busy && !stopping && !disconnecting && !safety.requiresReconnect

    internal fun slowdownMode() = slowdown.mode

    private fun finishing() = slowdown.mode == Slowdown.Mode.Finishing

    @Synchronized
    internal fun slowPlayback(
        finish: Boolean,
        displayed: Slowdown.Mode,
        low: Int,
        high: Int,
        goal: Int,
    ) {
        if (!finish && displayed != slowdown.mode) return
        if (!playbackActive() || motion.touching() || motion.preparingPlayback() || finishing()) return
        val now = SystemClock.elapsedRealtime()
        val speed = motion.loopSpeedPercent()
        speedRamp.setEnabled(false, now)
        speedRamp.setManual(speed, now)
        if (finish) {
            randomPlayback = false
            pausedRandom = false
            synchronized(motion) {
                motion.setRandomNext(null)
                slowdown.finish(now, speed, motion.position())
            }
        } else if (slowdown.mode == Slowdown.Mode.Idle) {
            slowdown.arm(now, speed, low, high, goal)
        } else {
            // Only a deliberate Restore tap may return to the higher speed.
            motion.setLoopSpeedPercent(speedRamp.setManual(slowdown.original, now))
            slowdown.cancel()
        }
        publish()
    }

    private fun cancelSlowdown() {
        if (slowdown.mode != Slowdown.Mode.Idle) {
            speedRamp.setManual(motion.loopSpeedPercent(), SystemClock.elapsedRealtime())
            slowdown.cancel()
        }
    }

    fun loopSpeedPercent(): Int {
        return motion.loopSpeedPercent()
    }

    var easeMs: Int
        get() = motion.easeMs
        set(value) { motion.easeMs = value }
    val pausing get() = motion.ease.pausing && !stopping

    @Synchronized fun pauseLoop() {
        if (!playbackActive() || motion.touching() || motion.preparingPlayback() || easeMs == 0) {
            stopMotion()
        } else motion.pauseLoop()
    }

    fun playbackActive(): Boolean {
        return armed && !stopping && motion.active()
    }

    @Synchronized
    fun speedRampEnabled(): Boolean {
        return speedRamp.enabled()
    }

    fun bluetoothGap(): Int {
        return bluetoothGap
    }

    fun setBluetoothGap(ms: Int) {
        if (ms < 20 || ms > BlePointReducer.MAX_GAP_MS || ms % 20 != 0) {
            throw IllegalArgumentException("Invalid Bluetooth interval")
        }
        bluetoothGap = ms
        preferences.edit().putInt("bluetoothGap", ms).apply()
    }

    fun minimumSpeed(): Int {
        return motion.minimumSpeed()
    }

    fun setMinimumSpeed(value: Int) {
        motion.setMinimumSpeed(value, strokeRange.percent())
        preferences.edit().putInt("minimumSpeed", value).apply()
    }

    fun reduction(): Int {
        return motion.reduction()
    }

    fun setReduction(hundredths: Int) {
        motion.setReduction(hundredths)
        preferences.edit().putInt("reduction", hundredths).apply()
    }

    @Synchronized
    fun smoothingStrength(): Int {
        return smoothingStrength
    }

    // The preview has two independent endpoints. Change them as one operation
    // and let StrokeRange ease the offset on the motion worker.
    @Synchronized
    internal fun setPreviewLimits(lower: Int, upper: Int): Boolean {
        if (finishing() || motion.touching() || stopping) return false
        strokeRange.setLimits(lower, upper)
        motion.setMinimumSpeed(motion.minimumSpeed(), upper - lower)
        return true
    }

    internal fun effectiveSpeedPercent() = motion.effectiveSpeedPercent()

    @Synchronized
    internal fun setPreviewCompensation(enabled: Boolean): Boolean {
        if (finishing() || motion.touching() || stopping) return false
        motion.setStrokeCompensation(enabled)
        return true
    }

    internal fun savedLoop(slot: Int): List<MotionEngine.Point>? = synchronized(loops) {
        if (loops.occupied()[slot]) loops.get(slot) else null
    }

    fun strokeRangePercent(): Int {
        return strokeRange.percent()
    }

    fun strokeRangeTop(): Boolean {
        return strokeRange.top()
    }

    fun setStrokeRangePercent(percent: Int) {
        if (finishing()) return
        strokeRange.setPercent(percent)
        preferences.edit().putInt("strokeRange", percent).apply()
        motion.setMinimumSpeed(motion.minimumSpeed(), percent)
    }

    fun setStrokeRangeTop(top: Boolean) {
        if (finishing() || motion.touching() || stopping) return
        strokeRange.setTop(top)
        preferences.edit().putBoolean("strokeTop", top).apply()
    }

    @Synchronized
    fun canPlay(): Boolean {
        return connected &&
            armed &&
            !stopping &&
            !busy &&
            !safety.requiresReconnect &&
            !motion.active() &&
            (pausedLoop?.let { it.smoothed != null || smoothingStrength == 0 }
                ?: synchronized(loops) { preparedLoops.getOrNull(preferredSlot()) != null })
    }

    @Synchronized
    fun setSmoothingStrength(strength: Int) {
        if (strength < 0 || strength > 100) {
            throw IllegalArgumentException("Smoothing strength must be 0% to 100%")
        }
        smoothingStrength = strength
        preferences.edit().putInt("smoothing", strength).apply()
        motion.setSmoothingPercent(strength)
        if (strength == 0 && pendingRecording != null && armed && !stopping) {
            if (pendingRecording?.let { motion.startUnsmoothedIfPreparing(it) } == true) {
                state("Playing original loop; smoothing is being prepared.")
            }
        }
    }

    @Synchronized
    fun setLoopSpeedPercent(percent: Int) {
        if (finishing()) return
        cancelSlowdown()
        motion.setLoopSpeedPercent(speedRamp.setManual(percent, SystemClock.elapsedRealtime()))
        preferences.edit().putInt("loopSpeed", percent).apply()
        publish()
    }

    @Synchronized
    fun setSpeedRampEnabled(enabled: Boolean) {
        if (finishing()) return
        cancelSlowdown()
        motion.setLoopSpeedPercent(speedRamp.setEnabled(enabled, SystemClock.elapsedRealtime()))
        preferences
            .edit()
            .putBoolean("auto", enabled)
            .putInt("loopSpeed", motion.loopSpeedPercent())
            .apply()
        publish()
    }

    @Synchronized
    fun beginSpeedAdjustment() {
        if (finishing()) return
        cancelSlowdown()
        motion.setLoopSpeedPercent(speedRamp.beginDrag(SystemClock.elapsedRealtime()))
    }

    @Synchronized
    fun endSpeedAdjustment() {
        if (finishing()) return
        cancelSlowdown()
        motion.setLoopSpeedPercent(speedRamp.endDrag(SystemClock.elapsedRealtime()))
        publish()
    }

    @Synchronized
    private fun advanceSpeedRamp() {
        val now = SystemClock.elapsedRealtime()
        if (slowdown.complete(now)) {
            stopMotion()
            return
        }
        val mode = slowdown.mode
        val running = playbackActive() && playing && !motion.touching() && !motion.preparingPlayback()
        val next =
            if (mode == Slowdown.Mode.Idle) speedRamp.advance(now, running)
            else slowdown.speed(now)
        if (mode != slowdown.mode && motion.loopSpeedPercent() == next) publish()
        if (motion.loopSpeedPercent() != next) {
            motion.setLoopSpeedPercent(next)
            publish()
        }
    }

    private fun publish() {
        val activePlayback: Boolean = armed && motion.active()
        history.update(motion.position(), activePlayback)
        val current = listener
        if (current != null) {
            var occupied: BooleanArray
            val ready = BooleanArray(LoopLibrary.CAPACITY)
            synchronized(loops) {
                occupied = loops.occupied()
                for (i in 0 until ready.size) {
                    ready[i] = occupied[i] && preparedLoops[i] != null
                }
            }
            val phase: Phase = phase(activePlayback)
            current.update(
                phase,
                alert(phase),
                connected,
                armed,
                activePlayback,
                motion.loopSpeedPercent(),
                speedRampEnabled(),
                history,
                (if (connected) ble?.battery() else null),
                currentTemperature(),
                occupied,
                ready,
                randomPlayback,
                if (phase == Phase.Ready) preferredSlot() else currentSlot,
            )
        }
    }

    private fun phase(activePlayback: Boolean): Phase {
        if (safety.requiresReconnect) {
            return Phase.Fault
        }
        if (stopping || disconnecting) {
            return Phase.Stopping
        }
        if (!connected) {
            return (if (busy) Phase.Connecting else Phase.Offline)
        }
        if (activePlayback && motion.touching()) {
            return Phase.Recording
        }
        if (activePlayback && motion.preparingPlayback()) {
            return Phase.Preparing
        }
        if (activePlayback) {
            return Phase.Playing
        }
        if (pausedLoop != null) {
            return Phase.Paused
        }
        return (if (armed) Phase.Ready else Phase.Preparing)
    }

    private fun alert(phase: Phase): String {
        if (phase === Phase.Fault) {
            return displayStatus()
        }
        val warning: String =
            (if (
                status.contains("not saved") ||
                    status.contains("without saving") ||
                    status.contains("smoothing failed")
            )
                status
            else "")
        return (warning + " " + storageFailure + " " + deviceStorageFailure).trim()
    }

    private fun displayStatus(): String {
        return status +
            ((if (storageFailure.isEmpty()) "" else " " + storageFailure)) +
            ((if (deviceStorageFailure.isEmpty()) "" else " " + deviceStorageFailure))
    }

    private fun persistLoops() {
        if (storageFailure.isNotEmpty()) {
            throw IOException(storageFailure)
        }
        var snapshot: ByteArray
        try {
            snapshot = loops.encode()
        } catch (error: IOException) {
            storageFailure =
                "Loop storage failed; changes may not survive restart: " + error.message
            throw error
        }
        STORAGE_WORKER.execute(
            save@{
                if (storageFailure.isNotEmpty()) {
                    return@save
                }
                try {
                    loopStore.save(snapshot)
                } catch (error: IOException) {
                    storageFailure =
                        "Loop storage failed; changes may not survive restart: " + error.message
                    Log.e("HandyDirect", "Loop storage write failed", error)
                    if (!destroyed) {
                        state(status)
                    }
                } catch (error: SecurityException) {
                    storageFailure =
                        "Loop storage failed; changes may not survive restart: " + error.message
                    Log.e("HandyDirect", "Loop storage write failed", error)
                    if (!destroyed) {
                        state(status)
                    }
                }
            }
        )
    }

    private fun state(value: String) {
        status = value
        getSystemService(NotificationManager::class.java).notify(1, notification())
        publish()
    }

    @Synchronized
    fun connectIfIdle(address: String): Boolean {
        if (connected || armed || busy || stopping || disconnecting) {
            return false
        }
        if (safety.requiresReconnect) return false
        connect(address, automatic = true)
        return true
    }

    @Synchronized
    fun connect(address: String, automatic: Boolean = false) {
        if (connected || armed || busy || stopping || disconnecting) {
            throw IllegalStateException("Wait for the current connection operation")
        }
        safety.beginConnection(automatic)
        motion.setLoopSpeedPercent(speedRamp.connect(PlaybackSettings(preferences.all).speed))
        busy = true
        faultReason = ""
        disconnecting = false
        firmware = ""
        slideProfile = ""
        scriptSpeed = false
        jitterFilter = false
        optionError = ""
        measurementFailed = false
        history.clearMeasurements()
        motorC = Double.NaN
        lastTemperature = 0L
        state("Connecting...")
        worker.execute({
            try {
                if (ble != null) {
                    ble?.close()
                }
                ble =
                    BleTransport(
                        { reason ->
                            connected = false
                            fault(IllegalStateException(reason))
                        },
                        {
                            if (!destroyed) {
                                worker.execute(this::publish)
                            }
                        },
                    )
                transport.connect(
                    this,
                    getSystemService(BluetoothManager::class.java)
                        .getAdapter()
                        .getRemoteDevice(address),
                )
                val capabilities: ByteArray = Rpc.body(transport.call(713, ByteArray(0)), 713)
                if (Rpc.value(capabilities, 3) == 0L) {
                    throw IllegalStateException("Selected device is not a slider")
                }
                transport.call(715, ByteArray(0))
                try {
                    firmware = transport.readFirmware()
                } catch (error: Exception) {
                    Log.w("HandyDirect", "Firmware version unavailable", error)
                }
                if (Rpc.supportsHspOptions(firmware)) {
                    try {
                        slideProfile = Rpc.slideProfile(transport.call(2019, ByteArray(0)))
                    } catch (error: Exception) {
                        slideProfile = "Unavailable"
                        Log.w("HandyDirect", "Motion profile unavailable", error)
                    }
                }
                if (Rpc.value(capabilities, 2) != 0L) {
                    try {
                        transport.readBattery()
                    } catch (error: Exception) {
                        Log.w("HandyDirect", "Battery reading unavailable", error)
                    }
                }
                if (
                    !getSharedPreferences(DEVICE_PREFERENCES, MODE_PRIVATE)
                        .edit()
                        .putString(LAST_DEVICE, address)
                        .commit()
                ) {
                    deviceStorageFailure = "Could not remember the Bluetooth device for next time."
                    Log.e("HandyDirect", deviceStorageFailure)
                } else {
                    deviceStorageFailure = ""
                }
                connected = true
                stopping = false
                pausedLoop = null
                pausedRandom = false
                currentSlot = -1
                autoPrepare = true
                state("Bluetooth connected. Preparing full-range control...")
            } catch (error: Exception) {
                if (!safety.requiresReconnect) {
                    fault(error)
                }
                if (ble != null) {
                    ble?.close()
                }
                connected = false
                publish()
            } finally {
                busy = false
            }
        })
    }

    fun arm() {
        if (!connected || stopping || armed || busy || safety.requiresReconnect) {
            throw IllegalStateException(
                "Wait for Bluetooth and a confirmed Stop; reconnect if Stop failed"
            )
        }
        val min = 0
        val max = 100
        busy = true
        val operation: Int = generation.get()
        state("Preparing HSP...")
        worker.execute(
            prepare@{
                try {
                    if (operation != generation.get()) {
                        return@prepare
                    }
                    transport.call(701, Rpc.integer(1, 4L))
                    if (operation != generation.get()) {
                        return@prepare
                    }
                    transport.call(
                        841,
                        Rpc.join(Rpc.decimal(1, (min).toFloat()), Rpc.decimal(2, (max).toFloat())),
                    )
                    if (operation != generation.get()) {
                        return@prepare
                    }
                    transport.call(860, Rpc.integer(1, (SystemClock.elapsedRealtime() and 65535)))
                    if (operation != generation.get()) {
                        return@prepare
                    }
                    // HSP setup resets both toggles. Only save changes the device confirms.
                    if (Rpc.supportsHspOptions(firmware)) {
                        val saved = PlaybackSettings(preferences.all)
                        scriptSpeed = false
                        jitterFilter = false
                        optionError = ""
                        if (saved.script) {
                            applyOption(true, true)
                        }
                        if (operation != generation.get()) {
                            return@prepare
                        }
                        if (saved.jitter) {
                            applyOption(false, true)
                        }
                        if (operation != generation.get()) {
                            return@prepare
                        }
                    }
                    val physical =
                        safety.initialPosition(
                            read = ::readSlider,
                            cancelled = { operation != generation.get() },
                            onRejected = { attempt, position ->
                                Log.w("HandyDirect", "Rejected startup slider reading attempt=$attempt position=$position")
                            },
                            waitForSample = { Thread.sleep(150) },
                        ) ?: return@prepare
                    strokeRange.reset(physical)
                    motion.reset(strokeRange.logicalPosition(physical))
                    playing = false
                    reducer.reset()
                    tail = -20
                    lastSentTime = -1
                    minimumLead = Integer.MAX_VALUE
                    reportAt = 0L
                    index = -1
                    timing.reset()
                    synchronized(this) {
                        if (operation != generation.get()) {
                            return@prepare
                        }
                        armed = true
                    }
                    state(
                        (if (pausedLoop == null) "Ready"
                        else
                            String.format(
                                java.util.Locale.ROOT,
                                "Paused. Position report: %.3f, last scheduled: %.3f.",
                                physical,
                                history.position(),
                            ))
                    )
                } catch (error: Exception) {
                    fault(error)
                } finally {
                    busy = false
                    publish()
                }
            }
        )
    }

    @Synchronized
    fun input(position: Double, time: Long, first: Boolean = false) {
        if (!motion.touching() && (!first || temporary != null)) return
        if (finishing()) return
        if (!armed || stopping) {
            return
        }
        try {
            if (!motion.touching()) {
                cancelSlowdown()
                reachedLimit = false
                currentSlot = -1
                pendingRecording = null
                pausedLoop = null
                pausedRandom = false
            }
            motion.input(position, time)
            if (motion.atLimit(time)) release()
        } catch (error: RuntimeException) {
            fault(error)
        }
    }

    @Volatile private var temporary: List<MotionEngine.Point>? = null
    @Volatile private var reachedLimit = false

    fun hasTemporary() = temporary != null
    fun remainingSeconds() = motion.remaining(SystemClock.elapsedRealtime())
    fun limitReached() = reachedLimit

    @Synchronized
    fun saveTemporary() {
        val take = temporary ?: return
        if (storageFailure.isNotEmpty()) throw IOException(storageFailure)
        val index = loops.save(take)
        if (index < 0) return
        persistLoops()
        temporary = null
        if (currentSlot == -1 && (pausedLoop?.source === take || motion.active())) {
            currentSlot = index
        }
        prepareLoop(index, loops.get(index), null)
        publish()
    }

    @Synchronized
    fun release() {
        if (!motion.touching()) return
        if (finishing()) return
        if (!armed || stopping) {
            return
        }
        try {
            val now = SystemClock.elapsedRealtime()
            reachedLimit = motion.atLimit(now)
            val recording = motion.release(now)
            pendingRecording = recording
            val holding = reachedLimit || smoothingStrength > 0
            if (!holding) {
                motion.startUnsmoothedIfPreparing(recording)
            }
            if (storageFailure.isNotEmpty()) {
                currentSlot = -1
                prepareLoop(-1, recording, recording)
                state(
                    ((if (holding) "Preparing playback" else "Playing original loop")) +
                        "; this recording was not saved."
                )
                return
            }
            val slot: Int = loops.save(recording)
            currentSlot = slot
            if (slot < 0) {
                temporary = recording
                prepareLoop(-1, recording, recording)
                state(
                    ((if (holding) "Preparing playback" else "Playing original loop")) +
                        " without saving: all 10 slots are full."
                )
            } else {
                prepareLoop(slot, loops.get(slot), recording)
                persistLoops()
                state(
                    ((if (holding) "Preparing playback in slot "
                    else "Playing original loop in slot ")) + (slot + 1) + "."
                )
            }
        } catch (error: IOException) {
            storageFailure =
                "Loop storage failed; changes may not survive restart: " + error.message
            state("Preparing playback, but this recording was not saved.")
        } catch (error: RuntimeException) {
            fault(error)
        } finally {
            if (reachedLimit && !stopping) stopMotion()
        }
    }

    private fun prepareLoop(
        slot: Int,
        source: List<MotionEngine.Point>,
        activeRecording: List<MotionEngine.Point>?,
    ) {
        smoothingWorker.execute({
            try {
                val prepared: List<MotionEngine.Point> = LoopSmoother.smooth(source)
                if (slot >= 0) {
                    synchronized(loops) {
                        if (loops.occupied()[slot] && loops.get(slot) === source) {
                            preparedLoops.set(slot, prepared)
                        }
                    }
                }
                synchronized(this) {
                    if (
                        !destroyed &&
                            activeRecording != null &&
                            pausedLoop?.source === activeRecording
                    ) {
                        pausedLoop = pausedLoop?.copy(smoothed = prepared)
                        pendingRecording = null
                        state("Paused loop smoothing ready.")
                    } else if (!destroyed && activeRecording != null && armed && !stopping) {
                        if (motion.replaceLoopIfCurrent(activeRecording, prepared)) {
                            pendingRecording = null
                            state("Loop smoothing ready.")
                        }
                    }
                }
                if (!destroyed) {
                    publish()
                }
            } catch (error: RuntimeException) {
                Log.e("HandyDirect", "Loop smoothing failed", error)
                synchronized(this) {
                    if (
                        !destroyed &&
                            activeRecording != null &&
                            armed &&
                            !stopping &&
                            motion.preparing(activeRecording)
                    ) {
                        pendingRecording = null
                        fault(
                            IllegalStateException(
                                "Loop preparation failed: " + error.message,
                                error,
                            )
                        )
                    } else if (!destroyed) {
                        state(status + " Loop smoothing failed: " + error.message)
                    }
                }
            }
        })
    }

    private fun preparedLoop(slot: Int): List<MotionEngine.Point> {
        synchronized(loops) {
            loops.get(slot)
            val prepared: List<MotionEngine.Point>? = preparedLoops[slot]
            if (prepared == null) {
                throw IllegalStateException(
                    "Loop smoothing is still being prepared, or failed; check status."
                )
            }
            return prepared
        }
    }

    private fun randomPreparedNext(previous: Int): Int {
        synchronized(loops) {
            var occupied: BooleanArray = loops.occupied()
            val choices: MutableList<Int> = ArrayList()
            for (i in 0 until occupied.size) {
                if (occupied[i] && preparedLoops[i] != null && i != previous) {
                    choices.add(i)
                }
            }
            if (choices.isNotEmpty()) {
                return choices.get(random.nextInt(choices.size))
            }
            if (
                previous >= 0 &&
                    previous < occupied.size &&
                    occupied[previous] &&
                    preparedLoops[previous] != null
            ) {
                return previous
            }
            return -1
        }
    }

    @Synchronized
    fun selectLoop(slot: Int) {
        if (finishing() || motion.touching()) return
        if (!armed || stopping) {
            throw IllegalStateException("Wait for the connected device to be ready")
        }
        val prepared: List<MotionEngine.Point> = preparedLoop(slot)
        val original: List<MotionEngine.Point> = loops.get(slot)
        reachedLimit = false
        motion.playLoop(original, prepared)
        pendingRecording = null
        pausedLoop = null
        pausedRandom = false
        currentSlot = slot
        randomPlayback = false
        motion.setRandomNext(null)
        state("Playing slot " + (slot + 1) + ".")
    }

    @Synchronized
    fun clearLoop(slot: Int) {
        if (storageFailure.isNotEmpty()) {
            throw IOException(storageFailure)
        }
        loops.get(slot)
        synchronized(loops) {
            loops.clear(slot)
            preparedLoops.set(slot, null)
        }
        if (currentSlot == slot) {
            currentSlot = -1
        }
        var any = false
        for (occupied in loops.occupied()) {
            any = any or occupied
        }
        if (!any) {
            randomPlayback = false
            pausedRandom = false
            motion.setRandomNext(null)
        }
        persistLoops()
        state("Slot " + (slot + 1) + " cleared. Current playback continues.")
    }

    @Synchronized
    fun setRandomPlayback(enabled: Boolean) {
        if (finishing() || motion.touching()) return
        if (!armed || stopping) {
            throw IllegalStateException("Wait for the connected device to be ready")
        }
        if (enabled && motion.touching()) {
            throw IllegalStateException("Lift your thumb before enabling Shuffle")
        }
        if (enabled) {
            val first: Int = randomPreparedNext(currentSlot)
            if (first < 0) {
                throw IllegalStateException(
                    "No prepared loops available; record a loop or wait for smoothing."
                )
            }
            if (!motion.active()) {
                reachedLimit = false
                motion.playLoop(loops.get(first), preparedLoop(first))
                currentSlot = first
                pausedLoop = null
                pausedRandom = false
            }
            motion.setRandomNext(
                choose@{
                    synchronized(loops) {
                        val next: Int = randomPreparedNext(currentSlot)
                        if (next < 0 || next == currentSlot) {
                            return@choose null
                        }
                        val selected = preparedLoops[next] ?: return@choose null
                        currentSlot = next
                        return@choose MotionEngine.LoopChoice(loops.get(next), selected)
                    }
                }
            )
        } else {
            motion.setRandomNext(null)
        }
        randomPlayback = enabled
        state(
            (if (enabled) "Shuffle on. Choosing a loop after each cycle."
            else "Shuffle off.")
        )
    }

    fun hidden() {
        if (motion.touching()) {
            stopMotion()
        }
    }

    @Synchronized
    fun play() {
        if (stopping || busy) {
            throw IllegalStateException("Wait for the device to finish preparing or pausing")
        }
        if (!connected) {
            throw IllegalStateException("Connect Bluetooth first")
        }
        if (safety.requiresReconnect) {
            throw IllegalStateException(
                "Control fault. Check the device has stopped and reconnect."
            )
        }
        if (!armed) {
            autoPrepare = true
            state("Preparing the device. Press Play when ready.")
            return
        }
        if (motion.active()) {
            throw IllegalStateException("The device is already playing")
        }
        val paused = pausedLoop
        if (paused == null) {
            val selected = preferredSlot()
            check(selected >= 0) { "Draw a loop first" }
            selectLoop(selected)
            return
        }
        if (paused.smoothed == null && smoothingStrength > 0) {
            throw IllegalStateException("Loop smoothing is not ready; wait or set smoothing to 0%.")
        }
        reachedLimit = false
        motion.resumeLoop(paused)
        pausedLoop = null
        val restoreRandom: Boolean = pausedRandom
        pausedRandom = false
        if (restoreRandom && randomPreparedNext(currentSlot) >= 0) {
            setRandomPlayback(true)
        }
        state("Resuming the paused loop.")
    }

    private fun savePausedLoop() {
        if (finishing()) {
            pausedLoop = null
            pausedRandom = false
            return
        }
        if (!motion.active()) {
            return
        }
        val elapsed: Int =
            (if (playing)
                (Math.max(
                        0L,
                        Math.min(
                            (Integer.MAX_VALUE).toLong(),
                            SystemClock.elapsedRealtime() - playBase,
                        ),
                    ))
                    .toInt()
            else 0)
        pausedLoop = motion.snapshotAt(elapsed)
        pausedRandom = pausedLoop != null && randomPlayback
        if (pausedLoop?.source !== pendingRecording) {
            pendingRecording = null
        }
    }

    @Synchronized
    fun stopMotion() {
        savePausedLoop()
        generation.incrementAndGet()
        armed = false
        speedRamp.advance(SystemClock.elapsedRealtime(), false)
        cancelSlowdown()
        autoPrepare = false
        randomPlayback = false
        if (pausedLoop == null) {
            currentSlot = -1
        }
        stopping = true
        if (!safety.requiresReconnect) {
            state("Stopping... use the device button if Bluetooth is unavailable.")
        }
    }

    // Worker-only timings for the last completed tick. No position or packet data.
    private var tickFinishedAt = 0L
    private var tickWriteMs = 0L
    private var tickReadMs = 0L

    private fun tick() {
        val tickStartedAt = SystemClock.elapsedRealtime()
        try {
            if (stopping) {
                try {
                    safety.requestStop(ble?.ready() == true) { transport.call(715, ByteArray(0)) }
                    if (!safety.requiresReconnect) {
                        state("Paused. Preparing the device...")
                    }
                } catch (error: Exception) {
                    Log.e("HandyDirect", "Device Stop could not be confirmed", error)
                    state(
                        ((if (faultReason.isEmpty()) "" else "Cause: " + faultReason + ". ")) +
                            "Stop NOT confirmed. Use the device button. " +
                            error.message
                    )
                } finally {
                    playing = false
                    motion.reset(motion.position())
                    if (wakeLock.isHeld()) {
                        wakeLock.release()
                    }
                    stopping = false
                    if (!safety.requiresReconnect && !disconnecting && connected) {
                        autoPrepare = true
                    }
                }
                return
            }
            if (playing && motion.ease.complete((SystemClock.elapsedRealtime() - playBase).toInt())) {
                stopMotion()
                return
            }
            advanceSpeedRamp()
            if (stopping) return
            if (
                connected &&
                    autoPrepare &&
                    !armed &&
                    !busy &&
                    !safety.requiresReconnect &&
                    !disconnecting
            ) {
                autoPrepare = false
                arm()
                return
            }
            if (!connected || disconnecting || busy || safety.requiresReconnect) {
                return
            }
            if (!armed || !motion.active()) {
                if (SystemClock.elapsedRealtime() - lastTemperature >= 1500) {
                    try {
                        readSlider()
                        if (armed) {
                            safety.requireCoolMotor(motorC)
                        }
                    } catch (e: Exception) {
                        if (armed) {
                            throw e
                        }
                    }
                    publish()
                }
                return
            }
            if (!playing) {
                readSlider()
            }
            safety.requireCoolMotor(motorC, SystemClock.elapsedRealtime() - lastTemperature)
            if (!wakeLock.isHeld()) {
                wakeLock.acquire(10 * 60 * 1000L)
            }
            val now: Long = SystemClock.elapsedRealtime()
            if (motion.atLimit(now)) {
                release()
                return
            }
            motion.checkFresh(now)
            if (!playing) {
                playBase = now
            }
            val elapsed: Int = (if (playing) ((now - playBase)).toInt() else 0)
            val ahead: Int = timing.lookAhead()
            if (playing && elapsed > reducer.emittedTime()) {
                Log.w(
                    "HandyDirect",
                    "Underrun lateMs=${elapsed - reducer.emittedTime()} visible=$visible " +
                        "workerGapMs=${tickStartedAt - tickFinishedAt} " +
                        "previousWriteMs=$tickWriteMs previousReadMs=$tickReadMs",
                )
            }
            tickWriteMs = 0L
            tickReadMs = 0L
            var end: Int = (if (playing) timing.end(elapsed, reducer.emittedTime()) else ahead)
            val outgoing: MutableList<MotionEngine.Point> = ArrayList()
            val gap: Int = bluetoothGap
            val recordedGap = if (playing && motion.canExtendRamp()) {
                timing.recordedGap(gap, visible, showMeasurements && !measurementFailed)
            } else 0
            if (recordedGap > 0) {
                end = timing.recordedEnd(elapsed, reducer.emittedTime(), recordedGap)
            }
            while (true) {
                val t: Int = tail + 20
                val extending: Boolean = t > end
                if (
                    extending &&
                        (!timing.needsRefill(elapsed, reducer.emittedTime(), recordedGap) ||
                            !reducer.extendingRamp(gap))
                ) {
                    break
                }
                // Only commit extra frames along a recorded ramp. Keep the touch clock
                // on the normal queue and stop before a loop boundary or manual input.
                val added =
                    synchronized(motion) {
                        val recorded: Boolean = motion.canExtendRamp()
                        if (!recorded && (extending || t > elapsed + ahead)) {
                            return@synchronized false
                        }
                        val source: Long =
                            (if (t > elapsed + ahead) now
                            else timing.sourceTime(playBase, t, ahead))
                        val logical = motion.output(t, source) {
                            slowdown.position(playBase + t, it)
                        }
                        val point = MotionEngine.Point(t, strokeRange.output(logical.position))
                        reducer.add(
                            point,
                            (if (recorded) gap else Math.min(gap, BlePointReducer.SHORT_GAP_MS)),
                            outgoing,
                        )
                        true
                    }
                if (!added) break
                tail = t
                if (!armed || stopping) {
                    return
                }
            }
            // Never count unsent points towards the device queue.
            if (
                !playing ||
                    gap == 20 ||
                    timing.needsRefill(elapsed, reducer.emittedTime(), recordedGap)
            ) {
                reducer.flush(outgoing)
            }
            val batch: MutableList<MotionEngine.Point> = ArrayList()
            for (point in outgoing) {
                val candidate: MutableList<MotionEngine.Point> = ArrayList(batch)
                candidate.add(point)
                if (
                    batch.isNotEmpty() &&
                        Rpc.request(65535, 861, Rpc.add(candidate, index + candidate.size)).size >
                            transport.maxPayload()
                ) {
                    send(batch)
                    batch.clear()
                }
                batch.add(point)
                if (!armed || stopping) {
                    return
                }
            }
            if (batch.isNotEmpty()) {
                send(batch)
            }
            // A short queue has the most headroom immediately after an acknowledged write.
            if (playing) {
                samplePosition()
            }
            if (!playing && armed && !stopping) {
                safety.requireCoolMotor(motorC, SystemClock.elapsedRealtime() - lastTemperature)
                val playRequestedAt: Long = SystemClock.elapsedRealtime()
                transport.call(863, Rpc.join(Rpc.integer(1, 0L), Rpc.decimal(3, 1f)))
                // Playback can start before its acknowledgement arrives.
                playBase = playRequestedAt
                clockOrigin = playBase
                nextMeasurement = playBase + 100
                measurementCount = 0
                playing = true
            }
            publish()
        } catch (error: Exception) {
            fault(error)
        } finally {
            tickFinishedAt = SystemClock.elapsedRealtime()
        }
    }

    private fun currentTemperature(): Double {
        return safety.temperature(motorC, SystemClock.elapsedRealtime() - lastTemperature)
    }

    private fun readSlider(): ByteArray {
        try {
            val response: ByteArray = transport.sliderState()
            motorC = Rpc.motorTemperature(response)
            return response
        } catch (error: Exception) {
            motorC = Double.NaN
            throw error
        } finally {
            lastTemperature = SystemClock.elapsedRealtime()
        }
    }

    private fun samplePosition() {
        val start: Long = SystemClock.elapsedRealtime()
        if (!armed || stopping || disconnecting) {
            return
        }
        val graph: Boolean = visible && showMeasurements && !measurementFailed && !motion.touching()
        val due: Boolean = start - lastTemperature >= 500
        val spare: Boolean = timing.canSample(((start - playBase)).toInt(), lastSentTime)
        // Keep the temperature guard active during touch, hidden and background playback.
        if (!due && (!graph || start < nextMeasurement || !spare)) {
            return
        }
        if (!spare && lastSentTime - (start - playBase) < 120) {
            return
        }
        val response: ByteArray = readSlider()
        safety.requireCoolMotor(motorC)
        var end: Long = SystemClock.elapsedRealtime()
        tickReadMs = end - start
        nextMeasurement = end + (if (tickReadMs > 65) 200 else 0)
        if (!graph || !armed || stopping) {
            return
        }
        try {
            val position: Double = Rpc.sliderPosition(response)
            if (history.measure(((start + (end - start) / 2 - clockOrigin)).toInt(), position)) {
                measurementCount++
            }
        } catch (error: IllegalArgumentException) {
            measurementFailed = true
            Log.w("HandyDirect", "Position overlay suspended", error)
        }
    }

    private fun send(points: List<MotionEngine.Point>) {
        if (!armed || stopping) {
            return
        }
        val started: Long = SystemClock.elapsedRealtime()
        val response: ByteArray = transport.call(861, Rpc.add(points, index + points.size))
        val now: Long = SystemClock.elapsedRealtime()
        tickWriteMs += now - started
        timing.acknowledge(now - started)
        // HspAdd replies include the device clock. Compare it with the PREVIOUS
        // tail to detect a late refill without issuing another Bluetooth request.
        if (playing && lastSentTime >= 0) {
            val clock: Int = Rpc.playbackTime(response)
            if (clock >= 0) {
                clockOrigin = started + (now - started) / 2 - clock
                minimumLead = Math.min(minimumLead, lastSentTime - clock)
                if (now >= reportAt) {
                    Log.i(
                        "HandyDirect",
                        "Minimum queue remaining at refill: " + minimumLead + " ms",
                    )
                    if (showMeasurements && visible) {
                        Log.i(
                            "HandyDirect",
                            "Measured graph samples since last report: " + measurementCount,
                        )
                        measurementCount = 0
                    }
                    minimumLead = Integer.MAX_VALUE
                    reportAt = now + 5000
                }
            }
        }
        lastSentTime = points[points.size - 1].t
        index += points.size
        history.acknowledged(points)
    }

    @Synchronized
    private fun fault(error: Exception) {
        savePausedLoop()
        generation.incrementAndGet()
        Log.e("HandyDirect", "Control failed", error)
        armed = false
        speedRamp.advance(SystemClock.elapsedRealtime(), false)
        cancelSlowdown()
        autoPrepare = false
        randomPlayback = false
        if (pausedLoop == null) {
            currentSlot = -1
        }
        stopping = true
        safety.fault()
        var cause: Throwable = error
        while (cause is java.util.concurrent.ExecutionException && cause.cause != null) {
            cause = cause.cause ?: break
        }
        faultReason = cause.message ?: cause.javaClass.simpleName
        state("Paused: " + faultReason + ". If needed, use the device Stop button.")
        if (::wakeLock.isInitialized && wakeLock.isHeld()) {
            wakeLock.release()
        }
    }

    fun disconnect() {
        disconnecting = true
        stopMotion()
        worker.execute({
            try {
                if (ble?.ready() == true) {
                    transport.call(715, ByteArray(0))
                }
            } catch (error: Exception) {
                Log.e("HandyDirect", "Stop before disconnect failed", error)
                safety.fault()
                state("Stop NOT confirmed; use the device button.")
            } finally {
                if (ble != null) {
                    ble?.close()
                }
                connected = false
                playing = false
                stopping = false
                autoPrepare = false
                pausedLoop = null
                pausedRandom = false
                currentSlot = -1
                motion.reset(motion.position())
                if (wakeLock.isHeld()) {
                    wakeLock.release()
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                disconnecting = false
                publish()
            }
        })
    }

    @Synchronized
    override fun onDestroy() {
        armed = false
        pendingRecording = null
        destroyed = true
        smoothingWorker.shutdownNow()
        worker.shutdownNow()
        if (ble != null) {
            ble?.close()
        }
        if (wakeLock.isHeld()) {
            wakeLock.release()
        }
        super.onDestroy()
    }

    companion object {
        const val DEVICE_PREFERENCES: String = "device"
        const val LAST_DEVICE: String = "last_connected"
        private val STORAGE_WORKER: ExecutorService = Executors.newSingleThreadExecutor()
        @Volatile private var storageFailure: String = ""
    }
}
