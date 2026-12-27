package app.handy.phone.direct

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.view.*
import android.webkit.*
import android.widget.FrameLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

// Only packaged, offline resources can access the preview controller.
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var control: ControlService? = null
    private var bound = false
    private var visible = false
    private var ready = false
    private var simulator: OfflineSession? = null
    private var session = 0
    private var simClock = 0L
    private var recording = false
    private var compensate = true
    private var speedDragging = false
    private val prefs by lazy { getSharedPreferences("preview", MODE_PRIVATE) }
    private lateinit var web: WebView
    private var scanner: BluetoothLeScanner? = null
    private var deviceDialog: AlertDialog? = null
    private val devices = ArrayList<BluetoothDevice>()
    private val names = ArrayList<String>()
    private var deviceAdapter: android.widget.ArrayAdapter<String>? = null
    private var lower = 0
    private var upper = 100
    private val simNames = Array(10) { "" }
    private var framePending = false
    private var lastFrame = ""
    private var lastLibrary = ""
    private val previews = arrayOfNulls<JSONArray>(10)
    private val originals = arrayOfNulls<List<MotionEngine.Point>>(10)

    private data class State(
        val phase: ControlService.Phase = ControlService.Phase.Offline,
        val alert: String = "",
        val connected: Boolean = false,
        val armed: Boolean = false,
        val active: Boolean = false,
        val history: StrokeHistory = StrokeHistory(),
        val battery: Rpc.Battery? = null,
        val temp: Double = Double.NaN,
        val occupied: BooleanArray = BooleanArray(10),
        val prepared: BooleanArray = BooleanArray(10),
        val random: Boolean = false,
        val slot: Int = -1,
    )
    @Volatile private var live = State()
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val service = (binder as ControlService.LocalBinder).service()
            control = service
            session++
            service.setVisible(visible)
            loadRange(service)
            service.listen { phase, alert, connected, armed, active, _, _, history, battery,
                             temp, occupied, prepared, random, slot ->
                live = State(phase, alert, connected, armed, active, history, battery, temp,
                    occupied, prepared, random, slot)
            }
        }
        override fun onServiceDisconnected(name: ComponentName) {
            session++
            recording = false
            control = null
            live = State(ControlService.Phase.Fault, "Service lost. Check standstill and use the device Stop.")
            ready = false
            web.reload()
        }
    }

    private fun loadRange(service: ControlService) {
        service.easeMs = prefs.getInt("easeMs", 250).coerceIn(0, 500)
        val saved = PlaybackSettings(getSharedPreferences("playback", MODE_PRIVATE).all)
        lower = prefs.getInt("lower", if (saved.top) 100 - saved.range else 0)
        upper = prefs.getInt("upper", if (saved.top) 100 else saved.range)
        compensate = prefs.getBoolean("compensate", true)
        if (!service.playbackActive()) {
            service.setPreviewLimits(lower, upper)
            service.setPreviewCompensation(compensate)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (!prefs.contains("left")) {
            val left = getSharedPreferences("layout", MODE_PRIVATE).getBoolean("leftHand", false)
            prefs.edit().putBoolean("left", left).apply()
        }
        val frame = FrameLayout(this)
        frame.setBackgroundColor(0xff0d1521.toInt())
        web = WebView(this)
        frame.addView(web, -1, -1)
        if (Build.VERSION.SDK_INT >= 35) {
            frame.setOnApplyWindowInsetsListener { view, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        }
        setContentView(frame)
        web.setBackgroundColor(0xff0d1521.toInt())
        web.settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            javaScriptEnabled = true
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(byteArrayOf()))
            override fun onPageFinished(view: WebView, url: String) {
                lastFrame = ""
                lastLibrary = ""
                ready = true
            }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                ready = false
                stop()
                finish()
                return true
            }
        }
        web.addJavascriptInterface(Commands(), "Preview")
        web.loadDataWithBaseURL("https://preview.invalid/",
            assets.open("controller.html").bufferedReader().use { it.readText() }
                .replace("<!-- BACKGROUND -->", "Switching apps does not pause live playback.")
                .replace("APP_VERSION", BuildConfig.VERSION_NAME)
                .replace("Looper Preview", applicationInfo.loadLabel(packageManager).toString()),
            "text/html", "UTF-8", null)
        bound = bindService(Intent(this, ControlService::class.java), connection, BIND_AUTO_CREATE)
        if (!bound) showStatus("Control service unavailable")
    }

    override fun onStart() {
        super.onStart()
        visible = true
        control?.setVisible(true)
        web.onResume()
        simClock = SystemClock.elapsedRealtime()
        main.post(refresh)
    }

    override fun onStop() {
        visible = false
        session++
        main.removeCallbacks(refresh)
        recording = false
        control?.apply {
            setVisible(false)
            if (speedDragging) endSpeedAdjustment()
            speedDragging = false
            hidden()
        }
        simulator?.stop()
        stopScan()
        deviceDialog?.dismiss()
        web.onPause()
        super.onStop()
    }

    override fun onDestroy() {
        control?.listen(null)
        if (bound) unbindService(connection)
        main.removeCallbacksAndMessages(null)
        web.removeJavascriptInterface("Preview")
        web.destroy()
        super.onDestroy()
    }

    @Deprecated("WebView navigation")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun showStatus(text: String) {
        if (text.isNotBlank()) Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private fun stop() {
        session++
        recording = false
        val sim = simulator
        if (sim != null) sim.stop()
        else control?.apply {
            stopMotion()
            if (speedDragging) endSpeedAdjustment()
        }
        speedDragging = false
    }

    private inner class Commands {
        @JavascriptInterface
        fun post(action: String, data: String, expected: String) {
            val sent = SystemClock.elapsedRealtime()
            main.post handle@{
                val s = control ?: return@handle
                if (!visible || isDestroyed) return@handle
                if (action == "stop" || (action == "pause" &&
                        (expected != epoch(s) || SystemClock.elapsedRealtime() - sent > 500))) {
                    stop()
                    return@handle
                }
                // A stale release or click must not restart motion after Stop.
                if (expected != epoch(s)) return@handle
                if (SystemClock.elapsedRealtime() - sent > 500) {
                    if (recording) stop()
                    return@handle
                }
                try {
                    synchronized(s) {
                        if (expected == epoch(s)) execute(action, JSONArray(data), s)
                    }
                } catch (e: Exception) {
                    if (recording) stop()
                    lastFrame = ""
                    lastLibrary = ""
                    showStatus(e.message ?: "Command unavailable")
                }
            }
        }
    }

    private fun epoch(s: ControlService) = "$session/${s.playbackGeneration}"

    private fun execute(action: String, d: JSONArray, s: ControlService) {
        val sim = simulator
        val playing = sim?.playing ?: s.playbackActive()
        val mode = sim?.slowdown?.mode ?: s.slowdownMode()
        val index = d.optInt(0, -1)
        val enabled = d.optBoolean(0)
        val prefsEdit = prefs.edit()
        if (action == "pause") {
            val pausing = sim?.motion?.ease?.pausing ?: s.pausing
            if (pausing || recording || !playing || mode == Slowdown.Mode.Finishing) stop()
            else if (sim == null) s.pauseLoop()
            else if (sim.frozen || sim.motion.easeMs == 0) stop()
            else sim.motion.pauseLoop()
            return
        }
        if ((sim?.motion?.ease?.pausing ?: s.pausing) &&
            action !in listOf("disconnect", "simulation", "speedEnd")) return
        when (action) {
            "connect" -> {
                if (sim != null || live.connected || playing) return
                if (hasPermissions()) selectDevice() else requestPermissions(permissions(), 1)
            }
            "disconnect" -> if (sim == null && live.connected) {
                recording = false
                session++
                s.disconnect()
            }
            "simulation" -> {
                if (sim == null && !s.availableForSimulation()) return
                session++
                recording = false
                simNames.fill("")
                if (sim == null) {
                    compensate = true
                    simulator = OfflineSession().apply {
                        motion.setStrokeCompensation(compensate)
                        motion.easeMs = s.easeMs
                    }
                    simSmoothing = 100
                    lower = 0
                    upper = 100
                    simClock = SystemClock.elapsedRealtime()
                } else {
                    sim.stop()
                    simulator = null
                    loadRange(s)
                }
                lastLibrary = ""
            }
            "compensate" -> {
                if (recording || mode == Slowdown.Mode.Finishing) return
                if (sim != null) sim.motion.setStrokeCompensation(enabled)
                else {
                    if (!s.setPreviewCompensation(enabled)) return
                    prefsEdit.putBoolean("compensate", enabled).apply()
                }
                compensate = enabled
            }
            "sweep", "hold", "turn", "freeze", "step", "simDelay", "hot", "lost" -> {
                if (sim == null || !sim.canSelect) return
                when (action) {
                    "freeze" -> if (sim.playing) sim.frozen = !sim.frozen
                    "step" -> if (sim.canStep) sim.step()
                    "simDelay" -> if (index in 0..600) sim.delay = index
                    "hot" -> sim.stop("Simulated temperature limit")
                    "lost" -> sim.stop("Simulated disconnect")
                    else -> sim.example(listOf("sweep", "hold", "turn").indexOf(action))
                }
            }
            "limits" -> {
                val high = d.getInt(1)
                if (recording || mode == Slowdown.Mode.Finishing) return
                if (sim != null) {
                    sim.range.setLimits(index, high)
                    sim.motion.setMinimumSpeed(sim.motion.minimumSpeed(), high - index)
                } else {
                    if (!s.setPreviewLimits(index, high)) return
                    prefsEdit.putInt("lower", index).putInt("upper", high).apply()
                }
                lower = index
                upper = high
            }
            "rename" -> {
                require(index in 0..9)
                val label = d.getString(1).trim().take(24)
                if (sim != null) simNames[index] = label
                else if (s.savedLoop(index) != null) prefsEdit.putString("name$index", label).apply()
            }
            "clear" -> {
                require(index in 0..9)
                if (recording || (playing && index == (sim?.selected ?: live.slot))) return
                if (sim != null) {
                    sim.clear(index)
                    simNames[index] = ""
                } else {
                    s.clearLoop(index)
                    prefsEdit.remove("name$index").apply()
                }
            }
            "tourSeen" -> prefsEdit.putBoolean("tourSeen", true).apply()
            "left" -> prefsEdit.putBoolean("left", enabled).apply()
            "delay", "goal" -> if (index in 0..2) prefsEdit.putInt(action, index).apply()
            "overlay" -> if (sim != null) sim.measured = enabled else s.setOverlay(enabled)
            "auto" -> if (sim != null) {
                sim.cancelEffect()
                sim.motion.setLoopSpeedPercent(sim.auto.setEnabled(enabled, sim.clock.toLong()))
            } else s.setSpeedRampEnabled(enabled)
            "speedStart" -> if (sim == null) {
                speedDragging = true
                s.beginSpeedAdjustment()
            } else sim.auto.beginDrag(sim.clock.toLong())
            "speedEnd" -> if (sim == null) {
                if (speedDragging) s.endSpeedAdjustment()
                speedDragging = false
            } else sim.auto.endDrag(sim.clock.toLong())
            "speed" -> if (index in 25..200 && mode != Slowdown.Mode.Finishing) {
                if (sim != null) {
                    sim.cancelEffect()
                    sim.motion.setLoopSpeedPercent(sim.auto.setManual(index, sim.clock.toLong()))
                } else s.setLoopSpeedPercent(index)
            }
            "gap" -> if (index in 0..27) {
                val gap = BlePointReducer.gapAt(index)
                if (sim != null) sim.gap = gap else s.setBluetoothGap(gap)
            }
            "ease" -> if (index in 0..500 && index % 50 == 0) {
                if (sim != null) sim.motion.easeMs = index else {
                    s.easeMs = index
                    prefsEdit.putInt("easeMs", index).apply()
                }
            }
            "smooth" -> if (index in 0..100) {
                if (sim != null) sim.motion.setSmoothingPercent(index).also { simSmoothing = index } else s.setSmoothingStrength(index)
            }
            "reduce" -> if (index in 0..200) {
                if (sim != null) sim.motion.setReduction(index) else s.setReduction(index)
            }
            "minimum" -> if (index in 0..20) {
                if (sim != null) sim.motion.setMinimumSpeed(index, upper - lower) else s.setMinimumSpeed(index)
            }
            "script", "jitter" -> if (sim == null && s.deviceOptions().editable) s.setHspOption(action == "script", enabled)
            "start", "move" -> {
                val first = action == "start"
                if (first && (recording || (sim?.unsaved ?: s.hasTemporary()))) return
                if (!first && !recording) return
                if (mode == Slowdown.Mode.Finishing || (sim == null && !live.armed)) return
                val value = d.getDouble(0)
                require(value in 0.0..1.0)
                recording = true
                if (sim != null) sim.touch(value)
                else s.input(value, SystemClock.elapsedRealtime(), first)
            }
            "lift" -> if (recording) {
                recording = false
                if (sim != null) sim.lift() else s.release()
            }
            "play" -> if (!recording && !playing) {
                if (sim != null) sim.play() else if (s.canPlay()) s.play()
            }
            "slot" -> if (index in 0..9 && !recording) {
                if (sim != null) sim.slot(index)
                else if (live.prepared[index]) s.selectLoop(index)
            }
            "save" -> if (!recording) {
                if (sim != null) sim.slot(sim.free) else s.saveTemporary()
            }
            "shuffle" -> if (!recording) {
                if (sim != null) sim.shuffle(enabled) else s.setRandomPlayback(enabled)
            }
            "edge", "finish" -> {
                val window = listOf(5..15, 15..45, 30..90)[prefs.getInt("delay", 1)]
                val goal = listOf(25, 50, 75)[prefs.getInt("goal", 1)]
                val finish = action == "finish"
                if (mode.name != d.optString(0)) return
                if (sim != null) sim.effect(finish, window, goal)
                else s.slowPlayback(finish, mode, window.first, window.last, goal)
            }
        }
    }

    private var simSmoothing = 100
    private val refresh = object : Runnable {
        override fun run() {
            if (!visible) return
            val s = control
            val sim = simulator
            val now = SystemClock.elapsedRealtime()
            if (sim != null) {
                if (now - simClock > 200) simClock = now
                while (simClock + 20 <= now) {
                    if (!sim.frozen) sim.step()
                    simClock += 20
                }
                if (!sim.recording) recording = false
            } else if (live.phase == ControlService.Phase.Fault || s?.limitReached() == true || !live.armed) {
                recording = false
            }
            if (s != null && ready && !framePending) publish(s, sim)
            main.postDelayed(this, if (sim != null || recording || live.active) 32L else 95L)
        }
    }

    private fun publish(s: ControlService, sim: OfflineSession?) {
        val state = live
        val options = s.deviceOptions()
        val history = sim?.history ?: state.history
        val phase = if (sim != null && sim.fault.isNotEmpty()) "Fault" else sim?.state ?: state.phase.name
        val occupied = sim?.slots?.occupied() ?: state.occupied
        val active = sim?.motion?.active() ?: state.active
        val slot = sim?.selected ?: state.slot
        val mode = sim?.slowdown?.mode ?: s.slowdownMode()
        val battery = state.battery
        val data = JSONObject().apply {
            put("session", epoch(s))
            put("sim", sim != null)
            put("frozen", sim?.frozen == true)
            put("simDelay", sim?.delay ?: 120)
            put("phase", phase)
            put("pausing", sim?.motion?.ease?.pausing ?: s.pausing)
            put("ease", sim?.motion?.easeMs ?: s.easeMs)
            put("ready", sim?.fault?.isEmpty() ?: state.armed)
            put("connected", sim == null && state.connected)
            put("canSim", sim != null || s.availableForSimulation())
            put("canPlay", sim?.canPlay ?: s.canPlay())
            put("active", active)
            put("recording", recording || phase == "Recording")
            put("slot", slot)
            put("prepared", JSONArray(sim?.slots?.occupied() ?: state.prepared))
            put("shuffle", sim?.shuffle ?: state.random)
            put("mode", mode.name)
            put("temp", if (sim == null && state.connected && state.temp.isFinite()) motorReading(state.temp) else "—")
            put("battery", if (sim == null && state.connected && battery != null) "${battery.level}%" else "—")
            put("alert", if (sim != null) sim.fault else listOf(state.alert, options.error,
                if (options.unavailable) "Measurement paused. Toggle Measured position to retry." else ""
            ).filter { it.isNotBlank() }.joinToString(" "))
            put("firmware", if (sim == null) options.firmware else "")
            put("temporary", sim?.unsaved ?: s.hasTemporary())
            put("remaining", if (!recording) 60 else sim?.motion?.remaining(sim.clock.toLong()) ?: s.remainingSeconds())
            put("low", lower)
            put("high", upper)
            put("compensate", compensate)
            put("effective", sim?.motion?.effectiveSpeedPercent() ?: s.effectiveSpeedPercent())
            put("speed", sim?.motion?.loopSpeedPercent() ?: s.loopSpeedPercent())
            put("auto", sim?.auto?.enabled() ?: s.speedRampEnabled())
            put("tourSeen", prefs.getBoolean("tourSeen", false))
            put("left", prefs.getBoolean("left", false))
            put("measure", sim?.measured ?: options.overlay)
            put("delay", prefs.getInt("delay", 1))
            put("goal", prefs.getInt("goal", 1))
            put("minimum", sim?.motion?.minimumSpeed() ?: s.minimumSpeed())
            put("smooth", if (sim == null) s.smoothingStrength() else simSmoothing)
            put("reduce", (sim?.motion?.reduction() ?: s.reduction()) / 100.0)
            put("gap", BlePointReducer.progressFor(sim?.gap ?: s.bluetoothGap()))
            put("script", sim == null && options.script)
            put("jitter", sim == null && options.jitter)
            put("editable", sim == null && options.editable)
        }
        // Cache waveforms by immutable recording identity, never stream entire files.
        val entries = JSONArray()
        var changed = false
        for (i in occupied.indices) {
            val points = when {
                !occupied[i] -> null
                sim != null -> sim.slots.get(i)
                else -> s.savedLoop(i)
            }
            if (points !== originals[i]) {
                changed = true
                originals[i] = points
                previews[i] = points?.let { take ->
                    JSONArray().apply {
                        for (j in 0..55) put(take[j * take.lastIndex / 55].position)
                    }
                }
            }
            entries.put(if (points == null) JSONObject.NULL else JSONObject().apply {
                put("duration", points.last().t)
                put("name", if (sim != null) simNames[i] else prefs.getString("name$i", ""))
            })
        }
        val library = entries.toString()
        if (changed || library != lastLibrary) {
            for (i in occupied.indices) entries.optJSONObject(i)?.put("wave", previews[i])
            data.put("library", entries)
            lastLibrary = library
        }
        if (active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val frame = data.toString()
        if (!active && frame == lastFrame && !data.has("library")) return
        lastFrame = frame
        val points = history.samples()
        val latest = points.lastOrNull()?.timeMs ?: 0L
        data.put("targets", JSONArray().apply {
            if (history.hasTarget()) for (p in points) put(JSONArray().put(latest - p.timeMs).put(p.position).put(p.paused))
        })
        data.put("feedback", JSONArray().apply {
            if (data.getBoolean("measure")) for (p in history.measurements()) {
                if (p.timeMs <= latest) put(JSONArray().put(latest - p.timeMs).put(p.position))
            }
        })
        framePending = true
        web.evaluateJavascript("window.receive && window.receive(" + data.toString() + ")") {
            framePending = false
        }
    }

    override fun onRequestPermissionsResult(code: Int, requested: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, requested, results)
        if (code == 1 && hasPermissions() && visible) selectDevice()
        else showStatus("Allow Nearby devices and notifications to connect.")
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
                            if (visible && simulator == null) {
                                startForegroundService(Intent(this, ControlService::class.java))
                                control?.connect(devices[which].address)
                            }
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

}
