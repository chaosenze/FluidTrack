/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.*
import com.chaosenze.fluidtrack.wear.common.WearPaths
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

    private suspend fun findPhoneNode(): Node? {
        return try {
            val capResult = Wearable.getCapabilityClient(this)
                .getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await()
            val capNode = capResult.nodes.firstOrNull()
            if (capNode != null) {
                Log.d(TAG, "Found phone via capability: ${capNode.id} (${capNode.displayName})")
                return capNode
            }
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
            text       = "Verbinde…",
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
    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text      = errorMsg,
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
            Text("Retry", color = TEAL, fontSize = 11.sp)
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
//  SUMMARY  –  alles sichtbar ohne Scrollen
// ══════════════════════════════════════════════════════════════════════════════
//
//  Layout (von oben nach unten, ~195 dp Nutzhöhe bei runden Uhren):
//
//    ┌─────────────────────────┐
//    │      FluidTrack         │  10 dp top-padding
//    ├──────────┬──────────────┤
//    │ 💧 450ml │  🚿 300ml   │  große Kacheln
//    ├──────────┴──────────────┤
//    │ ↑ 12:30  · 250 ml      │  letzte Einnahme
//    │ ↓ 11:00  · 150 ml      │  letzte Ausscheidung
//    ├─────────────────────────┤
//    │           [+]           │  immer sichtbar
//    └─────────────────────────┘

@Composable
fun SummaryScreen(summary: WearSummary, onAddClick: () -> Unit) {
    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // ── Titel ───────────────────────────────────────────────────────────
        Text(
            text       = "FluidTrack",
            color      = TEAL,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        // ── Totale ──────────────────────────────────────────────────────────
        Row(
            modifier            = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TotalCard(
                modifier = Modifier.weight(1f),
                label    = "Einnahme",
                value    = "${summary.intakeMl} ml",
                color    = TEAL
            )
            TotalCard(
                modifier = Modifier.weight(1f),
                label    = "Ausscheid.",
                value    = "${summary.outputMl} ml",
                color    = CORAL
            )
        }

        // ── Letzte Einträge ──────────────────────────────────────────────────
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

        // ── + Button ────────────────────────────────────────────────────────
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

// ── Kleine Kachel für Tageswert ──────────────────────────────────────────────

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

// ── Kompakte Zeile für letzten Eintrag ──────────────────────────────────────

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
//  ADD ENTRY  –  kompaktes Eingabe-Sheet
// ══════════════════════════════════════════════════════════════════════════════
//
//  Layout:
//
//    ┌─────────────────────────┐
//    │      Neuer Eintrag      │
//    │   [ - ]  250 ml  [ + ]  │
//    │  [Einnahme] [Ausscheid] │
//    │           [X]           │
//    └─────────────────────────┘

@Composable
fun AddEntryScreen(onDismiss: () -> Unit, onSave: (type: String, amount: Int) -> Unit) {
    var amount by remember { mutableIntStateOf(300) }
    val amountMod = 20

    Column(
        modifier            = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // ── Titel ───────────────────────────────────────────────────────────
        Text(
            text       = "Neuer Eintrag",
            color      = DIM,
            fontSize   = 11.sp,
            fontFamily = FontFamily.Monospace,
            textAlign  = TextAlign.Center
        )

        // ── Mengenwahl ──────────────────────────────────────────────────────
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactButton(
                onClick = { if (amount > 50) amount -= amountMod },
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
                onClick = { if (amount < 2000) amount += amountMod },
                colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
            ) {
                Text("+", color = DIM, fontSize = 16.sp)
            }
        }

        // ── Typ-Buttons ─────────────────────────────────────────────────────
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
                        text      = "Einnahme",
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
                        text      = "Ausscheid.",
                        color     = CORAL,
                        fontSize  = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier  = Modifier.fillMaxWidth()
                    )
                }
            )
        }

        // ── Abbrechen ───────────────────────────────────────────────────────
        CompactButton(
            onClick = onDismiss,
            colors  = ButtonDefaults.buttonColors(backgroundColor = SURFACE)
        ) {
            Text("✕", color = DIM, fontSize = 13.sp)
        }
    }
}
