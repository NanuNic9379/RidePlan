package io.github.nanunic9379.rideplan

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.live.NearbyAdvert
import io.github.nanunic9379.rideplan.live.NearbyRadio
import io.github.nanunic9379.rideplan.live.NearbyState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import java.util.UUID

/**
 * Bluetooth LE for group positions between nearby bikes (#201).
 *
 * - Broadcasts one frame at a time as a non-connectable, non-scannable extended advertisement
 *   (Bluetooth 5, Android 8+): service data under the group's rotating 128-bit topic id. No device
 *   name, no TX power, no connection. The stack uses a random private address; the advertising set
 *   is started again whenever the service id rotates, so the address changes with it.
 * - Listens with a scan filtered on the current service ids (filtered scans also run with the
 *   screen off inside the navigation service), legacy and extended advertisements, every PHY.
 * - Hands over only the service id and data of a complete advertisement: never the address, the
 *   signal strength or anything else, and logs nothing.
 *
 * Android 12+ asks for "nearby devices" (BLUETOOTH_SCAN with neverForLocation, BLUETOOTH_ADVERTISE);
 * BLUETOOTH_CONNECT is not needed since nothing connects and the device name is never read. Before
 * Android 12 scanning needs the location permission, which navigation already holds.
 */
class AndroidNearbyRadio(context: Context) : NearbyRadio {
    private val app = context.applicationContext
    private val adapter: BluetoothAdapter? get() = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val mutableState = MutableStateFlow(compute())
    override val state: StateFlow<NearbyState> = mutableState.asStateFlow()

    private val lock = Any()
    private var callback: AdvertisingSetCallback? = null
    private var set: AdvertisingSet? = null
    private var serviceId: ByteArray? = null
    /** The newest data while the set is still starting, applied once it runs. */
    private var pending: AdvertiseData? = null

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) != BluetoothAdapter.STATE_ON) {
                    // The stack drops every advertising set when Bluetooth goes off.
                    synchronized(lock) { forget() }
                }
                refresh()
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun hasPermission(): Boolean = PERMISSIONS.all {
        ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Reads the state again, e.g. after the permission dialog. */
    fun refresh() {
        mutableState.value = compute()
    }

    private fun compute(): NearbyState {
        val a = adapter ?: return NearbyState.UNSUPPORTED
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) return NearbyState.UNSUPPORTED
        if (!hasPermission()) return NearbyState.NO_PERMISSION
        if (!a.isEnabled) return NearbyState.BLUETOOTH_OFF
        // Known only while Bluetooth is on.
        if (!a.isLeExtendedAdvertisingSupported || a.leMaximumAdvertisingDataLength < MAX_ADVERTISEMENT) return NearbyState.UNSUPPORTED
        return NearbyState.READY
    }

    @SuppressLint("MissingPermission")
    override fun advertise(serviceId: ByteArray, data: ByteArray) {
        refresh()
        if (state.value != NearbyState.READY) return
        val advertiser = adapter?.bluetoothLeAdvertiser ?: return
        val ad = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceData(ParcelUuid(uuidOf(serviceId)), data)
            .build()
        synchronized(lock) {
            if (callback != null && this.serviceId.contentEquals(serviceId)) {
                val running = set
                if (running == null) pending = ad
                else runCatching { running.setAdvertisingData(ad) }
                return
            }
            stopLocked()
            this.serviceId = serviceId.copyOf()
            val cb = object : AdvertisingSetCallback() {
                override fun onAdvertisingSetStarted(advertisingSet: AdvertisingSet?, txPower: Int, status: Int) {
                    synchronized(lock) {
                        if (callback !== this) {
                            // Stopped or replaced while starting.
                            runCatching { advertiser.stopAdvertisingSet(this) }
                            return
                        }
                        if (status != ADVERTISE_SUCCESS || advertisingSet == null) {
                            forget()
                            return
                        }
                        set = advertisingSet
                        pending?.let { runCatching { advertisingSet.setAdvertisingData(it) } }
                        pending = null
                    }
                }
            }
            callback = cb
            val started = runCatching { advertiser.startAdvertisingSet(PARAMETERS, ad, null, null, null, cb) }.isSuccess
            if (!started) forget()
        }
    }

    override fun stopAdvertising() = synchronized(lock) { stopLocked() }

    @SuppressLint("MissingPermission")
    private fun stopLocked() {
        val cb = callback ?: return
        runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertisingSet(cb) }
        forget()
    }

    private fun forget() {
        callback = null
        set = null
        serviceId = null
        pending = null
    }

    /** Scans while Bluetooth is usable; stops when it goes off and starts again when it is back. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun listen(serviceIds: List<ByteArray>): Flow<NearbyAdvert> =
        state.flatMapLatest { if (it == NearbyState.READY && serviceIds.isNotEmpty()) scan(serviceIds) else emptyFlow() }

    @SuppressLint("MissingPermission")
    private fun scan(serviceIds: List<ByteArray>): Flow<NearbyAdvert> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close()
            return@callbackFlow
        }
        val uuids = serviceIds.map { ParcelUuid(uuidOf(it)) }
        val filters = uuids.map { ScanFilter.Builder().setServiceData(it, ByteArray(0)).build() }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .setLegacy(false)
            .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
            .build()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = deliver(result)

            override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::deliver)

            private fun deliver(result: ScanResult) {
                if (result.dataStatus != ScanResult.DATA_COMPLETE) return
                val record = result.scanRecord ?: return
                for ((i, uuid) in uuids.withIndex()) {
                    record.getServiceData(uuid)?.let { trySend(NearbyAdvert(serviceIds[i], it)) }
                }
            }
        }
        val started = runCatching { scanner.startScan(filters, settings, cb) }.isSuccess
        if (!started) {
            close()
            return@callbackFlow
        }
        awaitClose { runCatching { scanner.stopScan(cb) } }
    }

    companion object {
        /** What "Riders nearby over Bluetooth" asks for when turned on. */
        val PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE)
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

        /** Bytes of the largest advertisement: service data header (2), 128-bit id (16), frame (164). */
        private const val MAX_ADVERTISEMENT = 2 + 16 + NearbyRadio.MAX_FRAME_BYTES

        /**
         * Extended, neither connectable nor scannable, about four times a second (INTERVAL_MEDIUM,
         * 250 ms) at high power for the 50 m between bikes; 1M PHY for every Bluetooth 5 phone.
         */
        private val PARAMETERS: AdvertisingSetParameters = AdvertisingSetParameters.Builder()
            .setLegacyMode(false)
            .setConnectable(false)
            .setScannable(false)
            .setInterval(AdvertisingSetParameters.INTERVAL_MEDIUM)
            .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH)
            .setPrimaryPhy(BluetoothDevice.PHY_LE_1M)
            .setSecondaryPhy(BluetoothDevice.PHY_LE_1M)
            .build()

        private fun uuidOf(id: ByteArray): UUID {
            var msb = 0L
            var lsb = 0L
            for (i in 0 until 8) msb = (msb shl 8) or (id[i].toLong() and 0xFF)
            for (i in 8 until 16) lsb = (lsb shl 8) or (id[i].toLong() and 0xFF)
            return UUID(msb, lsb)
        }
    }
}
