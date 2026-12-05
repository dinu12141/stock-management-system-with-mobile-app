package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.stockline.fieldsales.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.BuildConfig
import com.stockline.fieldsales.data.CredentialVault
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.network.ApiRejectedException
import com.stockline.fieldsales.network.StocklineApiClient
import java.io.IOException
import kotlinx.coroutines.launch
import org.json.JSONException

@Composable
fun SignInScreen(
    database: StocklineDatabase,
    onSignedIn: () -> Unit,
    onOpenPrinterTest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val savedCreds = remember(database) { CredentialVault.load(database) }
    var username by remember { mutableStateOf(savedCreds?.username ?: "") }
    var password by remember { mutableStateOf(savedCreds?.password ?: "") }
    var rememberCredentials by remember { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showServerConfig by remember { mutableStateOf(false) }
    var debugApiUrl by remember { mutableStateOf(StocklineApiClient.resolveBaseUrl(database)) }

    Scaffold(containerColor = StocklineColors.SurfaceBg) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Surface(
                color = StocklineColors.ForestGreen,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.cosmo_icon),
                                contentDescription = "Cosmo Stock Management logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        Column {
                            Text(
                                text = "Cosmo Stock Management",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "COSMOSL · FIELD SALES",
                                style = MaterialTheme.typography.labelSmall,
                                color = StocklineColors.LimeAccent,
                            )
                        }
                    }
                    Text(
                        text = "Bill offline in the field. Sync when signal returns.",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFD0E2DA),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeatureBadge(Icons.Default.CloudOff, "Offline Billing", Modifier.weight(1f))
                        FeatureBadge(Icons.Default.Print, "ESC/POS Print", Modifier.weight(1f))
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Officer sign in",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Sign in online once to download your van stock, customer list, and device receipt allotment.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklineColors.MutedText,
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            checked = rememberCredentials,
                            onCheckedChange = { rememberCredentials = it },
                            enabled = !busy,
                        )
                        Text(
                            text = "Save username & password on this phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.DarkText,
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(10.dp),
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
                    Button(
                        enabled = !busy && username.isNotBlank() && password.isNotEmpty() && activeUrl.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        onClick = {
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
                                } catch (_: IOException) {
                                    errorMessage = "Could not reach Stockline API ($activeUrl). Check your connection."
                                } catch (_: JSONException) {
                                    errorMessage = "Unexpected response from Stockline server."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.size(8.dp))
                            Text("Preparing device…")
                        } else {
                            Text("Sign in & Setup Offline")
                        }
                    }

                    if (BuildConfig.DEBUG) {
                        TextButton(onClick = { showServerConfig = !showServerConfig }) {
                            Text(if (showServerConfig) "Hide server URL" else "Server URL (${debugApiUrl})")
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
                        OutlinedButton(
                            onClick = onOpenPrinterTest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Receipt printer test")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureBadge(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFF153F34),
        border = BorderStroke(1.dp, Color(0xFF2B574A)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = StocklineColors.LimeAccent, modifier = Modifier.size(18.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}
