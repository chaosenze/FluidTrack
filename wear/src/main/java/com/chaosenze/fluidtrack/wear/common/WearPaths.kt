/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.wear.common

object WearPaths {
    // Watch → Phone
    const val REQUEST_SUMMARY = "/request_summary"
    const val ADD_ENTRY       = "/add_entry"

    // Phone → Watch
    const val SUMMARY_RESPONSE = "/summary_response"
    const val ENTRY_SAVED      = "/entry_saved"

    const val SEP = "|"

    // Capability: Phone advertises this so Watch can find it reliably
    const val PHONE_CAPABILITY = "fluidtrack_phone"
}
