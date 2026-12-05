package com.stockline.fieldsales.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.stockline.fieldsales.data.CredentialVault
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.network.ApiRejectedException
import com.stockline.fieldsales.network.SessionExpiredApiException
import com.stockline.fieldsales.network.StocklineApiClient
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncOutcome {
    SUCCESS,
    CONFLICTS_FOUND,
    SESSION_EXPIRED,
    NO_SESSION,
    RETRY_LATER,
}

data class SyncRuntimeState(
    val isSyncing: Boolean = false,
    val isOnline: Boolean = false,
    val statusMessage: String? = null,
    val lastCompletedEpochMs: Long = 0L,
)

object SyncCoordinator {
    private const val WORK_NAME = "stockline_offline_sync"
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SyncRuntimeState())
    val state: StateFlow<SyncRuntimeState> = _state.asStateFlow()

    @Volatile
    private var networkCallbackRegistered = false

    fun startMonitoringNetwork(context: Context) {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        _state.value = _state.value.copy(isOnline = hasValidatedInternet(cm))
        if (networkCallbackRegistered) return
        synchronized(this) {
            if (networkCallbackRegistered) return
            networkCallbackRegistered = true
            runCatching {
                cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        updateConnectivity(appContext, cm)
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        updateConnectivity(appContext, cm)
                    }

                    override fun onLost(network: Network) {
                        _state.value = _state.value.copy(isOnline = hasValidatedInternet(cm))
                    }
                })
            }
        }
    }

    private fun updateConnectivity(appContext: Context, cm: ConnectivityManager) {
        val wasOnline = _state.value.isOnline
        val nowOnline = hasValidatedInternet(cm)
        _state.value = _state.value.copy(isOnline = nowOnline)
        if (!wasOnline && nowOnline) {
            scope.launch {
                val db = StocklineDatabase.getInstance(appContext)
                val session = db.getActiveSession() ?: return@launch
                val summary = db.getSyncSummary(session.officerId)
                if (summary.totalPending > 0 && !session.sessionExpired) {
                    syncNow(appContext)
                }
            }
        }
    }

    fun scheduleBackgroundSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun syncNow(context: Context): SyncOutcome = mutex.withLock {
        val appContext = context.applicationContext
        val db = StocklineDatabase.getInstance(appContext)
        var session = db.getActiveSession() ?: return@withLock SyncOutcome.NO_SESSION
        val baseUrl = StocklineApiClient.resolveBaseUrl(db)

        if (session.token.isBlank() || session.sessionExpired) {
            val saved = CredentialVault.load(db)?.takeIf { it.username.equals(session.username, ignoreCase = true) }
            if (saved != null) {
                val refreshed = runCatching { StocklineApiClient.signIn(baseUrl, saved.username, saved.password) }.getOrNull()
                if (refreshed != null) {
                    db.updateSessionToken(session.officerId, refreshed.token, refreshed.expiresAt)
                    session = db.getSessionByOfficer(session.officerId) ?: session
                }
            }
        }

        if (session.token.isBlank() || session.sessionExpired) {
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = "Session expired. Sign in again to sync.",
            )
            return@withLock SyncOutcome.SESSION_EXPIRED
        }

        _state.value = _state.value.copy(isSyncing = true, statusMessage = "Syncing with Stockline…")
        return@withLock try {
            val pendingCustomers = db.getPendingCustomers(session.officerId)
            val pendingSales = db.getPendingSales(session.officerId)
            val pendingCollections = db.getPendingCollections(session.officerId)

            suspend fun runSync(tokenToUse: String) = StocklineApiClient.syncBatch(
                baseUrl = baseUrl,
                token = tokenToUse,
                officerId = session.officerId,
                deviceId = session.deviceId,
                customers = pendingCustomers,
                sales = pendingSales,
                collections = pendingCollections,
            )

            val response = try {
                runSync(session.token)
            } catch (expired: SessionExpiredApiException) {
                val saved = CredentialVault.load(db)?.takeIf { it.username.equals(session.username, ignoreCase = true) }
                    ?: throw expired
                val refreshed = StocklineApiClient.signIn(baseUrl, saved.username, saved.password)
                db.updateSessionToken(session.officerId, refreshed.token, refreshed.expiresAt)
                runSync(refreshed.token)
            }

            db.applySyncResult(session.officerId, response)
            val conflicts = response.customerResults.count { !it.synced } +
                response.saleResults.count { !it.synced } +
                response.collectionResults.count { !it.synced }
            val syncedCount = response.customerResults.count { it.synced } +
                response.saleResults.count { it.synced } +
                response.collectionResults.count { it.synced }
            val msg = when {
                conflicts > 0 -> "Synced $syncedCount item(s). $conflicts item(s) need review."
                syncedCount > 0 -> "Synced $syncedCount offline item(s)."
                else -> "Stock and customers are up to date."
            }
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = msg,
                lastCompletedEpochMs = System.currentTimeMillis(),
            )
            if (conflicts > 0) SyncOutcome.CONFLICTS_FOUND else SyncOutcome.SUCCESS
        } catch (_: SessionExpiredApiException) {
            db.markSessionExpired(session.officerId, true)
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = "Session expired. Sign in again to sync.",
                lastCompletedEpochMs = System.currentTimeMillis(),
            )
            SyncOutcome.SESSION_EXPIRED
        } catch (error: ApiRejectedException) {
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = error.message ?: "Sync rejected by server.",
                lastCompletedEpochMs = System.currentTimeMillis(),
            )
            SyncOutcome.CONFLICTS_FOUND
        } catch (_: IOException) {
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = "Offline — pending items will sync automatically when signal returns.",
                lastCompletedEpochMs = System.currentTimeMillis(),
            )
            SyncOutcome.RETRY_LATER
        }
    }

    private fun hasValidatedInternet(cm: ConnectivityManager): Boolean {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
