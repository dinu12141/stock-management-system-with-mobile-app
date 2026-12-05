package com.stockline.fieldsales.printer

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.stockline.fieldsales.model.PrinterTransport
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class DiscoveredPrinter(
    val device: BluetoothDevice,
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val deviceType: Int,
    val isLikelyPrinter: Boolean,
) {
    val typeLabel: String
        get() = when (deviceType) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
            BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual"
            else -> "BT"
        }
}

object BluetoothPrinterManager {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

    // Common BLE thermal printer service & characteristic UUIDs (ordered by specificity)
    private val knownBleServicePrefixes = listOf(
        "000018f0", // Standard Chinese thermal BLE (Xprinter, Goojprt, Rongta, Munbyn)
        "e7810a71", // Star / Bixolon / Hoin BLE
        "49535343", // Microchip / ISSC Transparent UART (Peripage / MPT / Zjiang)
        "0000ffe0", // HM-10 / JDY / generic BLE serial
        "0000ff00", // Phomemo / mini thermal printers
        "6e400001", // Nordic UART Service
        "0000ae30", // Luck Jingle / portable printers
    )

    private val knownBleCharPrefixes = listOf(
        "00002af1", // 18F0 write char
        "bef8d6c9", // e7810a71 write char
        "49535343-8841", // ISSC TX char
        "0000ffe1",
        "0000ff02",
        "6e400002", // Nordic UART RX
        "0000ae01",
    )

    private val ignoredSystemServices = setOf("00001800", "00001801", "0000180a", "0000180f")

    private val printerNameHints = listOf(
        "print", "pos", "mtp", "mpt", "xp-", "xprinter", "rongta", "rpp", "bixolon",
        "epson", "tm-", "star", "tsp", "sunmi", "inner", "imin", "goojprt", "pt-",
        "zjiang", "zj-", "munbyn", "hoin", "peripage", "phomemo", "niimbot", "zebra",
        "zq", "spp", "gp-", "thermal", "receipt", "bt-58", "bt-80", "58mm", "80mm",
    )

    @SuppressLint("MissingPermission")
    fun toDiscoveredPrinter(device: BluetoothDevice, isBonded: Boolean): DiscoveredPrinter {
        val rawName = runCatching { device.name }.getOrNull()?.trim().orEmpty()
        val displayName = rawName.ifEmpty { "Unnamed device" }
        val btClass = runCatching { device.bluetoothClass }.getOrNull()
        val isImaging = btClass?.majorDeviceClass == BluetoothClass.Device.Major.IMAGING
        val lower = displayName.lowercase()
        val nameLooksLikePrinter = printerNameHints.any { lower.contains(it) }
        val type = runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        return DiscoveredPrinter(
            device = device,
            name = displayName,
            address = device.address,
            isBonded = isBonded,
            deviceType = type,
            isLikelyPrinter = isImaging || nameLooksLikePrinter,
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun printPayload(
        context: Context,
        adapter: BluetoothAdapter?,
        device: BluetoothDevice,
        payload: ByteArray,
        transport: PrinterTransport,
    ): String = withContext(Dispatchers.IO) {
        val devType = runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        runCatching { adapter?.cancelDiscovery() }

        when (transport) {
            PrinterTransport.CLASSIC -> {
                printClassicSpp(device, payload)
            }
            PrinterTransport.BLE -> {
                printBleGatt(context, device, payload)
            }
            PrinterTransport.AUTO -> {
                if (devType == BluetoothDevice.DEVICE_TYPE_LE) {
                    printBleGatt(context, device, payload)
                } else {
                    try {
                        printClassicSpp(device, payload)
                    } catch (classicErr: IOException) {
                        if (devType == BluetoothDevice.DEVICE_TYPE_DUAL || devType == BluetoothDevice.DEVICE_TYPE_UNKNOWN) {
                            try {
                                printBleGatt(context, device, payload)
                            } catch (bleErr: Exception) {
                                throw IOException("${classicErr.message}; BLE fallback also failed: ${bleErr.message}", classicErr)
                            }
                        } else {
                            throw classicErr
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun printClassicSpp(device: BluetoothDevice, payload: ByteArray): String {
        val attempts = buildList<Pair<String, () -> BluetoothSocket?>> {
            val deviceSpp = runCatching {
                device.uuids?.mapNotNull { it?.uuid }?.firstOrNull { it == sppUuid }
            }.getOrNull() ?: sppUuid

            add("Classic SPP (Secure)" to { device.createRfcommSocketToServiceRecord(deviceSpp) })
            add("Classic SPP (Insecure)" to { device.createInsecureRfcommSocketToServiceRecord(deviceSpp) })
            add("RFCOMM Channel 1" to { createReflectionSocket(device, 1) })
            add("RFCOMM Channel 2" to { createReflectionSocket(device, 2) })
        }

        var lastError: Exception? = null
        for ((label, socketFactory) in attempts) {
            var socket: BluetoothSocket? = null
            try {
                socket = socketFactory() ?: continue
                socket.connect()
                writeChunked(socket, payload)
                return label
            } catch (err: Exception) {
                lastError = err
                runCatching { socket?.close() }
            }
        }
        throw IOException(lastError?.message ?: "Could not open Bluetooth RFCOMM connection.", lastError)
    }

    @Suppress("DiscouragedPrivateApi")
    private fun createReflectionSocket(device: BluetoothDevice, channel: Int): BluetoothSocket? =
        runCatching {
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            method.invoke(device, channel) as? BluetoothSocket
        }.getOrNull()

    private fun writeChunked(socket: BluetoothSocket, payload: ByteArray) {
        val stream = socket.outputStream
        val chunkSize = 256
        var offset = 0
        while (offset < payload.size) {
            val len = minOf(chunkSize, payload.size - offset)
            stream.write(payload, offset, len)
            stream.flush()
            offset += len
            if (offset < payload.size) {
                Thread.sleep(16)
            }
        }
        // Let the printer hardware drain the RFCOMM buffer before closing the socket.
        Thread.sleep(350)
        socket.close()
    }

    @SuppressLint("MissingPermission")
    private suspend fun printBleGatt(
        context: Context,
        device: BluetoothDevice,
        payload: ByteArray,
    ): String = withTimeout(18_000L) {
        suspendCancellableCoroutine { cont ->
            var activeGatt: BluetoothGatt? = null
            var finished = false
            var negotiatedMtu = 23
            var writeLatch: CountDownLatch? = null
            var lastWriteStatus = BluetoothGatt.GATT_SUCCESS

            fun fail(message: String) {
                if (!finished) {
                    finished = true
                    runCatching { activeGatt?.disconnect() }
                    runCatching { activeGatt?.close() }
                    cont.resumeWithException(IOException(message))
                }
            }

            fun succeed(mode: String) {
                if (!finished) {
                    finished = true
                    runCatching { activeGatt?.disconnect() }
                    runCatching { activeGatt?.close() }
                    cont.resume(mode)
                }
            }

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        runCatching { gatt.requestMtu(247) }
                            .onFailure { gatt.discoverServices() }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                        fail("BLE disconnected (status=$status).")
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                        negotiatedMtu = mtu
                    }
                    gatt.discoverServices()
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        fail("BLE service discovery failed (status=$status).")
                        return
                    }
                    val target = findBestWritableCharacteristic(gatt)
                    if (target == null) {
                        fail("No writable print service found on BLE device.")
                        return
                    }
                    Thread {
                        try {
                            val props = target.properties
                            val noResponse = (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                            val writeType = if (noResponse) {
                                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                            } else {
                                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                            }
                            val maxPacket = (negotiatedMtu - 3).coerceIn(20, 180)
                            var offset = 0
                            while (offset < payload.size) {
                                val len = minOf(maxPacket, payload.size - offset)
                                val slice = payload.copyOfRange(offset, offset + len)
                                val latch = CountDownLatch(1)
                                writeLatch = latch
                                lastWriteStatus = BluetoothGatt.GATT_SUCCESS

                                val started = writeGattCharacteristic(gatt, target, slice, writeType)
                                if (!started) {
                                    throw IOException("BLE write rejected by Android stack.")
                                }
                                latch.await(4, TimeUnit.SECONDS)
                                if (lastWriteStatus != BluetoothGatt.GATT_SUCCESS) {
                                    throw IOException("BLE write failed (status=$lastWriteStatus).")
                                }
                                offset += len
                                if (noResponse && offset < payload.size) {
                                    Thread.sleep(15)
                                }
                            }
                            Thread.sleep(300)
                            succeed("BLE GATT (${maxPacket}B)")
                        } catch (err: Exception) {
                            fail(err.message ?: "BLE printing failed.")
                        }
                    }.start()
                }

                override fun onCharacteristicWrite(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int,
                ) {
                    lastWriteStatus = status
                    writeLatch?.countDown()
                }
            }

            activeGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, callback)
            }

            cont.invokeOnCancellation {
                finished = true
                runCatching { activeGatt?.disconnect() }
                runCatching { activeGatt?.close() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeGattCharacteristic(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        data: ByteArray,
        writeType: Int,
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, data, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.writeType = writeType
            characteristic.value = data
            gatt.writeCharacteristic(characteristic)
        }
    }

    private fun findBestWritableCharacteristic(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
        val services = gatt.services.orEmpty()
        val writableChars = services.flatMap { svc ->
            val svcUuid = svc.uuid.toString().lowercase()
            if (ignoredSystemServices.any { svcUuid.startsWith(it) }) emptyList()
            else svc.characteristics.orEmpty().map { svcUuid to it }
        }.filter { (_, ch) ->
            val props = ch.properties
            (props and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
        }

        // 1. Exact known printer characteristic prefix
        for (charPrefix in knownBleCharPrefixes) {
            writableChars.firstOrNull { (_, ch) ->
                ch.uuid.toString().lowercase().startsWith(charPrefix)
            }?.let { return it.second }
        }
        // 2. Known printer service prefix
        for (svcPrefix in knownBleServicePrefixes) {
            writableChars.firstOrNull { (svcUuid, _) ->
                svcUuid.startsWith(svcPrefix)
            }?.let { return it.second }
        }
        // 3. Any other non-system writable characteristic
        return writableChars.firstOrNull()?.second
    }
}
