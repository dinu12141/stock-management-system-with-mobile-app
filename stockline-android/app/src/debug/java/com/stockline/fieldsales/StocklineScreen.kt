package com.stockline.fieldsales

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val serialPortUuid = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

private data class PairedDevice(val device: BluetoothDevice, val name: String, val address: String)

@SuppressLint("MissingPermission")
@Composable
internal fun StocklineScreen() {
    val context = LocalContext.current
    val adapter = remember(context) { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val scope = rememberCoroutineScope()
    var pairedDevices by remember { mutableStateOf(emptyList<PairedDevice>()) }
    var selected by remember { mutableStateOf<PairedDevice?>(null) }
    var status by remember { mutableStateOf("Pair the printer in Bluetooth settings, then load paired devices.") }
    var printing by remember { mutableStateOf(false) }

    fun loadPairedDevices() {
        selected = null
        pairedDevices = emptyList()
        status = when {
            adapter == null -> "Bluetooth is unavailable on this phone."
            else -> try {
                if (!adapter.isEnabled) {
                    "Turn on Bluetooth and load paired devices again."
                } else {
                    pairedDevices = adapter.bondedDevices.map { device ->
                        PairedDevice(device, device.name ?: "Unnamed device", device.address)
                    }.sortedBy { it.name }
                    if (pairedDevices.isEmpty()) "No paired devices found." else "Select the paired printer."
                }
            } catch (_: SecurityException) {
                "Allow Nearby devices access and try again."
            }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) loadPairedDevices() else status = "Nearby devices permission is needed to connect."
    }

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Receipt printer test", style = MaterialTheme.typography.headlineSmall)
            Text("Send a sample receipt to a paired Bluetooth Classic ESC/POS printer.")
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                enabled = !printing && adapter != null,
            ) {
                Text("Bluetooth settings")
            }
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                    ) {
                        requestPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        loadPairedDevices()
                    }
                },
                enabled = !printing,
            ) {
                Text("Load paired devices")
            }
            pairedDevices.forEach { item ->
                val label = if (selected == item) "${item.name} (selected)" else item.name
                OutlinedButton(
                    onClick = { selected = item },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !printing,
                ) {
                    Text("$label · ${item.address}")
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Text(SampleReceipt.text.trimEnd(), Modifier.padding(16.dp), fontFamily = FontFamily.Monospace)
            }
            Button(
                onClick = {
                    val printer = selected ?: return@Button
                    printing = true
                    status = "Sending to ${printer.name}…"
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                printer.device.createRfcommSocketToServiceRecord(serialPortUuid).use { socket ->
                                    socket.connect()
                                    socket.outputStream.write(SampleReceipt.bytes())
                                    socket.outputStream.flush()
                                }
                            }
                            status = "Sample sent. Check the paper output."
                        } catch (_: IOException) {
                            status = "Could not confirm delivery. Check the printer and paper before retrying."
                        } catch (_: SecurityException) {
                            status = "Allow Nearby devices access and load paired devices again."
                        } finally {
                            printing = false
                        }
                    }
                },
                enabled = selected != null && !printing,
            ) {
                Text("Print sample receipt")
            }
            Text(status)
        }
    }
}
