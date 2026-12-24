package app.handy.phone.direct;

import android.Manifest;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

public final class BleTransport {
    public static final UUID SERVICE = UUID.fromString("77834d26-40f7-11ee-be56-0242ac120002");
    private static final UUID TX = UUID.fromString("77835032-40f7-11ee-be56-0242ac120002");
    private static final UUID RX = UUID.fromString("77835410-40f7-11ee-be56-0242ac120002");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Consumer<String> disconnected;
    private final Runnable batteryChanged;
    private static final UUID DEVICE_INFO = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb");
    private static final UUID FW_REVISION = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb");
    private final CompletableFuture<String> revision = new CompletableFuture<>();
    private volatile Rpc.Battery battery;
    private volatile boolean hasBattery;
    private volatile BluetoothGatt gatt;
    private Context context;
    private BluetoothGattCharacteristic tx;
    private int mtu = 23;
    private int requestId;
    private CompletableFuture<Void> connection;
    private volatile CompletableFuture<Void> write;
    private volatile CompletableFuture<byte[]> response;
    private volatile int awaitingId;
    private volatile boolean ready;

    public BleTransport(Consumer<String> disconnected, Runnable batteryChanged) {
        this.batteryChanged = batteryChanged;
        this.disconnected = disconnected;
    }

    Rpc.Battery battery() { return battery; }

    String readFirmware() throws Exception {
        // Older FW4 devices may expose the standard BLE Firmware Revision String.
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("Bluetooth permission was revoked");
        }
        BluetoothGattService info = gatt.getService(DEVICE_INFO);
        BluetoothGattCharacteristic fw = info == null ? null : info.getCharacteristic(FW_REVISION);
        if (fw != null && gatt.readCharacteristic(fw)) {
            String version = revision.get(2, TimeUnit.SECONDS);
            if (!version.isEmpty()) return version;
        }
        return Rpc.firmware(call(718, new byte[0]));
    }

    void readBattery() throws Exception {
        hasBattery = true;
        battery = Rpc.battery(Rpc.body(call(710, new byte[0]), 710));
    }

    public void connect(
        Context context,
        BluetoothDevice device
    ) throws Exception {
        this.context = context;
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("Bluetooth connection permission is required");
        }
        connection = new CompletableFuture<>();
        gatt = device.connectGatt(
            context,
            false,
            callback,
            BluetoothDevice.TRANSPORT_LE
        );
        if (gatt == null) throw new IllegalStateException("Could not open Bluetooth connection");
        connection.get(
            15,
            TimeUnit.SECONDS
        );
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(
            BluetoothGatt client,
            int status,
            int state
        ) {
            if (client != gatt) return;
            if (status != BluetoothGatt.GATT_SUCCESS || state == BluetoothProfile.STATE_DISCONNECTED) {
                fail("Bluetooth disconnected (status " + status + ")");
            } else if (state == BluetoothProfile.STATE_CONNECTED) {
                if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    fail("Bluetooth permission was revoked");
                    return;
                }
                client.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
                if (!client.requestMtu(512)) fail("Could not request Bluetooth MTU");
            }
        }

        @Override
        public void onMtuChanged(
            BluetoothGatt client,
            int value,
            int status
        ) {
            if (client != gatt) return;
            if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                fail("Bluetooth permission was revoked");
                return;
            }
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = Math.min(
                value,
                515
            );
            if (mtu < 64) {
                fail("Bluetooth MTU is too small for HSP streaming");
                return;
            }
            if (!client.discoverServices()) fail("Bluetooth service discovery failed");
        }

        @Override
        public void onServicesDiscovered(
            BluetoothGatt client,
            int status
        ) {
            if (client != gatt) return;
            if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                fail("Bluetooth permission was revoked");
                return;
            }
            BluetoothGattService service = client.getService(SERVICE);
            if (status != BluetoothGatt.GATT_SUCCESS || service == null) {
                fail("FW4 Handy Bluetooth service not found. Use BLE, not Legacy BLE.");
                return;
            }
            tx = service.getCharacteristic(TX);
            BluetoothGattCharacteristic rx = service.getCharacteristic(RX);
            BluetoothGattDescriptor descriptor = rx == null ? null : rx.getDescriptor(CCC);
            if (tx == null || rx == null || descriptor == null || !client.setCharacteristicNotification(
                rx,
                true
            )) {
                fail("Handy Bluetooth characteristics are unavailable");
                return;
            }
            boolean queued;
            if (Build.VERSION.SDK_INT >= 33) {
                queued = client.writeDescriptor(
                    descriptor,
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                ) == BluetoothStatusCodes.SUCCESS;
            } else {
                descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                queued = client.writeDescriptor(descriptor);
            }
            if (!queued) fail("Could not enable Handy notifications");
        }

        @Override
        public void onDescriptorWrite(
            BluetoothGatt client,
            BluetoothGattDescriptor descriptor,
            int status
        ) {
            if (client != gatt) return;
            if (status != BluetoothGatt.GATT_SUCCESS) {
                fail("Handy notification subscription failed");
            } else {
                ready = true;
                connection.complete(null);
            }
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt client, BluetoothGattCharacteristic characteristic, int status) {
            if (Build.VERSION.SDK_INT < 33) onCharacteristicRead(client, characteristic, characteristic.getValue(), status);
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt client, BluetoothGattCharacteristic characteristic, byte[] value, int status) {
            if (client == gatt && FW_REVISION.equals(characteristic.getUuid())) {
                revision.complete(status == BluetoothGatt.GATT_SUCCESS && value != null
                    ? new String(value, java.nio.charset.StandardCharsets.UTF_8).trim() : "");
            }
        }

        @Override
        public void onCharacteristicWrite(
            BluetoothGatt client,
            BluetoothGattCharacteristic characteristic,
            int status
        ) {
            if (client != gatt || write == null) return;
            if (status == BluetoothGatt.GATT_SUCCESS) write.complete(null);
            else write.completeExceptionally(new IllegalStateException("Bluetooth write failed: " + status));
        }

        @Override
        public void onCharacteristicChanged(
            BluetoothGatt client,
            BluetoothGattCharacteristic characteristic,
            byte[] value
        ) {
            if (client == gatt) receive(value);
        }

        @Override
        public void onCharacteristicChanged(
            BluetoothGatt client,
            BluetoothGattCharacteristic characteristic
        ) {
            if (Build.VERSION.SDK_INT < 33 && client == gatt) receive(characteristic.getValue());
        }
    };

    private void receive(byte[] bytes) {
        try {
            byte[] reply = Rpc.body(
                bytes,
                4
            );
            if (reply.length > 0 && Rpc.value(
                reply,
                1
            ) == awaitingId && response != null) {
                response.complete(reply);
            } else if (Rpc.value(
                bytes,
                1
            ) == 4) {
                byte[] notification = Rpc.body(
                    bytes,
                    5
                );
                for (Rpc.Field field : Rpc.fields(notification)) {
                    if (field.number() == 705 && hasBattery) {
                        try {
                            Rpc.Battery next = Rpc.battery(field.bytes());
                            if (next != null && !next.equals(battery)) {
                                battery = next;
                                batteryChanged.run();
                            }
                        } catch (RuntimeException error) {
                            android.util.Log.w("HandyDirect", "Battery update unavailable", error);
                        }
                    }
                    if (field.number() == 706 || field.number() == 707 || field.number() == 1000
                        || field.number() == 1002 || field.number() == 1004) {
                        fail("Handy reported a safety event (" + field.number() + "). Use device Stop and check it.");
                        return;
                    }
                }
            }
        } catch (RuntimeException error) {
            fail("Invalid Handy Bluetooth response: " + error.getMessage());
        }
    }

    double measuredPosition() throws Exception {
        return Rpc.sliderPosition(call(842, new byte[0], 90));
    }

    public byte[] call(int method, byte[] body) throws Exception {
        return call(method, body, 2000);
    }

    private byte[] call(
        int method,
        byte[] body,
        int replyTimeoutMs
    ) throws Exception {
        if (!ready) throw new IllegalStateException("Bluetooth is not ready");
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("Bluetooth permission was revoked");
        }
        int id = ++requestId;
        byte[] bytes = Rpc.request(
            id,
            method,
            body
        );
        if (bytes.length > Math.min(
            512,
            mtu - 3
        )) throw new IllegalStateException("Bluetooth message exceeds negotiated MTU");
        awaitingId = id;
        CompletableFuture<byte[]> reply = new CompletableFuture<>();
        CompletableFuture<Void> written = new CompletableFuture<>();
        response = reply;
        write = written;
        boolean queued;
        if (Build.VERSION.SDK_INT >= 33) {
            queued = gatt.writeCharacteristic(
                tx,
                bytes,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ) == BluetoothStatusCodes.SUCCESS;
        } else {
            tx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            tx.setValue(bytes);
            queued = gatt.writeCharacteristic(tx);
        }
        if (!queued) {
            response = null;
            write = null;
            throw new IllegalStateException("Bluetooth rejected the write");
        }
        try {
            try {
                written.get(
                    2,
                    TimeUnit.SECONDS
                );
            } catch (TimeoutException error) {
                throw new IllegalStateException("Bluetooth write timed out for request " + method, error);
            }
            byte[] result;
            try {
                result = reply.get(replyTimeoutMs, TimeUnit.MILLISECONDS);
            } catch (TimeoutException error) {
                throw new IllegalStateException("Handy response timed out for request " + method, error);
            }
            Rpc.validateResponse(
                result,
                method
            );
            return result;
        } finally {
            response = null;
            write = null;
        }
    }

    public int maxPayload() { return Math.min(
        512,
        mtu - 3
    ); }
    public boolean ready() { return ready; }

    private void fail(String reason) {
        ready = false;
        IllegalStateException error = new IllegalStateException(reason);
        if (connection != null) connection.completeExceptionally(error);
        if (write != null) write.completeExceptionally(error);
        if (response != null) response.completeExceptionally(error);
        disconnected.accept(reason);
    }

    public void close() {
        ready = false;
        BluetoothGatt previous = gatt;
        gatt = null;
        if (previous != null) {
            if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                Log.e(
                    "HandyDirect",
                    "Bluetooth permission revoked; connection cleanup unavailable"
                );
                disconnected.accept("Bluetooth permission revoked; use the device Stop button");
                return;
            }
            previous.disconnect();
            previous.close();
        }
    }
}
