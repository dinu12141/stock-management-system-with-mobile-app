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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.receipt.ReceiptFormatter
import com.stockline.fieldsales.ui.StocklineColors
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val serialPortUuid = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

private data class PairedDevice(val device: BluetoothDevice, val name: String, val address: String)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
internal fun ReceiptPrinterScreen(
    receiptText: String,
    sample: Boolean = false,
    saleId: String? = null,
    onBack: (() -> Unit)? = null,
    onPrinted: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val database = remember(context) { StocklineDatabase.getInstance(context) }
    val savedPrinter = remember(database) { database.getSavedPrinter() }
    val adapter = remember(context) { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val scope = rememberCoroutineScope()
    var pairedDevices by remember { mutableStateOf(emptyList<PairedDevice>()) }
    var selected by remember { mutableStateOf<PairedDevice?>(null) }
    var status by remember {
        mutableStateOf(
            savedPrinter?.let { "Saved printer: ${it.name}. Load paired devices if needed." }
                ?: "Pair the printer in Bluetooth settings, then load paired devices.",
        )
    }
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
                    val autoMatch = savedPrinter?.let { saved ->
                        pairedDevices.firstOrNull { it.address == saved.address }
                    }
                    if (autoMatch != null) {
                        selected = autoMatch
                        "Ready to print on ${autoMatch.name}."
                    } else if (pairedDevices.isEmpty()) {
                        "No paired devices found."
                    } else {
                        "Select the paired printer."
                    }
                }
            } catch (_: SecurityException) {
                "Allow Nearby devices access and try again."
            }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) loadPairedDevices() else status = "Nearby devices permission is needed to connect."
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        ) {
            loadPairedDevices()
        }
    }

    Scaffold(
        containerColor = StocklineColors.SurfaceBg,
        topBar = {
            TopAppBar(
                title = { Text(if (sample) "Receipt printer test" else "Print receipt") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = StocklineColors.ForestGreen,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, enabled = !printing) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Send receipt via Bluetooth Classic ESC/POS (works completely offline).",
                style = MaterialTheme.typography.bodySmall,
                color = StocklineColors.MutedText,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                    enabled = !printing && adapter != null,
                    modifier = Modifier.weight(1f),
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
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Refresh devices")
                }
            }

            pairedDevices.forEach { item ->
                val isSelected = selected == item
                OutlinedButton(
                    onClick = {
                        selected = item
                        database.savePrinter(item.name, item.address)
                        status = "Selected ${item.name} (saved as default)."
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !printing,
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (isSelected) "${item.name} (selected) · ${item.address}" else "${item.name} · ${item.address}",
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = receiptText.trimEnd(),
                    modifier = Modifier.padding(16.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = {
                    val printer = selected ?: return@Button
                    database.savePrinter(printer.name, printer.address)
                    printing = true
                    status = "Sending to ${printer.name}…"
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                printer.device.createRfcommSocketToServiceRecord(serialPortUuid).use { socket ->
                                    socket.connect()
                                    socket.outputStream.write(ReceiptFormatter.toEscPosBytes(receiptText))
                                    socket.outputStream.flush()
                                }
                            }
                            status = "Receipt sent to ${printer.name}. Check paper output."
                            if (saleId != null) {
                                withContext(Dispatchers.IO) {
                                    database.recordPrintAttempt(saleId, status, succeeded = true)
                                }
                                onPrinted?.invoke()
                            }
                        } catch (_: IOException) {
                            status = "Could not confirm delivery. Check printer power & paper before retrying."
                            if (saleId != null) {
                                withContext(Dispatchers.IO) {
                                    database.recordPrintAttempt(saleId, status, succeeded = false)
                                }
                            }
                        } catch (_: SecurityException) {
                            status = "Allow Nearby devices access and refresh devices."
                        } finally {
                            printing = false
                        }
                    }
                },
                enabled = selected != null && !printing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (sample) "Print sample receipt" else "Print receipt")
            }

            Surface(
                color = StocklineColors.CardWhite,
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = StocklineColors.DarkText,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}
