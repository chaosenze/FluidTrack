/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack

import android.util.Log
import com.chaosenze.fluidtrack.common.WearPaths
import com.chaosenze.fluidtrack.data.EntryType
import com.chaosenze.fluidtrack.data.FluidDatabase
import com.chaosenze.fluidtrack.data.FluidEntry
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class WearListenerService : WearableListenerService() {

    private val scope   = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    companion object {
        private const val TAG = "WearListenerService"
    }

    // ── Verbindungsstatus-Logging ─────────────────────────────────────────────

    override fun onPeerConnected(peer: Node) {
        super.onPeerConnected(peer)
        Log.i(TAG, "Peer connected: ${peer.displayName} (${peer.id})")
    }

    override fun onPeerDisconnected(peer: Node) {
        super.onPeerDisconnected(peer)
        Log.i(TAG, "Peer disconnected: ${peer.displayName} (${peer.id})")
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        super.onChannelOpened(channel)
        Log.i(TAG, "Channel opened: ${channel.path} from ${channel.nodeId}")
    }

    // ── Nachrichten empfangen ─────────────────────────────────────────────────

    override fun onMessageReceived(event: MessageEvent) {
        Log.i(TAG, "Message received: path=${event.path} from=${event.sourceNodeId}")

        when (event.path) {
            WearPaths.REQUEST_SUMMARY -> {
                Log.d(TAG, "Handling REQUEST_SUMMARY")
                scope.launch {
                    try {
                        val summary = buildSummaryPayload()
                        sendToWatch(event.sourceNodeId, WearPaths.SUMMARY_RESPONSE, summary)
                        Log.d(TAG, "SUMMARY_RESPONSE sent successfully")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling REQUEST_SUMMARY: ${e.message}", e)
                    }
                }
            }

            WearPaths.ADD_ENTRY -> {
                Log.d(TAG, "Handling ADD_ENTRY: ${String(event.data)}")
                scope.launch {
                    try {
                        val parts  = String(event.data).split(WearPaths.SEP)
                        if (parts.size >= 2) {
                            val type   = EntryType.valueOf(parts[0])
                            val amount = parts[1].toIntOrNull() ?: return@launch
                            val desc   = if (parts.size >= 3) parts[2] else ""

                            FluidDatabase.getInstance(this@WearListenerService)
                                .fluidDao()
                                .insert(
                                    FluidEntry(
                                        date        = LocalDate.now().format(dateFmt),
                                        time        = LocalTime.now().format(timeFmt),
                                        type        = type,
                                        amountMl    = amount,
                                        description = desc
                                    )
                                )
                            Log.d(TAG, "Entry saved: $type $amount ml")

                            val summary = buildSummaryPayload()
                            sendToWatch(event.sourceNodeId, WearPaths.ENTRY_SAVED, summary)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling ADD_ENTRY: ${e.message}", e)
                    }
                }
            }

            else -> Log.w(TAG, "Unknown path: ${event.path}")
        }
    }

    private suspend fun buildSummaryPayload(): ByteArray {
        val today   = LocalDate.now().format(dateFmt)
        val dao     = FluidDatabase.getInstance(this).fluidDao()
        val entries = dao.getEntriesForDate(today).firstOrNull() ?: emptyList()

        val intakeMl = entries.filter { it.type == EntryType.INTAKE    }.sumOf { it.amountMl }
        val outputMl = entries.filter { it.type == EntryType.EXCRETION }.sumOf { it.amountMl }

        val lastIntake = entries.filter { it.type == EntryType.INTAKE    }.maxByOrNull { it.time }
        val lastOutput = entries.filter { it.type == EntryType.EXCRETION }.maxByOrNull { it.time }

        val payload = listOf(
            intakeMl.toString(),
            outputMl.toString(),
            lastIntake?.time              ?: "-",
            lastIntake?.amountMl?.toString() ?: "-",
            lastOutput?.time              ?: "-",
            lastOutput?.amountMl?.toString() ?: "-"
        ).joinToString(WearPaths.SEP)

        Log.d(TAG, "Summary payload: $payload")
        return payload.toByteArray()
    }

    private suspend fun sendToWatch(nodeId: String, path: String, payload: ByteArray) {
        Log.d(TAG, "Sending $path to $nodeId")
        Wearable.getMessageClient(this)
            .sendMessage(nodeId, path, payload)
            .await()
    }
}