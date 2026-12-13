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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ControlService extends Service {
    public interface Listener {
        void update(
            String status,
            boolean connected,
            boolean armed,
            double position
        );
    }
    public final class LocalBinder extends Binder {
        public ControlService service() { return ControlService.this; }
    }
    private final LocalBinder binder = new LocalBinder();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final MotionEngine motion = new MotionEngine();
    private final BleQueueTiming timing = new BleQueueTiming();
    private BleTransport ble;
    private PowerManager.WakeLock wakeLock;
    private volatile Listener listener;
    private volatile boolean armed;
    private volatile boolean connected;
    private volatile boolean stopping;
    private volatile boolean busy;
    private volatile boolean stopUnconfirmed;
    private volatile boolean faulted;
    private volatile String faultReason = "";
    private final AtomicInteger generation = new AtomicInteger();
    private volatile String status = "Connect a FW4 Handy";
    private boolean playing;
    private long playBase;
    private int tail;
    private int index;

    @Override
    public void onCreate() {
        super.onCreate();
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
            .setContentText(status)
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

    private void publish() {
        Listener current = listener;
        if (current != null) current.update(
            status,
            connected,
            armed,
            motion.position()
        );
    }

    private void state(String value) {
        status = value;
        getSystemService(NotificationManager.class).notify(
            1,
            notification()
        );
        publish();
    }

    public void connect(String address) {
        if (connected || armed || busy) throw new IllegalStateException("Wait for the current connection operation");
        busy = true;
        faulted = false;
        faultReason = "";
        state("Connecting...");
        worker.execute(() -> {
            try {
                if (ble != null) ble.close();
                ble = new BleTransport(reason -> {
                    connected = false;
                    fault(new IllegalStateException(reason));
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
                connected = true;
                stopping = false;
                stopUnconfirmed = false;
                state("Bluetooth connected. Choose range, then Arm.");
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

    public void arm(
        int min,
        int max
    ) {
        if (!connected || stopping || armed || busy || stopUnconfirmed) throw new IllegalStateException("Wait for Bluetooth and a confirmed Stop; reconnect if Stop failed");
        if (min < 0 || max > 100 || min >= max) throw new IllegalArgumentException("Choose 0 <= minimum < maximum <= 100");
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
                byte[] slider = Rpc.body(
                    ble.call(
                        842,
                        new byte[0]
                    ),
                    842
                );
                double physical = Float.intBitsToFloat((int) Rpc.value(
                        slider,
                        1
                    ));
                if (!Double.isFinite(physical)) throw new IllegalStateException("Handy returned an invalid position");
                motion.reset(Math.min(
                        1,
                        Math.max(
                            0,
                            (physical - min) / (max - min)
                        )
                    ));
                playing = false;
                tail = -20;
                index = -1;
                timing.reset();
                synchronized (this) {
                    if (operation != generation.get()) return;
                    wakeLock.setReferenceCounted(false);
                    wakeLock.acquire(10 * 60 * 1000L);
                    armed = true;
                }
                state("Armed. Touch records; lift loops.");
            } catch (Exception error) {
                fault(error);
            } finally {
                busy = false;
                publish();
            }
        });
    }

    public void input(
        double position,
        long time
    ) {
        if (!armed || stopping) return;
        try {
            motion.input(
                position,
                time
            );
        } catch (RuntimeException error) {
            fault(error);
        }
    }

    public void release() {
        if (!armed || stopping) return;
        try {
            motion.release(SystemClock.elapsedRealtime());
            state("Looping. Touch replaces the loop.");
        } catch (RuntimeException error) {
            fault(error);
        }
    }

    public void hidden() {
        if (motion.touching()) stopMotion();
    }

    public synchronized void stopMotion() {
        generation.incrementAndGet();
        armed = false;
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
                    if (!faulted) state("Stopped. Arm explicitly to start again.");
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
                }
                return;
            }
            if (!armed || !motion.active()) return;
            if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
            long now = SystemClock.elapsedRealtime();
            motion.checkFresh(now);
            if (!playing) playBase = now;
            int elapsed = playing ? (int) (now - playBase) : 0;
            int ahead = timing.lookAhead();
            int end = playing ? timing.end(
                elapsed,
                tail
            ) : ahead;
            List<MotionEngine.Point> batch = new ArrayList<>();
            while (tail + 20 <= end) {
                int t = tail + 20;
                MotionEngine.Point point = motion.output(
                    t,
                    timing.sourceTime(
                        playBase,
                        t,
                        ahead
                    )
                );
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
                tail = t;
                if (!armed || stopping) return;
            }
            if (!batch.isEmpty()) send(batch);
            if (!playing && armed && !stopping) {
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
                playing = true;
            }
            publish();
        } catch (Exception error) {
            fault(error);
        }
    }

    private void send(List<MotionEngine.Point> points) throws Exception {
        if (!armed || stopping) return;
        long started = SystemClock.elapsedRealtime();
        ble.call(
            861,
            Rpc.add(
                points,
                index + points.size()
            )
        );
        timing.acknowledge(SystemClock.elapsedRealtime() - started);
        index += points.size();
    }

    private synchronized void fault(Exception error) {
        generation.incrementAndGet();
        Log.e(
            "HandyDirect",
            "Control failed",
            error
        );
        armed = false;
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
                state("Stop NOT confirmed; use the device button.");
            } finally {
                if (ble != null) ble.close();
                connected = false;
                playing = false;
                stopping = false;
                motion.reset(motion.position());
                if (wakeLock.isHeld()) wakeLock.release();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                publish();
            }
        });
    }

    @Override
    public void onDestroy() {
        armed = false;
        worker.shutdownNow();
        if (ble != null) ble.close();
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
