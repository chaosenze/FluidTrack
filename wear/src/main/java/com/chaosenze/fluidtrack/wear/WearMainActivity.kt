package com.chaosenze.fluidtrack.wear

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.*
import com.chaosenze.fluidtrack.common.WearPaths
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "FluidTrackWear"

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

class WearMainActivity : ComponentActivity(), MessageClient.OnMessageReceivedListener {

    private var summaryState = mutableStateOf(WearSummary())
    private var loadingState = mutableStateOf(true)
    private var errorState   = mutableStateOf(false)
    private var errorMsg     = mutableStateOf("Phone nicht erreichbar")
    private var showAddSheet = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FluidTrackWearApp(
                summary      = summaryState.value,
                loading      = loadingState.value,
                error        = errorState.value,
                errorMsg     = errorMsg.value,
                showAdd      = showAddSheet.value,
                onAddClick   = { showAddSheet.value = true },
                onAddDismiss = { showAddSheet.value = false },
                onSaveEntry  = { type, amount -> sendEntry(type, amount) },
                onRetry      = { requestSummary() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        Wearable.getMessageClient(this).addListener(this)
        requestSummary()
    }

    override fun onPause() {
        super.onPause()
        Wearable.getMessageClient(this).removeListener(this)
    }

    override fun onMessageReceived(event: MessageEvent) {
        Log.d(TAG, "Message received: ${event.path}")
        if (event.path == WearPaths.SUMMARY_RESPONSE ||
            event.path == WearPaths.ENTRY_SAVED) {
            val parts = String(event.data).split(WearPaths.SEP)
            if (parts.size >= 6) {
                summaryState.value = WearSummary(
                    intakeMl         = parts[0].toIntOrNull() ?: 0,
                    outputMl         = parts[1].toIntOrNull() ?: 0,
                    lastIntakeTime   = parts[2],
                    lastIntakeAmount = parts[3],
                    lastOutputTime   = parts[4],
                    lastOutputAmount = parts[5]
                )
            }
            loadingState.value = false
            errorState.value   = false
            showAddSheet.value = false
        }
    }

    // ── Node per Capability suchen (zuverlässiger als connectedNodes) ──────────
    private suspend fun findPhoneNode(): Node? {
        return try {
            // Erst per Capability suchen (beste Methode)
            val capResult = Wearable.getCapabilityClient(this)
                .getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await()
            val capNode = capResult.nodes.firstOrNull()
            if (capNode != null) {
                Log.d(TAG, "Found phone via capability: ${capNode.id} (${capNode.displayName})")
                return capNode
            }

            // Fallback: alle verbundenen Nodes
            val nodes = Wearable.getNodeClient(this).connectedNodes.await()
            Log.d(TAG, "Connected nodes: ${nodes.size} — ${nodes.map { it.displayName }}")
            nodes.firstOrNull()
        } catch (e: Exception) {
            Log.e(TAG, "findPhoneNode error: ${e.message}")
            null
        }
    }

    private fun requestSummary() {
        loadingState.value = true
        errorState.value   = false
        lifecycleScope.launch {
            try {
                val node = findPhoneNode()
                if (node == null) {
                    Log.w(TAG, "No phone node found")
                    errorMsg.value     = "Phone nicht gefunden\n(${WearPaths.PHONE_CAPABILITY})"
                    loadingState.value = false
                    errorState.value   = true
                    return@launch
                }

                Log.d(TAG, "Sending REQUEST_SUMMARY to ${node.displayName}")
                Wearable.getMessageClient(this@WearMainActivity)
                    .sendMessage(node.id, WearPaths.REQUEST_SUMMARY, byteArrayOf())
                    .await()

                // Timeout 6 Sekunden
                delay(6_000)
                if (loadingState.value) {
                    Log.w(TAG, "Timeout – no response from phone")
                    errorMsg.value     = "Keine Antwort vom Phone"
                    loadingState.value = false
                    errorState.value   = true
                }
            } catch (e: Exception) {
                Log.e(TAG, "requestSummary error: ${e.message}")
                errorMsg.value     = e.message ?: "Unbekannter Fehler"
                loadingState.value = false
                errorState.value   = true
            }
        }
    }

    private fun sendEntry(type: String, amount: Int) {
        lifecycleScope.launch {
            try {
                val node = findPhoneNode() ?: run {
                    errorState.value = true
                    return@launch
                }
                val payload = "$type${WearPaths.SEP}$amount${WearPaths.SEP}".toByteArray()
                Wearable.getMessageClient(this@WearMainActivity)
                    .sendMessage(node.id, WearPaths.ADD_ENTRY, payload)
                    .await()
            } catch (e: Exception) {
                Log.e(TAG, "sendEntry error: ${e.message}")
                errorState.value = true
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  COMPOSE UI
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
                loading -> {
                    Column(
                        modifier            = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(indicatorColor = TEAL, trackColor = SURFACE)
                        Text("Verbinde...", color = DIM, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                error -> {
                    Column(
                        modifier            = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text       = errorMsg,
                            color      = DIM,
                            fontSize   = 11.sp,
                            textAlign  = TextAlign.Center,
                            fontFamily = FontFamily.Monospace
                        )
                        CompactButton(
                            onClick = onRetry,
                            colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
                        ) {
                            Text("Retry", color = TEAL, fontSize = 11.sp)
                        }
                    }
                }
                showAdd -> AddEntryScreen(onDismiss = onAddDismiss, onSave = onSaveEntry)
                else    -> SummaryScreen(summary = summary, onAddClick = onAddClick)
            }
        }
    }
}

@Composable
fun SummaryScreen(summary: WearSummary, onAddClick: () -> Unit) {
    ScalingLazyColumn(
        modifier            = Modifier.fillMaxSize().background(BG),
        contentPadding      = PaddingValues(top = 28.dp, bottom = 80.dp, start = 8.dp, end = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Text("FluidTrack", color = TEAL, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SummaryCard(Modifier.weight(1f), "Einnahme",   "${summary.intakeMl} ml",  TEAL)
                SummaryCard(Modifier.weight(1f), "Ausscheid.", "${summary.outputMl} ml",  CORAL)
            }
        }
        item { LastEntryRow("Letzte Einnahme",   summary.lastIntakeTime, summary.lastIntakeAmount, TEAL)  }
        item { LastEntryRow("Letzte Ausscheid.",  summary.lastOutputTime, summary.lastOutputAmount, CORAL) }
        item {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick  = onAddClick,
                modifier = Modifier.size(48.dp),
                colors   = ButtonDefaults.buttonColors(backgroundColor = TEAL)
            ) {
                Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BG)
            }
        }
    }
}

@Composable
fun SummaryCard(modifier: Modifier, label: String, value: String, color: Color) {
    Chip(
        modifier = modifier, onClick = {}, enabled = false,
        colors   = ChipDefaults.chipColors(backgroundColor = SURFACE, disabledBackgroundColor = SURFACE),
        label = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = DIM,   fontSize = 9.sp,  fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                Text(value, color = color, fontSize = 15.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    )
}

@Composable
fun LastEntryRow(label: String, time: String, amount: String, color: Color) {
    Chip(
        modifier = Modifier.fillMaxWidth(), onClick = {}, enabled = false,
        colors   = ChipDefaults.chipColors(backgroundColor = SURFACE, disabledBackgroundColor = SURFACE),
        label = {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text(label,                              color = DIM,   fontSize = 9.sp,  fontFamily = FontFamily.Monospace)
                    Text(if (time == "-") "-" else time,    color = color, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (amount == "-") "-" else "$amount ml",
                    color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
                )
            }
        }
    )
}

@Composable
fun AddEntryScreen(onDismiss: () -> Unit, onSave: (type: String, amount: Int) -> Unit) {
    var amount by remember { mutableIntStateOf(250) }

    Column(
        Modifier.fillMaxSize().background(BG).padding(horizontal = 12.dp),
        Arrangement.Center, Alignment.CenterHorizontally
    ) {
        Text("Neuer Eintrag", color = DIM, fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton(onClick = { if (amount > 50) amount -= 50 },
                colors = ButtonDefaults.buttonColors(backgroundColor = SURFACE)) {
                Text("-", color = DIM, fontSize = 18.sp)
            }
            Text("$amount ml", color = BLUE, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center)
            CompactButton(onClick = { if (amount < 1000) amount += 50 },
                colors = ButtonDefaults.buttonColors(backgroundColor = SURFACE)) {
                Text("+", color = DIM, fontSize = 18.sp)
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(
                modifier = Modifier.weight(1f).border(1.dp, TEAL, RoundedCornerShape(50)),
                onClick  = { onSave("INTAKE", amount) },
                colors   = ChipDefaults.chipColors(backgroundColor = Color(0x2200C9A7)),
                label    = { Text("Einnahme", color = TEAL, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            )
            Chip(
                modifier = Modifier.weight(1f).border(1.dp, CORAL, RoundedCornerShape(50)),
                onClick  = { onSave("EXCRETION", amount) },
                colors   = ChipDefaults.chipColors(backgroundColor = Color(0x22FF6B6B)),
                label    = { Text("Ausscheid.", color = CORAL, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            )
        }

        Spacer(Modifier.height(6.dp))
        CompactButton(onClick = onDismiss, colors = ButtonDefaults.buttonColors(backgroundColor = SURFACE)) {
            Text("X", color = DIM, fontSize = 14.sp)
        }
    }
}
