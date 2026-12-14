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
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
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
    private Button playPause;
    private final Button[] slots = new Button[LoopLibrary.CAPACITY];
    private Button random;
    private SeekBar loopSpeed;
    private TextView loopSpeedLabel;
    private CheckBox speedRamp;
    private SeekBar smoothingStrength;
    private TextView smoothingLabel;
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
    private boolean speedDragging;
    private boolean updatingSpeedRamp;
    private boolean foreground;
    private String autoConnectAddress;
    private long graphSequence = -1;

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(
            ComponentName name,
            IBinder binder
        ) {
            control = ((ControlService.LocalBinder) binder).service();
            loopSpeed.setEnabled(true);
            loopSpeed.setProgress(control.loopSpeedPercent() - 25);
            updatingSpeedRamp = true;
            speedRamp.setChecked(control.speedRampEnabled());
            updatingSpeedRamp = false;
            speedRamp.setEnabled(true);
            smoothingStrength.setProgress(control.smoothingStrength());
            smoothingStrength.setEnabled(true);
            control.listen((message, ready, active, playbackActive, speedPercent, rampOn, position, outputSequence, occupied, readySlots, randomOn, currentSlot) -> main.post(() -> {
                status.setText(message);
                connected = ready;
                armed = active;
                if (!active) {
                    stroke.pointer = -1;
                    main.removeCallbacks(stroke.keepalive);
                }
                connect.setText(ready ? "Disconnect" : "Connect Bluetooth");
                playPause.setEnabled(ready);
                playPause.setText(playbackActive ? "Pause" : "Play");
                int currentSpeed = control == null ? speedPercent : control.loopSpeedPercent();
                if (!speedDragging && loopSpeed.getProgress() != currentSpeed - 25) loopSpeed.setProgress(currentSpeed - 25);
                updatingSpeedRamp = true;
                speedRamp.setChecked(control == null ? rampOn : control.speedRampEnabled());
                updatingSpeedRamp = false;
                for (int i = 0; i < slots.length; i++) {
                    int visibility = occupied[i] ? View.VISIBLE : View.GONE;
                    if (slots[i].getVisibility() != visibility) slots[i].setVisibility(visibility);
                    String label = Integer.toString(i + 1) + (readySlots[i] ? "" : "...") + (i == currentSlot ? " *" : "");
                    if (!slots[i].getText().toString().equals(label)) slots[i].setText(label);
                    slots[i].setContentDescription("Slot " + (i + 1) + (readySlots[i] ? ", ready" : ", smoothing not ready"));
                }
                random.setEnabled(active);
                randomEnabled = randomOn;
                random.setSelected(randomOn);
                random.setContentDescription(randomOn ? "Random, on" : "Random, off");
                random.setBackgroundTintList(ColorStateList.valueOf(randomOn ? 0xff2563eb : 0xff4b5563));
                random.setTextColor(Color.WHITE);
                random.setAlpha(active ? 1f : 0.5f);
                stroke.updateGraph(
                    position,
                    playbackActive,
                    outputSequence != graphSequence && outputSequence != 0
                );
                graphSequence = outputSequence;
                if (active) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }));
            reconnectSavedDevice();
            if (selecting) {
                selecting = false;
                selectDevice();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            control = null;
            loopSpeed.setEnabled(false);
            speedRamp.setEnabled(false);
            smoothingStrength.setEnabled(false);
            speedDragging = false;
            armed = false;
            connected = false;
            stroke.updateGraph(
                stroke.history.position(),
                false,
                false
            );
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
        int stopSize = (int) (64 * getResources().getDisplayMetrics().density + 0.5f);
        int stopMargin = (int) (8 * getResources().getDisplayMetrics().density + 0.5f);
        int minStrokeHeight = stopSize + 2 * stopMargin;
        ScrollView top = new ScrollView(this) {
            @Override
            protected void onMeasure(
                int widthMeasureSpec,
                int heightMeasureSpec
            ) {
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = Math.max(
                        0,
                        MeasureSpec.getSize(heightMeasureSpec) - minStrokeHeight
                    );
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(
                        available,
                        MeasureSpec.AT_MOST
                    );
                }
                super.onMeasure(
                    widthMeasureSpec,
                    heightMeasureSpec
                );
            }
        };
        int scrollWidth = dp(48);
        top.setPadding(
            0,
            0,
            scrollWidth,
            0
        );
        top.setVerticalScrollBarEnabled(false);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        top.addView(controls);
        FrameLayout controlsArea = new FrameLayout(this);
        controlsArea.addView(
            top,
            new FrameLayout.LayoutParams(
                -1,
                -2
            )
        );
        ScrollThumb scrollThumb = new ScrollThumb(
            top,
            controls
        );
        controlsArea.addView(
            scrollThumb,
            new FrameLayout.LayoutParams(
                scrollWidth,
                0,
                Gravity.RIGHT
            )
        );
        top.addOnLayoutChangeListener((view, left, topEdge, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            android.view.ViewGroup.LayoutParams params = scrollThumb.getLayoutParams();
            int height = bottom - topEdge;
            if (params.height != height) {
                params.height = height;
                scrollThumb.setLayoutParams(params);
            }
        });
        top.setOnScrollChangeListener((view, x, y, oldX, oldY) -> scrollThumb.invalidate());
        controls.addOnLayoutChangeListener((view, left, topEdge, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> scrollThumb.invalidate());
        root.addView(
            controlsArea,
            new LinearLayout.LayoutParams(
                -1,
                -2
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
        playPause = button(
            "Play",
            buttons
        );
        playPause.setEnabled(false);
        controls.addView(buttons);
        status = new TextView(this);
        status.setText("Connect a Handy in FW4 BLE mode. Stop the desktop controller first.");
        controls.addView(status);
        loopSpeedLabel = new TextView(this);
        controls.addView(loopSpeedLabel);
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(speedRow);
        speedRamp = new CheckBox(this);
        speedRamp.setText("Auto");
        speedRamp.setContentDescription("Automatically increase loop speed to 2 times");
        speedRamp.setEnabled(false);
        speedRow.addView(speedRamp);
        speedRamp.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingSpeedRamp && control != null) control.setSpeedRampEnabled(checked);
        });
        loopSpeed = new SeekBar(this);
        enlargeThumb(loopSpeed);
        loopSpeed.setMax(175);
        loopSpeed.setProgress(75);
        loopSpeed.setEnabled(false);
        speedRow.addView(
            loopSpeed,
            new LinearLayout.LayoutParams(
                0,
                -2,
                1
            )
        );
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
            public void onStartTrackingTouch(SeekBar seekBar) {
                speedDragging = true;
                if (control != null) control.beginSpeedAdjustment();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (control != null) control.endSpeedAdjustment();
                speedDragging = false;
            }
        });
        smoothingLabel = new TextView(this);
        controls.addView(smoothingLabel);
        smoothingStrength = new SeekBar(this);
        enlargeThumb(smoothingStrength);
        smoothingStrength.setMax(100);
        smoothingStrength.setProgress(100);
        smoothingStrength.setEnabled(false);
        controls.addView(smoothingStrength);
        updateSmoothingLabel(100);
        smoothingStrength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(
                SeekBar seekBar,
                int progress,
                boolean fromUser
            ) {
                updateSmoothingLabel(progress);
                if (fromUser && control != null) control.setSmoothingStrength(progress);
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
                        if (control == null) throw new IllegalStateException("Connect Bluetooth first");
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
            "Random",
            randomRow
        );
        random.setEnabled(false);
        random.setBackgroundTintList(ColorStateList.valueOf(0xff4b5563));
        random.setTextColor(Color.WHITE);
        random.setAlpha(0.5f);
        random.setContentDescription("Random, off");
        random.setOnClickListener(view -> {
            try {
                if (control == null) throw new IllegalStateException("Connect Bluetooth first");
                control.setRandomPlayback(!randomEnabled);
            } catch (RuntimeException error) {
                status.setText(error.getMessage());
            }
        });
        FrameLayout strokeArea = new FrameLayout(this);
        stroke = new StrokeView();
        strokeArea.addView(
            stroke,
            new FrameLayout.LayoutParams(
                -1,
                -1
            )
        );
        Button stop = new Button(this);
        stop.setText("STOP");
        stop.setTextColor(Color.WHITE);
        stop.setTextSize(16);
        stop.setPadding(
            0,
            0,
            0,
            0
        );
        stop.setBackgroundColor(Color.rgb(
            185,
            28,
            28
        ));
        FrameLayout.LayoutParams stopLayout = new FrameLayout.LayoutParams(
            stopSize,
            stopSize,
            Gravity.BOTTOM | Gravity.LEFT
        );
        stopLayout.leftMargin = stopMargin;
        stopLayout.bottomMargin = stopMargin;
        strokeArea.addView(
            stop,
            stopLayout
        );
        root.addView(
            strokeArea,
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
        playPause.setOnClickListener(view -> {
            try {
                if (control == null) throw new IllegalStateException("Connect Bluetooth first");
                if (control.playbackActive()) {
                    stroke.pointer = -1;
                    main.removeCallbacks(stroke.keepalive);
                }
                control.playPause();
            } catch (RuntimeException error) {
                status.setText(error.getMessage());
            }
        });
        stop.setOnClickListener(view -> {
            stroke.pointer = -1;
            main.removeCallbacks(stroke.keepalive);
            if (control != null) control.stopMotion();
        });
        if (state == null) autoConnectAddress = getSharedPreferences(
            ControlService.DEVICE_PREFERENCES,
            MODE_PRIVATE
        ).getString(
            ControlService.LAST_DEVICE,
            null
        );
        if (autoConnectAddress != null && !hasPermissions()) {
            requestPermissions(
                permissions(),
                2
            );
        } else if (hasPermissions()) {
            bound = bindService(
                new Intent(
                    this,
                    ControlService.class
                ),
                serviceConnection,
                BIND_AUTO_CREATE
            );
            if (!bound) status.setText("Control service is unavailable. Press Connect Bluetooth to try again.");
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void enlargeThumb(SeekBar bar) {
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setSize(
            dp(32),
            dp(32)
        );
        thumb.setColor(Color.rgb(
            96,
            165,
            250
        ));
        bar.setThumb(thumb);
        bar.setThumbOffset(dp(16));
        bar.setPadding(
            dp(16),
            0,
            dp(16),
            0
        );
        bar.setMinimumHeight(dp(48));
    }

    private final class ScrollThumb extends View {
        private final ScrollView scroll;
        private final View content;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float dragOffset;

        ScrollThumb(
            ScrollView scroll,
            View content
        ) {
            super(MainActivity.this);
            this.scroll = scroll;
            this.content = content;
            setContentDescription("Scroll controls");
        }

        private int scrollRange() {
            return Math.max(
                0,
                content.getHeight() - scroll.getHeight() + scroll.getPaddingTop() + scroll.getPaddingBottom()
            );
        }

        private float thumbHeight() {
            int range = scrollRange();
            return Math.min(
                getHeight(),
                Math.max(
                    dp(48),
                    (float) getHeight() * getHeight() / (getHeight() + range)
                )
            );
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int range = scrollRange();
            if (range == 0) return;
            float height = thumbHeight();
            float top = (getHeight() - height) * scroll.getScrollY() / range;
            paint.setColor(Color.rgb(
                96,
                165,
                250
            ));
            float inset = (getWidth() - dp(24)) / 2f;
            canvas.drawRoundRect(
                inset,
                top,
                getWidth() - inset,
                top + height,
                dp(12),
                dp(12),
                paint
            );
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int range = scrollRange();
            if (range == 0) return false;
            float height = thumbHeight();
            float travel = getHeight() - height;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    float top = travel * scroll.getScrollY() / range;
                    dragOffset = event.getY() >= top && event.getY() <= top + height ? event.getY() - top : height / 2;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case MotionEvent.ACTION_MOVE:
                    break;
                case MotionEvent.ACTION_UP:
                    performClick();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return true;
            }
            if (travel > 0) scroll.scrollTo(
                0,
                Math.round(Math.max(
                    0,
                    Math.min(
                        travel,
                        event.getY() - dragOffset
                    )
                ) * range / travel)
            );
            invalidate();
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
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

    private void updateSmoothingLabel(int percent) {
        String label = "Smoothing strength: " + percent + "%" + (percent == 0 ? " (off)" : "");
        smoothingLabel.setText(label);
        smoothingStrength.setContentDescription(label + ", range 0% to 100%");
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

    private void reconnectSavedDevice() {
        if (autoConnectAddress == null || control == null) return;
        String address = autoConnectAddress;
        autoConnectAddress = null;
        try {
            if (!hasPermissions()) throw new IllegalStateException("Bluetooth permissions are required");
            android.bluetooth.BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null || !adapter.isEnabled()) throw new IllegalStateException("Enable Bluetooth, then connect manually");
            startForegroundService(new Intent(
                this,
                ControlService.class
            ));
            control.connectIfIdle(address);
        } catch (RuntimeException error) {
            main.post(() -> status.setText("Automatic connection failed: " + error.getMessage()));
        }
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
        if (requestCode == 2 && hasPermissions() && autoConnectAddress != null) {
            Intent service = new Intent(
                this,
                ControlService.class
            );
            if (!bound) bound = bindService(
                service,
                serviceConnection,
                BIND_AUTO_CREATE
            );
            else reconnectSavedDevice();
            if (!bound) status.setText("Control service is unavailable. Press Connect Bluetooth to try again.");
            return;
        }
        if (requestCode == 2) autoConnectAddress = null;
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
    protected void onStart() {
        super.onStart();
        foreground = true;
        if (stroke != null) stroke.schedulePausedSample();
    }

    @Override
    protected void onStop() {
        foreground = false;
        if (speedDragging && control != null) control.endSpeedAdjustment();
        speedDragging = false;
        stopScan();
        stroke.pointer = -1;
        main.removeCallbacks(stroke.keepalive);
        stroke.cancelPausedSample();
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
        private final StrokeHistory history = new StrokeHistory();
        private int pointer = -1;
        private double inputPosition = 0.5;
        private boolean pausedSampleScheduled;
        private final Runnable pausedSample = new Runnable() {
            @Override
            public void run() {
                pausedSampleScheduled = false;
                if (!foreground || !history.paused()) return;
                history.samplePaused();
                invalidate();
                schedulePausedSample();
            }
        };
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

        void updateGraph(
            double position,
            boolean playing,
            boolean scheduled
        ) {
            history.update(
                position,
                playing,
                scheduled
            );
            if (history.paused()) schedulePausedSample();
            else cancelPausedSample();
            invalidate();
        }

        void schedulePausedSample() {
            if (foreground && history.paused() && !pausedSampleScheduled) {
                pausedSampleScheduled = true;
                main.postDelayed(
                    pausedSample,
                    100
                );
            }
        }

        void cancelPausedSample() {
            main.removeCallbacks(pausedSample);
            pausedSampleScheduled = false;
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
            List<StrokeHistory.Sample> samples = history.samples();
            for (int i = 1; i < samples.size(); i++) {
                StrokeHistory.Sample sample = samples.get(i);
                if (sample.paused()) {
                    if (i % 2 == 0) {
                        paint.setStrokeWidth(dp(3));
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        canvas.drawPoint(
                            i * getWidth() / 120f,
                            (float) (1 - sample.position()) * getHeight(),
                            paint
                        );
                        paint.setStrokeWidth(3);
                        paint.setStrokeCap(Paint.Cap.BUTT);
                    }
                } else {
                    canvas.drawLine(
                        (i - 1) * getWidth() / 120f,
                        (float) (1 - samples.get(i - 1).position()) * getHeight(),
                        i * getWidth() / 120f,
                        (float) (1 - sample.position()) * getHeight(),
                        paint
                    );
                }
            }
            paint.setColor(armed ? Color.WHITE : Color.GRAY);
            canvas.drawCircle(
                getWidth() - 32,
                (float) (1 - history.position()) * getHeight(),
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
