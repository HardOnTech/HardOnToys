package app.handy.phone.direct;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

public final class ControlService extends Service {
    static final String DEVICE_PREFERENCES = "device";
    static final String LAST_DEVICE = "last_connected";


    public enum Phase {
        Offline, Connecting, Preparing, Ready, Recording, Playing, Stopping, Paused, Fault
    }

    public interface Listener {
        void update(
            Phase phase,
            String alert,
            boolean connected,
            boolean armed,
            boolean playbackActive,
            int speedPercent,
            boolean speedRamp,
            StrokeHistory history,
            Rpc.Battery battery,
            double motorC,
            boolean[] slots,
            boolean[] readySlots,
            boolean random,
            int currentSlot
        );
    }
    public final class LocalBinder extends Binder {
        public ControlService service() { return ControlService.this; }
    }
    private final LocalBinder binder = new LocalBinder();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService smoothingWorker = Executors.newSingleThreadExecutor();
    private static final ExecutorService STORAGE_WORKER = Executors.newSingleThreadExecutor();
    private static volatile String storageFailure = "";
    private final MotionEngine motion = new MotionEngine();
    private final StrokeRange strokeRange = new StrokeRange();
    private final LoopSpeedRamp speedRamp = new LoopSpeedRamp(new Random());
    private LoopLibrary loops = new LoopLibrary();
    private final List<List<MotionEngine.Point>> preparedLoops = new ArrayList<>(
        java.util.Collections.nCopies(
            LoopLibrary.CAPACITY,
            null
        )
    );
    private LoopStore loopStore;
    private final Random random = new Random();
    private volatile boolean randomPlayback;
    private volatile int currentSlot = -1;
    private List<MotionEngine.Point> pendingRecording;
    private MotionEngine.LoopSnapshot pausedLoop;
    private boolean pausedRandom;
    private int smoothingStrength = 100;
    private volatile boolean destroyed;
    private final BlePointReducer reducer = new BlePointReducer();
    private volatile int bluetoothGap = 100;
    private final BleQueueTiming timing = new BleQueueTiming();
    private volatile BleTransport ble;
    private PowerManager.WakeLock wakeLock;
    private volatile String firmware = "";
    private volatile String slideProfile = "";
    private volatile boolean scriptSpeed;
    private volatile boolean jitterFilter;
    private volatile boolean updatingOptions;
    private volatile String optionError = "";
    private volatile boolean showMeasurements = true;
    private volatile boolean visible;
    private volatile boolean measurementFailed;
    private long nextMeasurement;
    private int measurementCount;
    private volatile double motorC = Double.NaN;
    private volatile long lastTemperature;
    private long clockOrigin;
    private volatile Listener listener;
    private volatile boolean armed;
    private volatile boolean connected;
    private volatile boolean stopping;
    private volatile boolean busy;
    private volatile boolean autoPrepare;
    private volatile boolean disconnecting;
    private volatile boolean stopUnconfirmed;
    private volatile boolean faulted;
    private volatile String faultReason = "";
    private final AtomicInteger generation = new AtomicInteger();
    private volatile String status = "Connect a FW4 Handy";
    private volatile boolean playing;
    private volatile long playBase;
    private final StrokeHistory history = new StrokeHistory();
    private volatile String deviceStorageFailure = "";
    private int lastSentTime;
    private int minimumLead = Integer.MAX_VALUE;
    private long reportAt;
    private int tail;
    private int index;

    @Override
    public void onCreate() {
        super.onCreate();
        bluetoothGap = getSharedPreferences("playback", MODE_PRIVATE).getInt("bluetoothGap", 100);
        motion.setMinimumSpeed(getSharedPreferences("playback", MODE_PRIVATE).getInt("minimumSpeed", 0), strokeRange.percent());
        motion.setReduction(getSharedPreferences("playback", MODE_PRIVATE).getInt("reduction", 10));
        loopStore = new LoopStore(new File(
            getFilesDir(),
            "loops.dat"
        ).toPath());
        try {
            loops = STORAGE_WORKER.submit(loopStore::load).get();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            storageFailure = "Loop storage could not be loaded; existing data was preserved: " + error.getMessage();
            Log.e(
                "HandyDirect",
                "Loop storage load failed",
                error
            );
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            storageFailure = "Loop storage could not be loaded; existing data was preserved: " + cause.getMessage();
            Log.e(
                "HandyDirect",
                "Loop storage load failed",
                cause
            );
        }
        boolean[] occupied = loops.occupied();
        for (int slot = 0; slot < occupied.length; slot++) {
            if (occupied[slot]) prepareLoop(
                slot,
                loops.get(slot),
                null
            );
        }
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                "control",
                "Bluetooth control",
                NotificationManager.IMPORTANCE_LOW
            ));
        wakeLock = getSystemService(PowerManager.class).newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "HandyDirect:Playback"
        );
        wakeLock.setReferenceCounted(false);
        worker.scheduleWithFixedDelay(
            this::tick,
            20,
            20,
            TimeUnit.MILLISECONDS
        );
    }

    @Override
    public int onStartCommand(
        Intent intent,
        int flags,
        int startId
    ) {
        startForeground(
            1,
            notification()
        );
        if (intent != null && "stop".equals(intent.getAction())) stopMotion();
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return binder; }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(
            this,
            0,
            new Intent(
                this,
                MainActivity.class
            ),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        PendingIntent stop = PendingIntent.getService(
            this,
            1,
            new Intent(
                    this,
                    ControlService.class
                ).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        return new Notification.Builder(
                                        this,
                                        "control"
                                    )
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Handy Phone Direct")
            .setContentText(displayStatus())
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Stop",
                    stop
                ).build())
            .build();
    }

    public void listen(Listener value) {
        listener = value;
        publish();
    }

    public record DeviceOptions(String firmware, String profile, boolean script, boolean jitter, boolean editable,
                                String error, boolean overlay, boolean unavailable) {}

    public DeviceOptions deviceOptions() {
        return new DeviceOptions(firmware, slideProfile, scriptSpeed, jitterFilter,
            connected && armed && !stopping && !updatingOptions && !playing && !motion.active()
                && Rpc.supportsHspOptions(firmware),
            optionError, showMeasurements, measurementFailed);
    }

    public void setVisible(boolean value) { visible = value; }

    public void setOverlay(boolean value) {
        showMeasurements = value;
        measurementFailed = false;
        if (!value) history.clearMeasurements();
        publish();
    }

    // Only the serialized Bluetooth worker may write session settings.
    public synchronized void setHspOption(boolean script, boolean enabled) {
        if (!deviceOptions().editable()) {
            publish();
            return;
        }
        updatingOptions = true;
        int operation = generation.get();
        worker.execute(() -> {
            try {
                if (operation == generation.get() && armed && !playing && !motion.active() && !stopping) {
                    optionError = "";
                    applyOption(script, enabled);
                }
            } finally {
                updatingOptions = false;
                publish();
            }
        });
    }

    private void applyOption(boolean script, boolean enabled) {
        int method = script ? 874 : 873;
        try {
            boolean actual = Rpc.optionEnabled(ble.call(method, Rpc.integer(1, enabled ? 1 : 0)), method);
            if (script) scriptSpeed = actual;
            else jitterFilter = actual;
            if (actual != enabled) optionError = "Device did not apply the requested setting.";
        } catch (Exception error) {
            optionError = (script ? "Script speed" : "Jitter filter") + " could not be confirmed.";
            Log.w("HandyDirect", optionError, error);
        }
    }

    public int loopSpeedPercent() { return motion.loopSpeedPercent(); }
    public boolean playbackActive() { return armed && !stopping && motion.active(); }

    public synchronized boolean speedRampEnabled() { return speedRamp.enabled(); }
    public int bluetoothGap() { return bluetoothGap; }

    public void setBluetoothGap(int ms) {
        if (ms < 20 || ms > BlePointReducer.MAX_GAP_MS || ms % 20 != 0) throw new IllegalArgumentException("Invalid Bluetooth interval");
        bluetoothGap = ms;
        getSharedPreferences("playback", MODE_PRIVATE).edit().putInt("bluetoothGap", ms).apply();
    }

    public int minimumSpeed() { return motion.minimumSpeed(); }

    public void setMinimumSpeed(int value) {
        motion.setMinimumSpeed(value, strokeRange.percent());
        getSharedPreferences("playback", MODE_PRIVATE).edit().putInt("minimumSpeed", value).apply();
    }

    public int reduction() { return motion.reduction(); }

    public void setReduction(int hundredths) {
        motion.setReduction(hundredths);
        getSharedPreferences("playback", MODE_PRIVATE).edit().putInt("reduction", hundredths).apply();
    }

    public synchronized int smoothingStrength() { return smoothingStrength; }
    public int strokeRangePercent() { return strokeRange.percent(); }
    public boolean strokeRangeTop() { return strokeRange.top(); }

    public void setStrokeRangePercent(int percent) {
        strokeRange.setPercent(percent);
        motion.setMinimumSpeed(motion.minimumSpeed(), percent);
    }

    public void setStrokeRangeTop(boolean top) {
        strokeRange.setTop(top);
    }

    public synchronized boolean canPlay() {
        return connected && armed && !stopping && !busy && !stopUnconfirmed
            && !motion.active() && pausedLoop != null;
    }

    public synchronized void setSmoothingStrength(int strength) {
        if (strength < 0 || strength > 100) throw new IllegalArgumentException("Smoothing strength must be 0% to 100%");
        smoothingStrength = strength;
        motion.setSmoothingPercent(strength);
        if (strength == 0 && pendingRecording != null && armed && !stopping) {
            if (motion.startUnsmoothedIfPreparing(pendingRecording)) state("Playing original loop; smoothing is being prepared.");
        }
    }

    public synchronized void setLoopSpeedPercent(int percent) {
        motion.setLoopSpeedPercent(speedRamp.setManual(
            percent,
            SystemClock.elapsedRealtime()
        ));
        publish();
    }

    public synchronized void setSpeedRampEnabled(boolean enabled) {
        motion.setLoopSpeedPercent(speedRamp.setEnabled(
            enabled,
            SystemClock.elapsedRealtime()
        ));
        publish();
    }

    public synchronized void beginSpeedAdjustment() {
        motion.setLoopSpeedPercent(speedRamp.beginDrag(SystemClock.elapsedRealtime()));
    }

    public synchronized void endSpeedAdjustment() {
        motion.setLoopSpeedPercent(speedRamp.endDrag(SystemClock.elapsedRealtime()));
        publish();
    }

    private synchronized void advanceSpeedRamp() {
        int next = speedRamp.advance(SystemClock.elapsedRealtime());
        if (motion.loopSpeedPercent() != next) {
            motion.setLoopSpeedPercent(next);
            publish();
        }
    }

    private void publish() {
        boolean activePlayback = armed && motion.active();
        history.update(motion.position(), activePlayback);
        Listener current = listener;
        if (current != null) {

            boolean[] occupied;
            boolean[] ready = new boolean[LoopLibrary.CAPACITY];
            synchronized (loops) {
                occupied = loops.occupied();
                for (int i = 0; i < ready.length; i++) ready[i] = occupied[i] && preparedLoops.get(i) != null;
            }
            Phase phase = phase(activePlayback);
            current.update(
                phase,
                alert(phase),
                connected,
                armed,
                activePlayback,
                motion.loopSpeedPercent(),
                speedRampEnabled(),
                history,
                connected && ble != null ? ble.battery() : null,
                currentTemperature(),
                occupied,
                ready,
                randomPlayback,
                currentSlot
            );
        }
    }

    private Phase phase(boolean activePlayback) {
        if (faulted || stopUnconfirmed) return Phase.Fault;
        if (stopping || disconnecting) return Phase.Stopping;
        if (!connected) return busy ? Phase.Connecting : Phase.Offline;
        if (activePlayback && motion.touching()) return Phase.Recording;
        if (activePlayback && motion.preparingPlayback()) return Phase.Preparing;
        if (activePlayback) return Phase.Playing;
        if (pausedLoop != null) return Phase.Paused;
        return armed ? Phase.Ready : Phase.Preparing;
    }

    private String alert(Phase phase) {
        if (phase == Phase.Fault) return displayStatus();
        String warning = status.contains("not saved") || status.contains("without saving")
            || status.contains("smoothing failed") ? status : "";
        return (warning + " " + storageFailure + " " + deviceStorageFailure).trim();
    }

    private String displayStatus() {
        return status + (storageFailure.isEmpty() ? "" : " " + storageFailure)
            + (deviceStorageFailure.isEmpty() ? "" : " " + deviceStorageFailure);
    }

    private void persistLoops() throws IOException {
        if (!storageFailure.isEmpty()) throw new IOException(storageFailure);
        byte[] snapshot;
        try {
            snapshot = loops.encode();
        } catch (IOException error) {
            storageFailure = "Loop storage failed; changes may not survive restart: " + error.getMessage();
            throw error;
        }
        STORAGE_WORKER.execute(() -> {
            if (!storageFailure.isEmpty()) return;
            try {
                loopStore.save(snapshot);
            } catch (IOException | SecurityException error) {
                storageFailure = "Loop storage failed; changes may not survive restart: " + error.getMessage();
                Log.e(
                    "HandyDirect",
                    "Loop storage write failed",
                    error
                );
                if (!destroyed) state(status);
            }
        });
    }

    private void state(String value) {
        status = value;
        getSystemService(NotificationManager.class).notify(
            1,
            notification()
        );
        publish();
    }

    public synchronized boolean connectIfIdle(String address) {
        if (connected || armed || busy || stopping || disconnecting) return false;
        connect(address);
        return true;
    }

    public synchronized void connect(String address) {
        if (connected || armed || busy || stopping || disconnecting) throw new IllegalStateException("Wait for the current connection operation");
        busy = true;
        faulted = false;
        faultReason = "";
        disconnecting = false;
        firmware = "";
        slideProfile = "";
        scriptSpeed = false;
        jitterFilter = false;
        optionError = "";
        measurementFailed = false;
        history.clearMeasurements();
        motorC = Double.NaN;
        lastTemperature = 0;
        state("Connecting...");
        worker.execute(() -> {
            try {
                if (ble != null) ble.close();
                ble = new BleTransport(reason -> {
                    connected = false;
                    fault(new IllegalStateException(reason));
                }, () -> {
                    if (!destroyed) worker.execute(this::publish);
                });
                ble.connect(
                    this,
                    getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address)
                );
                byte[] capabilities = Rpc.body(
                    ble.call(
                        713,
                        new byte[0]
                    ),
                    713
                );
                if (Rpc.value(
                    capabilities,
                    3
                ) == 0) throw new IllegalStateException("Selected device is not a slider");
                ble.call(
                    715,
                    new byte[0]
                );
                try {
                    firmware = ble.readFirmware();
                } catch (Exception error) {
                    Log.w("HandyDirect", "Firmware version unavailable", error);
                }
                if (Rpc.supportsHspOptions(firmware)) {
                    try {
                        slideProfile = Rpc.slideProfile(ble.call(2019, new byte[0]));
                    } catch (Exception error) {
                        slideProfile = "Unavailable";
                        Log.w("HandyDirect", "Motion profile unavailable", error);
                    }
                }
                if (Rpc.value(capabilities, 2) != 0) {
                    try {
                        ble.readBattery();
                    } catch (Exception error) {
                        Log.w("HandyDirect", "Battery reading unavailable", error);
                    }
                }
                if (!getSharedPreferences(
                    DEVICE_PREFERENCES,
                    MODE_PRIVATE
                ).edit().putString(
                    LAST_DEVICE,
                    address
                ).commit()) {
                    deviceStorageFailure = "Could not remember the Bluetooth device for next time.";
                    Log.e(
                        "HandyDirect",
                        deviceStorageFailure
                    );
                } else {
                    deviceStorageFailure = "";
                }
                connected = true;
                stopping = false;
                stopUnconfirmed = false;
                pausedLoop = null;
                pausedRandom = false;
                currentSlot = -1;
                autoPrepare = true;
                state("Bluetooth connected. Preparing full-range control...");
            } catch (Exception error) {
                if (!faulted) fault(error);
                if (ble != null) ble.close();
                connected = false;
                publish();
            } finally {
                busy = false;
            }
        });
    }

    public void arm() {
        if (!connected || stopping || armed || busy || stopUnconfirmed) throw new IllegalStateException("Wait for Bluetooth and a confirmed Stop; reconnect if Stop failed");
        int min = 0;
        int max = 100;
        busy = true;
        faulted = false;
        faultReason = "";
        int operation = generation.get();
        state("Preparing HSP...");
        worker.execute(() -> {
            try {
                if (operation != generation.get()) return;
                ble.call(
                    701,
                    Rpc.integer(
                        1,
                        4
                    )
                );
                if (operation != generation.get()) return;
                ble.call(
                    841,
                    Rpc.join(
                        Rpc.decimal(
                            1,
                            min
                        ),
                        Rpc.decimal(
                            2,
                            max
                        )
                    )
                );
                if (operation != generation.get()) return;
                ble.call(
                    860,
                    Rpc.integer(
                        1,
                        SystemClock.elapsedRealtime() & 65535
                    )
                );
                if (operation != generation.get()) return;
                // HSP setup resets both toggles. Restore only confirmed session choices.
                if (Rpc.supportsHspOptions(firmware)) {
                    boolean restoreScript = scriptSpeed;
                    boolean restoreJitter = jitterFilter;
                    scriptSpeed = false;
                    jitterFilter = false;
                    optionError = "";
                    if (restoreScript) applyOption(true, true);
                    if (operation != generation.get()) return;
                    if (restoreJitter) applyOption(false, true);
                    if (operation != generation.get()) return;
                }
                double physical = Rpc.sliderPosition(readSlider());
                Rpc.requireCoolMotor(motorC);
                strokeRange.reset(physical);
                motion.reset(strokeRange.logicalPosition(physical));
                playing = false;
                reducer.reset();
                tail = -20;
                lastSentTime = -1;
                minimumLead = Integer.MAX_VALUE;
                reportAt = 0;
                index = -1;
                timing.reset();
                synchronized (this) {
                    if (operation != generation.get()) return;
                    armed = true;
                }
                state(pausedLoop == null ? "Ready" : String.format(
                    java.util.Locale.ROOT,
                    "Paused. Position report: %.3f, last scheduled: %.3f.",
                    physical,
                    history.position()
                ));
            } catch (Exception error) {
                fault(error);
            } finally {
                busy = false;
                publish();
            }
        });
    }

    public synchronized void input(
        double position,
        long time
    ) {
        if (!armed || stopping) return;
        try {
            if (!motion.touching()) {
                currentSlot = -1;
                pendingRecording = null;
                pausedLoop = null;
                pausedRandom = false;
            }
            motion.input(
                position,
                time
            );
        } catch (RuntimeException error) {
            fault(error);
        }
    }

    public synchronized void release() {
        if (!armed || stopping) return;
        try {
            List<MotionEngine.Point> recording = motion.release(SystemClock.elapsedRealtime());
            pendingRecording = recording;
            boolean holding = smoothingStrength > 0;
            if (!holding) motion.startUnsmoothedIfPreparing(recording);
            if (!storageFailure.isEmpty()) {
                currentSlot = -1;
                prepareLoop(
                    -1,
                    recording,
                    recording
                );
                state((holding ? "Preparing playback" : "Playing original loop") + "; this recording was not saved.");
                return;
            }
            int slot = loops.save(recording);
            currentSlot = slot;
            if (slot < 0) {
                prepareLoop(
                    -1,
                    recording,
                    recording
                );
                state((holding ? "Preparing playback" : "Playing original loop") + " without saving: all 10 slots are full.");
            }
            else {
                prepareLoop(
                    slot,
                    loops.get(slot),
                    recording
                );
                persistLoops();
                state((holding ? "Preparing playback in slot " : "Playing original loop in slot ") + (slot + 1) + ".");
            }
        } catch (IOException error) {
            storageFailure = "Loop storage failed; changes may not survive restart: " + error.getMessage();
            state("Preparing playback, but this recording was not saved.");
        } catch (RuntimeException error) {
            fault(error);
        }
    }

    private void prepareLoop(
        int slot,
        List<MotionEngine.Point> source,
        List<MotionEngine.Point> activeRecording
    ) {
        smoothingWorker.execute(() -> {
            try {
                List<MotionEngine.Point> prepared = LoopSmoother.smooth(source);
                if (slot >= 0) {
                    synchronized (loops) {
                        if (loops.occupied()[slot] && loops.get(slot) == source) {
                            preparedLoops.set(
                                slot,
                                prepared
                            );
                        }
                    }
                }
                synchronized (this) {
                    if (!destroyed && activeRecording != null && pausedLoop != null && pausedLoop.source() == activeRecording) {
                        pausedLoop = new MotionEngine.LoopSnapshot(
                            pausedLoop.original(),
                            prepared,
                            pausedLoop.source(),
                            pausedLoop.phase()
                        );
                        pendingRecording = null;
                        state("Paused loop smoothing ready.");
                    } else if (!destroyed && activeRecording != null && armed && !stopping) {
                        if (motion.replaceLoopIfCurrent(
                            activeRecording,
                            prepared
                        )) {
                            pendingRecording = null;
                            state("Loop smoothing ready.");
                        }
                    }
                }
                if (!destroyed) publish();
            } catch (RuntimeException error) {
                Log.e(
                    "HandyDirect",
                    "Loop smoothing failed",
                    error
                );
                synchronized (this) {
                    if (!destroyed && activeRecording != null && armed && !stopping && motion.preparing(activeRecording)) {
                        pendingRecording = null;
                        fault(new IllegalStateException(
                            "Loop preparation failed: " + error.getMessage(),
                            error
                        ));
                    } else if (!destroyed) {
                        state(status + " Loop smoothing failed: " + error.getMessage());
                    }
                }
            }
        });
    }

    private List<MotionEngine.Point> preparedLoop(int slot) {
        synchronized (loops) {
            loops.get(slot);
            List<MotionEngine.Point> prepared = preparedLoops.get(slot);
            if (prepared == null) throw new IllegalStateException("Loop smoothing is still being prepared, or failed; check status.");
            return prepared;
        }
    }

    private int randomPreparedNext(int previous) {
        synchronized (loops) {
            boolean[] occupied = loops.occupied();
            List<Integer> choices = new ArrayList<>();
            for (int i = 0; i < occupied.length; i++) {
                if (occupied[i] && preparedLoops.get(i) != null && i != previous) choices.add(i);
            }
            if (!choices.isEmpty()) return choices.get(random.nextInt(choices.size()));
            if (previous >= 0 && previous < occupied.length && occupied[previous] && preparedLoops.get(previous) != null) return previous;
            return -1;
        }
    }

    public synchronized void selectLoop(int slot) {
        if (!armed || stopping) throw new IllegalStateException("Wait for the connected device to be ready");
        List<MotionEngine.Point> prepared = preparedLoop(slot);
        List<MotionEngine.Point> original = loops.get(slot);
        motion.playLoop(
            original,
            prepared
        );
        pendingRecording = null;
        pausedLoop = null;
        pausedRandom = false;
        currentSlot = slot;
        randomPlayback = false;
        motion.setRandomNext(null);
        state("Playing slot " + (slot + 1) + ".");
    }

    public synchronized void clearLoop(int slot) throws IOException {
        if (!storageFailure.isEmpty()) throw new IOException(storageFailure);
        loops.get(slot);
        synchronized (loops) {
            loops.clear(slot);
            preparedLoops.set(
                slot,
                null
            );
        }
        if (currentSlot == slot) currentSlot = -1;
        boolean any = false;
        for (boolean occupied : loops.occupied()) any |= occupied;
        if (!any) {
            randomPlayback = false;
            pausedRandom = false;
            motion.setRandomNext(null);
        }
        persistLoops();
        state("Slot " + (slot + 1) + " cleared. Current playback continues.");
    }

    public synchronized void setRandomPlayback(boolean enabled) {
        if (!armed || stopping) throw new IllegalStateException("Wait for the connected device to be ready");
        if (enabled && motion.touching()) throw new IllegalStateException("Release the touch before enabling random playback");
        if (enabled) {
            int first = randomPreparedNext(currentSlot);
            if (first < 0) throw new IllegalStateException("No prepared loops available; record a loop or wait for smoothing.");
            if (!motion.active()) {
                motion.playLoop(
                    loops.get(first),
                    preparedLoop(first)
                );
                currentSlot = first;
                pausedLoop = null;
                pausedRandom = false;
            }
            motion.setRandomNext(() -> {
                synchronized (loops) {
                    int next = randomPreparedNext(currentSlot);
                    if (next < 0 || next == currentSlot) return null;
                    List<MotionEngine.Point> selected = preparedLoops.get(next);
                    currentSlot = next;
                    return new MotionEngine.LoopChoice(
                        loops.get(next),
                        selected
                    );
                }
            });
        } else {
            motion.setRandomNext(null);
        }
        randomPlayback = enabled;
        state(enabled ? "Random playback on; selecting a new loop after each cycle." : "Random playback off.");
    }

    public void hidden() {
        if (motion.touching()) stopMotion();
    }

    public synchronized void play() {
        if (stopping || busy) throw new IllegalStateException("Wait for the device to finish preparing or pausing");
        if (!connected) throw new IllegalStateException("Connect Bluetooth first");
        if (stopUnconfirmed) throw new IllegalStateException("Stop was not confirmed. Use the device button and reconnect.");
        if (!armed) {
            autoPrepare = true;
            state("Preparing the device. Press Play when ready.");
            return;
        }
        if (motion.active()) throw new IllegalStateException("The device is already playing");
        if (pausedLoop == null) throw new IllegalStateException("Select a loop or touch the stroke area first");
        if (pausedLoop.smoothed() == null && smoothingStrength > 0) {
            throw new IllegalStateException("Loop smoothing is not ready; wait or set smoothing to 0%.");
        }
        motion.resumeLoop(pausedLoop);
        pausedLoop = null;
        boolean restoreRandom = pausedRandom;
        pausedRandom = false;
        if (restoreRandom && randomPreparedNext(currentSlot) >= 0) setRandomPlayback(true);
        state("Resuming the paused loop.");
    }

    private void savePausedLoop() {
        if (!motion.active()) return;
        int elapsed = playing ? (int) Math.max(
            0,
            Math.min(
                Integer.MAX_VALUE,
                SystemClock.elapsedRealtime() - playBase
            )
        ) : 0;
        pausedLoop = motion.snapshotAt(elapsed);
        pausedRandom = pausedLoop != null && randomPlayback;
        if (pausedLoop == null || pausedLoop.source() != pendingRecording) pendingRecording = null;
    }

    public synchronized void stopMotion() {
        savePausedLoop();
        generation.incrementAndGet();
        armed = false;
        autoPrepare = false;
        randomPlayback = false;
        if (pausedLoop == null) currentSlot = -1;
        stopping = true;
        faulted = false;
        faultReason = "";
        state("Stopping... use the device button if Bluetooth is unavailable.");
    }

    private void tick() {
        try {
            if (stopping) {
                try {
                    if (ble == null || !ble.ready()) throw new IllegalStateException("Bluetooth is unavailable");
                    ble.call(
                        715,
                        new byte[0]
                    );
                    stopUnconfirmed = false;
                    if (!faulted) state("Paused. Preparing the device...");
                } catch (Exception error) {
                    Log.e(
                        "HandyDirect",
                        "Device Stop could not be confirmed",
                        error
                    );
                    stopUnconfirmed = true;
                    state((faultReason.isEmpty() ? "" : "Cause: " + faultReason + ". ")
                        + "Stop NOT confirmed. Use the device button. " + error.getMessage());
                } finally {
                    playing = false;
                    motion.reset(motion.position());
                    if (wakeLock.isHeld()) wakeLock.release();
                    stopping = false;
                    if (!faulted && !disconnecting && connected && !stopUnconfirmed) autoPrepare = true;
                }
                return;
            }
            advanceSpeedRamp();
            if (connected && autoPrepare && !armed && !busy && !stopUnconfirmed && !disconnecting) {
                autoPrepare = false;
                arm();
                return;
            }
            if (!connected || disconnecting || busy || stopUnconfirmed) return;
            if (!armed || !motion.active()) {
                if (SystemClock.elapsedRealtime() - lastTemperature >= 1500) {
                    try {
                        readSlider();
                        if (armed) Rpc.requireCoolMotor(motorC);
                    } catch (Exception e) {
                        if (armed) throw e;
                    }
                    publish();
                }
                return;
            }
            if (!playing) readSlider();
            Rpc.requireCoolMotor(currentTemperature());
            if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
            long now = SystemClock.elapsedRealtime();
            motion.checkFresh(now);
            if (!playing) playBase = now;
            int elapsed = playing ? (int) (now - playBase) : 0;
            int ahead = timing.lookAhead();
            int end = playing ? timing.end(
                elapsed,
                reducer.emittedTime()
            ) : ahead;
            List<MotionEngine.Point> outgoing = new ArrayList<>();
            int gap = bluetoothGap;
            // Budget space for a slider read even at short target intervals.
            boolean sampling = visible && showMeasurements && !measurementFailed;
            boolean reserve = sampling || gap > BlePointReducer.SHORT_GAP_MS;
            int recordedGap = playing && reserve && motion.canExtendRamp() ? gap : 0;
            if (recordedGap > 0) end = timing.recordedEnd(elapsed, reducer.emittedTime(), recordedGap);
            while (true) {
                int t = tail + 20;
                boolean extending = t > end;
                if (extending && (!timing.needsRefill(elapsed, reducer.emittedTime(), recordedGap)
                    || !reducer.extendingRamp(gap))) break;

                // Only commit extra frames along a recorded ramp. Keep the touch clock
                // on the normal queue and stop before a loop boundary or manual input.
                synchronized (motion) {
                    boolean recorded = motion.canExtendRamp();
                    if (!recorded && (extending || t > elapsed + ahead)) break;
                    long source = t > elapsed + ahead ? now : timing.sourceTime(playBase, t, ahead);
                    MotionEngine.Point logical = motion.output(t, source);
                    MotionEngine.Point point = new MotionEngine.Point(t, strokeRange.output(logical.position()));
                    reducer.add(point, recorded ? gap : Math.min(gap, BlePointReducer.SHORT_GAP_MS), outgoing);
                }
                tail = t;
                if (!armed || stopping) return;
            }
            // Never count unsent points towards the device queue.
            if (!playing || gap == 20 || timing.needsRefill(elapsed, reducer.emittedTime(), recordedGap)) reducer.flush(outgoing);
            List<MotionEngine.Point> batch = new ArrayList<>();
            for (MotionEngine.Point point : outgoing) {
                List<MotionEngine.Point> candidate = new ArrayList<>(batch);
                candidate.add(point);
                if (!batch.isEmpty() && Rpc.request(
                    65535,
                    861,
                    Rpc.add(
                        candidate,
                        index + candidate.size()
                    )
                ).length > ble.maxPayload()) {
                    send(batch);
                    batch.clear();
                }
                batch.add(point);
                if (!armed || stopping) return;
            }
            if (!batch.isEmpty()) send(batch);
            // A short queue has the most headroom immediately after an acknowledged write.
            if (playing) samplePosition();
            if (!playing && armed && !stopping) {
                Rpc.requireCoolMotor(currentTemperature());
                long playRequestedAt = SystemClock.elapsedRealtime();
                ble.call(
                    863,
                    Rpc.join(
                        Rpc.integer(
                            1,
                            0
                        ),
                        Rpc.decimal(
                            3,
                            1
                        )
                    )
                );
                // Playback can start before its acknowledgement arrives.
                playBase = playRequestedAt;
                clockOrigin = playBase;
                nextMeasurement = playBase + 100;
                measurementCount = 0;
                playing = true;
            }
            publish();
        } catch (Exception error) {
            fault(error);
        }
    }

    private double currentTemperature() {
        return SystemClock.elapsedRealtime() - lastTemperature < 3000 ? motorC : Double.NaN;
    }

    private byte[] readSlider() throws Exception {
        try {
            byte[] response = ble.sliderState();
            motorC = Rpc.motorTemperature(response);
            return response;
        } catch (Exception error) {
            motorC = Double.NaN;
            throw error;
        } finally {
            lastTemperature = SystemClock.elapsedRealtime();
        }
    }

    private void samplePosition() throws Exception {
        long start = SystemClock.elapsedRealtime();
        if (!armed || stopping || disconnecting) return;
        boolean graph = visible && showMeasurements && !measurementFailed && !motion.touching();
        boolean due = start - lastTemperature >= 500;
        boolean spare = timing.canSample((int) (start - playBase), lastSentTime);
        // Keep the temperature guard active during touch, hidden and background playback.
        if (!due && (!graph || start < nextMeasurement || !spare)) return;
        if (!spare && lastSentTime - (start - playBase) < 120) return;
        byte[] response = readSlider();
        Rpc.requireCoolMotor(motorC);
        long end = SystemClock.elapsedRealtime();
        nextMeasurement = end + (end - start > 65 ? 200 : 0);
        if (!graph || !armed || stopping) return;
        try {
            double position = Rpc.sliderPosition(response);
            if (history.measure((int) (start + (end - start) / 2 - clockOrigin), position)) measurementCount++;
        } catch (IllegalArgumentException error) {
            measurementFailed = true;
            Log.w("HandyDirect", "Position overlay suspended", error);
        }
    }

    private void send(List<MotionEngine.Point> points) throws Exception {
        if (!armed || stopping) return;
        long started = SystemClock.elapsedRealtime();
        byte[] response = ble.call(
            861,
            Rpc.add(
                points,
                index + points.size()
            )
        );
        long now = SystemClock.elapsedRealtime();
        timing.acknowledge(now - started);
        // HspAdd replies include the device clock. Compare it with the PREVIOUS
        // tail to detect a late refill without issuing another Bluetooth request.
        if (playing && lastSentTime >= 0) {
            int clock = Rpc.playbackTime(response);
            if (clock >= 0) {
                clockOrigin = started + (now - started) / 2 - clock;
                minimumLead = Math.min(minimumLead, lastSentTime - clock);
                if (now >= reportAt) {
                    Log.i("HandyDirect", "Minimum queue remaining at refill: " + minimumLead + " ms");
                    if (showMeasurements && visible) {
                        Log.i("HandyDirect", "Measured graph samples since last report: " + measurementCount);
                        measurementCount = 0;
                    }
                    minimumLead = Integer.MAX_VALUE;
                    reportAt = now + 5000;
                }
            }
        }
        lastSentTime = points.get(points.size() - 1).t();
        index += points.size();
        history.acknowledged(points);
    }

    private synchronized void fault(Exception error) {
        savePausedLoop();
        generation.incrementAndGet();
        Log.e(
            "HandyDirect",
            "Control failed",
            error
        );
        armed = false;
        autoPrepare = false;
        randomPlayback = false;
        if (pausedLoop == null) currentSlot = -1;
        stopping = true;
        faulted = true;
        Throwable cause = error;
        while (cause instanceof java.util.concurrent.ExecutionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        faultReason = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        state("Paused: " + faultReason + ". If needed, use the device Stop button.");
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    public void disconnect() {
        disconnecting = true;
        stopMotion();
        worker.execute(() -> {
            try {
                if (ble != null && ble.ready()) ble.call(
                    715,
                    new byte[0]
                );
            } catch (Exception error) {
                Log.e(
                    "HandyDirect",
                    "Stop before disconnect failed",
                    error
                );
                stopUnconfirmed = true;
                state("Stop NOT confirmed; use the device button.");
            } finally {
                if (ble != null) ble.close();
                connected = false;
                playing = false;
                stopping = false;
                autoPrepare = false;
                pausedLoop = null;
                pausedRandom = false;
                currentSlot = -1;
                motion.reset(motion.position());
                if (wakeLock.isHeld()) wakeLock.release();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                disconnecting = false;
                publish();
            }
        });
    }

    @Override
    public synchronized void onDestroy() {
        armed = false;
        pendingRecording = null;
        destroyed = true;
        smoothingWorker.shutdownNow();
        worker.shutdownNow();
        if (ble != null) ble.close();
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
