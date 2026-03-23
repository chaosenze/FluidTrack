/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.wear

import com.google.android.gms.wearable.WearableListenerService

/**
 * Wear-seitiger Listener – aktuell nur als Platzhalter registriert.
 * Die Nachrichten vom Phone werden direkt in WearMainActivity verarbeitet,
 * solange die App geöffnet ist. Dieser Service würde Hintergrund-Updates
 * ermöglichen (z.B. Complications für ein Watchface), falls später benötigt.
 */
class WearDataListenerService : WearableListenerService()
