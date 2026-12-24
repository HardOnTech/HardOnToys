package app.handy.phone.direct

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.function.Consumer

class BleTransport {
    private val disconnected: Consumer<String>
    private val batteryChanged: Runnable
    private val revision: CompletableFuture<String> = CompletableFuture()
    @Volatile private var battery: Rpc.Battery? = null
    @Volatile private var hasBattery: Boolean = false
    @Volatile private var gatt: BluetoothGatt? = null
    private lateinit var context: Context
    private var tx: BluetoothGattCharacteristic? = null
    private var mtu: Int = 23
    private var requestId: Int = 0
    private var connection: CompletableFuture<Void>? = null
    @Volatile private var write: CompletableFuture<Void>? = null
    @Volatile private var response: CompletableFuture<ByteArray>? = null
    @Volatile private var awaitingId: Int = 0
    @Volatile private var ready: Boolean = false

    constructor(disconnected: Consumer<String>, batteryChanged: Runnable) {
        this.batteryChanged = batteryChanged
        this.disconnected = disconnected
    }

    fun battery(): Rpc.Battery? {
        return battery
    }

    fun readFirmware(): String {
        // Older FW4 devices may expose the standard BLE Firmware Revision String.
        if (
            Build.VERSION.SDK_INT >= 31 &&
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Bluetooth permission was revoked")
        }
        val client = checkNotNull(gatt)
        val info = client.getService(DEVICE_INFO)
        val fw = (if (info == null) null else info.getCharacteristic(FW_REVISION))
        if (fw != null && client.readCharacteristic(fw)) {
            val version: String = revision.get(2L, TimeUnit.SECONDS)
            if (version.isNotEmpty()) {
                return version
            }
        }
        return Rpc.firmware(call(718, ByteArray(0)))
    }

    fun readBattery() {
        hasBattery = true
        battery = Rpc.battery(Rpc.body(call(710, ByteArray(0)), 710))
    }

    fun connect(context: Context, device: BluetoothDevice) {
        this.context = context
        if (
            Build.VERSION.SDK_INT >= 31 &&
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Bluetooth connection permission is required")
        }
        connection = CompletableFuture()
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) {
            throw IllegalStateException("Could not open Bluetooth connection")
        }
        checkNotNull(connection).get(15L, TimeUnit.SECONDS)
    }

    private val callback: BluetoothGattCallback =
        object : BluetoothGattCallback() {
            override fun onConnectionStateChange(client: BluetoothGatt, status: Int, state: Int) {
                if (client !== gatt) {
                    return
                }
                if (
                    status != BluetoothGatt.GATT_SUCCESS ||
                        state == BluetoothProfile.STATE_DISCONNECTED
                ) {
                    fail("Bluetooth disconnected (status " + status + ")")
                } else if (state == BluetoothProfile.STATE_CONNECTED) {
                    if (
                        Build.VERSION.SDK_INT >= 31 &&
                            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                                PackageManager.PERMISSION_GRANTED
                    ) {
                        fail("Bluetooth permission was revoked")
                        return
                    }
                    client.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                    if (!client.requestMtu(512)) {
                        fail("Could not request Bluetooth MTU")
                    }
                }
            }

            override fun onMtuChanged(client: BluetoothGatt, value: Int, status: Int) {
                if (client !== gatt) {
                    return
                }
                if (
                    Build.VERSION.SDK_INT >= 31 &&
                        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                ) {
                    fail("Bluetooth permission was revoked")
                    return
                }
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    mtu = Math.min(value, 515)
                }
                if (mtu < 64) {
                    fail("Bluetooth MTU is too small for HSP streaming")
                    return
                }
                if (!client.discoverServices()) {
                    fail("Bluetooth service discovery failed")
                }
            }

            override fun onServicesDiscovered(client: BluetoothGatt, status: Int) {
                if (client !== gatt) {
                    return
                }
                if (
                    Build.VERSION.SDK_INT >= 31 &&
                        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                ) {
                    fail("Bluetooth permission was revoked")
                    return
                }
                val service: BluetoothGattService? = client.getService(SERVICE)
                if (status != BluetoothGatt.GATT_SUCCESS || service == null) {
                    fail("FW4 Handy2 Bluetooth service not found. Use BLE, not Legacy BLE.")
                    return
                }
                tx = service.getCharacteristic(TX)
                val rx: BluetoothGattCharacteristic? = service.getCharacteristic(RX)
                val descriptor = (if (rx == null) null else rx.getDescriptor(CCC))
                if (
                    tx == null ||
                        rx == null ||
                        descriptor == null ||
                        !client.setCharacteristicNotification(rx, true)
                ) {
                    fail("Handy2 Bluetooth characteristics are unavailable")
                    return
                }
                var queued: Boolean
                if (Build.VERSION.SDK_INT >= 33) {
                    queued =
                        client.writeDescriptor(
                            descriptor,
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE,
                        ) == BluetoothStatusCodes.SUCCESS
                } else {
                    descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    queued = client.writeDescriptor(descriptor)
                }
                if (!queued) {
                    fail("Could not enable Handy2 notifications")
                }
            }

            override fun onDescriptorWrite(
                client: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int,
            ) {
                if (client !== gatt) {
                    return
                }
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    fail("Handy2 notification subscription failed")
                } else {
                    ready = true
                    connection?.complete(null)
                }
            }

            override fun onCharacteristicRead(
                client: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                if (Build.VERSION.SDK_INT < 33) {
                    onCharacteristicRead(
                        client,
                        characteristic,
                        characteristic.getValue() ?: byteArrayOf(),
                        status,
                    )
                }
            }

            override fun onCharacteristicRead(
                client: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int,
            ) {
                if (client === gatt && FW_REVISION.equals(characteristic.getUuid())) {
                    revision.complete(
                        (if (status == BluetoothGatt.GATT_SUCCESS)
                            String(value, java.nio.charset.StandardCharsets.UTF_8).trim()
                        else "")
                    )
                }
            }

            override fun onCharacteristicWrite(
                client: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                if (client !== gatt || write == null) {
                    return
                }
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    write?.complete(null)
                } else {
                    write?.completeExceptionally(
                        IllegalStateException("Bluetooth write failed: " + status)
                    )
                }
            }

            override fun onCharacteristicChanged(
                client: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (client === gatt) {
                    receive(value)
                }
            }

            override fun onCharacteristicChanged(
                client: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
            ) {
                if (Build.VERSION.SDK_INT < 33 && client === gatt) {
                    characteristic.getValue()?.let(::receive)
                }
            }
        }

    private fun receive(bytes: ByteArray) {
        try {
            val reply: ByteArray = Rpc.body(bytes, 4)
            if (
                reply.size > 0 && Rpc.value(reply, 1) == (awaitingId).toLong() && response != null
            ) {
                response?.complete(reply)
            } else if (Rpc.value(bytes, 1) == 4L) {
                val notification: ByteArray = Rpc.body(bytes, 5)
                for (field in Rpc.fields(notification)) {
                    if (field.number == 705 && hasBattery) {
                        try {
                            val next = Rpc.battery(field.bytes)
                            if (next != null && !next.equals(battery)) {
                                battery = next
                                batteryChanged.run()
                            }
                        } catch (error: RuntimeException) {
                            android.util.Log.w("HandyDirect", "Battery update unavailable", error)
                        }
                    }
                    if (
                        field.number == 706 ||
                            field.number == 707 ||
                            field.number == 1000 ||
                            field.number == 1002 ||
                            field.number == 1004
                    ) {
                        fail(
                            "Handy2 reported a safety event (" +
                                field.number +
                                "). Use device Stop and check it."
                        )
                        return
                    }
                }
            }
        } catch (error: RuntimeException) {
            fail("Invalid Handy2 Bluetooth response: " + error.message)
        }
    }

    fun sliderState(): ByteArray {
        return call(842, ByteArray(0), 300)
    }

    fun call(method: Int, body: ByteArray): ByteArray {
        return call(method, body, 2000)
    }

    private fun call(method: Int, body: ByteArray, replyTimeoutMs: Int): ByteArray {
        if (!ready) {
            throw IllegalStateException("Bluetooth is not ready")
        }
        if (
            Build.VERSION.SDK_INT >= 31 &&
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Bluetooth permission was revoked")
        }
        val id: Int = ++requestId
        val bytes: ByteArray = Rpc.request(id, method, body)
        if (bytes.size > Math.min(512, mtu - 3)) {
            throw IllegalStateException("Bluetooth message exceeds negotiated MTU")
        }
        val client = checkNotNull(gatt)
        val characteristic = checkNotNull(tx)
        awaitingId = id
        val reply: CompletableFuture<ByteArray> = CompletableFuture()
        val written: CompletableFuture<Void> = CompletableFuture()
        response = reply
        write = written
        var queued: Boolean
        if (Build.VERSION.SDK_INT >= 33) {
            queued =
                client.writeCharacteristic(
                    characteristic,
                    bytes,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                ) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            characteristic.setValue(bytes)
            queued = client.writeCharacteristic(characteristic)
        }
        if (!queued) {
            response = null
            write = null
            throw IllegalStateException("Bluetooth rejected the write")
        }
        try {
            try {
                written.get(2L, TimeUnit.SECONDS)
            } catch (error: TimeoutException) {
                throw IllegalStateException(
                    "Bluetooth write timed out for request " + method,
                    error,
                )
            }
            var result: ByteArray
            try {
                result = reply.get((replyTimeoutMs).toLong(), TimeUnit.MILLISECONDS)
            } catch (error: TimeoutException) {
                throw IllegalStateException(
                    "Handy2 response timed out for request " + method,
                    error,
                )
            }
            Rpc.validateResponse(result, method)
            return result
        } finally {
            response = null
            write = null
        }
    }

    fun maxPayload(): Int {
        return Math.min(512, mtu - 3)
    }

    fun ready(): Boolean {
        return ready
    }

    private fun fail(reason: String) {
        ready = false
        val error = IllegalStateException(reason)
        connection?.completeExceptionally(error)
        if (write != null) {
            write?.completeExceptionally(error)
        }
        if (response != null) {
            response?.completeExceptionally(error)
        }
        disconnected.accept(reason)
    }

    fun close() {
        ready = false
        val previous = gatt
        gatt = null
        if (previous != null) {
            if (
                Build.VERSION.SDK_INT >= 31 &&
                    context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                        PackageManager.PERMISSION_GRANTED
            ) {
                Log.e("HandyDirect", "Bluetooth permission revoked; connection cleanup unavailable")
                disconnected.accept("Bluetooth permission revoked; use the device Stop button")
                return
            }
            previous.disconnect()
            previous.close()
        }
    }

    companion object {
        val SERVICE: UUID = UUID.fromString("77834d26-40f7-11ee-be56-0242ac120002")
        private val TX: UUID = UUID.fromString("77835032-40f7-11ee-be56-0242ac120002")
        private val RX: UUID = UUID.fromString("77835410-40f7-11ee-be56-0242ac120002")
        private val CCC: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val DEVICE_INFO: UUID = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")
        private val FW_REVISION: UUID = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb")
    }
}
