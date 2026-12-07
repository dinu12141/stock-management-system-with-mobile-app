package com.stockline.fieldsales

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockline.fieldsales.data.CompanyProfile
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaperWidth
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.PrinterTransport
import com.stockline.fieldsales.model.SavedPrinter
import com.stockline.fieldsales.model.SyncStatus
import com.stockline.fieldsales.printer.BluetoothPrinterManager
import com.stockline.fieldsales.printer.DiscoveredPrinter
import com.stockline.fieldsales.receipt.ReceiptBitmapRenderer
import com.stockline.fieldsales.receipt.ReceiptFormatter
import com.stockline.fieldsales.ui.StatusPill
import com.stockline.fieldsales.ui.StocklineColors
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val printerColomboFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")
    .withZone(ZoneId.of("Asia/Colombo"))

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
internal fun ReceiptPrinterScreen(
    receiptText: String = "",
    sample: Boolean = false,
    sale: LocalSaleRecord? = null,
    collection: LocalCollectionRecord? = null,
    collectionRemainingCents: Long = 0L,
    officerName: String = "",
    saleId: String? = null,
    onBack: (() -> Unit)? = null,
    onPrinted: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val database = remember(context) { StocklineDatabase.getInstance(context) }
    var savedPrinter by remember { mutableStateOf<SavedPrinter?>(null) }
    var companyProfile by remember { mutableStateOf(CompanyProfile()) }
    val adapter = remember(context) { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val scope = rememberCoroutineScope()

    val discoveredDevices = remember { mutableStateListOf<DiscoveredPrinter>() }
    var selected by remember { mutableStateOf<DiscoveredPrinter?>(null) }
    var activeConfig by remember {
        mutableStateOf(
            SavedPrinter(
                name = "Default printer",
                address = "",
                paperColumns = PaperWidth.MM_58.columns,
                escPosStyled = true,
                autoCut = false,
                extraFeedLines = 3,
                transport = PrinterTransport.AUTO.key,
            ),
        )
    }
    var printerPanelExpanded by remember { mutableStateOf(false) }
    var showRawPreview by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }
    var showAllDevices by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf("Loading saved printer profile...")
    }

    LaunchedEffect(database) {
        val (loaded, loadedCompany) = withContext(Dispatchers.IO) {
            database.getSavedPrinter() to database.getCompanyProfile()
        }
        companyProfile = loadedCompany
        savedPrinter = loaded
        if (loaded != null) {
            activeConfig = loaded
            printerPanelExpanded = false
            status = "Ready: ${loaded.name} (${PaperWidth.fromColumns(loaded.paperColumns).label})."
        } else {
            printerPanelExpanded = true
            status = "Tap Refresh Devices to find & select any Classic or BLE printer."
        }
    }

    fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun requiredScanPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasScanPermissions(): Boolean =
        requiredScanPermissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun upsertDevice(entry: DiscoveredPrinter) {
        val idx = discoveredDevices.indexOfFirst { it.address.equals(entry.address, ignoreCase = true) }
        if (idx >= 0) {
            val prev = discoveredDevices[idx]
            discoveredDevices[idx] = entry.copy(
                name = if (entry.name == "Unnamed device" && prev.name != "Unnamed device") prev.name else entry.name,
                isBonded = entry.isBonded || prev.isBonded,
                isLikelyPrinter = entry.isLikelyPrinter || prev.isLikelyPrinter,
            )
        } else {
            discoveredDevices.add(entry)
        }
    }

    fun selectDevice(device: DiscoveredPrinter) {
        selected = device
        scope.launch {
            val updated = withContext(Dispatchers.IO) {
                val profile = database.getPrinterProfile(device.name, device.address)
                val cfg = profile.copy(name = device.name, address = device.address)
                database.savePrinterConfig(cfg)
                cfg
            }
            activeConfig = updated
            status = "Selected ${device.name} · ${PaperWidth.fromColumns(updated.paperColumns).label} · ${PrinterTransport.fromKey(updated.transport).label}."
        }
    }

    fun updateConfig(transform: (SavedPrinter) -> SavedPrinter) {
        val next = transform(activeConfig)
        activeConfig = next
        if (next.address.isNotBlank()) {
            scope.launch(Dispatchers.IO) { database.savePrinterConfig(next) }
        }
    }

    fun loadPairedDevices() {
        selected = null
        discoveredDevices.clear()
        if (adapter == null) {
            status = "Bluetooth is unavailable on this phone."
            return
        }
        if (!adapter.isEnabled) {
            status = "Turn on Bluetooth and tap Refresh Devices."
            return
        }
        scope.launch {
            try {
                val (sorted, autoMatch, autoProfile) = withContext(Dispatchers.IO) {
                    val bonded = adapter.bondedDevices
                        .map { BluetoothPrinterManager.toDiscoveredPrinter(it, isBonded = true) }
                        .sortedWith(compareByDescending<DiscoveredPrinter> { it.isLikelyPrinter }.thenBy { it.name })
                    val currentSaved = savedPrinter ?: database.getSavedPrinter()
                    val matched = currentSaved?.let { saved ->
                        bonded.firstOrNull { it.address.equals(saved.address, ignoreCase = true) }
                    }
                    val profile = matched?.let { database.getPrinterProfile(it.name, it.address) }
                    Triple(bonded, matched, profile)
                }
                sorted.forEach { upsertDevice(it) }
                if (autoMatch != null && autoProfile != null) {
                    selected = autoMatch
                    activeConfig = autoProfile
                    status = "Connected profile: ${autoMatch.name} (${PaperWidth.fromColumns(autoProfile.paperColumns).label})."
                } else if (discoveredDevices.isEmpty()) {
                    printerPanelExpanded = true
                    status = "No paired printers yet. Tap Refresh Devices to scan nearby."
                } else {
                    printerPanelExpanded = true
                    status = "Select your printer from the list below."
                }
            } catch (_: SecurityException) {
                status = "Allow Nearby devices access and try again."
            }
        }
    }

    val classicReceiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        if (dev != null) {
                            val bonded = dev.bondState == BluetoothDevice.BOND_BONDED
                            upsertDevice(BluetoothPrinterManager.toDiscoveredPrinter(dev, isBonded = bonded))
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> scanning = false
                }
            }
        }
    }

    val bleCallback = remember {
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val bonded = dev.bondState == BluetoothDevice.BOND_BONDED
                upsertDevice(BluetoothPrinterManager.toDiscoveredPrinter(dev, isBonded = bonded))
            }
        }
    }

    fun stopNearbyScan() {
        scanning = false
        runCatching {
            if (hasScanPermissions()) {
                adapter?.cancelDiscovery()
                adapter?.bluetoothLeScanner?.stopScan(bleCallback)
            }
        }
    }

    fun startNearbyScan() {
        if (adapter == null) {
            status = "Bluetooth is unavailable on this phone."
            return
        }
        if (!adapter.isEnabled) {
            status = "Turn on Bluetooth first, then tap Refresh Devices."
            return
        }
        loadPairedDevices()
        printerPanelExpanded = true
        scanning = true
        status = "Scanning for Classic & BLE Bluetooth printers nearby…"
        runCatching { adapter.cancelDiscovery() }
        val startedClassic = runCatching { adapter.startDiscovery() }.getOrDefault(false)
        runCatching {
            val scanner = adapter.bluetoothLeScanner
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner?.startScan(null, settings, bleCallback)
        }
        if (!startedClassic && adapter.bluetoothLeScanner == null) {
            scanning = false
            status = "Could not start Bluetooth scan. Open Bluetooth Settings to pair manually."
            return
        }
        scope.launch {
            delay(12_000L)
            if (scanning) {
                stopNearbyScan()
                status = if (discoveredDevices.isEmpty()) {
                    "No nearby printers found. Check printer power & Bluetooth."
                } else {
                    "Found ${discoveredDevices.size} device(s). Tap your printer to select."
                }
            }
        }
    }

    DisposableEffect(context) {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(classicReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(classicReceiver, filter)
        }
        onDispose {
            stopNearbyScan()
            runCatching { context.unregisterReceiver(classicReceiver) }
        }
    }

    val requestScanPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) {
            startNearbyScan()
        } else {
            status = "Allow Nearby devices permission to scan for printers."
        }
    }

    LaunchedEffect(Unit) {
        if (hasConnectPermission()) {
            loadPairedDevices()
        }
    }

    val activeColumns = activeConfig.paperColumns
    val effectivePrinterName = selected?.name ?: savedPrinter?.name.orEmpty()
    val renderedReceipt = remember(
        receiptText,
        sample,
        sale,
        collection,
        collectionRemainingCents,
        officerName,
        activeColumns,
        effectivePrinterName,
        companyProfile,
    ) {
        when {
            sale != null -> ReceiptFormatter.formatReceipt(
                sale = sale,
                officerName = officerName,
                isReprint = sale.printCount > 0,
                columns = activeColumns,
                companyName = companyProfile.companyName,
                companyAddress = companyProfile.address,
                companyPhone = companyProfile.phone,
            )
            collection != null -> ReceiptFormatter.formatCollectionReceipt(
                collection = collection,
                remainingBalanceCents = collectionRemainingCents,
                officerName = officerName,
                columns = activeColumns,
                companyName = companyProfile.companyName,
                companyAddress = companyProfile.address,
                companyPhone = companyProfile.phone,
            )
            sample -> ReceiptFormatter.formatSampleReceipt(
                columns = activeColumns,
                printerName = effectivePrinterName,
                companyName = companyProfile.companyName,
                companyAddress = companyProfile.address,
                companyPhone = companyProfile.phone,
            )
            else -> receiptText
        }
    }

    val visibleDevices = remember(discoveredDevices.size, discoveredDevices.toList(), showAllDevices, selected) {
        val sorted = discoveredDevices.sortedWith(
            compareByDescending<DiscoveredPrinter> { it.address == selected?.address }
                .thenByDescending { it.isLikelyPrinter }
                .thenByDescending { it.isBonded }
                .thenBy { it.name },
        )
        if (showAllDevices) sorted
        else {
            val likelyOrSelected = sorted.filter { it.isLikelyPrinter || it.isBonded || it.address == selected?.address }
            if (likelyOrSelected.isNotEmpty()) likelyOrSelected else sorted
        }
    }

    fun sendToPrinter(textToPrint: String, recordSalePrint: Boolean) {
        val printer = selected ?: run {
            printerPanelExpanded = true
            status = "Select a Bluetooth printer first."
            return
        }
        stopNearbyScan()
        printing = true
        status = "Connecting to ${printer.name}…"
        scope.launch {
            try {
                val payload = withContext(Dispatchers.Default) {
                    database.savePrinterConfig(activeConfig.copy(name = printer.name, address = printer.address))
                    ReceiptBitmapRenderer.toRasterEscPosBytes(
                        receiptText = textToPrint,
                        columns = activeConfig.paperColumns,
                        autoCut = activeConfig.autoCut,
                        extraFeedLines = activeConfig.extraFeedLines,
                    )
                }
                val modeUsed = BluetoothPrinterManager.printPayload(
                    context = context,
                    adapter = adapter,
                    device = printer.device,
                    payload = payload,
                    transport = PrinterTransport.fromKey(activeConfig.transport),
                )
                status = "Printed cleanly on ${printer.name} via $modeUsed (${PaperWidth.fromColumns(activeConfig.paperColumns).label})."
                if (recordSalePrint && saleId != null) {
                    withContext(Dispatchers.IO) {
                        database.recordPrintAttempt(saleId, status, succeeded = true)
                    }
                    onPrinted?.invoke()
                }
            } catch (err: Exception) {
                status = "Print failed: ${err.message ?: "Check printer power, paper & Bluetooth."}"
                if (recordSalePrint && saleId != null) {
                    withContext(Dispatchers.IO) {
                        database.recordPrintAttempt(saleId, status, succeeded = false)
                    }
                }
            } finally {
                printing = false
            }
        }
    }

    Scaffold(
        containerColor = Color(0xFFEAF3ED),
        bottomBar = {
            Surface(
                color = Color.White,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val printEnabled = selected != null && !printing
                    val printBrush = if (printEnabled) {
                        Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0A543E)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFF93B3A5), Color(0xFF7B9D8F)))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(printBrush)
                            .clickable(enabled = printEnabled) {
                                sendToPrinter(renderedReceipt, recordSalePrint = true)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text(
                                text = if (printing) "Printing…" else if (sample) "Print Test Receipt" else "Print Receipt",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, sale?.receiptRef ?: collection?.receiptRef ?: "Cosmo Stock Receipt")
                                    putExtra(Intent.EXTRA_TEXT, renderedReceipt.trim())
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share receipt"))
                                }.onFailure {
                                    status = "No app available to share text."
                                }
                            },
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Receipt", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                        }

                        OutlinedButton(
                            onClick = {
                                saveReceiptAsPdf(
                                    context = context,
                                    jobTitle = sale?.receiptRef ?: collection?.receiptRef ?: "Cosmo-Stock-Receipt",
                                    receiptText = renderedReceipt,
                                )
                                status = "Opened Android Save as PDF preview."
                            },
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save as PDF", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                        }
                    }
                }
            }
        },
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(StocklineColors.ForestGreen, Color(0xFF0E4B39), Color(0xFFEAF3ED)),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            enabled = !printing,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    }
                    Column {
                        Text(
                            text = if (sample) "Universal Printer Setup" else "Print Receipt",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = "Send receipt to any Classic or BLE printer (offline)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC5DFD2),
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val activePrinter = selected
                        Surface(
                            color = Color(0xFFF3FAF5),
                            border = BorderStroke(1.dp, if (activePrinter != null) Color(0xFFB5DBC6) else StocklineColors.BorderSoft),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { printerPanelExpanded = !printerPanelExpanded },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFDDF5E6)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(22.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = activePrinter?.name ?: savedPrinter?.name ?: "Select Bluetooth printer",
                                            fontWeight = FontWeight.Bold,
                                            color = StocklineColors.ForestGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color(0xFF1E88E5), modifier = Modifier.size(13.dp))
                                            Text(
                                                text = (activePrinter?.address ?: savedPrinter?.address ?: "Tap to choose printer") +
                                                    " · ${PaperWidth.fromColumns(activeColumns).label}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = StocklineColors.MutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    StatusPill(
                                        text = if (activePrinter != null) "Connected" else "Setup",
                                        background = if (activePrinter != null) Color(0xFFDCF5D6) else StocklineColors.WarningBg,
                                        foreground = if (activePrinter != null) StocklineColors.ForestGreen else StocklineColors.WarningFg,
                                    )
                                    Icon(
                                        imageVector = if (printerPanelExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Toggle printer options",
                                        tint = StocklineColors.MutedText,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(
                                onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                                enabled = !printing && adapter != null,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("BT Settings", fontSize = 11.sp, color = StocklineColors.ForestGreen, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (scanning) {
                                        stopNearbyScan()
                                        status = "Scan stopped."
                                    } else if (hasScanPermissions()) {
                                        startNearbyScan()
                                    } else {
                                        requestScanPermissions.launch(requiredScanPermissions())
                                    }
                                },
                                enabled = !printing,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1.05f),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (scanning) "Stop Scan" else "Scan Devices", fontSize = 11.sp, color = StocklineColors.ForestGreen, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val testPayload = ReceiptFormatter.formatSampleReceipt(
                                        columns = activeColumns,
                                        printerName = effectivePrinterName,
                                        companyName = companyProfile.companyName,
                                        companyAddress = companyProfile.address,
                                        companyPhone = companyProfile.phone,
                                    )
                                    sendToPrinter(testPayload, recordSalePrint = false)
                                },
                                enabled = selected != null && !printing,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(0.95f),
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test Print", fontSize = 11.sp, color = StocklineColors.ForestGreen, maxLines = 1)
                            }
                        }

                        if (printerPanelExpanded) {
                            HorizontalDivider(color = StocklineColors.BorderSoft)

                            if (visibleDevices.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Printers (${visibleDevices.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    if (discoveredDevices.size > visibleDevices.size || showAllDevices) {
                                        TextButton(onClick = { showAllDevices = !showAllDevices }) {
                                            Text(if (showAllDevices) "Printers first" else "Show all (${discoveredDevices.size})", fontSize = 11.sp)
                                        }
                                    }
                                }
                                visibleDevices.forEach { item ->
                                    val isSel = selected?.address.equals(item.address, ignoreCase = true)
                                    Surface(
                                        color = if (isSel) Color(0xFFDDF5E6) else Color(0xFFF9FCFA),
                                        border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !printing) {
                                                stopNearbyScan()
                                                selectDevice(item)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StocklineColors.ForestGreen)
                                                Text("${item.address} · ${if (item.isBonded) "Paired" else "Nearby"}", fontSize = 11.sp, color = StocklineColors.MutedText)
                                            }
                                            StatusPill(
                                                text = if (item.isLikelyPrinter) "${item.typeLabel} Printer" else item.typeLabel,
                                                background = if (item.isLikelyPrinter) StocklineColors.SuccessBg else StocklineColors.SurfaceBg,
                                                foreground = if (item.isLikelyPrinter) StocklineColors.SuccessFg else StocklineColors.MutedText,
                                            )
                                        }
                                    }
                                }
                            }

                            Text("Paper width & printer format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PaperWidth.entries.forEach { widthOpt ->
                                    FilterChip(
                                        selected = activeConfig.paperColumns == widthOpt.columns,
                                        onClick = { updateConfig { it.copy(paperColumns = widthOpt.columns) } },
                                        label = { Text("${widthOpt.label} (${widthOpt.columns}c)", fontSize = 12.sp) },
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                FilterChip(
                                    selected = activeConfig.escPosStyled,
                                    onClick = { updateConfig { it.copy(escPosStyled = true) } },
                                    label = { Text("ESC/POS Bold", fontSize = 12.sp) },
                                )
                                FilterChip(
                                    selected = !activeConfig.escPosStyled,
                                    onClick = { updateConfig { it.copy(escPosStyled = false) } },
                                    label = { Text("Plain Text", fontSize = 12.sp) },
                                )
                                FilterChip(
                                    selected = activeConfig.autoCut,
                                    onClick = { updateConfig { it.copy(autoCut = !it.autoCut) } },
                                    label = { Text("Auto-cut", fontSize = 12.sp) },
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PrinterTransport.entries.forEach { mode ->
                                    FilterChip(
                                        selected = PrinterTransport.fromKey(activeConfig.transport) == mode,
                                        onClick = { updateConfig { it.copy(transport = mode.key) } },
                                        label = { Text(mode.label, fontSize = 11.sp) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Styled Paper Receipt Preview with serrated zigzag paper edges
            PaperReceiptCard(
                sale = sale,
                collection = collection,
                collectionRemainingCents = collectionRemainingCents,
                officerName = officerName,
                sample = sample,
                activeColumns = activeColumns,
                showRawPreview = showRawPreview,
                rawText = renderedReceipt,
                companyProfile = companyProfile,
                onToggleRaw = { showRawPreview = !showRawPreview },
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Surface(
                color = Color.White,
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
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

@Composable
private fun PaperReceiptCard(
    sale: LocalSaleRecord?,
    collection: LocalCollectionRecord?,
    collectionRemainingCents: Long,
    officerName: String,
    sample: Boolean,
    activeColumns: Int,
    showRawPreview: Boolean,
    rawText: String,
    companyProfile: CompanyProfile = CompanyProfile(),
    onToggleRaw: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Top serrated zigzag paper edge
        SerratedEdge(topEdge = true)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.cosmo_icon),
                    contentDescription = "Cosmo Stock logo",
                    modifier = Modifier.size(34.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = companyProfile.companyName.ifBlank { "COSMO STOCK MANAGEMENT" },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = StocklineColors.ForestGreen,
                    )
                    if (companyProfile.address.isNotBlank()) {
                        Text(
                            text = companyProfile.address,
                            fontSize = 10.sp,
                            color = StocklineColors.MutedText,
                        )
                    }
                    if (companyProfile.phone.isNotBlank()) {
                        Text(
                            text = "Tel: ${companyProfile.phone}",
                            fontSize = 10.sp,
                            color = StocklineColors.MutedText,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color(0xFFE5F4EB),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = when {
                            collection != null -> "CREDIT COLLECTION"
                            sample -> "PRINTER TEST (${PaperWidth.fromColumns(activeColumns).label})"
                            else -> "INVOICE"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                        color = StocklineColors.ForestGreen,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (sale != null && sale.printCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    StatusPill(text = "COPY", background = StocklineColors.WarningBg, foreground = StocklineColors.WarningFg)
                }
            }

            if (showRawPreview || (sale == null && collection == null && !sample)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = rawText.trimEnd(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (activeColumns >= 48) 10.sp else 12.sp,
                        lineHeight = if (activeColumns >= 48) 14.sp else 16.sp,
                        color = StocklineColors.DarkText,
                    )
                }
            } else if (sale != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        ReceiptMetaLine("Invoice No", sale.receiptRef, boldValue = true)
                        ReceiptMetaLine("Date & Time", formatReceiptDate(sale.occurredAt))
                        ReceiptMetaLine("Officer", officerName)
                        ReceiptMetaLine("Shop", sale.shopName)
                        if (sale.shopArea.isNotBlank()) {
                            ReceiptMetaLine("Area", sale.shopArea)
                        }
                    }
                    StatusPill(
                        text = sale.method.label,
                        background = if (sale.method == PaymentMethod.CASH) StocklineColors.SuccessBg else Color(0xFFDCF2E4),
                        foreground = StocklineColors.ForestGreen,
                    )
                }

                Surface(
                    color = Color(0xFFEAF5EE),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Item", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1.9f), color = StocklineColors.ForestGreen)
                        Text("Qty", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f), color = StocklineColors.ForestGreen)
                        Text("Price", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f), color = StocklineColors.ForestGreen)
                        Text("Amount", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f), color = StocklineColors.ForestGreen)
                    }
                }

                sale.lines.forEach { line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = line.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = StocklineColors.DarkText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.9f),
                        )
                        Text(
                            text = "${line.quantity}",
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.6f),
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%,.2f", line.priceCents / 100.0),
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%,.2f", line.lineTotalCents / 100.0),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }

                HorizontalDivider(color = StocklineColors.BorderSoft)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = StocklineColors.ForestGreen)
                    Text(MoneyFormat.formatLkr(sale.totalCents), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = StocklineColors.ForestGreen)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (sale.method == PaymentMethod.CASH) "Paid" else "Paid so far", fontSize = 13.sp, color = StocklineColors.MutedText)
                    Text(MoneyFormat.formatLkr(sale.effectivePaidCents), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }

                if (sale.outstandingCents > 0L) {
                    Surface(
                        color = Color(0xFFFCF2DA),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Balance Due", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF834713))
                            Text(MoneyFormat.formatLkr(sale.outstandingCents), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF834713))
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFEAF2ED))

                ReceiptMetaLine("Payment Method", sale.method.label.uppercase(), boldValue = true)
                ReceiptStatusLine(sale.syncStatus)
            } else if (collection != null) {
                ReceiptMetaLine("Invoice No", collection.receiptRef, boldValue = true)
                ReceiptMetaLine("Date & Time", formatReceiptDate(collection.collectedAt))
                ReceiptMetaLine("Officer", officerName)
                ReceiptMetaLine("Shop", collection.shopName)
                HorizontalDivider(color = StocklineColors.BorderSoft)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Collected (${collection.method.label})", fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                    Text(MoneyFormat.formatLkr(collection.amountCents), fontWeight = FontWeight.Bold, color = StocklineColors.PrimaryGreen)
                }
                Surface(
                    color = Color(0xFFFCF2DA),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Remaining Balance", fontWeight = FontWeight.Bold, color = Color(0xFF834713))
                        Text(MoneyFormat.formatLkr(collectionRemainingCents), fontWeight = FontWeight.Bold, color = Color(0xFF834713))
                    }
                }
                ReceiptStatusLine(collection.syncStatus)
            } else {
                // Interactive sample test layout
                Surface(
                    color = Color(0xFFEAF5EE),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Item", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1.9f))
                        Text("Qty", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
                        Text("Price", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        Text("Amount", fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text("ජෙලි 10", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1.9f))
                    Text("2", fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
                    Text("10.00", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    Text("20.00", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text("මුරුක්කු 10", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1.9f))
                    Text("1", fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
                    Text("10.00", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    Text("10.00", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                }
                HorizontalDivider(color = StocklineColors.BorderSoft)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                    Text("LKR 30.00", fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Thank you for your business!",
                    fontStyle = FontStyle.Italic,
                    fontSize = 12.sp,
                    color = StocklineColors.MutedText,
                )
                TextButton(onClick = onToggleRaw) {
                    Text(
                        text = if (showRawPreview) "Styled view" else "Text (${activeColumns}c)",
                        fontSize = 11.sp,
                        color = StocklineColors.PrimaryGreen,
                    )
                }
            }
            Text(
                text = ReceiptFormatter.POWERED_BY_FOOTER,
                fontSize = 10.sp,
                color = StocklineColors.MutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Bottom serrated zigzag paper edge
        SerratedEdge(topEdge = false)
    }
}

@Composable
private fun SerratedEdge(topEdge: Boolean) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(9.dp),
    ) {
        val teethCount = 24
        val step = size.width / teethCount
        val path = Path()
        if (topEdge) {
            path.moveTo(0f, size.height)
            for (i in 0 until teethCount) {
                path.lineTo(i * step + step / 2f, 0f)
                path.lineTo((i + 1) * step, size.height)
            }
            path.close()
        } else {
            path.moveTo(0f, 0f)
            for (i in 0 until teethCount) {
                path.lineTo(i * step + step / 2f, size.height)
                path.lineTo((i + 1) * step, 0f)
            }
            path.close()
        }
        drawPath(path, color = Color.White)
    }
}

@Composable
private fun ReceiptMetaLine(label: String, value: String, boldValue: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = StocklineColors.MutedText,
            modifier = Modifier.width(102.dp),
        )
        Text(":  ", fontSize = 12.sp, color = StocklineColors.MutedText)
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium,
            color = StocklineColors.ForestGreen,
        )
    }
}

@Composable
private fun ReceiptStatusLine(status: SyncStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Status",
            fontSize = 12.sp,
            color = StocklineColors.MutedText,
            modifier = Modifier.width(102.dp),
        )
        Text(":  ", fontSize = 12.sp, color = StocklineColors.MutedText)
        val (text, tint, icon) = when (status) {
            SyncStatus.SYNCED -> Triple("Synced", StocklineColors.PrimaryGreen, Icons.Default.CheckCircle)
            SyncStatus.PENDING -> Triple("Pending Sync", StocklineColors.WarningFg, Icons.Default.Schedule)
            SyncStatus.NEEDS_REVIEW -> Triple("Needs Review", StocklineColors.ErrorFg, Icons.Default.Warning)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint)
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        }
    }
}

private fun formatReceiptDate(iso: String): String =
    runCatching { printerColomboFormatter.format(Instant.parse(iso)) }.getOrElse { iso }

private fun saveReceiptAsPdf(context: Context, jobTitle: String, receiptText: String) {
    val printManager = context.getSystemService(PrintManager::class.java) ?: return
    val lines = receiptText.trimEnd().split("\n")
    val adapter = object : PrintDocumentAdapter() {
        private var currentAttributes: PrintAttributes? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            currentAttributes = newAttributes
            val info = PrintDocumentInfo.Builder("$jobTitle.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val attrs = currentAttributes ?: PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
            val pdf = PrintedPdfDocument(context, attrs)
            try {
                val page = pdf.startPage(0)
                val canvas = page.canvas
                val paint = Paint().apply {
                    color = AndroidColor.parseColor("#132C25")
                    typeface = Typeface.MONOSPACE
                    textSize = 11f
                    isAntiAlias = true
                }
                var y = 48f
                for (line in lines) {
                    canvas.drawText(line, 36f, y, paint)
                    y += 16f
                }
                pdf.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (err: Exception) {
                callback.onWriteFailed(err.message)
            } finally {
                pdf.close()
            }
        }
    }
    printManager.print(jobTitle, adapter, null)
}
