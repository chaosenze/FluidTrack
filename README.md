# FluidTrack

**FluidTrack** (`com.chaosenze.fluidtrack`) is a personal fluid tracking app for Android with a Wear OS companion. Log daily fluid intake and excretion, view summaries, and interact directly from your wrist.

---

## Features

- **Fluid logging** — Record intake and excretion entries with amount, type, time, and optional description
- **Daily summary** — See total intake and output for the current day at a glance
- **Date navigation** — Browse and review past days
- **Print reports** — Generate date-range reports as printable HTML via Android `PrintManager`
- **Backup & restore** — Export and import the Room database as a ZIP archive via Android Storage Access Framework
- **Wear OS companion** — View today's summary and log new entries directly from the watch

---

## Architecture

### Modules

| Module  | Description              |
|---------|--------------------------|
| `app/`  | Main Android app (phone) |
| `wear/` | Wear OS companion app    |

### Shared

- `com.chaosenze.fluidtrack.common.WearPaths` — Message path constants and separator shared between phone and watch modules

### Database

Room database (`fluid_track.db`) with a single `FluidEntry` entity:

| Field         | Type        | Description               |
|---------------|-------------|---------------------------|
| `amountMl`    | `Int`       | Volume in millilitres     |
| `type`        | `EntryType` | `INTAKE` or `EXCRETION`   |
| `time`        | `String`    | Entry time                |
| `date`        | `String`    | Entry date (`YYYY-MM-DD`) |
| `description` | `String?`   | Optional note             |

The DAO exposes `getEntriesForDate(date: String): Flow<List<FluidEntry>>` for reactive UI updates.

---

## Wear OS Integration

Communication between phone and watch uses the **Wearable Data Layer API** (`MessageClient`).

### Message Paths (defined in `WearPaths.kt`)

| Path               | Direction     | Description                    |
|--------------------|---------------|--------------------------------|
| `REQUEST_SUMMARY`  | Watch → Phone | Request today's summary        |
| `SUMMARY_RESPONSE` | Phone → Watch | Summary payload                |
| `ADD_ENTRY`        | Watch → Phone | New entry from watch           |
| `ENTRY_SAVED`      | Phone → Watch | Confirmation + updated summary |

### Summary payload format

Fields are separated by `WearPaths.SEP`:

```
intakeMl|outputMl|lastIntakeTime|lastIntakeAmount|lastOutputTime|lastOutputAmount
```

### Node discovery

The watch locates the phone using `CapabilityClient.FILTER_REACHABLE` on `WearPaths.PHONE_CAPABILITY`, with a fallback to `NodeClient.connectedNodes`. The `MessageClient` listener is registered in `onResume` / unregistered in `onPause` to ensure reliable delivery.

---

## Wear OS UI (`WearMainActivity`)

Built with **Wear Compose** and Material3-inspired theming.

### Screens

**Summary screen** — Displays today's totals and the last intake/excretion entry. A `+` button opens the add-entry screen.

**Add entry screen** — Step through amounts in 20 ml increments (50–2000 ml) and tap **Einnahme** (intake) or **Ausscheid.** (excretion) to save.

**Loading state** — Shown while waiting for a response from the phone (6-second timeout).

**Error state** — Shown when the phone is unreachable or the request times out, with a **Retry** button.

### Color palette

| Token     | Hex       | Usage                   |
|-----------|-----------|-------------------------|
| `BG`      | `#0D1117` | Background              |
| `SURFACE` | `#161B22` | Cards / chips           |
| `TEAL`    | `#00C9A7` | Intake accent           |
| `CORAL`   | `#FF6B6B` | Excretion accent        |
| `BLUE`    | `#58A6FF` | Amount display          |
| `DIM`     | `#8B949E` | Labels / secondary text |

---

## Tech Stack

- **Language** — Kotlin
- **UI** — Jetpack Compose (phone), Wear Compose (watch)
- **Database** — Room
- **Theming** — Material3 (`md_*` color tokens, dark/light via `values-night/`)
- **Wearable** — Wearable Data Layer API (GMS)
- **Printing** — Android `PrintManager` + custom HTML via `PrintHelper.kt`
- **Backup** — Storage Access Framework (ZIP of Room SQLite files)
- **Date picker** — `MaterialDatePicker` for print date range selection

---

## Acknowledgements

Parts of this project were developed with the assistance of [Claude](https://claude.com/claude-code) (Anthropic).

---

## License

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

This project is licensed under the GNU General Public License v3.0 – see the [LICENSE](LICENSE) file for details.
