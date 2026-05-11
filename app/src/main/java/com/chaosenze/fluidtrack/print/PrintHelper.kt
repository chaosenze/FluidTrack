/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.print

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ── Datenmodell für den Druckbericht ──────────────────────────────────────────

data class EntryRow(
    val time: String,       // "08:30"
    val type: String,       // "Einnahme" / "Ausscheidung"
    val desc: String,       // Beschreibung (kann leer sein)
    val amount: Int,        // in ml
    val isIntake: Boolean
)

data class DayReport(
    val displayDate: String,      // "Mo., 10.03.2026"
    val intakeMl: Int,
    val outputMl: Int,
    val balance: Int,
    val excretionCount: Int,
    val entries: List<EntryRow>
)

// ── Hilfsklasse: HTML bauen + Druckdialog starten ─────────────────────────────

object PrintHelper {

    /**
     * Erstellt einen WebView mit dem generierten HTML-Bericht und öffnet
     * den Android-Druckdialog. Der WebView wird nur für den Druckvorgang
     * verwendet und danach vom GC freigegeben.
     */
    fun print(context: Context, reports: List<DayReport>, jobName: String = "FluidTrack Bericht") {
        val html = buildHtml(reports)

        // WebView darf NICHT ins Layout eingehängt sein – trotzdem funktioniert createPrintDocumentAdapter
        val webView = WebView(context)
        webView.settings.apply {
            javaScriptEnabled = false
            allowFileAccess = false
            allowContentAccess = false
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    private fun String.escapeHtml(): String = buildString(length) {
        for (c in this@escapeHtml) {
            when (c) {
                '&'  -> append("&amp;")
                '<'  -> append("&lt;")
                '>'  -> append("&gt;")
                '"'  -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    // ── HTML-Generator ────────────────────────────────────────────────────────

    private fun buildHtml(reports: List<DayReport>): String {
        val now = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMAN))

        return buildString {

            // ── Head ──────────────────────────────────────────────────────────
            append("""
                <!DOCTYPE html>
                <html lang="de">
                <head>
                  <meta charset="UTF-8">
                  <style>
                    * { box-sizing: border-box; margin: 0; padding: 0; }
                    body {
                      font-family: 'Helvetica Neue', Arial, sans-serif;
                      font-size: 13px;
                      color: #222;
                      padding: 28px 32px;
                    }

                    /* ── Kopfzeile ── */
                    .report-header {
                      display: flex;
                      justify-content: space-between;
                      align-items: flex-end;
                      border-bottom: 2px solid #333;
                      padding-bottom: 8px;
                      margin-bottom: 24px;
                    }
                    .report-title { font-size: 20px; font-weight: bold; }
                    .report-meta  { font-size: 11px; color: #888; text-align: right; }

                    /* ── Tages-Block ── */
                    .day-section {
                      margin-bottom: 32px;
                      page-break-inside: avoid;
                    }
                    .day-header {
                      font-size: 16px;
                      font-weight: bold;
                      background: #f5f5f5;
                      border-left: 4px solid #00796b;
                      padding: 6px 10px;
                      margin-bottom: 10px;
                    }

                    /* ── Summary-Leiste ── */
                    .summary {
                      display: flex;
                      gap: 0;
                      margin-bottom: 12px;
                      border: 1px solid #e0e0e0;
                      border-radius: 6px;
                      overflow: hidden;
                    }
                    .summary-item {
                      flex: 1;
                      text-align: center;
                      padding: 8px 4px;
                      border-right: 1px solid #e0e0e0;
                    }
                    .summary-item:last-child { border-right: none; }
                    .summary-label {
                      font-size: 9px;
                      letter-spacing: 0.06em;
                      text-transform: uppercase;
                      color: #888;
                      margin-bottom: 3px;
                    }
                    .summary-value {
                      font-size: 15px;
                      font-weight: bold;
                      font-family: monospace;
                    }
                    .intake  { color: #2e7d32; }
                    .output  { color: #c62828; }
                    .balance-pos { color: #00796b; }
                    .balance-neg { color: #c62828; }
                    .neutral { color: #333; }

                    /* ── Eintrags-Tabelle ── */
                    table {
                      width: 100%;
                      border-collapse: collapse;
                      font-size: 12px;
                    }
                    th {
                      background: #eeeeee;
                      font-weight: bold;
                      text-align: left;
                      padding: 6px 8px;
                      border: 1px solid #ccc;
                      font-size: 11px;
                      letter-spacing: 0.04em;
                    }
                    td {
                      padding: 5px 8px;
                      border: 1px solid #e0e0e0;
                      vertical-align: middle;
                    }
                    tr:nth-child(even) td { background: #fafafa; }

                    /* ── Seitenumbruch zwischen Tagen (für mehrseitigen Druck) ── */
                    .day-section + .day-section { page-break-before: auto; }
                  </style>
                </head>
                <body>
            """.trimIndent())

            // ── Kopfzeile des Dokuments ──────────────────────────────────────
            append("""
                <div class="report-header">
                  <div class="report-title">💧 FluidTrack – Flüssigkeitsprotokoll</div>
                  <div class="report-meta">Erstellt am $now<br>${reports.size} Tag${if (reports.size != 1) "e" else ""}</div>
                </div>
            """.trimIndent())

            // ── Ein Block pro Tag ────────────────────────────────────────────
            for (report in reports) {
                val balStr = if (report.balance >= 0) "+${report.balance}" else "${report.balance}"
                val balClass = if (report.balance >= 0) "balance-pos" else "balance-neg"

                append("""
                    <div class="day-section">
                      <div class="day-header">${report.displayDate.escapeHtml()}</div>

                      <div class="summary">
                        <div class="summary-item">
                          <div class="summary-label">Einnahme</div>
                          <div class="summary-value intake">${report.intakeMl} ml</div>
                        </div>
                        <div class="summary-item">
                          <div class="summary-label">Ausscheid.</div>
                          <div class="summary-value output">${report.outputMl} ml</div>
                        </div>
                        <div class="summary-item">
                          <div class="summary-label">Bilanz</div>
                          <div class="summary-value $balClass">$balStr ml</div>
                        </div>
                        <div class="summary-item">
                          <div class="summary-label">Anzahl</div>
                          <div class="summary-value neutral">${report.excretionCount}×</div>
                        </div>
                      </div>

                      <table>
                        <tr>
                          <th style="width:12%">Zeit</th>
                          <th style="width:20%">Typ</th>
                          <th>Beschreibung</th>
                          <th style="width:14%;text-align:right">Menge</th>
                        </tr>
                """.trimIndent())

                for (entry in report.entries) {
                    val cls = if (entry.isIntake) "intake" else "output"
                    val descText = entry.desc.ifBlank { "–" }
                    append("""
                        <tr>
                          <td>${entry.time.escapeHtml()}</td>
                          <td class="$cls">${entry.type.escapeHtml()}</td>
                          <td>${descText.escapeHtml()}</td>
                          <td class="$cls" style="text-align:right">${entry.amount} ml</td>
                        </tr>
                    """.trimIndent())
                }

                append("</table></div>")
            }

            append("</body></html>")
        }
    }
}
