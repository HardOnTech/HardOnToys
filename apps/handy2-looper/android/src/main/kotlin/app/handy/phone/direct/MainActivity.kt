package app.handy.phone.direct

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import app.handy.phone.direct.ControlService.Phase.*
import java.util.ArrayList
import java.util.Locale

class MainActivity : Activity() {
    private var closeHelp: (() -> Unit)? = null

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        closeHelp?.invoke() ?: super.onBackPressed()
    }

    private val main: Handler = Handler(Looper.getMainLooper())
    private var control: ControlService? = null
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var charge: TextView
    private lateinit var temperature: TextView
    private lateinit var sensorDivider: View
    private lateinit var statusDivider: View
    private var localAlertUntil: Long = 0L
    private var faultVisible: Boolean = false
    private lateinit var firmwareLabel: TextView
    private lateinit var scriptSpeed: CheckBox
    private lateinit var jitterFilter: CheckBox
    private lateinit var measuredPosition: CheckBox
    private lateinit var connect: Button
    private lateinit var play: Button
    private lateinit var stop: Button
    private lateinit var simulate: Button
    private lateinit var slotHint: TextView
    private val slots = ArrayList<Button>(LoopLibrary.CAPACITY)
    private lateinit var random: Button
    private lateinit var loopSpeed: SeekBar
    private var displayedMode = Slowdown.Mode.Idle
    private lateinit var edgeButton: Button
    private lateinit var finishButton: Button
    private lateinit var loopSpeedLabel: TextView
    private lateinit var speedRamp: CheckBox
    private lateinit var bluetoothGap: SeekBar
    private lateinit var bluetoothGapLabel: TextView
    private lateinit var minimumSpeedLabel: TextView
    private lateinit var minimumSpeed: SeekBar
    private lateinit var reduction: SeekBar
    private lateinit var reductionLabel: TextView
    private lateinit var smoothingStrength: SeekBar
    private lateinit var smoothingLabel: TextView
    private lateinit var strokeRange: SeekBar
    private lateinit var strokeRangeTop: CheckBox
    private lateinit var strokeRangeLabel: TextView
    private lateinit var stroke: StrokeView
    private var scanner: BluetoothLeScanner? = null
    private var deviceDialog: AlertDialog? = null
    private val devices: MutableList<BluetoothDevice> = ArrayList()
    private val names: MutableList<String> = ArrayList()
    private var deviceAdapter: android.widget.ArrayAdapter<String>? = null
    private var bound: Boolean = false
    private var connected: Boolean = false
    private var armed: Boolean = false
    private var randomEnabled: Boolean = false
    private var selecting: Boolean = false
    private var speedDragging: Boolean = false
    private var updatingSpeedRamp: Boolean = false
    private var activityVisible: Boolean = false
    private var autoConnectAddress: String? = null
    private val serviceConnection: ServiceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val service = (binder as ControlService.LocalBinder).service()
                control = service
                service.setVisible(activityVisible)
                loopSpeed.setEnabled(true)
                loopSpeed.setProgress(service.loopSpeedPercent() - 25)
                updatingSpeedRamp = true
                speedRamp.setChecked(service.speedRampEnabled())
                updatingSpeedRamp = false
                speedRamp.setEnabled(true)
                smoothingStrength.setProgress(service.smoothingStrength())
                smoothingStrength.setEnabled(true)
                reduction.setProgress(service.reduction())
                reduction.setEnabled(true)
                minimumSpeed.setProgress(service.minimumSpeed())
                minimumSpeed.setEnabled(true)
                bluetoothGap.setProgress(BlePointReducer.progressFor(service.bluetoothGap()))
                bluetoothGap.setEnabled(true)
                strokeRangeTop.setChecked(service.strokeRangeTop())
                strokeRangeTop.setEnabled(true)
                strokeRange.setProgress(service.strokeRangePercent() - 50)
                strokeRange.setEnabled(true)
                service.listen({
                    phase,
                    alert,
                    ready,
                    active,
                    playbackActive,
                    speedPercent,
                    rampOn,
                    history,
                    battery,
                    motorC,
                    occupied,
                    readySlots,
                    randomOn,
                    currentSlot ->
                    main.post({
                        connected = ready
                        showPhase(phase, alert)
                        armed = active
                        if (!active) {
                            stroke.pointer = -1
                            main.removeCallbacks(stroke.keepalive)
                        }
                        val caption: String = (if (ready) "Disconnect" else "Connect")
                        updateHealth(ready, battery, motorC)
                        if (!caption.contentEquals(connect.getText())) {
                            connect.setText(caption)
                        }
                        setMotionButtonState(play, control?.canPlay() == true, 0xff15803d.toInt())
                        setMotionButtonState(
                            stop,
                            ready && phase != ControlService.Phase.Stopping && (!active || playbackActive),
                            0xffb91c1c.toInt(),
                        )
                        val currentSpeed: Int = control?.loopSpeedPercent() ?: speedPercent
                        if (!speedDragging && loopSpeed.getProgress() != currentSpeed - 25) {
                            loopSpeed.setProgress(currentSpeed - 25)
                        }
                        updatingSpeedRamp = true
                        speedRamp.setChecked(control?.speedRampEnabled() ?: rampOn)
                        updatingSpeedRamp = false
                        val recording = phase == ControlService.Phase.Recording
                        val mode = control?.slowdownMode() ?: Slowdown.Mode.Idle
                        val finishing = mode == Slowdown.Mode.Finishing
                        val maySelect = active && !finishing && (phase == ControlService.Phase.Ready ||
                            phase == ControlService.Phase.Paused || phase == ControlService.Phase.Playing)
                        simulate.isEnabled = !ready && control?.availableForSimulation() == true
                        simulate.alpha = if (simulate.isEnabled) 1f else 0.45f
                        connect.isEnabled = phase != ControlService.Phase.Connecting &&
                            phase != ControlService.Phase.Stopping
                        val free = occupied.indexOfFirst { !it }
                        val temporary = control?.hasTemporary() == true
                        val remaining = control?.remainingSeconds() ?: 60
                        val destination = if (free < 0) "Temporary" else "Slot ${free + 1}"
                        val hint = when {
                            recording && remaining <= 10 -> "$destination · Stops in ${remaining}s"
                            recording -> "Recording · $destination"
                            temporary && free < 0 -> "Temporary · Hold a slot to clear it"
                            temporary -> "Tap + to save the temporary loop"
                            control?.limitReached() == true && phase == ControlService.Phase.Paused ->
                                "60 s limit · Paused"
                            else -> "Draw to save · Blue = Play · Hold to clear"
                        }
                        if (slotHint.text != hint) slotHint.text = hint
                        slotHint.setTextColor(if (recording || temporary) 0xffffb454.toInt() else LooperColors.blue)
                        for (i in 0 until slots.size) {
                            val target = recording && i == free
                            val saveHere = !recording && temporary && free == i
                            slots[i].isEnabled = maySelect && (readySlots[i] || saveHere)
                            val tile = slots[i] as SlotButton
                            tile.saved = occupied[i]
                            tile.recording = target
                            val selected = i == currentSlot && phase == ControlService.Phase.Ready
                            val playing: Boolean =
                                i == currentSlot && phase === ControlService.Phase.Playing
                            tile.playing = playing
                            val paused: Boolean =
                                i == currentSlot && phase === ControlService.Phase.Paused
                            val label = when {
                                saveHere -> "+"
                                occupied[i] && !readySlots[i] -> "${i + 1}…"
                                else -> (i + 1).toString()
                            }
                            if (!label.contentEquals(slots[i].getText())) {
                                slots[i].setText(label)
                            }
                            val tint: Int =
                                (if (target || saveHere) 0xffffb454.toInt()
                                else if (playing) LooperColors.mint
                                else if (selected) 0xff1d4ed8.toInt()
                                else if (paused) 0xffffcb75.toInt() else LooperColors.button)
                            val colors: ColorStateList? = slots[i].getBackgroundTintList()
                            if (colors == null || colors.getDefaultColor() != tint) {
                                slots[i].setBackgroundTintList(ColorStateList.valueOf(tint))
                            }
                            tile.setTextColor(when {
                                playing || paused || target || saveHere -> LooperColors.background
                                !occupied[i] -> 0xff8da1bb.toInt()
                                else -> Color.WHITE
                            })
                            slots[i].setSelected(playing || selected)
                            slots[i].setContentDescription(
                                "Slot " +
                                    (i + 1) +
                                    ((if (target) ", recording"
                                    else if (saveHere) ", save temporary recording"
                                    else if (!occupied[i]) ", empty"
                                    else if (playing) ", playing"
                                    else
                                        (if (paused) ", paused"
                                        else
                                            (if (selected && readySlots[i]) ", selected for Play"
                                            else if (readySlots[i]) ", ready"
                                            else ", smoothing not ready"))))
                            )
                        }
                        displayedMode = mode
                        val available = phase == ControlService.Phase.Playing && !finishing
                        for (action in listOf(edgeButton, finishButton)) {
                            action.isEnabled = available
                            action.alpha = if (available) 1f else 0.45f
                        }
                        edgeButton.text = when (mode) {
                            Slowdown.Mode.Waiting -> "Cancel"
                            Slowdown.Mode.Slowing, Slowdown.Mode.Slow -> "Restore"
                            else -> "Edging"
                        }
                        finishButton.text = if (finishing) "Easing" else "Finish"
                        loopSpeed.isEnabled = !finishing && control != null
                        speedRamp.isEnabled = loopSpeed.isEnabled
                        strokeRange.isEnabled = loopSpeed.isEnabled
                        strokeRangeTop.isEnabled = loopSpeed.isEnabled && !recording && phase != ControlService.Phase.Stopping
                        updateLoopSpeedLabel(currentSpeed)
                        random.isEnabled = maySelect && (randomOn || readySlots.any { it })
                        randomEnabled = randomOn
                        random.setSelected(randomOn)
                        random.setContentDescription(
                            (if (randomOn) "Shuffle, on" else "Shuffle, off")
                        )
                        random.setBackgroundTintList(
                            ColorStateList.valueOf(
                                (if (randomOn) LooperColors.selected else LooperColors.button)
                            )
                        )
                        random.setTextColor(Color.WHITE)
                        random.alpha = if (random.isEnabled) 1f else 0.45f
                        updateDeviceOptions(ready)
                        stroke.updateGraph(history)
                        if (active) {
                            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    })
                })
                reconnectSavedDevice()
                if (selecting) {
                    selecting = false
                    selectDevice()
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                control = null
                updateDeviceOptions(false)
                connect.setText("Connect")
                updateHealth(false, null, Double.NaN)
                loopSpeed.setEnabled(false)
                speedRamp.setEnabled(false)
                smoothingStrength.setEnabled(false)
                reduction.setEnabled(false)
                minimumSpeed.setEnabled(false)
                bluetoothGap.setEnabled(false)
                strokeRange.setEnabled(false)
                strokeRangeTop.setEnabled(false)
                setMotionButtonState(play, false, 0xff15803d.toInt())
                setMotionButtonState(stop, false, 0xffb91c1c.toInt())
                edgeButton.isEnabled = false
                finishButton.isEnabled = false
                for (button in listOf(random, edgeButton, finishButton)) {
                    button.isEnabled = false
                    button.alpha = 0.45f
                }
                slots.forEach { it.isEnabled = false }
                connect.isEnabled = true
                speedDragging = false
                armed = false
                connected = false
                stroke.history.update(stroke.history.position(), false)
                stroke.updateGraph(stroke.history)
                showPhase(
                    ControlService.Phase.Fault,
                    "Control service stopped. Use the device button if motion continues.",
                )
            }
        }

    private var leftHand = false

    private fun cancelGraphGesture() {
        if (stroke.pointer == -1) return
        stroke.pointer = -1
        main.removeCallbacks(stroke.keepalive)
        control?.stopMotion()
    }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        cancelGraphGesture()
        super.onConfigurationChanged(config)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        val root = LinearLayout(this)
        root.setOrientation(LinearLayout.VERTICAL)
        root.setPadding(16, 16, 16, 32)
        root.setBackgroundColor(LooperColors.background)
        val preferences = getSharedPreferences("layout", MODE_PRIVATE)
        leftHand = preferences.getBoolean("leftHand", false)
        val panes = LinearLayout(this)
        val motionPane = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val transportSize = dp(85)
        val dock = SlotDock(this)
        val settingsPanel = ExpandablePanel(this)
        val controls = LinearLayout(this)
        controls.orientation = LinearLayout.VERTICAL
        val scrollWidth = dp(48)
        val top =
            ScrollView(this).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                addView(controls)
            }
        // Reserve up to 40% below the header for thumb travel, regardless
        // of settings height. Only Settings scrolls.
        val controlsArea =
            object : LinearLayout(this) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val available = MeasureSpec.getSize(heightMeasureSpec)
                    val remaining = available - transportSize - dock.dockHeight()
                    val strokeHeight = minOf(available * 2 / 5, (remaining - dp(156)).coerceAtLeast(dp(84)))
                    val viewport =
                        if (panes.orientation == LinearLayout.HORIZONTAL) available
                        else (remaining - strokeHeight).coerceAtLeast(0)
                    super.onMeasure(
                        widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(viewport, MeasureSpec.EXACTLY),
                    )
                }
            }
        controlsArea.orientation = LinearLayout.VERTICAL
        val viewport = FrameLayout(this)
        controlsArea.addView(viewport, LinearLayout.LayoutParams(-1, 0, 1f))
        viewport.addView(top, FrameLayout.LayoutParams(-1, -1))
        val scrollThumb = ScrollThumb(top, controls)
        viewport.addView(scrollThumb, FrameLayout.LayoutParams(scrollWidth, -1))
        top.setOnScrollChangeListener({ view, x, y, oldX, oldY -> scrollThumb.invalidate() })
        controls.addOnLayoutChangeListener({
            view,
            left,
            topEdge,
            right,
            bottom,
            oldLeft,
            oldTop,
            oldRight,
            oldBottom ->
            scrollThumb.invalidate()
        })
        val header = LinearLayout(this)
        header.setGravity(Gravity.CENTER_VERTICAL)
        title = TextView(this)
        title.setText("Handy2 Looper")
        title.setTextSize(16f)
        title.setAutoSizeTextTypeUniformWithConfiguration(
            11,
            16,
            1,
            android.util.TypedValue.COMPLEX_UNIT_SP,
        )
        title.setSingleLine(true)
        title.setEllipsize(android.text.TextUtils.TruncateAt.END)
        charge = indicator(header, R.drawable.ic_battery)
        sensorDivider = addDivider(header)
        temperature = indicator(header, R.drawable.ic_temperature)
        statusDivider = addDivider(header)
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        connect =
            Button(this).apply { backgroundTintList = ColorStateList.valueOf(LooperColors.button) }
        connect.setText("Connect")
        connect.setAllCaps(false)
        connect.setTextSize(12f)
        connect.setPadding(0, 0, 0, 0)
        connect.setMinWidth(0)
        header.addView(connect, LinearLayout.LayoutParams(dp(78), dp(48)))
        val settings = Button(this)
        settings.setText("\u2630")
        settings.setTextSize(22f)
        settings.setPadding(0, 0, 0, 0)
        settings.setMinWidth(0)
        settings.setContentDescription("Show settings")
        header.addView(settings, LinearLayout.LayoutParams(dp(48), dp(48)))
        val helpButton =
            Button(this).apply {
                text = "?"
                backgroundTintList = ColorStateList.valueOf(LooperColors.button)
                textSize = 21f
                minWidth = 0
                setPadding(0, 0, 0, 0)
                contentDescription = "Open user manual"
            }
        header.addView(helpButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(header)
        status = TextView(this)
        status.setVisibility(View.INVISIBLE)
        status.setLines(2)
        status.setGravity((Gravity.START or Gravity.CENTER_VERTICAL))
        status.setPadding(dp(10), dp(3), dp(10), dp(3))
        status.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance())
        status.setVerticalScrollBarEnabled(true)
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(panes, LinearLayout.LayoutParams(-1, 0, 1f))
        panes.addView(controlsArea, LinearLayout.LayoutParams(-1, -2))
        panes.addView(motionPane, LinearLayout.LayoutParams(-1, 0, 1f))
        controls.addView(settingsPanel)
        settingsPanel.bind(settings) { show ->
            settings.contentDescription = if (show) "Hide settings" else "Show settings"
            top.smoothScrollTo(0, 0)
        }
        loopSpeedLabel = TextView(this)
        val speedGroup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        controlsArea.addView(speedGroup)
        speedGroup.addView(loopSpeedLabel)
        val speedRow = LinearLayout(this)
        speedRow.setGravity(Gravity.CENTER_VERTICAL)
        speedGroup.addView(speedRow, LinearLayout.LayoutParams(-1, -2))
        speedRamp = CheckBox(this)
        speedRamp.setText("Auto")
        speedRamp.setContentDescription("Automatically increase loop speed to 2 times")
        speedRamp.setEnabled(false)
        speedRow.addView(speedRamp)
        speedRamp.setOnCheckedChangeListener({ button, checked ->
            if (!updatingSpeedRamp && control != null) {
                control?.setSpeedRampEnabled(checked)
            }
        })
        loopSpeed = SeekBar(this)
        enlargeThumb(loopSpeed)
        loopSpeed.id = View.generateViewId()
        loopSpeedLabel.labelFor = loopSpeed.id
        loopSpeed.setMax(175)
        loopSpeed.setProgress(75)
        loopSpeed.setEnabled(false)
        speedRow.addView(loopSpeed, LinearLayout.LayoutParams(0, -2, 1f))
        updateLoopSpeedLabel(100)
        loopSpeed.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val percent: Int = progress + 25
                    updateLoopSpeedLabel(percent)
                    if (fromUser && control != null) {
                        control?.setLoopSpeedPercent(percent)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    speedDragging = true
                    control?.beginSpeedAdjustment()
                }

                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    control?.endSpeedAdjustment()
                    speedDragging = false
                }
            }
        )
        val advanced = ExpandablePanel(this)
        smoothingLabel = TextView(this)
        advanced.addView(smoothingLabel)
        smoothingStrength = SeekBar(this)
        enlargeThumb(smoothingStrength)
        smoothingStrength.id = View.generateViewId()
        smoothingLabel.labelFor = smoothingStrength.id
        smoothingStrength.setMax(100)
        smoothingStrength.setProgress(100)
        smoothingStrength.setEnabled(false)
        advanced.addView(smoothingStrength)
        updateSmoothingLabel(100)
        smoothingStrength.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    updateSmoothingLabel(progress)
                    if (fromUser && control != null) {
                        control?.setSmoothingStrength(progress)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {}

                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )
        reductionLabel = TextView(this)
        advanced.addView(reductionLabel)
        reduction = SeekBar(this)
        enlargeThumb(reduction)
        reduction.id = View.generateViewId()
        reductionLabel.labelFor = reduction.id
        reduction.setMax(200)
        reduction.setProgress(PlaybackSettings.DEFAULT_REDUCTION)
        reduction.setEnabled(false)
        advanced.addView(reduction)
        updateReductionLabel(PlaybackSettings.DEFAULT_REDUCTION)
        reduction.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    updateReductionLabel(progress)
                    if (fromUser && control != null) {
                        control?.setReduction(progress)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {}

                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )
        minimumSpeedLabel = TextView(this)
        advanced.addView(minimumSpeedLabel)
        minimumSpeed = SeekBar(this)
        enlargeThumb(minimumSpeed)
        minimumSpeed.id = View.generateViewId()
        minimumSpeedLabel.labelFor = minimumSpeed.id
        minimumSpeed.setMax(20)
        minimumSpeed.setProgress(0)
        minimumSpeed.setEnabled(false)
        advanced.addView(minimumSpeed)
        updateMinimumSpeedLabel(0)
        minimumSpeed.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    updateMinimumSpeedLabel(progress)
                    if (fromUser && control != null) {
                        control?.setMinimumSpeed(progress)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {}

                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )
        bluetoothGapLabel = TextView(this)
        advanced.addView(bluetoothGapLabel)
        bluetoothGap = SeekBar(this)
        enlargeThumb(bluetoothGap)
        bluetoothGap.id = View.generateViewId()
        bluetoothGapLabel.labelFor = bluetoothGap.id
        bluetoothGap.setMax(BlePointReducer.progressFor(BlePointReducer.MAX_GAP_MS))
        bluetoothGap.setProgress(BlePointReducer.progressFor(PlaybackSettings.DEFAULT_INTERVAL))
        bluetoothGap.setEnabled(false)
        advanced.addView(bluetoothGap)
        updateBluetoothGapLabel(PlaybackSettings.DEFAULT_INTERVAL)
        bluetoothGap.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val ms: Int = BlePointReducer.gapAt(progress)
                    updateBluetoothGapLabel(ms)
                    if (fromUser && control != null) {
                        control?.setBluetoothGap(ms)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {}

                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )
        strokeRangeLabel = TextView(this)
        settingsPanel.addView(strokeRangeLabel)
        val strokeRangeRow = LinearLayout(this)
        strokeRangeRow.setGravity(Gravity.CENTER_VERTICAL)
        settingsPanel.addView(strokeRangeRow)
        strokeRangeTop = CheckBox(this)
        strokeRangeTop.setText("T/B")
        strokeRangeTop.setChecked(true)
        strokeRangeTop.setEnabled(false)
        strokeRangeRow.addView(strokeRangeTop)
        strokeRange = SeekBar(this)
        enlargeThumb(strokeRange)
        strokeRange.id = View.generateViewId()
        strokeRangeLabel.labelFor = strokeRange.id
        strokeRange.setMax(50)
        strokeRange.setProgress(50)
        strokeRange.setEnabled(false)
        strokeRangeRow.addView(strokeRange, LinearLayout.LayoutParams(0, -2, 1f))
        updateStrokeRangeLabel(100)
        strokeRangeTop.setOnCheckedChangeListener({ button, checked ->
            control?.let { service ->
                service.setStrokeRangeTop(checked)
                if (checked != service.strokeRangeTop()) button.isChecked = service.strokeRangeTop()
            }
            updateStrokeRangeLabel(strokeRange.getProgress() + 50)
        })
        strokeRange.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val percent: Int = progress + 50
                    updateStrokeRangeLabel(percent)
                    if (fromUser && control != null) {
                        control?.setStrokeRangePercent(percent)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {}

                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )
        val advancedToggle = Button(this)
        advancedToggle.setAllCaps(false)
        advancedToggle.setText("▸ Advanced")
        advancedToggle.setContentDescription("Expand advanced settings")
        settingsPanel.addView(advancedToggle)
        settingsPanel.addView(advanced)
        advanced.bind(advancedToggle) { expand ->
            advancedToggle.text = if (expand) "▾ Advanced" else "▸ Advanced"
            advancedToggle.contentDescription =
                if (expand) "Collapse advanced settings" else "Expand advanced settings"
            if (expand) top.smoothScrollTo(0, advancedToggle.top)
        }
        firmwareLabel = TextView(this)
        advanced.addView(firmwareLabel)
        val appVersion = TextView(this)
        appVersion.text = "App version: ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
        advanced.addView(appVersion)
        val options = LinearLayout(this)
        advanced.addView(options)
        scriptSpeed = CheckBox(this)
        scriptSpeed.setText("Script speed")
        scriptSpeed.setOnClickListener({ v ->
            control?.setHspOption(true, scriptSpeed.isChecked())
        })
        options.addView(scriptSpeed, LinearLayout.LayoutParams(0, -2, 1f))
        jitterFilter = CheckBox(this)
        jitterFilter.setText("Jitter filter")
        jitterFilter.setOnClickListener({ v ->
            control?.setHspOption(false, jitterFilter.isChecked())
        })
        options.addView(jitterFilter, LinearLayout.LayoutParams(0, -2, 1f))
        measuredPosition = CheckBox(this)
        measuredPosition.setTextColor(0xffffb454.toInt())
        measuredPosition.setOnClickListener({ v ->
            control?.setOverlay(measuredPosition.isChecked())
        })
        advanced.addView(measuredPosition)
        updateDeviceOptions(false)
        val help = TextView(this)
        slotHint = help
        help.setText("Draw to save · Blue = Play · Hold to clear")
        help.setPadding(0, 8, 0, 12)
        speedGroup.addView(help)
        for (row in 0 until 2) {
            for (column in 0 until 5) {
                val slot: Int = row * 5 + column
                val tile = SlotButton(this)
                tile.text = (slot + 1).toString()
                tile.isEnabled = false
                tile.setTextColor(0xff8da1bb.toInt())
                tile.setPadding(0, 0, 0, dp(17))
                tile.backgroundTintList = ColorStateList.valueOf(LooperColors.button)
                slots.add(tile)
                dock.addTile(tile, slot)
                slots[slot].onPlaybackClick({ view ->
                    try {
                        val service = control ?: error("Connect Bluetooth first")
                        if ((view as SlotButton).saved) service.selectLoop(slot)
                        else service.saveTemporary()
                    } catch (error: java.io.IOException) {
                        showStatus("Error: " + error.message)
                    } catch (error: RuntimeException) {
                        showStatus("Error: " + error.message)
                    }
                })
                slots[slot].setOnLongClickListener(
                    clear@{ view ->
                        try {
                            val service = control ?: error("Control service is unavailable")
                            if ((view as SlotButton).saved) service.clearLoop(slot)
                        } catch (error: java.io.IOException) {
                            showStatus("Error: " + error.message)
                        } catch (error: RuntimeException) {
                            showStatus("Error: " + error.message)
                        }
                        return@clear true
                    }
                )
            }
        }
        val playbackRow = LinearLayout(this)
        motionPane.addView(dock, LinearLayout.LayoutParams(-1, -2))
        motionPane.addView(playbackRow, LinearLayout.LayoutParams(-1, transportSize))
        random = button("Shuffle", playbackRow)
        edgeButton = button("Edging", playbackRow)
        finishButton = button("Finish", playbackRow)
        for (action in listOf(random, edgeButton, finishButton)) {
            action.isAllCaps = false
            action.setPadding(0, 0, 0, 0)
            action.setSingleLine(true)
            action.setAutoSizeTextTypeUniformWithConfiguration(
                9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP
            )
            action.isEnabled = false
            action.alpha = 0.45f
            action.setTextColor(Color.WHITE)
            action.backgroundTintList = ColorStateList.valueOf(LooperColors.button)
        }
        finishButton.contentDescription = "Finish me, ease off and stop"
        val windows = listOf(5 to 15, 15 to 45, 30 to 90)
        val goals = listOf(25, 50, 75)
        fun choice(key: String, labels: List<String>, default: Int): android.widget.Spinner {
            val spinner = android.widget.Spinner(this)
            spinner.adapter = android.widget.ArrayAdapter(
                this, android.R.layout.simple_spinner_dropdown_item, labels
            )
            spinner.setSelection(preferences.getInt(key, default).coerceIn(labels.indices))
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?, view: View?, index: Int, id: Long
                ) {
                    preferences.edit().putInt(key, index).apply()
                }
            }
            advanced.addView(spinner, LinearLayout.LayoutParams(-1, dp(48)))
            return spinner
        }
        val timer = choice("timer", windows.map { "Edging delay: ${it.first}–${it.second} s" }, 1)
        val goal = choice("goal", goals.map { "Edging target: $it%" }, 0)
        fun activate(finish: Boolean) {
            val (low, high) = windows[timer.selectedItemPosition]
            control?.slowPlayback(finish, displayedMode, low, high, goals[goal.selectedItemPosition])
        }
        edgeButton.setOnClickListener { activate(false) }
        finishButton.setOnClickListener { activate(true) }
        random.setEnabled(false)
        random.setBackgroundTintList(ColorStateList.valueOf(LooperColors.button))
        random.setTextColor(Color.WHITE)
        random.setAlpha(0.5f)
        random.setContentDescription("Shuffle, off")
        random.onPlaybackClick({ view ->
            try {
                val service = control ?: error("Connect Bluetooth first")
                service.setRandomPlayback(!randomEnabled)
            } catch (error: RuntimeException) {
                showStatus("Error: " + error.message)
            }
        })
        val strokeArea = FrameLayout(this)
        stroke = StrokeView()
        strokeArea.addView(stroke, FrameLayout.LayoutParams(-1, -1))
        play = Button(this)
        play.setText("Play")
        play.setTextSize(14f)
        play.setTextColor(Color.WHITE)
        play.setPadding(0, 0, 0, 0)
        setMotionButtonState(play, false, 0xff15803d.toInt())
        playbackRow.addView(play, LinearLayout.LayoutParams(dp(64), transportSize))
        stop = Button(this)
        stop.setText("Stop")
        stop.setTextColor(Color.WHITE)
        stop.setTextSize(16f)
        stop.setPadding(0, 0, 0, 0)
        setMotionButtonState(stop, false, 0xffb91c1c.toInt())
        playbackRow.addView(stop, LinearLayout.LayoutParams(dp(64), transportSize))
        // Show help above the same Stop button without exposing the motion controls.
        val manual by lazy {
            UserManual(this).also {
                root.addView(
                    it,
                    root.indexOfChild(panes),
                    LinearLayout.LayoutParams(-1, 0, 1f),
                )
            }
        }
        helpButton.setOnClickListener {
            if (closeHelp != null) {
                closeHelp?.invoke()
                return@setOnClickListener
            }
            if (stroke.pointer != -1) return@setOnClickListener
            viewport.visibility = View.GONE
            speedGroup.visibility = View.GONE
            if (panes.orientation == LinearLayout.VERTICAL) controlsArea.visibility = View.GONE
            panes.layoutParams = LinearLayout.LayoutParams(-1, transportSize)
            dock.visibility = View.GONE
            strokeArea.visibility = View.GONE
            edgeButton.visibility = View.INVISIBLE
            finishButton.visibility = View.INVISIBLE
            random.visibility = View.INVISIBLE
            play.visibility = View.INVISIBLE
            settings.visibility = View.GONE
            manual.verticalScrollbarPosition = scrollbarSide(leftHand)
            manual.visibility = View.VISIBLE
            helpButton.text = "×"
            helpButton.contentDescription = "Close user manual"
            closeHelp = {
                manual.visibility = View.GONE
                viewport.visibility = View.VISIBLE
                speedGroup.visibility = View.VISIBLE
                controlsArea.visibility = View.VISIBLE
                panes.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
                dock.visibility = View.VISIBLE
                strokeArea.visibility = View.VISIBLE
                edgeButton.visibility = View.VISIBLE
                finishButton.visibility = View.VISIBLE
                random.visibility = View.VISIBLE
                play.visibility = View.VISIBLE
                settings.visibility = View.VISIBLE
                helpButton.text = "?"
                helpButton.contentDescription = "Open user manual"
                closeHelp = null
            }
            if (Build.VERSION.SDK_INT >= 33) {
                val callback = android.window.OnBackInvokedCallback { closeHelp?.invoke() }
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    callback,
                )
                val close = closeHelp
                closeHelp = {
                    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
                    close?.invoke()
                }
            }
        }
        motionPane.addView(strokeArea, LinearLayout.LayoutParams(-1, 0, 1f))
        fun arrange(wide: Boolean) {
            cancelGraphGesture()
            val side = if (leftHand) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            top.setPadding(if (leftHand) scrollWidth else 0, 0, if (leftHand) 0 else scrollWidth, 0)
            scrollThumb.layoutParams = FrameLayout.LayoutParams(
                scrollWidth, -1, if (leftHand) Gravity.LEFT else Gravity.RIGHT
            )
            status.verticalScrollbarPosition = scrollbarSide(leftHand)
            playbackRow.layoutDirection = side
            panes.layoutDirection = side
            controlsArea.layoutDirection = View.LAYOUT_DIRECTION_LTR
            val buttonsParent = if (wide) controlsArea else motionPane
            if (dock.parent !== buttonsParent) {
                (dock.parent as LinearLayout).removeView(dock)
                (playbackRow.parent as LinearLayout).removeView(playbackRow)
                (speedGroup.parent as LinearLayout).removeView(speedGroup)
                if (wide) {
                    motionPane.addView(speedGroup, 0)
                    controlsArea.addView(dock)
                    controlsArea.addView(playbackRow)
                } else {
                    controlsArea.addView(speedGroup)
                    motionPane.addView(dock, 0)
                    motionPane.addView(playbackRow, 1)
                }
            }
            if (closeHelp != null) controlsArea.visibility = if (wide) View.VISIBLE else View.GONE
            val compact = wide && resources.configuration.screenHeightDp < 400
            playbackRow.layoutParams = LinearLayout.LayoutParams(-1, if (compact) dp(55) else transportSize)
            for (button in listOf(play, stop)) {
                button.layoutParams = if (wide) LinearLayout.LayoutParams(0, -1, 1f)
                    else LinearLayout.LayoutParams(dp(64), -1)
            }
            panes.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            controlsArea.layoutParams =
                if (wide) LinearLayout.LayoutParams(0, -1, 1f)
                else LinearLayout.LayoutParams(-1, -2)
            motionPane.layoutParams =
                if (wide) LinearLayout.LayoutParams(0, -1, 1f)
                else LinearLayout.LayoutParams(-1, 0, 1f)
            stroke.invalidate()
        }
        val hand = android.widget.CheckBox(this)
        hand.text = "Left-handed"
        hand.setTextColor(Color.WHITE)
        hand.isChecked = leftHand
        settingsPanel.addView(hand, 0)
        simulate = Button(this).apply {
            text = "Try simulator"
            backgroundTintList = ColorStateList.valueOf(LooperColors.button)
            setOnClickListener {
                if (connected || selecting || scanner != null || autoConnectAddress != null ||
                    (bound && control == null) || control?.availableForSimulation() == false
                ) {
                    showStatus("Disconnect and confirm Stop before trying the simulator.")
                } else {
                    startActivity(Intent(this@MainActivity, SimulatorActivity::class.java)
                        .putExtra("leftHand", leftHand))
                }
            }
        }
        settingsPanel.addView(simulate, 0)
        hand.setOnCheckedChangeListener { _, checked ->
            leftHand = checked
            preferences.edit().putBoolean("leftHand", checked).apply()
            arrange(panes.orientation == LinearLayout.HORIZONTAL)
        }
        arrange(
            resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        )
        root.addOnLayoutChangeListener { _, _, _, w, h, _, _, oldW, oldH ->
            if (w != oldW || h != oldH) {
                cancelGraphGesture()
                if ((w > h) != (panes.orientation == LinearLayout.HORIZONTAL)) arrange(w > h)
            }
        }
        polish(root)
        root.setFitsSystemWindows(true)
        setContentView(root)
        connect.setOnClickListener(
            connect@{ view ->
                if (connected) {
                    control?.disconnect()
                    return@connect
                }
                if (!hasPermissions()) {
                    requestPermissions(permissions(), 1)
                    return@connect
                }
                selecting = true
                var service = Intent(this, ControlService::class.java)
                startForegroundService(service)
                if (!bound) {
                    bound = bindService(service, serviceConnection, BIND_AUTO_CREATE)
                } else {
                    selecting = false
                    selectDevice()
                }
            }
        )
        play.onPlaybackClick({ view ->
            try {
                val service = control ?: error("Connect Bluetooth first")
                service.play()
            } catch (error: RuntimeException) {
                showStatus("Error: " + error.message)
            }
        })
        stop.setOnClickListener({ view ->
            stroke.pointer = -1
            main.removeCallbacks(stroke.keepalive)
            control?.stopMotion()
        })
        if (state == null) {
            autoConnectAddress =
                getSharedPreferences(ControlService.DEVICE_PREFERENCES, MODE_PRIVATE)
                    .getString(ControlService.LAST_DEVICE, null)
        }
        if (autoConnectAddress != null && !hasPermissions()) {
            requestPermissions(permissions(), 2)
        } else if (hasPermissions()) {
            bound =
                bindService(
                    Intent(this, ControlService::class.java),
                    serviceConnection,
                    BIND_AUTO_CREATE,
                )
            if (!bound) {
                showStatus("Control service is unavailable. Press Connect Bluetooth to try again.")
            }
        }
    }

    private fun indicator(header: LinearLayout, icon: Int): TextView {
        val view = TextView(this)
        view.setTextSize(14f)
        view.setGravity(Gravity.CENTER)
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        view.setCompoundDrawablePadding(0)
        view.setVisibility(View.GONE)
        header.addView(
            view,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)),
        )
        return view
    }

    private fun reading(view: TextView, name: String, value: String, level: Int) {
        val color: Int = indicatorColor(level)
        if (view.getCurrentTextColor() != color) {
            view.setTextColor(color)
            view.setCompoundDrawableTintList(ColorStateList.valueOf(color))
        }
        if (!value.contentEquals(view.getText())) {
            view.setText(value)
            view.setContentDescription(
                name +
                    " " +
                    value +
                    ((if (level == 2) ", critical" else (if (level == 1) ", warning" else "")))
            )
        }
    }

    private fun addDivider(header: LinearLayout): View {
        val divider = View(this)
        divider.setBackgroundColor(0xffbcc8d6.toInt())
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        divider.setVisibility(View.GONE)
        val params =
            LinearLayout.LayoutParams(
                dp(1),
                charge.getCompoundDrawablesRelative()[0].getIntrinsicHeight(),
            )
        params.setMargins(dp(4), 0, dp(4), 0)
        header.addView(divider, params)
        return divider
    }

    private fun showPhase(phase: ControlService.Phase, alert: String) {
        statusDivider.setVisibility((if (connected) View.VISIBLE else View.GONE))
        val caption: String =
            (if (phase === ControlService.Phase.Offline) "Handy2 Looper" else phase.name)
        if (!caption.contentEquals(title.getText())) {
            title.setText(caption)
        }
        val color: Int =
            when (phase) {
                Ready,
                Playing -> indicatorColor(0)
                Paused,
                Stopping -> indicatorColor(1)
                Fault -> indicatorColor(2)
                Recording -> 0xffffb454.toInt()
                Connecting,
                Preparing -> 0xff91caff.toInt()
                else -> indicatorColor(-1)
            }
        if (title.getCurrentTextColor() != color) {
            title.setTextColor(color)
        }
        faultVisible = phase === ControlService.Phase.Fault
        if (alert.isNotEmpty()) {
            localAlertUntil = 0L
        }
        if (android.os.SystemClock.elapsedRealtime() >= localAlertUntil) {
            showBanner(alert, faultVisible)
        }
    }

    private fun showStatus(message: String) {
        if (faultVisible) {
            return
        }
        localAlertUntil = android.os.SystemClock.elapsedRealtime() + 4000
        showBanner(
            message,
            message.startsWith("Error:") ||
                message.startsWith("Control service") ||
                message.contains("failed") ||
                message.contains("revoked"),
        )
        status.postDelayed(
            {
                if (
                    localAlertUntil != 0L &&
                        android.os.SystemClock.elapsedRealtime() >= localAlertUntil
                ) {
                    localAlertUntil = 0L
                    showBanner("", false)
                }
            },
            4000L,
        )
    }

    private fun showBanner(message: String, fault: Boolean) {
        if (message.isEmpty()) {
            status.setVisibility(View.INVISIBLE)
            return
        }
        val color: Int = indicatorColor((if (fault) 2 else 1))
        if (status.getCurrentTextColor() != color) {
            status.setTextColor(color)
            status.setBackgroundColor((if (fault) 0xff521c24.toInt() else 0xff49320f.toInt()))
        }
        if (!message.contentEquals(status.getText()) || status.getVisibility() != View.VISIBLE) {
            status.setText(message)
            status.scrollTo(0, 0)
        }
        status.setVisibility(View.VISIBLE)
    }

    private fun updateHealth(ready: Boolean, battery: Rpc.Battery?, c: Double) {
        temperature.setVisibility((if (ready) View.VISIBLE else View.GONE))
        charge.setVisibility((if (ready && battery != null) View.VISIBLE else View.GONE))
        sensorDivider.setVisibility(charge.getVisibility())
        if (!ready) {
            return
        }
        if (battery != null) {
            val n: Int = battery.level
            reading(
                charge,
                "Battery",
                ((if (battery.charging) "\u26a1" else "")) + n + "%",
                (if (n < 10) 2 else (if (n <= 20) 1 else 0)),
            )
        }
        val valid: Boolean = (c).isFinite()
        reading(
            temperature,
            "Motor temperature",
            (if (valid) motorReading(c) else "\u2014"),
            (if (!valid) -1 else (if (c >= 70) 2 else (if (c >= Rpc.MOTOR_STOP_C) 1 else 0))),
        )
    }

    private fun dp(value: Int): Int {
        return ((value * getResources().getDisplayMetrics().density + 0.5f)).toInt()
    }

    private fun setMotionButtonState(button: Button, enabled: Boolean, color: Int) {
        button.setEnabled(enabled)
        button.alpha = if (enabled) 1f else 0.5f
        button.backgroundTintList =
            ColorStateList.valueOf(if (enabled) color else LooperColors.button)
    }

    private val thumbDiameter
        get() = dp(32)

    private fun enlargeThumb(bar: SeekBar) {
        bar.useHandle()
        bar.progressTintList = ColorStateList.valueOf(LooperColors.mint)
        bar.progressBackgroundTintList = ColorStateList.valueOf(LooperColors.track)
        bar.setMinimumHeight(dp(48))
    }

    private inner class ScrollThumb : View {
        private val scroll: ScrollView
        private val content: View
        private val handle = getDrawable(R.drawable.scroll_handle)!!
        private var dragOffset: Float = 0f

        constructor(scroll: ScrollView, content: View) : super(this@MainActivity) {
            this.scroll = scroll
            this.content = content
            setContentDescription("Scroll controls")
        }

        private fun scrollRange(): Int {
            return Math.max(
                0,
                content.getHeight() - scroll.getHeight() +
                    scroll.getPaddingTop() +
                    scroll.getPaddingBottom(),
            )
        }

        private fun thumbHeight(): Float {
            val proportional = height.toFloat() * height / (height + scrollRange()).coerceAtLeast(1)
            return minOf(maxOf(dp(52).toFloat(), proportional), height * 0.7f)
        }

        protected override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val range: Int = scrollRange()
            if (range == 0) {
                return
            }
            val height = thumbHeight()
            val top: Float = (getHeight() - height) * scroll.getScrollY() / range
            val half = minOf(dp(12), (height / 3).toInt())
            handle.setBounds(width / 2 - half, top.toInt(), width / 2 + half, (top + height).toInt())
            handle.draw(canvas)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val range: Int = scrollRange()
            if (range == 0) {
                return false
            }
            val height = thumbHeight()
            val travel: Float = getHeight() - height
            when (event.getActionMasked()) {
                MotionEvent.ACTION_DOWN -> {
                    val top: Float = travel * scroll.getScrollY() / range
                    dragOffset =
                        (if (event.getY() >= top && event.getY() <= top + height) event.getY() - top
                        else height / 2)
                    getParent().requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {}

                MotionEvent.ACTION_UP -> {
                    performClick()
                }
                MotionEvent.ACTION_CANCEL -> {
                    return true
                }
                else -> {
                    return true
                }
            }
            if (travel > 0) {
                scroll.scrollTo(
                    0,
                    Math.round(
                        Math.max(0f, Math.min(travel, event.getY() - dragOffset)) * range / travel
                    ),
                )
            }
            invalidate()
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun updateLoopSpeedLabel(percent: Int) {
        var label: String = String.format(Locale.ROOT, "Loop speed: %.2fx", percent / 100.0)
        val mode = control?.slowdownMode() ?: Slowdown.Mode.Idle
        if (mode != Slowdown.Mode.Idle) label += " · $mode"
        loopSpeedLabel.setText(label)
        loopSpeed.setContentDescription(label + ", range 0.25x to 2.00x")
    }

    private fun updateDeviceOptions(ready: Boolean) {
        val device = if (ready) control?.deviceOptions() else null
        var label = "Connect to check firmware"
        if (device != null) {
            label =
                (if (device.firmware.isEmpty()) "Firmware unavailable"
                else "Firmware " + device.firmware)
            if (!Rpc.supportsHspOptions(device.firmware)) {
                label += " · Options require FW 4.4+"
            } else if (!device.editable) {
                label += " · Change settings while paused"
            }
            if (!device.profile.isEmpty()) {
                label += "\nMotion profile: " + device.profile
            }
            if (!device.error.isEmpty()) {
                label += "\n" + device.error
            }
        }
        if (!label.contentEquals(firmwareLabel.getText())) {
            firmwareLabel.setText(label)
        }
        scriptSpeed.setEnabled(device != null && device.editable)
        jitterFilter.setEnabled(device != null && device.editable)
        scriptSpeed.setChecked(device != null && device.script)
        jitterFilter.setChecked(device != null && device.jitter)
        measuredPosition.setEnabled(device != null)
        measuredPosition.setChecked(device != null && device.overlay && !device.unavailable)
        val text: String =
            (if (device != null && device.unavailable) "Measured position unavailable · Retry"
            else "Measured position (orange)")
        if (!text.contentEquals(measuredPosition.getText())) {
            measuredPosition.setText(text)
        }
    }

    private fun updateBluetoothGapLabel(ms: Int) {
        var label: String =
            "Bluetooth max interval: " +
                ms +
                " ms" +
                ((if (ms == 20) " (off)"
                else (if (ms > BlePointReducer.SHORT_GAP_MS) " (loop ramps)" else "")))
        bluetoothGapLabel.setText(label)
        bluetoothGap.setContentDescription(label + ", 20 ms disables reduction")
    }

    private fun updateMinimumSpeedLabel(value: Int) {
        var label: String =
            "Minimum loop speed: " + ((if (value == 0) "off" else value.toString() + "% travel/s"))
        minimumSpeedLabel.setText(label)
        minimumSpeed.setContentDescription(
            label + ", target from 0 to 20 percent of full travel per second"
        )
    }

    private fun updateReductionLabel(hundredths: Int) {
        val value: String =
            (if (hundredths == 0) "off"
            else String.format(Locale.ROOT, "%.2f%%", hundredths / 100.0))
        var label: String = "Point reduction: " + value
        reductionLabel.setText(label)
        reduction.setContentDescription(label + ", range 0% to 2%")
    }

    private fun updateSmoothingLabel(percent: Int) {
        var label: String =
            "Smoothing strength: " + percent + "%" + ((if (percent == 0) " (off)" else ""))
        smoothingLabel.setText(label)
        smoothingStrength.setContentDescription(label + ", range 0% to 100%")
    }

    private fun updateStrokeRangeLabel(percent: Int) {
        val top: Boolean = strokeRangeTop.isChecked()
        var label =
            "Maximum stroke range: " +
                percent +
                "% (" +
                ((if (top) "top " + (100 - percent) + "–100%" else "bottom 0–" + percent + "%")) +
                ")"
        strokeRangeLabel.setText(label)
        strokeRange.setContentDescription(label + ", range 50% to 100%")
        strokeRangeTop.setContentDescription(
            "Stroke range position, checked for top, unchecked for bottom; " +
                ((if (top) "top selected" else "bottom selected"))
        )
        if (::stroke.isInitialized) {
            stroke.setRange(percent, top)
        }
    }

    private fun polish(view: View) {
        if (view is Button && view !is android.widget.CompoundButton) {
            val tint = view.backgroundTintList ?: ColorStateList.valueOf(LooperColors.button)
            val shape = GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(Color.WHITE)
            }
            view.background = if (view is SlotButton) shape
                else android.graphics.drawable.InsetDrawable(shape, dp(3))
            view.backgroundTintList = tint
            view.isAllCaps = false
            view.setTypeface(view.typeface, android.graphics.Typeface.BOLD)
            view.stateListAnimator = null
            view.elevation = 0f
        } else if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) polish(view.getChildAt(i))
        }
    }

    // A Stop (including notification Stop) invalidates an in-flight playback press.
    private fun Button.onPlaybackClick(action: (View) -> Unit) {
        var pressedService: ControlService? = null
        var generation: Int? = null
        fun rememberPress() {
            pressedService = control
            generation = pressedService?.playbackGeneration ?: -1
        }
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) rememberPress()
            false
        }
        setOnKeyListener { _, _, event ->
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) rememberPress()
            false
        }
        setOnClickListener { view ->
            val expected = generation
            generation = null
            val service = control ?: return@setOnClickListener
            synchronized(service) {
                if (expected == null || (service === pressedService && expected == service.playbackGeneration)) {
                    action(view)
                }
            }
        }
    }

    private fun button(text: String, parent: LinearLayout): Button {
        val value = Button(this)
        value.setText(text)
        parent.addView(value, LinearLayout.LayoutParams(0, -1, 1f))
        return value
    }

    private fun permissions(): Array<String> {
        if (Build.VERSION.SDK_INT >= 33) {
            return arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        if (Build.VERSION.SDK_INT >= 31) {
            return arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        }
        return arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    private fun hasPermissions(): Boolean {
        for (permission in permissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    private fun reconnectSavedDevice() {
        if (autoConnectAddress == null || control == null) {
            return
        }
        val address = autoConnectAddress ?: return
        autoConnectAddress = null
        try {
            if (!hasPermissions()) {
                throw IllegalStateException("Bluetooth permissions are required")
            }
            val adapter: android.bluetooth.BluetoothAdapter? =
                getSystemService(BluetoothManager::class.java).getAdapter()
            if (adapter == null || !adapter.isEnabled()) {
                throw IllegalStateException("Enable Bluetooth, then connect manually")
            }
            startForegroundService(Intent(this, ControlService::class.java))
            control?.connectIfIdle(address)
        } catch (error: RuntimeException) {
            main.post({ showStatus("Automatic connection failed: " + error.message) })
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        requested: Array<String>,
        results: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, requested, results)
        if (requestCode == 2 && hasPermissions() && autoConnectAddress != null) {
            var service = Intent(this, ControlService::class.java)
            if (!bound) {
                bound = bindService(service, serviceConnection, BIND_AUTO_CREATE)
            } else {
                reconnectSavedDevice()
            }
            if (!bound) {
                showStatus("Control service is unavailable. Press Connect Bluetooth to try again.")
            }
            return
        }
        if (requestCode == 2) {
            autoConnectAddress = null
        }
        showStatus(
            (if (hasPermissions()) ""
            else "Bluetooth and notification permissions are needed for safe background control.")
        )
    }

    private fun selectDevice() {
        if (
            Build.VERSION.SDK_INT >= 31 &&
                (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) !=
                    PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                        PackageManager.PERMISSION_GRANTED)
        ) {
            showStatus("Bluetooth permissions were revoked. Grant them before connecting.")
            return
        }
        if (
            Build.VERSION.SDK_INT < 31 &&
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            showStatus(
                "Location permission is needed for Bluetooth scanning on this Android version."
            )
            return
        }
        val adapter: android.bluetooth.BluetoothAdapter? =
            getSystemService(BluetoothManager::class.java).getAdapter()
        if (adapter == null || !adapter.isEnabled()) {
            showStatus("Enable Bluetooth in phone Settings, then Connect again.")
            return
        }
        scanner = adapter.getBluetoothLeScanner()
        devices.clear()
        names.clear()
        deviceAdapter =
            android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1, names)
        deviceDialog =
            AlertDialog.Builder(this)
                .setTitle("Select your FW4 Handy2")
                .setAdapter(
                    deviceAdapter,
                    { dialog, which ->
                        stopScan()
                        try {
                            control?.connect(devices[which].getAddress())
                        } catch (error: RuntimeException) {
                            showStatus("Error: " + error.message)
                        }
                    },
                )
                .setNegativeButton("Cancel", { dialog, which -> stopScan() })
                .create()
        deviceDialog?.setOnDismissListener({ dialog -> stopScan() })
        deviceDialog?.show()
        scanner?.startScan(
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(BleTransport.SERVICE)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            scanCallback,
        )
        main.postDelayed(
            {
                stopScan()
                if (
                    deviceDialog != null && deviceDialog?.isShowing() == true && devices.isEmpty()
                ) {
                    showStatus(
                        "No Handy2 found. Use FW4 BLE (not Legacy BLE), and close other Bluetooth controllers."
                    )
                    deviceDialog?.dismiss()
                }
            },
            10000L,
        )
    }

    private val scanCallback: ScanCallback =
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                var device: BluetoothDevice = result.getDevice()
                if (
                    Build.VERSION.SDK_INT >= 31 &&
                        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                ) {
                    showStatus("Bluetooth permission was revoked.")
                    stopScan()
                    return
                }
                if (devices.contains(device)) {
                    return
                }
                devices.add(device)
                names.add(
                    ((if (device.getName() == null) "Handy2" else device.getName())) +
                        "\n" +
                        device.getAddress()
                )
                deviceAdapter?.notifyDataSetChanged()
            }

            override fun onScanFailed(code: Int) {
                showStatus("Bluetooth scan failed (" + code + ")")
                if (deviceDialog != null) {
                    deviceDialog?.dismiss()
                }
            }
        }

    private fun stopScan() {
        if (scanner != null) {
            if (
                Build.VERSION.SDK_INT >= 31 &&
                    checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) !=
                        PackageManager.PERMISSION_GRANTED
            ) {
                showStatus("Bluetooth scan permission was revoked.")
            } else {
                scanner?.stopScan(scanCallback)
            }
        }
        scanner = null
    }

    protected override fun onStart() {
        super.onStart()
        activityVisible = true
        control?.setVisible(true)
        if (::stroke.isInitialized) {
            stroke.schedulePausedSample()
        }
    }

    protected override fun onStop() {
        activityVisible = false
        control?.setVisible(false)
        if (speedDragging && control != null) {
            control?.endSpeedAdjustment()
        }
        speedDragging = false
        stopScan()
        stroke.pointer = -1
        main.removeCallbacks(stroke.keepalive)
        stroke.cancelPausedSample()
        control?.hidden()
        super.onStop()
    }

    protected override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        control?.listen(null)
        if (bound) {
            unbindService(serviceConnection)
        }
        super.onDestroy()
    }

    private inner class StrokeView : View {
        private val frame = RangeFrame(resources.displayMetrics.density)
        private val handle = getDrawable(R.drawable.motion_handle)!!
        private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var history = StrokeHistory()
        private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xffffcb75.toInt()
            textSize = dp(14).toFloat()
            textAlign = Paint.Align.CENTER
        }
        var pointer = -1
        private var inputPosition: Double = 0.5
        private var rangePercent: Int = 100
        private var rangeTop: Boolean = true
        private var pausedSampleScheduled: Boolean = false
        val pausedSample: Runnable =
            object : Runnable {
                override fun run() {
                    pausedSampleScheduled = false
                    if (!activityVisible || !history.paused()) {
                        return
                    }
                    history.samplePaused()
                    invalidate()
                    schedulePausedSample()
                }
            }
        val keepalive: Runnable =
            object : Runnable {
                override fun run() {
                    if (pointer >= 0 && armed && control != null) {
                        control?.input(inputPosition, SystemClock.elapsedRealtime())
                        main.postDelayed(this, 30L)
                    }
                }
            }

        constructor() : super(this@MainActivity) {
            background = GradientDrawable().apply {
                setColor(LooperColors.graph)
                cornerRadius = dp(15).toFloat()
            }
            clipToOutline = true
            setContentDescription("Stroke control, top is maximum and bottom is minimum")
        }

        fun setRange(percent: Int, top: Boolean) {
            rangePercent = percent
            rangeTop = top
            setContentDescription(
                "Stroke control, " +
                    ((if (top) "top" else "bottom")) +
                    " " +
                    percent +
                    "% active; top is maximum and bottom is minimum"
            )
            invalidate()
        }

        fun updateGraph(value: StrokeHistory) {
            history = value
            if (history.paused()) {
                schedulePausedSample()
            } else {
                cancelPausedSample()
            }
            invalidate()
        }

        fun schedulePausedSample() {
            if (activityVisible && history.paused() && !pausedSampleScheduled) {
                pausedSampleScheduled = true
                main.postDelayed(pausedSample, (StrokeHistory.PAUSE_STEP_MS).toLong())
            }
        }

        fun cancelPausedSample() {
            main.removeCallbacks(pausedSample)
            pausedSampleScheduled = false
        }

        protected override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val thumbRadius = thumbDiameter / 2f
            val trackX = if (leftHand) dp(24).toFloat() else width - dp(24).toFloat()
            val span: Float = getHeight() * rangePercent / 100f
            val trackTop: Float = (if (rangeTop) 0f else getHeight() - span)
            val trackBottom: Float = (if (rangeTop) span else (getHeight()).toFloat())
            val center = frame.draw(canvas, width, height, rangePercent, rangeTop)
            val placeholder = !history.hasTarget()
            paint.setColor(LooperColors.track)
            paint.setStrokeWidth((dp(2)).toFloat())
            canvas.drawLine(trackX, trackTop, trackX, trackBottom, paint)
            paint.setColor(LooperColors.blue)
            paint.setStrokeWidth(3f)
            val samples: List<StrokeHistory.Sample> = history.samples()
            val newest: Long = (if (samples.isEmpty()) 0L else samples[samples.size - 1].timeMs)
            val right = if (leftHand) width - dp(3).toFloat() else trackX - thumbRadius - dp(5)
            val left = if (leftHand) trackX + thumbRadius + dp(5) else dp(3).toFloat()
            val pixelsPerMs: Float = (right - left) / StrokeHistory.WINDOW_MS
            val spacing: Float = 20 * pixelsPerMs
            val radius: Float = Math.min((dp(2)).toFloat(), spacing * 0.38f)
            val rim: Float = radius + 0.5f * getResources().getDisplayMetrics().density
            for (i in 1 until samples.size) {
                val sample: StrokeHistory.Sample = samples[i]
                if (sample.paused) {
                    continue
                }
                canvas.drawLine(
                    StrokeHistory.graphX(newest - samples[i - 1].timeMs, left, right, leftHand),
                    ((1 - samples[i - 1].position)).toFloat() * getHeight(),
                    StrokeHistory.graphX(newest - sample.timeMs, left, right, leftHand),
                    ((1 - sample.position)).toFloat() * getHeight(),
                    paint,
                )
            }
            // Draw markers over the trace so the line cannot cover their outlines.
            for (i in 0 until samples.size) {
                val sample: StrokeHistory.Sample = samples[i]
                val x: Float = StrokeHistory.graphX(newest - sample.timeMs, left, right, leftHand)
                val y = if (placeholder) center else (1 - sample.position).toFloat() * height
                if (sample.paused) {
                    paint.setColor(0xff94a3b8.toInt())
                    canvas.drawCircle(x, y, radius * 0.65f, paint)
                    continue
                }
                paint.setColor(0xff0b1220.toInt())
                canvas.drawCircle(x, y, rim, paint)
                paint.setColor(LooperColors.blue)
                canvas.drawCircle(x, y, radius, paint)
            }
            if (measuredPosition.isChecked()) {
                paint.setColor(0xffffb454.toInt())
                paint.setStrokeWidth((dp(1)).toFloat())
                var previous: StrokeHistory.Measurement? = null
                var px = 0f
                var py = 0f
                for (point in history.measurements()) {
                    if (point.timeMs > newest) {
                        break
                    }
                    val x: Float = StrokeHistory.graphX(newest - point.timeMs, left, right, leftHand)
                    val y: Float = ((1 - point.position)).toFloat() * getHeight()
                    if (previous != null && point.timeMs - previous.timeMs <= 250) {
                        canvas.drawLine(px, py, x, y, paint)
                    }
                    canvas.drawCircle(x, y, radius, paint)
                    previous = point
                    px = x
                    py = y
                }
            }
            val y = if (placeholder) center else (1 - history.position()).toFloat() * height
            val inset = minOf(thumbRadius, height / 2f)
            handle.drawVertical(canvas, trackX, y.coerceIn(inset, height - inset), thumbRadius)
            if (pointer >= 0) {
                canvas.drawText(slotHint.text.toString(), width / 2f, dp(22).toFloat(), caption)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!armed || control == null) {
                return false
            }
            val action: Int = event.getActionMasked()
            if (
                action == MotionEvent.ACTION_POINTER_UP &&
                    event.getPointerId(event.getActionIndex()) == pointer
            ) {
                pointer = -1
                main.removeCallbacks(keepalive)
                control?.release()
                return true
            }
            if (action == MotionEvent.ACTION_DOWN) {
                if (control?.slowdownMode() == Slowdown.Mode.Finishing || control?.hasTemporary() == true) return false
                pointer = event.getPointerId(0)
                getParent().requestDisallowInterceptTouchEvent(true)
                main.removeCallbacks(keepalive)
                main.postDelayed(keepalive, 30L)
            }
            val index: Int = event.findPointerIndex(pointer)
            if (action == MotionEvent.ACTION_CANCEL) {
                pointer = -1
                main.removeCallbacks(keepalive)
                control?.stopMotion()
                return true
            }
            if (index < 0) {
                return true
            }
            if (
                action == MotionEvent.ACTION_MOVE ||
                    action == MotionEvent.ACTION_DOWN ||
                    action == MotionEvent.ACTION_UP
            ) {
                val elapsedOffset: Long = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
                for (i in 0 until event.getHistorySize()) {
                    sample(
                        event.getHistoricalY(index, i),
                        event.getHistoricalEventTime(i) + elapsedOffset,
                    )
                }
                sample(event.getY(index), event.getEventTime() + elapsedOffset, action == MotionEvent.ACTION_DOWN)
            }
            if (action == MotionEvent.ACTION_UP) {
                pointer = -1
                main.removeCallbacks(keepalive)
                control?.release()
                performClick()
            }
            return true
        }

        private fun sample(y: Float, time: Long, first: Boolean = false) {
            inputPosition =
                StrokeRange.trackInput((y).toDouble() / getHeight(), rangePercent, rangeTop)
            control?.input(inputPosition, time, first)
            invalidate()
        }

        override fun performClick(): Boolean {
            return super.performClick()
        }
    }

    companion object {
        private fun indicatorColor(level: Int): Int {
            return when (level) {
                0 -> 0xff75e8ae.toInt()
                1 -> 0xffffd071.toInt()
                2 -> 0xffff9797.toInt()
                else -> 0xffbcc8d6.toInt()
            }
        }
    }
}
