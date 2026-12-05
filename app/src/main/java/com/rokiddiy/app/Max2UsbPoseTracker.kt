package com.rokiddiy.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Experimental, read-only USB input for the Rokid Max 2 IMU. */
class Max2UsbPoseTracker(context: Context) : HeadPoseSource {
    enum class Attempt { STARTED, PERMISSION_PENDING, DEVICE_NOT_FOUND, FAILED }

    data class Status(
        val message: String,
        val running: Boolean = false,
        val pending: Boolean = false,
        val permissionDenied: Boolean = false,
        val failed: Boolean = false
    )

    data class ModeResult(val success: Boolean, val message: String)

    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var poseListener: ((HeadPose) -> Unit)? = null
    private var statusListener: ((Status) -> Unit)? = null
    private var permissionReceiverRegistered = false
    private var usbConnection: UsbDeviceConnection? = null
    private var claimedInterface: UsbInterface? = null
    private val modeLock = Any()
    private var displayModeBeforeSbs: Int? = null
    @Volatile private var readerThread: Thread? = null

    @Volatile
    override var isRunning: Boolean = false
        private set

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_USB_PERMISSION) return
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            } ?: return

            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                if (openAndRead(device)) {
                    emitStatus(Status("Max 2 erkannt · USB-IMU aktiv. Gyro-Vorschau, Hardware-Kalibrierung offen.", running = true))
                }
            } else {
                emitStatus(Status("USB-Freigabe für die Max 2 wurde abgelehnt.", permissionDenied = true))
            }
        }
    }

    override fun start(onPoseChanged: (HeadPose) -> Unit): Boolean =
        startWithStatus(onPoseChanged) {} == Attempt.STARTED

    fun startWithStatus(onPoseChanged: (HeadPose) -> Unit, onStatus: (Status) -> Unit): Attempt {
        if (isRunning) return Attempt.STARTED
        poseListener = onPoseChanged
        statusListener = onStatus

        val device = usbManager.deviceList.values.firstOrNull(::isMax2)
            ?: return Attempt.DEVICE_NOT_FOUND

        if (!usbManager.hasPermission(device)) {
            registerPermissionReceiver()
            val permissionIntent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            usbManager.requestPermission(device, PendingIntent.getBroadcast(appContext, 0, permissionIntent, flags))
            emitStatus(Status("Max 2 gefunden · Bitte die USB-Freigabe auf dem Handy bestätigen.", pending = true))
            return Attempt.PERMISSION_PENDING
        }

        return if (openAndRead(device)) {
            emitStatus(Status("Max 2 erkannt · USB-IMU aktiv. Gyro-Vorschau, Hardware-Kalibrierung offen.", running = true))
            Attempt.STARTED
        } else {
            Attempt.FAILED
        }
    }

    override fun stop() {
        isRunning = false
        readerThread?.interrupt()
        readerThread = null
        synchronized(modeLock) {
            val (connection, usbInterface) = synchronized(this) {
                val oldConnection = usbConnection
                val oldInterface = claimedInterface
                usbConnection = null
                claimedInterface = null
                oldConnection to oldInterface
            }
            if (connection != null) {
                restoreDisplayMode(connection)
                if (usbInterface != null) runCatching { connection.releaseInterface(usbInterface) }
                runCatching { connection.close() }
            }
        }
        unregisterPermissionReceiver()
        poseListener = null
        statusListener = null
    }

    override fun recenter() {
        estimator.reset()
    }

    /** Manually selects 1200p/60 SBS and restores the mode that was active before the change. */
    fun setSbsMode(enabled: Boolean, onResult: (ModeResult) -> Unit) {
        val connection = synchronized(this) { usbConnection.takeIf { isRunning } }
        if (connection == null) {
            mainHandler.post { onResult(ModeResult(false, "Zuerst die Max 2 per USB verbinden und freigeben.")) }
            return
        }
        Thread({
            val result = try {
                synchronized(modeLock) {
                    val stillConnected = synchronized(this) { usbConnection === connection && isRunning }
                    if (!stillConnected) {
                        ModeResult(false, "Die USB-Verbindung zur Max 2 ist nicht mehr aktiv.")
                    } else if (enabled) {
                        enableSbsMode(connection)
                    } else {
                        disableSbsMode(connection)
                    }
                }
            } catch (error: Exception) {
                ModeResult(false, error.message ?: "Der Brillenmodus ließ sich nicht ändern.")
            }
            mainHandler.post { onResult(result) }
        }, "Rokid Max 2 display mode").apply { isDaemon = true }.start()
    }

    private fun enableSbsMode(connection: UsbDeviceConnection): ModeResult {
        val previous = displayModeBeforeSbs ?: readDisplayMode(connection)
            ?: return ModeResult(false, "Der aktuelle Brillenmodus ließ sich nicht auslesen; nichts wurde geändert.")
        if (displayModeBeforeSbs == null) displayModeBeforeSbs = previous

        val requestAccepted = writeDisplayMode(connection, MODE_SBS_1200_60)
        val current = readDisplayMode(connection)
        if (requestAccepted && current == MODE_SBS_1200_60) {
            return ModeResult(true, "Max 2 bestätigt SBS 1200p/60. Android kann die externe Auflösung neu aushandeln.")
        }

        writeDisplayMode(connection, previous)
        val restored = readDisplayMode(connection) == previous
        if (restored) displayModeBeforeSbs = null
        return ModeResult(false, if (restored) {
            "Die Max 2 hat den SBS-Modus nicht bestätigt; der vorherige Anzeigemodus wurde wiederhergestellt."
        } else {
            "SBS wurde nicht bestätigt und die Rückstellung ließ sich nicht verifizieren. Trenne und verbinde die Brille erneut."
        })
    }

    private fun disableSbsMode(connection: UsbDeviceConnection): ModeResult {
        val previous = displayModeBeforeSbs
            ?: return ModeResult(false, "Für diese Sitzung ist kein vorheriger Brillenmodus gespeichert.")
        val requestAccepted = writeDisplayMode(connection, previous)
        val restored = requestAccepted && readDisplayMode(connection) == previous
        if (restored) {
            displayModeBeforeSbs = null
            return ModeResult(true, "Der vorherige Brillenmodus wurde wiederhergestellt.")
        }
        return ModeResult(false, "Die Rückstellung wurde nicht bestätigt. Trenne und verbinde die Brille erneut.")
    }

    private fun restoreDisplayMode(connection: UsbDeviceConnection) {
        val previous = displayModeBeforeSbs ?: return
        runCatching { writeDisplayMode(connection, previous) && readDisplayMode(connection) == previous }
        displayModeBeforeSbs = null
    }

    private fun readDisplayMode(connection: UsbDeviceConnection): Int? {
        val buffer = ByteArray(DISPLAY_MODE_PACKET_SIZE)
        val count = connection.controlTransfer(
            REQUEST_TYPE_VENDOR_IN,
            REQUEST_GET_DISPLAY,
            0,
            INDEX_DISPLAY,
            buffer,
            buffer.size,
            CONTROL_TIMEOUT_MS
        )
        return if (count >= 2) buffer[1].toInt() and 0xff else null
    }

    private fun writeDisplayMode(connection: UsbDeviceConnection, mode: Int): Boolean =
        connection.controlTransfer(
            REQUEST_TYPE_VENDOR_OUT,
            REQUEST_SET_DISPLAY,
            mode,
            INDEX_DISPLAY,
            byteArrayOf(0),
            1,
            CONTROL_TIMEOUT_MS
        ) >= 0

    private val estimator = GyroPoseEstimator()

    private fun openAndRead(device: UsbDevice): Boolean {
        if (isRunning) return true
        val candidate = findImuEndpoint(device)
        if (candidate == null) {
            emitStatus(Status("Die Max 2 wurde erkannt, aber kein lesbarer IMU-Endpunkt gefunden.", failed = true))
            return false
        }

        val (usbInterface, endpoint) = candidate
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            emitStatus(Status("Android konnte die USB-Verbindung zur Max 2 nicht öffnen.", failed = true))
            return false
        }
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            emitStatus(Status("Android konnte den USB-Sensorzugriff nicht übernehmen.", failed = true))
            return false
        }

        synchronized(this) {
            if (isRunning) {
                connection.releaseInterface(usbInterface)
                connection.close()
                return true
            }
            usbConnection = connection
            claimedInterface = usbInterface
            isRunning = true
        }

        val reader = Thread({ readImu(connection, usbInterface, endpoint) }, "Rokid Max 2 IMU").apply {
            isDaemon = true
        }
        readerThread = reader
        reader.start()
        return true
    }

    private fun readImu(connection: UsbDeviceConnection, usbInterface: UsbInterface, endpoint: UsbEndpoint) {
        val parser = Max2ImuPacketParser()
        val buffer = ByteArray(maxOf(64, endpoint.maxPacketSize))
        var lastValidPacketAt = SystemClock.elapsedRealtime()
        var failure: String? = null

        try {
            while (isRunning && !Thread.currentThread().isInterrupted) {
                val count = connection.bulkTransfer(endpoint, buffer, buffer.size, READ_TIMEOUT_MS)
                if (count <= 0) {
                    if (SystemClock.elapsedRealtime() - lastValidPacketAt > NO_PACKET_TIMEOUT_MS) {
                        throw IOException("Es kommen keine IMU-Daten von der Max 2 an.")
                    }
                    continue
                }
                val sample = parser.parse(buffer, count) ?: continue
                lastValidPacketAt = SystemClock.elapsedRealtime()
                val pose = estimator.update(sample)
                mainHandler.post { if (isRunning) poseListener?.invoke(pose) }
            }
        } catch (error: Exception) {
            if (isRunning) failure = error.message ?: "USB-IMU-Verbindung unterbrochen."
        } finally {
            finishReader(connection, usbInterface, failure)
        }
    }

    private fun finishReader(connection: UsbDeviceConnection, usbInterface: UsbInterface, failure: String?) {
        val wasActive = synchronized(this) {
            if (usbConnection !== connection) return
            usbConnection = null
            claimedInterface = null
            readerThread = null
            isRunning = false
            true
        }
        if (!wasActive) return
        synchronized(modeLock) {
            restoreDisplayMode(connection)
            runCatching { connection.releaseInterface(usbInterface) }
            runCatching { connection.close() }
        }
        failure?.let { emitStatus(Status(it, failed = true)) }
    }

    private fun findImuEndpoint(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        var fallback: Pair<UsbInterface, UsbEndpoint>? = null
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.direction != UsbConstants.USB_DIR_IN ||
                    endpoint.type != UsbConstants.USB_ENDPOINT_XFER_INT
                ) continue
                val found = usbInterface to endpoint
                if (endpoint.address == EXPECTED_IMU_ENDPOINT) return found
                if (fallback == null && endpoint.maxPacketSize >= MIN_PACKET_SIZE) fallback = found
            }
        }
        return fallback
    }

    private fun isMax2(device: UsbDevice): Boolean {
        if (device.vendorId != ROKID_VENDOR_ID || device.productId != MAX2_PRODUCT_ID) return false
        val product = device.productName.orEmpty()
        return product.contains("Rokid", ignoreCase = true) && product.contains("Max", ignoreCase = true)
    }

    private fun registerPermissionReceiver() {
        if (permissionReceiverRegistered) return
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(permissionReceiver, filter)
        }
        permissionReceiverRegistered = true
    }

    private fun unregisterPermissionReceiver() {
        if (!permissionReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(permissionReceiver) }
        permissionReceiverRegistered = false
    }

    private fun emitStatus(status: Status) {
        mainHandler.post { statusListener?.invoke(status) }
    }

    private data class ImuSample(
        val timestampNs: Long,
        val accelX: Float,
        val accelY: Float,
        val accelZ: Float,
        val gyroX: Float,
        val gyroY: Float,
        val gyroZ: Float
    )

    private class Max2ImuPacketParser {
        private var accel: FloatArray? = null
        private var accelTimestampNs: Long? = null
        private var gyro: FloatArray? = null
        private var gyroTimestampNs: Long? = null

        fun parse(packet: ByteArray, length: Int): ImuSample? {
            if (length < MIN_PACKET_SIZE) return null
            val buffer = ByteBuffer.wrap(packet, 0, length).order(ByteOrder.LITTLE_ENDIAN)
            return when (packet[0].toInt() and 0xff) {
                TYPE_COMBINED -> {
                    if (length < COMBINED_PACKET_SIZE) return null
                    val time = buffer.getLong(1)
                    val acceleration = vector(buffer, COMBINED_ACCEL_OFFSET)
                    val angularRate = vector(buffer, COMBINED_GYRO_OFFSET)
                    if (time <= 0 || acceleration == null || angularRate == null) null
                    else ImuSample(
                        timestampNs = time,
                        accelX = acceleration[0], accelY = acceleration[1], accelZ = acceleration[2],
                        gyroX = angularRate[0], gyroY = angularRate[1], gyroZ = angularRate[2]
                    )
                }
                TYPE_SEPARATE -> {
                    val time = buffer.getLong(SEPARATE_TIMESTAMP_OFFSET) * 1_000L
                    val values = vector(buffer, VECTOR_OFFSET) ?: return null
                    when (packet[1].toInt() and 0xff) {
                        SENSOR_ACCEL -> {
                            accel = values
                            accelTimestampNs = time
                        }
                        SENSOR_GYRO -> {
                            gyro = values
                            gyroTimestampNs = time
                        }
                        else -> return null
                    }
                    val a = accel
                    val g = gyro
                    if (time <= 0 || a == null || g == null || accelTimestampNs != gyroTimestampNs) return null
                    accel = null
                    gyro = null
                    accelTimestampNs = null
                    gyroTimestampNs = null
                    ImuSample(
                        timestampNs = time,
                        accelX = a[0], accelY = a[1], accelZ = a[2],
                        gyroX = g[0], gyroY = g[1], gyroZ = g[2]
                    )
                }
                else -> null
            }
        }

        private fun vector(buffer: ByteBuffer, offset: Int): FloatArray? {
            if (offset + 12 > buffer.limit()) return null
            val values = floatArrayOf(buffer.getFloat(offset), buffer.getFloat(offset + 4), buffer.getFloat(offset + 8))
            return values.takeIf { vector -> vector.all(Float::isFinite) }
        }
    }

    /** Gyro-only integration is intentionally marked experimental; it drifts and needs glasses validation. */
    private class GyroPoseEstimator {
        private var lastTimestampNs = 0L
        private var yawRadians = 0.0
        private var pitchRadians = 0.0
        private var rollRadians = 0.0

        fun reset() {
            lastTimestampNs = 0L
            yawRadians = 0.0
            pitchRadians = 0.0
            rollRadians = 0.0
        }

        fun update(sample: ImuSample): HeadPose {
            val previous = lastTimestampNs
            if (previous > 0L && sample.timestampNs > previous) {
                val elapsed = (sample.timestampNs - previous) / 1_000_000_000.0
                if (elapsed in 0.0001..0.1) {
                    // The current mapping assumes sensor X=pitch, Y=yaw, Z=roll; hardware validation may revise it.
                    pitchRadians += sample.gyroX * elapsed
                    yawRadians += sample.gyroY * elapsed
                    rollRadians += sample.gyroZ * elapsed
                    yawRadians = wrap(yawRadians)
                    pitchRadians = wrap(pitchRadians)
                    rollRadians = wrap(rollRadians)
                }
            }
            lastTimestampNs = sample.timestampNs
            return HeadPose(
                yawDegrees = Math.toDegrees(yawRadians).toFloat(),
                pitchDegrees = Math.toDegrees(pitchRadians).toFloat(),
                rollDegrees = Math.toDegrees(rollRadians).toFloat()
            )
        }

        private fun wrap(angle: Double): Double = atan2(sin(angle), cos(angle))
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.rokiddiy.app.USB_PERMISSION"
        private const val ROKID_VENDOR_ID = 0x04D2
        private const val MAX2_PRODUCT_ID = 0x2002
        private const val EXPECTED_IMU_ENDPOINT = 0x82
        private const val MIN_PACKET_SIZE = 33
        private const val COMBINED_PACKET_SIZE = 45
        private const val TYPE_SEPARATE = 4
        private const val TYPE_COMBINED = 17
        private const val SENSOR_ACCEL = 1
        private const val SENSOR_GYRO = 2
        private const val SEPARATE_TIMESTAMP_OFFSET = 9
        private const val VECTOR_OFFSET = 21
        private const val COMBINED_ACCEL_OFFSET = 9
        private const val COMBINED_GYRO_OFFSET = 21
        private const val READ_TIMEOUT_MS = 500
        private const val NO_PACKET_TIMEOUT_MS = 3_000
        private const val REQUEST_TYPE_VENDOR_IN = 0xC0 // device-to-host | vendor | device
        private const val REQUEST_TYPE_VENDOR_OUT = 0x40 // host-to-device | vendor | device
        private const val REQUEST_GET_DISPLAY = 0x81
        private const val REQUEST_SET_DISPLAY = 0x01
        private const val INDEX_DISPLAY = 0x01
        private const val MODE_SBS_1200_60 = 5
        private const val DISPLAY_MODE_PACKET_SIZE = 64
        private const val CONTROL_TIMEOUT_MS = 250
    }
}
