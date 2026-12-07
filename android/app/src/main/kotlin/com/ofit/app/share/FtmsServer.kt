package com.ofit.app.share

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelUuid
import android.util.Log
import com.ofit.protocol.Ftms
import com.ofit.protocol.FtmsBroadcast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Makes this tablet show up in Zwift, Kinomap and other apps as a Bluetooth treadmill.
 *
 * TELEMETRY ONLY: there is no control point, so nothing on the other end can set the belt speed
 * or incline. Adapted from the STRIDE project's console app (github.com/keranm/strideApp,
 * Apache-2.0, copyright The Idea Works); the frame encoding lives in [FtmsBroadcast].
 *
 * Lessons carried over from STRIDE: send on our own clock (a gap makes clients decay to zero),
 * notify five times a second (a weak link needs more packets, not fewer), keep advertising after
 * a client connects (Android stops a connectable advertisement once accepted), and queue service
 * registration.
 */
@SuppressLint("MissingPermission") // The caller checks BLUETOOTH_ADVERTISE and BLUETOOTH_CONNECT first.
class FtmsServer(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter = manager?.adapter
    private val namePrefs = appContext.getSharedPreferences("ofit_ftms", Context.MODE_PRIVATE)

    private var server: BluetoothGattServer? = null
    private var data: BluetoothGattCharacteristic? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var originalName: String? = null
    private val subscribers = LinkedHashSet<BluetoothDevice>()
    private val thread = HandlerThread("ofit-ftms").apply { start() }
    private val handler = Handler(thread.looper)

    @Volatile private var latest = FtmsBroadcast.Telemetry(null, null, null, null, null, null)
    @Volatile private var running = false

    private val _status = MutableStateFlow(Status.OFF)
    /** What the settings screen shows. */
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _listeners = MutableStateFlow(0)
    /** How many apps are subscribed right now. */
    val listeners: StateFlow<Int> = _listeners.asStateFlow()

    enum class Status { OFF, ON, UNSUPPORTED, BLUETOOTH_OFF, FAILED }

    /** Hand over the newest numbers; they are sent on the next tick. */
    fun update(t: FtmsBroadcast.Telemetry) { latest = t }

    private val tick = object : Runnable {
        override fun run() {
            try {
                if (running) send()
            } catch (e: Exception) {
                Log.w(TAG, "frame failed: ${e.message}")
            } finally {
                // Always reschedule: a throw above must not silence the clock.
                if (running) handler.postDelayed(this, NOTIFY_EVERY_MS)
            }
        }
    }

    fun start() {
        if (running) return
        val a = adapter ?: run { _status.value = Status.UNSUPPORTED; return }
        if (!a.isEnabled) { _status.value = Status.BLUETOOTH_OFF; return }
        if (!a.isMultipleAdvertisementSupported) {
            Log.i(TAG, "this radio cannot advertise")
            _status.value = Status.UNSUPPORTED
            return
        }
        val srv = manager?.openGattServer(appContext, callback) ?: run { _status.value = Status.FAILED; return }
        server = srv

        val feature = BluetoothGattCharacteristic(
            uuid(Ftms.FEATURE), BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ,
        ).apply { value = FtmsBroadcast.featureBytes() }
        val treadmill = BluetoothGattCharacteristic(uuid(Ftms.TREADMILL_DATA), BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0).apply {
            addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        }
        data = treadmill
        val service = BluetoothGattService(uuid(Ftms.SERVICE), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(feature)
        service.addCharacteristic(treadmill)
        srv.addService(service)

        running = true
        advertise(a)
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, NOTIFY_EVERY_MS)
        _status.value = Status.ON
    }

    private fun advertise(a: android.bluetooth.BluetoothAdapter) {
        // The name rides in the scan response; the advertisement itself is full.
        try {
            // Remember the tablet's own name across restarts: an app killed while sharing (an
            // update, say) must still be able to give it back later.
            if (originalName == null) {
                val saved = namePrefs.getString(KEY_ORIGINAL_NAME, null)
                originalName = saved ?: a.name?.takeIf { it != DEVICE_NAME }
                if (saved == null) originalName?.let { namePrefs.edit().putString(KEY_ORIGINAL_NAME, it).apply() }
            }
            if (a.name != DEVICE_NAME) a.name = DEVICE_NAME
        } catch (e: Exception) {
            Log.w(TAG, "could not rename the adapter: ${e.message}")
        }
        val adv = a.bluetoothLeAdvertiser ?: run { _status.value = Status.FAILED; return }
        advertiser = adv
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val payload = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(uuid(Ftms.SERVICE)))
            .addServiceData(ParcelUuid(uuid(Ftms.SERVICE)), FtmsBroadcast.SERVICE_DATA)
            .build()
        val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(true).build()
        adv.startAdvertising(settings, payload, scanResponse, advertiseCallback)
    }

    private fun restartAdvertising() {
        val a = adapter ?: return
        if (!running || !a.isEnabled) return
        try { advertiser?.stopAdvertising(advertiseCallback) } catch (_: Exception) { }
        try { advertise(a) } catch (e: Exception) { Log.w(TAG, "could not resume advertising: ${e.message}") }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) { Log.i(TAG, "advertising as a treadmill") }
        override fun onStartFailure(errorCode: Int) {
            Log.w(TAG, "advertising refused (error $errorCode)")
            _status.value = Status.FAILED
        }
    }

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                synchronized(subscribers) { subscribers.remove(device); _listeners.value = subscribers.size }
                Log.i(TAG, "${device.address} disconnected (status $status)")
            } else if (newState == BluetoothGatt.STATE_CONNECTED) {
                Log.i(TAG, "${device.address} connected")
            }
            // Android stops a connectable advertisement once a client connects; put it back.
            restartAdvertising()
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, c: BluetoothGattCharacteristic) {
            val value = c.value ?: ByteArray(0)
            server?.sendResponse(
                device, requestId, BluetoothGatt.GATT_SUCCESS, offset,
                if (offset < value.size) value.copyOfRange(offset, value.size) else ByteArray(0),
            )
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, d: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (d.uuid == CCCD) {
                val on = value.isNotEmpty() && value[0].toInt() != 0
                synchronized(subscribers) {
                    if (on) subscribers.add(device) else subscribers.remove(device)
                    _listeners.value = subscribers.size
                }
                Log.i(TAG, "${device.address} ${if (on) "subscribed" else "unsubscribed"}")
            }
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
        }

        override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, d: BluetoothGattDescriptor) {
            val on = synchronized(subscribers) { subscribers.contains(device) }
            server?.sendResponse(
                device, requestId, BluetoothGatt.GATT_SUCCESS, offset,
                if (on) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE,
            )
        }
    }

    private fun send() {
        val srv = server ?: return
        val c = data ?: return
        val who = synchronized(subscribers) { subscribers.toList() }
        if (who.isEmpty()) return
        c.value = FtmsBroadcast.treadmillData(latest)
        for (d in who) {
            try { srv.notifyCharacteristicChanged(d, c, false) } catch (e: Exception) { Log.w(TAG, "notify failed: ${e.message}") }
        }
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        try { advertiser?.stopAdvertising(advertiseCallback) } catch (_: Exception) { }
        synchronized(subscribers) { subscribers.clear(); _listeners.value = 0 }
        try { server?.close() } catch (_: Exception) { }
        server = null
        data = null
        // Give the tablet its own Bluetooth name back.
        val restore = originalName ?: namePrefs.getString(KEY_ORIGINAL_NAME, null)
        try {
            if (restore != null && adapter?.name != restore) adapter?.name = restore
            namePrefs.edit().remove(KEY_ORIGINAL_NAME).apply()
        } catch (_: Exception) { }
        originalName = null
        if (_status.value == Status.ON) _status.value = Status.OFF
    }

    companion object {
        private const val TAG = "ofit-ftms"
        const val DEVICE_NAME = "OpenFit Treadmill"
        private const val NOTIFY_EVERY_MS = 200L
        private const val KEY_ORIGINAL_NAME = "original_adapter_name"
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private fun uuid(s: String): UUID = UUID.fromString(s)
    }
}
