package app.handy.phone.direct

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** No service binding, BLE, file access or preferences. Closing destroys the session. */
class SimulatorActivity : Activity() {
    private val lab = OfflineSession()
    private lateinit var graph: Trace
    private lateinit var status: TextView
    private lateinit var buttons: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var root: LinearLayout
    private lateinit var speedArea: LinearLayout
    private lateinit var stage: LinearLayout
    private lateinit var dock: SlotDock
    private lateinit var speed: SeekBar
    private lateinit var anchor: CheckBox
    private lateinit var automatic: CheckBox
    private lateinit var freeze: Button
    private lateinit var shuffleButton: Button
    private lateinit var playButton: Button
    private lateinit var stopButton: Button
    private lateinit var samples: LinearLayout
    private lateinit var actions: LinearLayout
    private lateinit var edge: Button
    private lateinit var finishButton: Button
    private val tiles = mutableListOf<SlotButton>()
    private var leftHand = false
    private var windowIndex = 1
    private var goal = 0
    private val delays = listOf(5..15, 15..45, 30..90)
    private val targets = listOf(25, 50, 75)
    private var last = 0L
    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()
    private fun row() = LinearLayout(this).also { panel.addView(it) }

    private fun action(
        parent: LinearLayout, name: String, tile: Button = Button(this), run: () -> Unit
    ): Button {
        val button = tile.apply {
            text = name
            isAllCaps = false
            isSingleLine = true
            setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            setPadding(0, 0, 0, 0)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (name == "Stop") 0xffba343e.toInt() else LooperColors.button)
            }
            setOnClickListener { run(); refresh() }
        }
        if (button is SlotButton) dock.addTile(button, tiles.size)
        else parent.addView(button, LinearLayout.LayoutParams(0, dp(if (::buttons.isInitialized && parent === buttons) 61 else 46), 1f).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        })
        return button
    }

    private fun toggle(name: String, initial: Boolean, parent: LinearLayout = panel, change: (Boolean) -> Unit): CheckBox {
        val box = CheckBox(this)
        box.text = name
        box.isChecked = initial
        box.setOnClickListener { change(box.isChecked); refresh() }
        parent.addView(box)
        return box
    }

    private fun slider(name: String, bounds: IntRange, initial: Int,
                       format: (Int) -> String, parent: LinearLayout = panel, set: (Int) -> Unit): SeekBar {
        val label = TextView(this)
        val group = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        parent.addView(group)
        group.addView(label)
        val bar = SeekBar(this)
        bar.useHandle()
        bar.id = View.generateViewId()
        label.labelFor = bar.id
        bar.contentDescription = name
        bar.min = bounds.first
        bar.max = bounds.last
        bar.progress = initial
        label.text = "$name  ${format(initial)}"
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view: SeekBar, value: Int, user: Boolean) {
                label.text = "$name  ${format(value)}"
                if (user) set(value)
            }
            override fun onStartTrackingTouch(view: SeekBar) {
                if (view === speed) {
                    lab.cancelEffect()
                    lab.auto.beginDrag(lab.clock.toLong())
                }
            }
            override fun onStopTrackingTouch(view: SeekBar) {
                if (view === speed) lab.auto.endDrag(lab.clock.toLong())
            }
        })
        group.addView(bar, LinearLayout.LayoutParams(-1, dp(44)))
        return bar
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        leftHand = intent.getBooleanExtra("leftHand", false)
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(LooperColors.background)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        val header = LinearLayout(this)
        shell.addView(header)
        status = TextView(this).apply {
            setTextColor(0xffffcb75.toInt())
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(status, LinearLayout.LayoutParams(0, -1, 2.4f))
        action(header, "Exit sim") { finish() }
        root = LinearLayout(this)
        shell.addView(root, LinearLayout.LayoutParams(-1, 0, 1f))
        val scroll = ScrollView(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column)
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(panel)
        stage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(stage)
        graph = Trace()
        buttons = LinearLayout(this)
        dock = SlotDock(this)
        stage.addView(dock, LinearLayout.LayoutParams(-1, -2))
        stage.addView(buttons)
        stage.addView(graph, LinearLayout.LayoutParams(-1, 0, 1f))
        shuffleButton = action(buttons, "Shuffle") { lab.shuffle(!lab.shuffle) }
        edge = action(buttons, "Edging") { lab.effect(false, delays[windowIndex], targets[goal]) }
        finishButton = action(buttons, "Finish") { lab.effect(true, delays[windowIndex], targets[goal]) }
        playButton = action(buttons, "Play") { lab.play() }
        stopButton = action(buttons, "Stop") { lab.stop() }
        panel.addView(TextView(this).apply {
            text = "Offline · Draw or pick a sample. Exit discards all changes."
        })
        samples = row()
        listOf("Slow ramp", "Hold", "Turn").forEachIndexed { index, name ->
            action(samples, name) { lab.example(index) }
        }
        actions = row()
        freeze = action(actions, "Freeze") { lab.frozen = !lab.frozen }
        action(actions, "+20 ms") { if (lab.frozen) lab.step() }
        action(actions, "Link loss") { lab.stop("Link lost") }
        action(actions, motorReading(60.0)) { lab.stop("${motorReading(60.0)} fault") }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        speedArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(row)
            addView(TextView(context).apply { text = "Draw to save · Simulator only" })
        }
        column.addView(speedArea)
        val speedGroup = LinearLayout(this)
        row.addView(speedGroup, LinearLayout.LayoutParams(0, -2, 1f))
        speed = slider("Loop speed", 25..200, 100, { "${it / 100.0}×" }, speedGroup) {
            lab.cancelEffect()
            lab.motion.setLoopSpeedPercent(lab.auto.setManual(it, lab.clock.toLong()))
        }
        automatic = toggle("Auto", false, row) {
            lab.cancelEffect()
            lab.auto.setEnabled(it, lab.clock.toLong())
        }
        repeat(LoopLibrary.CAPACITY) { index ->
            val tile = SlotButton(this)
            action(dock, (index + 1).toString(), tile) { lab.slot(index) }
            tile.setOnLongClickListener { lab.clear(index); refresh(); true }
            tile.setPadding(0, 0, 0, dp(17))
            tiles.add(tile)
        }
        toggle("Left-handed", leftHand) { leftHand = it; layout() }
        toggle("Measured position", true) { lab.measured = it; lab.history.clearMeasurements() }
        slider("Feedback delay", 0..40, 6, { "${it * 20} ms" }) { lab.delay = it * 20 }
        slider("Edging delay", 0..2, 1, { "${delays[it].first}–${delays[it].last} s" }) { windowIndex = it }
        slider("Edging target", 0..2, 0, { "${targets[it]}%" }) { goal = it }
        slider("Maximum range", 50..100, 100, { "$it%" }) {
            lab.range.setPercent(it)
            lab.motion.setMinimumSpeed(lab.motion.minimumSpeed(), it)
        }
        anchor = toggle("Anchor at top", true) { lab.range.setTop(it) }
        slider("Smoothing", 0..100, 100, { "$it%" }) { lab.motion.setSmoothingPercent(it) }
        slider("Reduction", 0..200, 70, { "${it / 100.0}%" }) { lab.motion.setReduction(it) }
        slider("Minimum speed", 0..20, 0, { "$it%/s" }) {
            lab.motion.setMinimumSpeed(it, lab.range.percent())
        }
        fun gap(i: Int) = if (i < 10) (i + 1) * 20 else 200 + (i - 9) * 100
        slider("Target interval", 0..27, 3, { "${gap(it)} ms" }) { lab.gap = gap(it) }
        setContentView(shell)
        layout()
        refresh()
    }

    private fun layout() {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        root.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        root.layoutDirection = if (wide && leftHand) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        val column = root.getChildAt(0) as LinearLayout
        column.getChildAt(0).verticalScrollbarPosition = scrollbarSide(leftHand)
        if ((dock.parent === column) != wide) {
            (dock.parent as LinearLayout).removeView(dock)
            (buttons.parent as LinearLayout).removeView(buttons)
            (speedArea.parent as LinearLayout).removeView(speedArea)
            if (wide) {
                column.addView(dock)
                column.addView(buttons)
                stage.addView(speedArea, 0)
            } else {
                column.addView(speedArea)
                stage.addView(dock, 0)
                stage.addView(buttons, 1)
            }
        }
        panel.layoutDirection = View.LAYOUT_DIRECTION_LTR
        buttons.layoutDirection = if (leftHand) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        for (i in 0..1) root.getChildAt(i).layoutParams =
            if (wide) LinearLayout.LayoutParams(0, -1, 1f) else LinearLayout.LayoutParams(-1, 0, if (i == 0) 0.34f else 0.66f)
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        if (lab.recording) lab.stop()
        layout()
    }

    private var lastControls: List<Any>? = null

    private fun refresh() {
        val text = "SIM · ${lab.state}"
        if (status.text != text) status.text = text
        anchor.isEnabled = !lab.recording && !lab.finishing
        speed.isEnabled = !lab.finishing
        speed.progress = lab.motion.loopSpeedPercent()
        automatic.isEnabled = !lab.finishing
        automatic.isChecked = lab.auto.enabled()
        val key = listOf(lab.state, lab.shuffle, lab.frozen, lab.slowdown.mode, lab.selected,
            lab.slots.occupied().contentHashCode(), lab.unsaved)
        graph.invalidate()
        if (key == lastControls) return
        lastControls = key
        shuffleButton.isSelected = lab.shuffle
        shuffleButton.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (lab.shuffle) LooperColors.selected else LooperColors.button
        )
        freeze.text = if (lab.frozen) "Continue" else "Freeze"
        fun View.available(enabled: Boolean) {
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.45f
        }
        edge.available(lab.canSlow)
        finishButton.available(lab.canSlow)
        playButton.available(lab.canPlay)
        stopButton.available(lab.motion.active())
        shuffleButton.available(lab.canSelect && lab.slots.occupied().any { it })
        freeze.available(lab.playing)
        actions.getChildAt(1).available(lab.canStep)
        for (i in 2 until actions.childCount) actions.getChildAt(i).available(lab.fault.isEmpty())
        for (i in 0 until samples.childCount) samples.getChildAt(i).available(lab.canSelect)
        edge.text = when (lab.slowdown.mode) {
            Slowdown.Mode.Waiting -> "Cancel"
            Slowdown.Mode.Slowing, Slowdown.Mode.Slow -> "Restore"
            else -> "Edging"
        }
        finishButton.text = if (lab.finishing) "Easing" else "Finish"
        val occupied = lab.slots.occupied()
        val free = lab.free
        tiles.forEachIndexed { i, tile ->
            tile.saved = occupied[i]
            tile.recording = lab.recording && i == free
            tile.playing = i == lab.selected && lab.playing
            tile.isEnabled = lab.canSelect && (tile.saved || lab.unsaved && i == free)
            tile.text = if (lab.unsaved && free == i) "+" else (i + 1).toString()
            tile.setTextColor(if (occupied[i] || lab.unsaved && free == i) Color.WHITE else Color.LTGRAY)
            tile.backgroundTintList = android.content.res.ColorStateList.valueOf(when {
                lab.recording && i == free -> 0xffbe7000.toInt()
                i == lab.selected && lab.playing -> LooperColors.mint
                i == lab.selected -> 0xff92400e.toInt()
                lab.unsaved && free == i -> LooperColors.selected
                else -> LooperColors.button
            })
        }
    }

    private val frame = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (lab.motion.active() && (!lab.frozen || lab.recording)) {
                if (now - last > 1000) lab.stop("Clock interrupted")
                while (lab.motion.active() && last + 20 <= now) {
                    lab.step()
                    last += 20
                }
                refresh()
            } else last = now
            graph.postOnAnimation(this)
        }
    }

    override fun onResume() {
        super.onResume()
        last = SystemClock.elapsedRealtime()
        graph.postOnAnimation(frame)
    }

    override fun onPause() {
        graph.removeCallbacks(frame)
        lab.stop()
        refresh()
        super.onPause()
    }

    private inner class Trace : View(this@SimulatorActivity) {
        private val frame = RangeFrame(resources.displayMetrics.density)
        private val handle = getDrawable(R.drawable.motion_handle)!!
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = dp(2).toFloat()
            textSize = dp(13).toFloat()
            textAlign = Paint.Align.CENTER
        }
        private var pointer = -1
        init {
            background = GradientDrawable().apply {
                setColor(LooperColors.graph)
                cornerRadius = dp(15).toFloat()
            }
            clipToOutline = true
            contentDescription = "Offline recording area"
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (lab.finishing || lab.unsaved || lab.fault.isNotEmpty()) return false
                    pointer = event.getPointerId(0)
                }
                MotionEvent.ACTION_CANCEL -> { if (lab.recording) lab.stop(); pointer = -1; return true }
            }
            val index = event.findPointerIndex(pointer)
            if (index < 0 || (!lab.recording && event.actionMasked != MotionEvent.ACTION_DOWN)) return true
            lab.touch(StrokeRange.trackInput(event.getY(index) / height.toDouble(), lab.range.percent(), lab.range.top()))
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_POINTER_UP && event.actionIndex == index) {
                lab.lift()
                pointer = -1
                performClick()
            }
            refresh()
            return true
        }

        override fun performClick(): Boolean { super.performClick(); return true }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val center = frame.draw(canvas, width, height, lab.range.percent(), lab.range.top())
            val placeholder = !lab.history.hasTarget()
            val samples = lab.history.samples()
            val newest = samples.lastOrNull()?.timeMs ?: 0L
            val start = if (leftHand) dp(42).toFloat() else 0f
            val end = if (leftHand) width.toFloat() else width - dp(42).toFloat()
            var px = 0f
            var py = 0f
            var prior = false
            fun point(time: Long, position: Double, paused: Boolean) {
                val x = StrokeHistory.graphX(newest - time, start, end, leftHand)
                val y = if (paused && placeholder) center else ((1 - position) * height).toFloat()
                if (prior && !paused) canvas.drawLine(px, py, x, y, paint)
                canvas.drawCircle(x, y, dp(2).toFloat(), paint)
                px = x
                py = y
                prior = !paused
            }
            paint.color = LooperColors.blue
            for (p in samples) point(p.timeMs, p.position, p.paused)
            val radius = minOf(dp(16).toFloat(), height / 2f)
            val y = if (placeholder) center else ((1 - lab.history.position()) * height).toFloat()
            handle.drawVertical(canvas, if (leftHand) dp(20).toFloat() else width - dp(20).toFloat(),
                y.coerceIn(radius, height - radius), radius)
            paint.color = 0xffffb454.toInt()
            prior = false
            for (p in lab.history.measurements()) point(p.timeMs, p.position, false)
            val message = when {
                lab.recording -> {
                    val remaining = lab.motion.remaining(lab.clock.toLong())
                    val dest = if (lab.free < 0) "Temporary" else "Slot ${lab.free + 1}"
                    if (remaining <= 10) "$dest · Stops in ${remaining}s" else dest
                }
                lab.unsaved -> if (lab.free < 0) "Temporary · Hold to clear a slot" else "Tap + to save"
                else -> "SIMULATION"
            }
            canvas.drawText(message, width / 2f, dp(22).toFloat(), paint)
        }
    }
}
