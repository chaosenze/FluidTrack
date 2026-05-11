/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.wear

import android.app.Application
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.wear.compose.material.*
import com.chaosenze.fluidtrack.R
import com.chaosenze.fluidtrack.wear.common.WearPaths
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "FluidTrackWear"
private const val SUMMARY_TIMEOUT_MS = 6_000L

private val BG      = Color(0xFF0D1117)
private val SURFACE = Color(0xFF161B22)
private val TEAL    = Color(0xFF00C9A7)
private val CORAL   = Color(0xFFFF6B6B)
private val BLUE    = Color(0xFF58A6FF)
private val DIM     = Color(0xFF8B949E)

data class WearSummary(
    val intakeMl: Int            = 0,
    val outputMl: Int            = 0,
    val lastIntakeTime: String   = "-",
    val lastIntakeAmount: String = "-",
    val lastOutputTime: String   = "-",
    val lastOutputAmount: String = "-"
)

data class WearUiState(
    val summary: WearSummary = WearSummary(),
    val loading: Boolean     = true,
    val error: Boolean       = false,
    val errorMsg: String     = "",
    val showAddSheet: Boolean = false
)

// ══════════════════════════════════════════════════════════════════════════════
//  VIEWMODEL
// ══════════════════════════════════════════════════════════════════════════════

class WearMainViewModel(app: Application) :
    AndroidViewModel(app),
    MessageClient.OnMessageReceivedListener {

    private val ctx = app
    private val _state = MutableStateFlow(WearUiState())
    val state: StateFlow<WearUiState> = _state.asStateFlow()

    private var summaryJob: Job? = null
    private var summaryWaiter: CompletableDeferred<Unit>? = null

    fun bindListener() {
        Wearable.getMessageClient(ctx).addListener(this)
    }

    fun unbindListener() {
        Wearable.getMessageClient(ctx).removeListener(this)
    }

    fun showAddSheet() { _state.update { it.copy(showAddSheet = true) } }
    fun hideAddSheet() { _state.update { it.copy(showAddSheet = false) } }

    override fun onMessageReceived(event: MessageEvent) {
        Log.d(TAG, "Message received: ${event.path}")
        if (event.path != WearPaths.SUMMARY_RESPONSE &&
            event.path != WearPaths.ENTRY_SAVED) return

        val parts = String(event.data).split(WearPaths.SEP)
        if (parts.size < 6) return

        val newSummary = WearSummary(
            intakeMl         = parts[0].toIntOrNull() ?: 0,
            outputMl         = parts[1].toIntOrNull() ?: 0,
            lastIntakeTime   = parts[2],
            lastIntakeAmount = parts[3],
            lastOutputTime   = parts[4],
            lastOutputAmount = parts[5]
        )
        _state.update {
            it.copy(
                summary      = newSummary,
                loading      = false,
                error        = false,
                showAddSheet = false
            )
        }
        summaryWaiter?.complete(Unit)
    }

    fun requestSummary() {
        summaryJob?.cancel()
        _state.update { it.copy(loading = true, error = false) }
        summaryJob = viewModelScope.launch {
            try {
                val node = findPhoneNode()
                if (node == null) {
                    Log.w(TAG, "No phone node found")
                    _state.update {
                        it.copy(
                            loading  = false,
                            error    = true,
                            errorMsg = ctx.getString(
                                R.string.error_phone_not_found,
                                WearPaths.PHONE_CAPABILITY
                            )
                        )
                    }
                    return@launch
                }

                val waiter = CompletableDeferred<Unit>()
                summaryWaiter = waiter

                Wearable.getMessageClient(ctx)
                    .sendMessage(node.id, WearPaths.REQUEST_SUMMARY, byteArrayOf())
                    .await()

                val response = withTimeoutOrNull(SUMMARY_TIMEOUT_MS) { waiter.await() }
                if (response == null) {
                    Log.w(TAG, "Timeout — no response from phone")
                    _state.update {
                        it.copy(
                            loading  = false,
                            error    = true,
                            errorMsg = ctx.getString(R.string.error_no_response_from_phone)
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "requestSummary error: ${e.message}")
                _state.update {
                    it.copy(
                        loading  = false,
                        error    = true,
                        errorMsg = e.message ?: ctx.getString(R.string.error_unknown)
                    )
                }
            } finally {
                summaryWaiter = null
            }
        }
    }

    fun sendEntry(type: String, amount: Int) {
        viewModelScope.launch {
            try {
                val node = findPhoneNode() ?: run {
                    _state.update { it.copy(error = true) }
                    return@launch
                }
                val payload = "$type${WearPaths.SEP}$amount${WearPaths.SEP}".toByteArray()
                Wearable.getMessageClient(ctx)
                    .sendMessage(node.id, WearPaths.ADD_ENTRY, payload)
                    .await()
            } catch (e: Exception) {
                Log.e(TAG, "sendEntry error: ${e.message}")
                _state.update { it.copy(error = true) }
            }
        }
    }

    private suspend fun findPhoneNode(): Node? {
        return try {
            val capResult = Wearable.getCapabilityClient(ctx)
                .getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await()
            val capNode = capResult.nodes.firstOrNull()
            if (capNode != null) {
                Log.d(TAG, "Found phone via capability: ${capNode.id}")
                return capNode
            }
            val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
            Log.d(TAG, "Connected nodes: ${nodes.size}")
            nodes.firstOrNull()
        } catch (e: Exception) {
            Log.e(TAG, "findPhoneNode error: ${e.message}")
            null
        }
    }

    override fun onCleared() {
        unbindListener()
        super.onCleared()
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  ACTIVITY
// ══════════════════════════════════════════════════════════════════════════════

class WearMainActivity : ComponentActivity() {

    private val vm: WearMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by vm.state.collectAsState()
            FluidTrackWearApp(
                summary      = state.summary,
                loading      = state.loading,
                error        = state.error,
                errorMsg     = state.errorMsg,
                showAdd      = state.showAddSheet,
                onAddClick   = vm::showAddSheet,
                onAddDismiss = vm::hideAddSheet,
                onSaveEntry  = vm::sendEntry,
                onRetry      = vm::requestSummary
            )
        }
    }

    override fun onResume() {
        super.onResume()
        vm.bindListener()
        vm.requestSummary()
    }

    override fun onPause() {
        super.onPause()
        vm.unbindListener()
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  ROOT COMPOSABLE
// ══════════════════════════════════════════════════════════════════════════════

@Composable
fun FluidTrackWearApp(
    summary: WearSummary,
    loading: Boolean,
    error: Boolean,
    errorMsg: String,
    showAdd: Boolean,
    onAddClick: () -> Unit,
    onAddDismiss: () -> Unit,
    onSaveEntry: (type: String, amount: Int) -> Unit,
    onRetry: () -> Unit
) {
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BG)
        ) {
            when {
                loading -> LoadingScreen()
                error   -> ErrorScreen(errorMsg = errorMsg, onRetry = onRetry)
                showAdd -> AddEntryScreen(onDismiss = onAddDismiss, onSave = onSaveEntry)
                else    -> SummaryScreen(summary = summary, onAddClick = onAddClick)
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  LOADING
// ══════════════════════════════════════════════════════════════════════════════

@Composable
fun LoadingScreen() {
    Column(
        modifier            = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(indicatorColor = TEAL, trackColor = SURFACE)
        Spacer(Modifier.height(8.dp))
        Text(
            text       = stringResource(R.string.connecting),
            color      = DIM,
            fontSize   = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  ERROR
// ══════════════════════════════════════════════════════════════════════════════

@Composable
fun ErrorScreen(errorMsg: String, onRetry: () -> Unit) {
    val fallback = stringResource(R.string.error_phone_unreachable)
    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text      = errorMsg.ifEmpty { fallback },
            color     = DIM,
            fontSize  = 11.sp,
            textAlign = TextAlign.Center,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(10.dp))
        CompactButton(
            onClick = onRetry,
            colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
        ) {
            Text(stringResource(R.string.retry), color = TEAL, fontSize = 11.sp)
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  SUMMARY
// ══════════════════════════════════════════════════════════════════════════════

@Composable
fun SummaryScreen(summary: WearSummary, onAddClick: () -> Unit) {
    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text       = stringResource(R.string.app_name),
            color      = TEAL,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        Row(
            modifier            = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TotalCard(
                modifier = Modifier.weight(1f),
                label    = stringResource(R.string.intake),
                value    = "${summary.intakeMl} ml",
                color    = TEAL
            )
            TotalCard(
                modifier = Modifier.weight(1f),
                label    = stringResource(R.string.excretion_short),
                value    = "${summary.outputMl} ml",
                color    = CORAL
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LastRow(
                prefix = "↑",
                time   = summary.lastIntakeTime,
                amount = summary.lastIntakeAmount,
                color  = TEAL
            )
            LastRow(
                prefix = "↓",
                time   = summary.lastOutputTime,
                amount = summary.lastOutputAmount,
                color  = CORAL
            )
        }

        Button(
            onClick  = onAddClick,
            modifier = Modifier.size(44.dp),
            colors   = ButtonDefaults.buttonColors(backgroundColor = TEAL)
        ) {
            Text(
                text       = "+",
                fontSize   = 22.sp,
                fontWeight = FontWeight.Bold,
                color      = BG
            )
        }
    }
}

@Composable
fun TotalCard(modifier: Modifier, label: String, value: String, color: Color) {
    Column(
        modifier            = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SURFACE)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text       = label,
            color      = DIM,
            fontSize   = 8.sp,
            fontFamily = FontFamily.Monospace,
            textAlign  = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text       = value,
            color      = color,
            fontSize   = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign  = TextAlign.Center
        )
    }
}

@Composable
fun LastRow(prefix: String, time: String, amount: String, color: Color) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(SURFACE)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(prefix, color = color,  fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text(
                text       = if (time == "-") "–" else time,
                color      = DIM,
                fontSize   = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Text(
            text       = if (amount == "-") "–" else "$amount ml",
            color      = color,
            fontSize   = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  ADD ENTRY — Step 20 ml, range 50–2000 ml
// ══════════════════════════════════════════════════════════════════════════════

private const val AMOUNT_MIN  = 50
private const val AMOUNT_MAX  = 2000
private const val AMOUNT_STEP = 20

@Composable
fun AddEntryScreen(onDismiss: () -> Unit, onSave: (type: String, amount: Int) -> Unit) {
    var amount by remember { mutableIntStateOf(300) }

    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text       = stringResource(R.string.new_entry),
            color      = DIM,
            fontSize   = 11.sp,
            fontFamily = FontFamily.Monospace,
            textAlign  = TextAlign.Center
        )

        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactButton(
                onClick = { if (amount - AMOUNT_STEP >= AMOUNT_MIN) amount -= AMOUNT_STEP },
                colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
            ) {
                Text("−", color = DIM, fontSize = 16.sp)
            }
            Text(
                text       = "$amount ml",
                color      = BLUE,
                fontSize   = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier   = Modifier.width(80.dp),
                textAlign  = TextAlign.Center
            )
            CompactButton(
                onClick = { if (amount + AMOUNT_STEP <= AMOUNT_MAX) amount += AMOUNT_STEP },
                colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
            ) {
                Text("+", color = DIM, fontSize = 16.sp)
            }
        }

        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Chip(
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, TEAL, RoundedCornerShape(50)),
                onClick  = { onSave("INTAKE", amount) },
                colors   = ChipDefaults.chipColors(backgroundColor = Color(0x2200C9A7)),
                label    = {
                    Text(
                        text      = stringResource(R.string.intake),
                        color     = TEAL,
                        fontSize  = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier  = Modifier.fillMaxWidth()
                    )
                }
            )
            Chip(
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, CORAL, RoundedCornerShape(50)),
                onClick  = { onSave("EXCRETION", amount) },
                colors   = ChipDefaults.chipColors(backgroundColor = Color(0x22FF6B6B)),
                label    = {
                    Text(
                        text      = stringResource(R.string.excretion_short),
                        color     = CORAL,
                        fontSize  = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier  = Modifier.fillMaxWidth()
                    )
                }
            )
        }

        CompactButton(
            onClick = onDismiss,
            colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
        ) {
            Text("✕", color = DIM, fontSize = 13.sp)
        }
    }
}
