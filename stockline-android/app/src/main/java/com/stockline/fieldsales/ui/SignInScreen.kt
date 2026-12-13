package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockline.fieldsales.BuildConfig
import com.stockline.fieldsales.R
import com.stockline.fieldsales.data.CredentialVault
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.network.ApiRejectedException
import com.stockline.fieldsales.network.SessionExpiredApiException
import com.stockline.fieldsales.network.StocklineApiClient
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException

@Composable
fun SignInScreen(
    database: StocklineDatabase,
    onSignedIn: () -> Unit,
    onOpenPrinterTest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    LaunchedEffect(database) {
        val savedCreds = withContext(Dispatchers.IO) { CredentialVault.load(database) }
        if (savedCreds != null) {
            if (username.isEmpty()) username = savedCreds.username
            if (password.isEmpty()) password = savedCreds.password
        }
    }
    var rememberCredentials by remember { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showServerConfig by remember { mutableStateOf(false) }
    var debugApiUrl by remember { mutableStateOf(StocklineApiClient.resolveBaseUrl(database)) }

    Scaffold(containerColor = Color(0xFFEAF5EE)) { insets ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding(),
        ) {
            SignInLandscapeFooter(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .height(78.dp),
            )

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF06251D), Color(0xFF0A392C), Color(0xFF0E4D3B)),
                            ),
                        ),
                ) {
                    // Soft emerald wave arcs in top backdrop
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = Color(0x2835B67C),
                            radius = size.width * 0.48f,
                            center = Offset(size.width * 0.08f, size.height * 0.04f),
                        )
                        drawCircle(
                            color = Color(0x22269966),
                            radius = size.width * 0.44f,
                            center = Offset(size.width * 0.96f, size.height * 0.62f),
                        )
                        val bottomCurve = Path().apply {
                            moveTo(0f, size.height * 0.86f)
                            quadraticTo(size.width * 0.5f, size.height * 1.02f, size.width, size.height * 0.86f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(bottomCurve, color = Color(0xFFEAF5EE))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(50.dp),
                        ) {
                            Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(R.drawable.cosmo_icon),
                                    contentDescription = "Cosmo Stock Management logo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }

                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.White)) { append("Cosmo ") }
                                withStyle(SpanStyle(color = Color(0xFF7DF0A0))) { append("Stock ") }
                                withStyle(SpanStyle(color = Color.White)) { append("Management") }
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )

                        Text(
                            text = "COSMOSL · FIELD SALES",
                            fontSize = 10.sp,
                            letterSpacing = 1.8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF9DEAB8),
                        )

                        Text(
                            text = "Bill offline in the field. Sync when signal returns.",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = Color(0xFFD0E2DA),
                            textAlign = TextAlign.Center,
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassFeaturePill(
                                icon = Icons.Default.CloudOff,
                                title = "Offline Billing",
                                subtitle = "Create bills without internet",
                                modifier = Modifier.weight(1f),
                            )
                            VerticalDivider(
                                color = Color(0x3883F2A2),
                                modifier = Modifier.height(30.dp),
                            )
                            GlassFeaturePill(
                                icon = Icons.Default.Print,
                                title = "ESC/POS Print",
                                subtitle = "Bluetooth & Classic printers",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-24).dp)
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFD3E6DC)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color(0xFFDDF5E6)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "Officer Sign In",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.ForestGreen,
                                )
                                Text(
                                    text = "Sign in once to download van stock & customers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp,
                                    color = StocklineColors.MutedText,
                                    lineHeight = 14.sp,
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFFEAF2ED))

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                            Text("Username", style = MaterialTheme.typography.labelMedium, color = StocklineColors.MutedText)
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            placeholder = { Text("Enter officer username") },
                            singleLine = true,
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = Color(0xFFF6FAF7),
                                focusedContainerColor = Color(0xFFF6FAF7),
                                unfocusedBorderColor = Color(0xFFD2E2D8),
                                focusedBorderColor = StocklineColors.PrimaryGreen,
                            ),
                            trailingIcon = {
                                if (username.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF198754),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                            Text("Password", style = MaterialTheme.typography.labelMedium, color = StocklineColors.MutedText)
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("Enter password") },
                            singleLine = true,
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = Color(0xFFF6FAF7),
                                focusedContainerColor = Color(0xFFF6FAF7),
                                unfocusedBorderColor = Color(0xFFD2E2D8),
                                focusedBorderColor = StocklineColors.PrimaryGreen,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password",
                                        tint = StocklineColors.MutedText,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = rememberCredentials,
                            onCheckedChange = { rememberCredentials = it },
                            enabled = !busy,
                            colors = CheckboxDefaults.colors(checkedColor = StocklineColors.PrimaryGreen),
                        )
                        Text(
                            text = "Save username & password on this phone",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = StocklineColors.DarkText,
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = StocklineColors.ErrorFg,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    val activeUrl = if (BuildConfig.DEBUG) debugApiUrl.trim() else BuildConfig.API_URL
                    val signInEnabled = !busy && username.isNotBlank() && password.isNotEmpty() && activeUrl.isNotBlank()
                    val buttonBrush = if (signInEnabled) {
                        Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0B5A42)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFF93B3A5), Color(0xFF7B9D8F)))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(buttonBrush)
                            .clickable(enabled = signInEnabled) {
                                busy = true
                                errorMessage = null
                                scope.launch {
                                    try {
                                        if (BuildConfig.DEBUG) {
                                            database.setDebugApiUrlOverride(debugApiUrl)
                                        }
                                        val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                                        val deviceId = database.getOrCreateDeviceId()
                                        val auth = StocklineApiClient.signIn(baseUrl, username.trim(), password)
                                        val bootstrap = StocklineApiClient.bootstrap(
                                            baseUrl = baseUrl,
                                            token = auth.token,
                                            expiresAt = auth.expiresAt,
                                            deviceId = deviceId,
                                        )
                                        database.saveBootstrap(bootstrap)
                                        if (rememberCredentials) {
                                            CredentialVault.save(database, username.trim(), password)
                                        } else {
                                            CredentialVault.clear(database)
                                        }
                                        password = ""
                                        onSignedIn()
                                    } catch (error: ApiRejectedException) {
                                        errorMessage = error.message
                                    } catch (error: SessionExpiredApiException) {
                                        errorMessage = error.message?.takeIf { it.isNotBlank() }
                                            ?: "Invalid username or password."
                                    } catch (error: IOException) {
                                        errorMessage = if (error.message?.startsWith("Server unavailable") == true) {
                                            error.message
                                        } else {
                                            "Could not reach Cosmo Stock API ($activeUrl). Check your connection."
                                        }
                                    } catch (_: JSONException) {
                                        errorMessage = "Unexpected response from Cosmo Stock server."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (busy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("Preparing device…", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                Text("Sign In", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x38000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenPrinterTest,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Color(0xFFCADFD4)),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .fillMaxWidth(0.76f)
                            .height(38.dp),
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Receipt Printer Test", color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }

                    if (BuildConfig.DEBUG) {
                        TextButton(
                            onClick = { showServerConfig = !showServerConfig },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(if (showServerConfig) "Hide server URL" else "Server URL ($debugApiUrl)", fontSize = 11.sp)
                        }
                        if (showServerConfig) {
                            OutlinedTextField(
                                value = debugApiUrl,
                                onValueChange = { debugApiUrl = it },
                                label = { Text("Debug API URL (ending in /v1)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { debugApiUrl = "http://localhost:4000/v1" },
                                    modifier = Modifier.weight(1f),
                                ) { Text("ADB localhost") }
                                OutlinedButton(
                                    onClick = { debugApiUrl = "http://10.0.2.2:4000/v1" },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Emulator 10.0.2.2") }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun GlassFeaturePill(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0x2E1A614A),
        border = BorderStroke(1.dp, Color(0x457CE89E)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0x3866E493)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFF9CF8BA), modifier = Modifier.size(16.dp))
            }
            Column {
                Text(title, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color(0xFFC5DFD2), fontSize = 10.sp, lineHeight = 12.sp)
            }
        }
    }
}
