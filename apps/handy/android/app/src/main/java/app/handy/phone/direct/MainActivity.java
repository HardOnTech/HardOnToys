package app.handy.phone.direct;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private ControlService control;
    private TextView status;
    private Button connect;
    private Button arm;
    private final Button[] slots = new Button[LoopLibrary.CAPACITY];
    private Button random;
    private SeekBar loopSpeed;
    private TextView loopSpeedLabel;
    private StrokeView stroke;
    private BluetoothLeScanner scanner;
    private AlertDialog deviceDialog;
    private final List<BluetoothDevice> devices = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private android.widget.ArrayAdapter<String> deviceAdapter;
    private boolean bound;
    private boolean connected;
    private boolean armed;
    private boolean randomEnabled;
    private boolean selecting;

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(
            ComponentName name,
            IBinder binder
        ) {
            control = ((ControlService.LocalBinder) binder).service();
            loopSpeed.setEnabled(true);
            loopSpeed.setProgress(control.loopSpeedPercent() - 25);
            control.listen((message, ready, active, position, occupied, readySlots, randomOn, currentSlot) -> main.post(() -> {
                status.setText(message);
                connected = ready;
                armed = active;
                connect.setText(ready ? "Disconnect" : "Connect Bluetooth");
                arm.setEnabled(ready && !active);
                for (int i = 0; i < slots.length; i++) {
                    int visibility = occupied[i] ? View.VISIBLE : View.GONE;
                    if (slots[i].getVisibility() != visibility) slots[i].setVisibility(visibility);
                    String label = Integer.toString(i + 1) + (readySlots[i] ? "" : "...") + (i == currentSlot ? " *" : "");
                    if (!slots[i].getText().toString().equals(label)) slots[i].setText(label);
                    slots[i].setContentDescription("Slot " + (i + 1) + (readySlots[i] ? ", ready" : ", smoothing not ready"));
                }
                random.setEnabled(active);
                randomEnabled = randomOn;
                random.setText(randomOn ? "Random: on" : "Random: off");
                stroke.position = position;
                stroke.history.add(position);
                if (stroke.history.size() > 120) stroke.history.remove(0);
                stroke.invalidate();
                if (active) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }));
            if (selecting) {
                selecting = false;
                selectDevice();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            control = null;
            loopSpeed.setEnabled(false);
            armed = false;
            connected = false;
            status.setText("Control service stopped. Use the device button if motion continues.");
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(
            16,
            16,
            16,
            32
        );
        root.setBackgroundColor(Color.rgb(
                17,
                24,
                39
            ));
        ScrollView top = new ScrollView(this);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        top.addView(controls);
        root.addView(
            top,
            new LinearLayout.LayoutParams(
                -1,
                0,
                1
            )
        );
        TextView title = new TextView(this);
        title.setText("Handy Phone Direct");
        title.setTextSize(22);
        controls.addView(title);
        LinearLayout buttons = new LinearLayout(this);
        connect = button(
            "Connect Bluetooth",
            buttons
        );
        arm = button(
            "Arm",
            buttons
        );
        arm.setEnabled(false);
        Button stop = button(
            "Stop",
            buttons
        );
        controls.addView(buttons);
        status = new TextView(this);
        status.setText("Connect a Handy in FW4 BLE mode. Stop the desktop controller first.");
        controls.addView(status);
        loopSpeedLabel = new TextView(this);
        controls.addView(loopSpeedLabel);
        loopSpeed = new SeekBar(this);
        loopSpeed.setMax(175);
        loopSpeed.setProgress(75);
        loopSpeed.setEnabled(false);
        controls.addView(loopSpeed);
        updateLoopSpeedLabel(100);
        loopSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(
                SeekBar seekBar,
                int progress,
                boolean fromUser
            ) {
                int percent = progress + 25;
                updateLoopSpeedLabel(percent);
                if (fromUser && control != null) control.setLoopSpeedPercent(percent);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        TextView help = new TextView(this);
        help.setText("Full stroke: 0–100%. Touch records; lift saves and loops. Tap a slot to play; hold to clear.");
        help.setPadding(
            0,
            8,
            0,
            12
        );
        controls.addView(help);
        for (int row = 0; row < 2; row++) {
            LinearLayout slotRow = new LinearLayout(this);
            controls.addView(slotRow);
            for (int column = 0; column < 5; column++) {
                int slot = row * 5 + column;
                slots[slot] = button(
                    Integer.toString(slot + 1),
                    slotRow
                );
                slots[slot].setVisibility(View.GONE);
                slots[slot].setOnClickListener(view -> {
                    try {
                        if (control == null) throw new IllegalStateException("Connect and arm first");
                        control.selectLoop(slot);
                    } catch (RuntimeException error) {
                        status.setText(error.getMessage());
                    }
                });
                slots[slot].setOnLongClickListener(view -> {
                    try {
                        if (control == null) throw new IllegalStateException("Control service is unavailable");
                        control.clearLoop(slot);
                    } catch (java.io.IOException | RuntimeException error) {
                        status.setText(error.getMessage());
                    }
                    return true;
                });
            }
        }
        LinearLayout randomRow = new LinearLayout(this);
        controls.addView(randomRow);
        random = button(
            "Random: off",
            randomRow
        );
        random.setEnabled(false);
        random.setOnClickListener(view -> {
            try {
                if (control == null) throw new IllegalStateException("Connect and arm first");
                control.setRandomPlayback(!randomEnabled);
                randomEnabled = !randomEnabled;
            } catch (RuntimeException error) {
                status.setText(error.getMessage());
            }
        });
        stroke = new StrokeView();
        root.addView(
            stroke,
            new LinearLayout.LayoutParams(
                -1,
                0,
                1
            )
        );
        root.setFitsSystemWindows(true);
        setContentView(root);
        connect.setOnClickListener(view -> {
            if (connected) {
                control.disconnect();
                return;
            }
            if (!hasPermissions()) {
                requestPermissions(
                    permissions(),
                    1
                );
                return;
            }
            selecting = true;
            Intent service = new Intent(
                this,
                ControlService.class
            );
            startForegroundService(service);
            if (!bound) bound = bindService(
                service,
                serviceConnection,
                BIND_AUTO_CREATE
            );
            else {
                selecting = false;
                selectDevice();
            }
        });
        arm.setOnClickListener(view -> {
            try {
                control.arm();
                arm.setEnabled(false);
            } catch (RuntimeException error) {
                status.setText(error.getMessage());
            }
        });
        stop.setOnClickListener(view -> { if (control != null) control.stopMotion(); });
        if (hasPermissions()) {
            bound = bindService(
                new Intent(
                    this,
                    ControlService.class
                ),
                serviceConnection,
                BIND_AUTO_CREATE
            );
        }
    }

    private void updateLoopSpeedLabel(int percent) {
        String label = String.format(
            Locale.ROOT,
            "Loop speed: %.2fx",
            percent / 100.0
        );
        loopSpeedLabel.setText(label);
        loopSpeed.setContentDescription(label + ", range 0.25x to 2.00x");
    }

    private Button button(
        String text,
        LinearLayout parent
    ) {
        Button value = new Button(this);
        value.setText(text);
        parent.addView(
            value,
            new LinearLayout.LayoutParams(
                0,
                -2,
                1
            )
        );
        return value;
    }

    private String[] permissions() {
        if (Build.VERSION.SDK_INT >= 33) return new String[] {
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS
        };
        if (Build.VERSION.SDK_INT >= 31) return new String[] {Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
        return new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
    }

    private boolean hasPermissions() {
        for (String permission : permissions()) if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] requested,
        int[] results
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            requested,
            results
        );
        status.setText(hasPermissions() ? "Permissions granted. Press Connect Bluetooth." : "Bluetooth and notification permissions are needed for safe background control.");
    }

    private void selectDevice() {
        if (Build.VERSION.SDK_INT >= 31 && (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
            || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)) {
            status.setText("Bluetooth permissions were revoked. Grant them before connecting.");
            return;
        }
        if (Build.VERSION.SDK_INT < 31 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            status.setText("Location permission is needed for Bluetooth scanning on this Android version.");
            return;
        }
        android.bluetooth.BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            status.setText("Enable Bluetooth in phone Settings, then Connect again.");
            return;
        }
        scanner = adapter.getBluetoothLeScanner();
        devices.clear();
        names.clear();
        deviceAdapter = new android.widget.ArrayAdapter<>(
            this,
            android.R.layout.simple_list_item_1,
            names
        );
        deviceDialog = new AlertDialog.Builder(this).setTitle("Select your FW4 Handy")
            .setAdapter(
                    deviceAdapter,
                    (dialog, which) -> {
                stopScan();
                try {
                    control.connect(devices.get(which).getAddress());
                } catch (RuntimeException error) {
                    status.setText(error.getMessage());
                }
            }
                ).setNegativeButton(
                "Cancel",
                (dialog, which) -> stopScan()
            ).create();
        deviceDialog.setOnDismissListener(dialog -> stopScan());
        deviceDialog.show();
        scanner.startScan(
            List.of(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(BleTransport.SERVICE)).build()),
            new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            scanCallback
        );
        main.postDelayed(
            () -> {
            stopScan();
            if (deviceDialog != null && deviceDialog.isShowing() && devices.isEmpty()) {
                status.setText("No Handy found. Use FW4 BLE (not Legacy BLE), and close other Bluetooth controllers.");
                deviceDialog.dismiss();
            }
        },
            10000
        );
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(
            int callbackType,
            ScanResult result
        ) {
            BluetoothDevice device = result.getDevice();
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                status.setText("Bluetooth permission was revoked.");
                stopScan();
                return;
            }
            if (devices.contains(device)) return;
            devices.add(device);
            names.add((device.getName() == null ? "Handy" : device.getName()) + "\n" + device.getAddress());
            deviceAdapter.notifyDataSetChanged();
        }

        @Override
        public void onScanFailed(int code) {
            status.setText("Bluetooth scan failed (" + code + ")");
            if (deviceDialog != null) deviceDialog.dismiss();
        }
    };

    private void stopScan() {
        if (scanner != null) {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                status.setText("Bluetooth scan permission was revoked.");
            } else {
                scanner.stopScan(scanCallback);
            }
        }
        scanner = null;
    }

    @Override
    protected void onStop() {
        stopScan();
        stroke.pointer = -1;
        main.removeCallbacks(stroke.keepalive);
        if (control != null) control.hidden();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (control != null) control.listen(null);
        if (bound) unbindService(serviceConnection);
        super.onDestroy();
    }

    private final class StrokeView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Double> history = new ArrayList<>();
        private int pointer = -1;
        private double position = 0.5;
        private double inputPosition = 0.5;
        private final Runnable keepalive = new Runnable() {
            @Override
            public void run() {
                if (pointer >= 0 && armed && control != null) {
                    control.input(
                        inputPosition,
                        SystemClock.elapsedRealtime()
                    );
                    main.postDelayed(
                        this,
                        30
                    );
                }
            }
        };

        StrokeView() {
            super(MainActivity.this);
            setBackgroundColor(Color.rgb(
                    31,
                    41,
                    55
                ));
            setContentDescription("Stroke control, top is maximum and bottom is minimum");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setColor(Color.rgb(
                    96,
                    165,
                    250
                ));
            paint.setStrokeWidth(3);
            for (int i = 1; i < history.size(); i++) {
                canvas.drawLine(
                    (i - 1) * getWidth() / 120f,
                    (float) (1 - history.get(i - 1)) * getHeight(),
                    i * getWidth() / 120f,
                    (float) (1 - history.get(i)) * getHeight(),
                    paint
                );
            }
            paint.setColor(armed ? Color.WHITE : Color.GRAY);
            canvas.drawCircle(
                getWidth() - 32,
                (float) (1 - position) * getHeight(),
                14,
                paint
            );
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!armed || control == null) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex()) == pointer) {
                pointer = -1;
                main.removeCallbacks(keepalive);
                control.release();
                return true;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                pointer = event.getPointerId(0);
                getParent().requestDisallowInterceptTouchEvent(true);
                main.removeCallbacks(keepalive);
                main.postDelayed(
                    keepalive,
                    30
                );
            }
            int index = event.findPointerIndex(pointer);
            if (action == MotionEvent.ACTION_CANCEL) {
                pointer = -1;
                main.removeCallbacks(keepalive);
                control.stopMotion();
                return true;
            }
            if (index < 0) return true;
            if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
                long elapsedOffset = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis();
                for (int i = 0; i < event.getHistorySize(); i++) sample(
                    event.getHistoricalY(
                        index,
                        i
                    ),
                    event.getHistoricalEventTime(i) + elapsedOffset
                );
                sample(
                    event.getY(index),
                    event.getEventTime() + elapsedOffset
                );
            }
            if (action == MotionEvent.ACTION_UP) {
                pointer = -1;
                main.removeCallbacks(keepalive);
                control.release();
                performClick();
            }
            return true;
        }

        private void sample(
            float y,
            long time
        ) {
            inputPosition = Math.min(
                1,
                Math.max(
                    0,
                    1 - y / getHeight()
                )
            );
            control.input(
                inputPosition,
                time
            );
            invalidate();
        }

        @Override
        public boolean performClick() { return super.performClick(); }
    }
}
