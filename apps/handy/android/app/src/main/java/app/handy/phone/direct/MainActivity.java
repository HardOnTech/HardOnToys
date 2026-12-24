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
    private TextView status, title, charge, temperature;
    private View sensorDivider, statusDivider;
    private long localAlertUntil;
    private boolean faultVisible;
    private TextView firmwareLabel;
    private CheckBox scriptSpeed;
    private CheckBox jitterFilter;
    private CheckBox measuredPosition;
    private Button connect;
    private Button play;
    private Button stop;
    private final Button[] slots = new Button[LoopLibrary.CAPACITY];
    private Button random;
    private SeekBar loopSpeed;
    private TextView loopSpeedLabel;
    private CheckBox speedRamp;
    private SeekBar bluetoothGap;
    private TextView bluetoothGapLabel;
    private TextView minimumSpeedLabel;
    private SeekBar minimumSpeed;
    private SeekBar reduction;
    private TextView reductionLabel;
    private SeekBar smoothingStrength;
    private TextView smoothingLabel;
    private SeekBar strokeRange;
    private CheckBox strokeRangeTop;
    private TextView strokeRangeLabel;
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

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(
            ComponentName name,
            IBinder binder
        ) {
            control = ((ControlService.LocalBinder) binder).service();
            control.setVisible(foreground);
            loopSpeed.setEnabled(true);
            loopSpeed.setProgress(control.loopSpeedPercent() - 25);
            updatingSpeedRamp = true;
            speedRamp.setChecked(control.speedRampEnabled());
            updatingSpeedRamp = false;
            speedRamp.setEnabled(true);
            smoothingStrength.setProgress(control.smoothingStrength());
            smoothingStrength.setEnabled(true);
            reduction.setProgress(control.reduction());
            reduction.setEnabled(true);
            minimumSpeed.setProgress(control.minimumSpeed());
            minimumSpeed.setEnabled(true);
            bluetoothGap.setProgress(BlePointReducer.progressFor(control.bluetoothGap()));
            bluetoothGap.setEnabled(true);
            strokeRangeTop.setChecked(control.strokeRangeTop());
            strokeRangeTop.setEnabled(true);
            strokeRange.setProgress(control.strokeRangePercent() - 50);
            strokeRange.setEnabled(true);
            control.listen((phase, alert, ready, active, playbackActive, speedPercent, rampOn, history, battery, motorC, occupied, readySlots, randomOn, currentSlot) -> main.post(() -> {
                connected = ready;
                showPhase(phase, alert);
                armed = active;
                if (!active) {
                    stroke.pointer = -1;
                    main.removeCallbacks(stroke.keepalive);
                }
                String caption = ready ? "Disconnect" : "Connect";
                updateHealth(ready, battery, motorC);
                if (!caption.contentEquals(connect.getText())) connect.setText(caption);
                setMotionButtonState(play, control != null && control.canPlay(), 0xff15803d);
                setMotionButtonState(stop, ready && (!active || playbackActive), 0xffb91c1c);
                int currentSpeed = control == null ? speedPercent : control.loopSpeedPercent();
                if (!speedDragging && loopSpeed.getProgress() != currentSpeed - 25) loopSpeed.setProgress(currentSpeed - 25);
                updatingSpeedRamp = true;
                speedRamp.setChecked(control == null ? rampOn : control.speedRampEnabled());
                updatingSpeedRamp = false;
                for (int i = 0; i < slots.length; i++) {
                    int visibility = occupied[i] ? View.VISIBLE : View.GONE;
                    if (slots[i].getVisibility() != visibility) slots[i].setVisibility(visibility);
                    boolean playing = i == currentSlot && phase == ControlService.Phase.Playing;
                    boolean paused = i == currentSlot && phase == ControlService.Phase.Paused;
                    String label = Integer.toString(i + 1) + (readySlots[i] ? "" : "…");
                    if (!label.contentEquals(slots[i].getText())) slots[i].setText(label);
                    int tint = playing ? 0xff15803d : paused ? 0xff92400e : 0xff4b5563;
                    ColorStateList colors = slots[i].getBackgroundTintList();
                    if (colors == null || colors.getDefaultColor() != tint) {
                        slots[i].setBackgroundTintList(ColorStateList.valueOf(tint));
                        slots[i].setTextColor(Color.WHITE);
                    }
                    slots[i].setSelected(playing);
                    slots[i].setContentDescription("Slot " + (i + 1) + (playing ? ", playing"
                        : paused ? ", paused" : readySlots[i] ? ", ready" : ", smoothing not ready"));
                }
                random.setEnabled(active);
                randomEnabled = randomOn;
                random.setSelected(randomOn);
                random.setContentDescription(randomOn ? "Random, on" : "Random, off");
                random.setBackgroundTintList(ColorStateList.valueOf(randomOn ? 0xff2563eb : 0xff4b5563));
                random.setTextColor(Color.WHITE);
                random.setAlpha(active ? 1f : 0.5f);
                updateDeviceOptions(ready);
                stroke.updateGraph(history);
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
            updateDeviceOptions(false);
            connect.setText("Connect");
            updateHealth(false, null, Double.NaN);
            loopSpeed.setEnabled(false);
            speedRamp.setEnabled(false);
            smoothingStrength.setEnabled(false);
            reduction.setEnabled(false);
            minimumSpeed.setEnabled(false);
            bluetoothGap.setEnabled(false);
            strokeRange.setEnabled(false);
            strokeRangeTop.setEnabled(false);
            setMotionButtonState(play, false, 0xff15803d);
            setMotionButtonState(stop, false, 0xffb91c1c);
            speedDragging = false;
            armed = false;
            connected = false;
            stroke.history.update(stroke.history.position(), false);
            stroke.updateGraph(stroke.history);
            showPhase(ControlService.Phase.Fault, "Control service stopped. Use the device button if motion continues.");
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
        int minStrokeHeight = 2 * stopSize + 3 * stopMargin;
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
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        title = new TextView(this);
        title.setText("Handy Phone Direct");
        title.setTextSize(16);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        charge = indicator(header, R.drawable.ic_battery);
        sensorDivider = addDivider(header);
        temperature = indicator(header, R.drawable.ic_temperature);
        statusDivider = addDivider(header);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        connect = new Button(this);
        connect.setText("Connect");
        connect.setAllCaps(false);
        connect.setTextSize(12);
        connect.setPadding(0, 0, 0, 0);
        connect.setMinWidth(0);
        header.addView(connect, new LinearLayout.LayoutParams(dp(88), dp(48)));
        Button settings = new Button(this);
        settings.setText("\u2630");
        settings.setTextSize(22);
        settings.setPadding(0, 0, 0, 0);
        settings.setMinWidth(0);
        settings.setContentDescription("Show settings");
        header.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(header);
        status = new TextView(this);
        status.setVisibility(View.INVISIBLE);
        status.setLines(2);
        status.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        status.setPadding(dp(10), dp(3), dp(10), dp(3));
        status.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());
        status.setVerticalScrollBarEnabled(true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        root.addView(
            controlsArea,
            new LinearLayout.LayoutParams(
                -1,
                -2
            )
        );
        LinearLayout settingsPanel = new LinearLayout(this);
        settingsPanel.setOrientation(LinearLayout.VERTICAL);
        settingsPanel.setVisibility(View.GONE);
        controls.addView(settingsPanel);
        settings.setOnClickListener(view -> {
            boolean show = settingsPanel.getVisibility() != View.VISIBLE;
            settingsPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            settings.setContentDescription(show ? "Hide settings" : "Show settings");
            if (show) top.post(() -> top.smoothScrollTo(0, 0));
        });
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
        LinearLayout advanced = new LinearLayout(this);
        advanced.setOrientation(LinearLayout.VERTICAL);
        advanced.setVisibility(View.GONE);
        smoothingLabel = new TextView(this);
        advanced.addView(smoothingLabel);
        smoothingStrength = new SeekBar(this);
        enlargeThumb(smoothingStrength);
        smoothingStrength.setMax(100);
        smoothingStrength.setProgress(100);
        smoothingStrength.setEnabled(false);
        advanced.addView(smoothingStrength);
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
        reductionLabel = new TextView(this);
        advanced.addView(reductionLabel);
        reduction = new SeekBar(this);
        enlargeThumb(reduction);
        reduction.setMax(200);
        reduction.setProgress(10);
        reduction.setEnabled(false);
        advanced.addView(reduction);
        updateReductionLabel(10);
        reduction.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(
                SeekBar seekBar,
                int progress,
                boolean fromUser
            ) {
                updateReductionLabel(progress);
                if (fromUser && control != null) control.setReduction(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        minimumSpeedLabel = new TextView(this);
        advanced.addView(minimumSpeedLabel);
        minimumSpeed = new SeekBar(this);
        enlargeThumb(minimumSpeed);
        minimumSpeed.setMax(20);
        minimumSpeed.setProgress(0);
        minimumSpeed.setEnabled(false);
        advanced.addView(minimumSpeed);
        updateMinimumSpeedLabel(0);
        minimumSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(
                SeekBar seekBar,
                int progress,
                boolean fromUser
            ) {
                updateMinimumSpeedLabel(progress);
                if (fromUser && control != null) control.setMinimumSpeed(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        bluetoothGapLabel = new TextView(this);
        advanced.addView(bluetoothGapLabel);
        bluetoothGap = new SeekBar(this);
        enlargeThumb(bluetoothGap);
        bluetoothGap.setMax(BlePointReducer.progressFor(BlePointReducer.MAX_GAP_MS));
        bluetoothGap.setProgress(BlePointReducer.progressFor(100));
        bluetoothGap.setEnabled(false);
        advanced.addView(bluetoothGap);
        updateBluetoothGapLabel(100);
        bluetoothGap.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(
                SeekBar seekBar,
                int progress,
                boolean fromUser
            ) {
                int ms = BlePointReducer.gapAt(progress);
                updateBluetoothGapLabel(ms);
                if (fromUser && control != null) control.setBluetoothGap(ms);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        strokeRangeLabel = new TextView(this);
        settingsPanel.addView(strokeRangeLabel);
        LinearLayout strokeRangeRow = new LinearLayout(this);
        strokeRangeRow.setGravity(Gravity.CENTER_VERTICAL);
        settingsPanel.addView(strokeRangeRow);
        strokeRangeTop = new CheckBox(this);
        strokeRangeTop.setText("T/B");
        strokeRangeTop.setChecked(true);
        strokeRangeTop.setEnabled(false);
        strokeRangeRow.addView(strokeRangeTop);
        strokeRange = new SeekBar(this);
        enlargeThumb(strokeRange);
        strokeRange.setMax(50);
        strokeRange.setProgress(50);
        strokeRange.setEnabled(false);
        strokeRangeRow.addView(strokeRange, new LinearLayout.LayoutParams(0, -2, 1));
        updateStrokeRangeLabel(100);
        strokeRangeTop.setOnCheckedChangeListener((button, checked) -> {
            updateStrokeRangeLabel(strokeRange.getProgress() + 50);
            if (control != null) control.setStrokeRangeTop(checked);
        });
        strokeRange.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int percent = progress + 50;
                updateStrokeRangeLabel(percent);
                if (fromUser && control != null) control.setStrokeRangePercent(percent);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        Button advancedToggle = new Button(this);
        advancedToggle.setAllCaps(false);
        advancedToggle.setText("▸ Advanced");
        advancedToggle.setContentDescription("Expand advanced settings");
        settingsPanel.addView(advancedToggle);
        settingsPanel.addView(advanced);
        advancedToggle.setOnClickListener(view -> {
            boolean expand = advanced.getVisibility() != View.VISIBLE;
            advanced.setVisibility(expand ? View.VISIBLE : View.GONE);
            advancedToggle.setText(expand ? "▾ Advanced" : "▸ Advanced");
            advancedToggle.setContentDescription(expand
                ? "Collapse advanced settings" : "Expand advanced settings");
            if (expand) top.post(() -> top.smoothScrollTo(0,
                Math.min(settingsPanel.getTop() + advancedToggle.getTop(),
                    Math.max(top.getScrollY(), settingsPanel.getBottom() - top.getHeight()))));
        });
        firmwareLabel = new TextView(this);
        advanced.addView(firmwareLabel);
        LinearLayout options = new LinearLayout(this);
        advanced.addView(options);
        scriptSpeed = new CheckBox(this);
        scriptSpeed.setText("Script speed");
        scriptSpeed.setOnClickListener(v -> {
            if (control != null) control.setHspOption(true, scriptSpeed.isChecked());
        });
        options.addView(scriptSpeed, new LinearLayout.LayoutParams(0, -2, 1));
        jitterFilter = new CheckBox(this);
        jitterFilter.setText("Jitter filter");
        jitterFilter.setOnClickListener(v -> {
            if (control != null) control.setHspOption(false, jitterFilter.isChecked());
        });
        options.addView(jitterFilter, new LinearLayout.LayoutParams(0, -2, 1));
        measuredPosition = new CheckBox(this);
        measuredPosition.setTextColor(0xffffb454);
        measuredPosition.setOnClickListener(v -> {
            if (control != null) control.setOverlay(measuredPosition.isChecked());
        });
        advanced.addView(measuredPosition);
        updateDeviceOptions(false);
        TextView help = new TextView(this);
        help.setText("Tap a slot to play; hold to clear.");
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
                        showStatus("Error: " + error.getMessage());
                    }
                });
                slots[slot].setOnLongClickListener(view -> {
                    try {
                        if (control == null) throw new IllegalStateException("Control service is unavailable");
                        control.clearLoop(slot);
                    } catch (java.io.IOException | RuntimeException error) {
                        showStatus("Error: " + error.getMessage());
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
                showStatus("Error: " + error.getMessage());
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
        play = new Button(this);
        play.setText("Play");
        play.setTextSize(14);
        play.setTextColor(Color.WHITE);
        play.setPadding(
            0,
            0,
            0,
            0
        );
        setMotionButtonState(play, false, 0xff15803d);
        FrameLayout.LayoutParams playLayout = new FrameLayout.LayoutParams(
            stopSize,
            stopSize,
            Gravity.BOTTOM | Gravity.LEFT
        );
        playLayout.leftMargin = stopMargin;
        playLayout.bottomMargin = 2 * stopMargin + stopSize;
        strokeArea.addView(
            play,
            playLayout
        );
        stop = new Button(this);
        stop.setText("STOP");
        stop.setTextColor(Color.WHITE);
        stop.setTextSize(16);
        stop.setPadding(
            0,
            0,
            0,
            0
        );
        setMotionButtonState(stop, false, 0xffb91c1c);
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
        play.setOnClickListener(view -> {
            try {
                if (control == null) throw new IllegalStateException("Connect Bluetooth first");
                control.play();
            } catch (RuntimeException error) {
                showStatus("Error: " + error.getMessage());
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
            if (!bound) showStatus("Control service is unavailable. Press Connect Bluetooth to try again.");
        }
    }

    private TextView indicator(LinearLayout header, int icon) {
        TextView view = new TextView(this);
        view.setTextSize(14);
        view.setGravity(Gravity.CENTER);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        view.setCompoundDrawablePadding(0);
        view.setVisibility(View.GONE);
        header.addView(view, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));
        return view;
    }

    private static int indicatorColor(int level) {
        return switch (level) {
            case 0 -> 0xff75e8ae;
            case 1 -> 0xffffd071;
            case 2 -> 0xffff9797;
            default -> 0xffbcc8d6;
        };
    }

    private void reading(TextView view, String name, String value, int level) {
        int color = indicatorColor(level);
        if (view.getCurrentTextColor() != color) {
            view.setTextColor(color);
            view.setCompoundDrawableTintList(ColorStateList.valueOf(color));
        }
        if (!value.contentEquals(view.getText())) {
            view.setText(value);
            view.setContentDescription(name + " " + value + (level == 2 ? ", critical" : level == 1 ? ", warning" : ""));
        }
    }

    private View addDivider(LinearLayout header) {
        View divider = new View(this);
        divider.setBackgroundColor(0xffbcc8d6);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        divider.setVisibility(View.GONE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                dp(1), charge.getCompoundDrawablesRelative()[0].getIntrinsicHeight());
        params.setMargins(dp(4), 0, dp(4), 0);
        header.addView(divider, params);
        return divider;
    }

    private void showPhase(ControlService.Phase phase, String alert) {
        statusDivider.setVisibility(connected ? View.VISIBLE : View.GONE);
        String caption = phase == ControlService.Phase.Offline ? "Handy Phone Direct" : phase.name();
        if (!caption.contentEquals(title.getText())) title.setText(caption);
        int color = switch (phase) {
            case Ready, Playing -> indicatorColor(0);
            case Paused, Stopping -> indicatorColor(1);
            case Fault -> indicatorColor(2);
            case Recording -> 0xffffb454;
            case Connecting, Preparing -> 0xff91caff;
            default -> indicatorColor(-1);
        };
        if (title.getCurrentTextColor() != color) title.setTextColor(color);
        faultVisible = phase == ControlService.Phase.Fault;
        if (!alert.isEmpty()) localAlertUntil = 0;
        if (android.os.SystemClock.elapsedRealtime() >= localAlertUntil) {
            showBanner(alert, faultVisible);
        }
    }

    private void showStatus(String message) {
        if (faultVisible) return;
        localAlertUntil = android.os.SystemClock.elapsedRealtime() + 4000;
        showBanner(message, message.startsWith("Error:") || message.startsWith("Control service")
            || message.contains("failed") || message.contains("revoked"));
        status.postDelayed(() -> {
            if (localAlertUntil != 0 && android.os.SystemClock.elapsedRealtime() >= localAlertUntil) {
                localAlertUntil = 0;
                showBanner("", false);
            }
        }, 4000);
    }

    private void showBanner(String message, boolean fault) {
        if (message.isEmpty()) {
            status.setVisibility(View.INVISIBLE);
            return;
        }
        int color = indicatorColor(fault ? 2 : 1);
        if (status.getCurrentTextColor() != color) {
            status.setTextColor(color);
            status.setBackgroundColor(fault ? 0xff521c24 : 0xff49320f);
        }
        if (!message.contentEquals(status.getText()) || status.getVisibility() != View.VISIBLE) {
            status.setText(message);
            status.scrollTo(0, 0);
        }
        status.setVisibility(View.VISIBLE);
    }

    private void updateHealth(boolean ready, Rpc.Battery battery, double c) {

        temperature.setVisibility(ready ? View.VISIBLE : View.GONE);
        charge.setVisibility(ready && battery != null ? View.VISIBLE : View.GONE);
        sensorDivider.setVisibility(charge.getVisibility());
        if (!ready) return;
        if (battery != null) {
            int n = battery.level();
            reading(charge, "Battery", (battery.charging() ? "\u26a1" : "") + n + "%",
                n < 10 ? 2 : n <= 20 ? 1 : 0);
        }
        boolean valid = Double.isFinite(c);
        reading(temperature, "Motor temperature", valid
            ? String.format(java.util.Locale.ROOT, "%.1f\u00b0C", c) : "\u2014",
            !valid ? -1 : c >= 70 ? 2 : c >= Rpc.MOTOR_STOP_C ? 1 : 0);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setMotionButtonState(Button button, boolean enabled, int color) {
        button.setEnabled(enabled);
        button.setBackgroundColor(enabled ? color : 0xff4b5563);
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

    private void updateDeviceOptions(boolean ready) {
        ControlService.DeviceOptions device = ready && control != null ? control.deviceOptions() : null;
        String label = "Connect to check firmware";
        if (device != null) {
            label = device.firmware().isEmpty() ? "Firmware unavailable" : "Firmware " + device.firmware();
            if (!Rpc.supportsHspOptions(device.firmware())) label += " · Options require FW 4.4+";
            else if (!device.editable()) label += " · Change settings while paused";
            if (!device.profile().isEmpty()) label += "\nMotion profile: " + device.profile();
            if (!device.error().isEmpty()) label += "\n" + device.error();
        }
        if (!label.contentEquals(firmwareLabel.getText())) firmwareLabel.setText(label);
        scriptSpeed.setEnabled(device != null && device.editable());
        jitterFilter.setEnabled(device != null && device.editable());
        scriptSpeed.setChecked(device != null && device.script());
        jitterFilter.setChecked(device != null && device.jitter());
        measuredPosition.setEnabled(device != null);
        measuredPosition.setChecked(device != null && device.overlay() && !device.unavailable());
        String text = device != null && device.unavailable()
            ? "Measured position unavailable · Retry" : "Measured position (orange)";
        if (!text.contentEquals(measuredPosition.getText())) measuredPosition.setText(text);
    }

    private void updateBluetoothGapLabel(int ms) {
        String label = "Bluetooth max interval: " + ms + " ms"
            + (ms == 20 ? " (off)" : ms > BlePointReducer.SHORT_GAP_MS ? " (loop ramps)" : "");
        bluetoothGapLabel.setText(label);
        bluetoothGap.setContentDescription(label + ", 20 ms disables reduction");
    }

    private void updateMinimumSpeedLabel(int value) {
        String label = "Minimum loop speed: " + (value == 0 ? "off" : value + "% travel/s");
        minimumSpeedLabel.setText(label);
        minimumSpeed.setContentDescription(label + ", target from 0 to 20 percent of full travel per second");
    }

    private void updateReductionLabel(int hundredths) {
        String value = hundredths == 0 ? "off" : String.format(Locale.ROOT, "%.2f%%", hundredths / 100.0);
        String label = "Point reduction: " + value;
        reductionLabel.setText(label);
        reduction.setContentDescription(label + ", range 0% to 2%");
    }

    private void updateSmoothingLabel(int percent) {
        String label = "Smoothing strength: " + percent + "%" + (percent == 0 ? " (off)" : "");
        smoothingLabel.setText(label);
        smoothingStrength.setContentDescription(label + ", range 0% to 100%");
    }

    private void updateStrokeRangeLabel(int percent) {
        boolean top = strokeRangeTop.isChecked();
        String label = "Maximum stroke range: " + percent + "% (" + (top ? "top " + (100 - percent) + "–100%" : "bottom 0–" + percent + "%") + ")";
        strokeRangeLabel.setText(label);
        strokeRange.setContentDescription(label + ", range 50% to 100%");
        strokeRangeTop.setContentDescription("Stroke range position, checked for top, unchecked for bottom; " + (top ? "top selected" : "bottom selected"));
        if (stroke != null) stroke.setRange(percent, top);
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
            main.post(() -> showStatus("Automatic connection failed: " + error.getMessage()));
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
            if (!bound) showStatus("Control service is unavailable. Press Connect Bluetooth to try again.");
            return;
        }
        if (requestCode == 2) autoConnectAddress = null;
        showStatus(hasPermissions() ? "" : "Bluetooth and notification permissions are needed for safe background control.");
    }

    private void selectDevice() {
        if (Build.VERSION.SDK_INT >= 31 && (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
            || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)) {
            showStatus("Bluetooth permissions were revoked. Grant them before connecting.");
            return;
        }
        if (Build.VERSION.SDK_INT < 31 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            showStatus("Location permission is needed for Bluetooth scanning on this Android version.");
            return;
        }
        android.bluetooth.BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            showStatus("Enable Bluetooth in phone Settings, then Connect again.");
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
                    showStatus("Error: " + error.getMessage());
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
                showStatus("No Handy found. Use FW4 BLE (not Legacy BLE), and close other Bluetooth controllers.");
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
                showStatus("Bluetooth permission was revoked.");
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
            showStatus("Bluetooth scan failed (" + code + ")");
            if (deviceDialog != null) deviceDialog.dismiss();
        }
    };

    private void stopScan() {
        if (scanner != null) {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                showStatus("Bluetooth scan permission was revoked.");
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
        if (control != null) control.setVisible(true);
        if (stroke != null) stroke.schedulePausedSample();
    }

    @Override
    protected void onStop() {
        foreground = false;
        if (control != null) control.setVisible(false);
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
        private StrokeHistory history = new StrokeHistory();
        private int pointer = -1;
        private double inputPosition = 0.5;
        private int rangePercent = 100;
        private boolean rangeTop = true;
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

        void setRange(int percent, boolean top) {
            rangePercent = percent;
            rangeTop = top;
            setContentDescription("Stroke control, " + (top ? "top" : "bottom") + " " + percent
                + "% active; top is maximum and bottom is minimum");
            invalidate();
        }

        void updateGraph(StrokeHistory value) {
            history = value;
            if (history.paused()) schedulePausedSample();
            else cancelPausedSample();
            invalidate();
        }

        void schedulePausedSample() {
            if (foreground && history.paused() && !pausedSampleScheduled) {
                pausedSampleScheduled = true;
                main.postDelayed(
                    pausedSample,
                    StrokeHistory.PAUSE_STEP_MS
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
            float span = getHeight() * rangePercent / 100f;
            float trackTop = rangeTop ? 0 : getHeight() - span;
            float trackBottom = rangeTop ? span : getHeight();
            paint.setColor(Color.rgb(17, 24, 39));
            if (trackTop > 0) canvas.drawRect(0, 0, getWidth(), trackTop, paint);
            if (trackBottom < getHeight()) canvas.drawRect(0, trackBottom, getWidth(), getHeight(), paint);
            paint.setColor(Color.rgb(75, 85, 99));
            paint.setStrokeWidth(dp(2));
            canvas.drawLine(getWidth() - dp(12), trackTop, getWidth() - dp(12), trackBottom, paint);
            paint.setColor(Color.rgb(
                    96,
                    165,
                    250
                ));
            paint.setStrokeWidth(3);
            List<StrokeHistory.Sample> samples = history.samples();
            long newest = samples.isEmpty() ? 0 : samples.get(samples.size() - 1).timeMs();
            float right = getWidth() - dp(22);
            float pixelsPerMs = (right - dp(3)) / StrokeHistory.WINDOW_MS;
            float spacing = 20 * pixelsPerMs;
            float radius = Math.min(dp(2), spacing * 0.38f);
            float rim = radius + 0.5f * getResources().getDisplayMetrics().density;
            for (int i = 1; i < samples.size(); i++) {
                StrokeHistory.Sample sample = samples.get(i);
                if (sample.paused()) continue;
                canvas.drawLine(
                    right - (newest - samples.get(i - 1).timeMs()) * pixelsPerMs,
                    (float) (1 - samples.get(i - 1).position()) * getHeight(),
                    right - (newest - sample.timeMs()) * pixelsPerMs,
                    (float) (1 - sample.position()) * getHeight(),
                    paint
                );
            }
            // Draw markers over the trace so the line cannot cover their outlines.
            for (int i = 0; i < samples.size(); i++) {
                StrokeHistory.Sample sample = samples.get(i);
                float x = right - (newest - sample.timeMs()) * pixelsPerMs;
                float y = (float) (1 - sample.position()) * getHeight();
                if (sample.paused()) {
                    paint.setColor(0xff94a3b8);
                    canvas.drawCircle(x, y, radius * 0.65f, paint);
                    continue;
                }
                paint.setColor(0xff0b1220);
                canvas.drawCircle(x, y, rim, paint);
                paint.setColor(0xff60a5fa);
                canvas.drawCircle(x, y, radius, paint);
            }
            if (measuredPosition.isChecked()) {
                paint.setColor(0xffffb454);
                paint.setStrokeWidth(dp(1));
                StrokeHistory.Measurement previous = null;
                float px = 0, py = 0;
                for (StrokeHistory.Measurement point : history.measurements()) {
                    if (point.timeMs() > newest) break;
                    float x = right - (newest - point.timeMs()) * pixelsPerMs;
                    float y = (float) (1 - point.position()) * getHeight();
                    if (previous != null && point.timeMs() - previous.timeMs() <= 250) {
                        canvas.drawLine(px, py, x, y, paint);
                    }
                    canvas.drawCircle(x, y, radius, paint);
                    previous = point;
                    px = x;
                    py = y;
                }
            }
            paint.setColor(armed ? Color.WHITE : Color.GRAY);
            canvas.drawCircle(
                getWidth() - dp(12),
                (float) (1 - history.position()) * getHeight(),
                dp(5),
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
            inputPosition = StrokeRange.trackInput((double) y / getHeight(), rangePercent, rangeTop);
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
