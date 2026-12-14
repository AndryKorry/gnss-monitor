# Design Document — GNSS Monitor (`com.example.gnssmonitor`)

## Overview

**GNSS Monitor** is structured around a layered **Clean Architecture** (`Domain`, `Data`, `Presentation`) in **Kotlin** with **Jetpack Compose** and **Room (KSP)** for Android (`minSdk = 31`, `targetSdk = 37`):

- **Presentation layer (`presentation.*`, `ui.*`, `MainActivity`):**
  - Renders the live **Telemetry** screen (`TelemetryScreen`, `CellularCard`, `SpoofingDetectorCard`, satellite chart/table) and the **History** screen (`SessionHistoryScreen` with expandable session cards, anomaly summaries, cellular records, and per-satellite $C/N_0$ dynamics).
  - `TelemetryViewModel` coordinates UI state (`LocationTelemetryState` and `SessionHistoryUiState`), session timers, satellite selection, and reactive flows from use cases.
  - `LocaleHelper` and `MainActivity` (`attachBaseContext` + `recreate()`) handle persistent `en` / `uk` locale selection backed by Android string resources (`values/strings.xml` and `values-uk/strings.xml`).
- **Domain layer (`domain.model`, `domain.repository`, `domain.usecase`):**
  - Defines core models (`FixSnapshot`, `GnssSnapshot`, `CellInfoSnapshot`, `CellularTelemetryState`, `SatelliteSamplePoint`, `SessionHistoryUiState`, `SpoofingRiskLevel`), repository contracts, session lifecycle use cases (`SessionUseCases`), telemetry observation (`ObserveLocationTelemetryUseCase`), and anomaly/spoofing evaluation (`SpoofingDetector`).
- **Data layer (`data.location`, `data.telephony`, `data.local`):**
  - `AndroidLocationTelemetryRepository` combines `FusedLocationProviderClient`, `LocationManager` (`GPS_PROVIDER`), `GnssStatus.Callback`, and `AndroidCellularRepository` into a unified telemetry stream.
  - `AndroidCellularRepository` queries `TelephonyManager` (`requestCellInfoUpdate` and `TelephonyCallback.CellInfoListener`) and normalizes `LTE (4G)`, `NR (5G)`, `WCDMA (3G)`, and `GSM (2G)` parameters while sanitizing sentinel values (`Int.MAX_VALUE`, `Long.MAX_VALUE`).
  - `RoomSessionRepository` and `SessionDao` persist sessions, satellite samples, cellular samples, and spoofing events in local Room tables.

---

## Key Design Decisions

### 1. Layered Clean Architecture + `StateFlow` over ad-hoc UI callbacks
- **Decision:** Separate UI composables from sensor/telephony/database code using use cases and expose immutable `StateFlow` streams.
- **Alternatives considered:** Putting `LocationManager`, `TelephonyManager`, and Room calls directly inside composables or a single monolithic activity.
- **Trade-offs:** Requires more boilerplate (interfaces, mappers, state classes), but keeps sensor lifecycle, spoofing evaluation, and database queries testable and easier to debug without UI coupling.

### 2. Local Room (KSP) storage with session-linked telemetry tables
- **Decision:** Store sessions (`gnss_sessions`), satellite samples (`satellite_samples`), cellular samples (`cellular_samples`), and spoofing events (`spoofing_events`) locally in Room using KSP, linked by `sessionId` and `timestampMs`.
- **Alternatives considered:** Keeping only in-memory session history or uploading telemetry to a remote backend.
- **Trade-offs:** Works offline and preserves full session history across restarts, though it requires schema migrations when adding fields (such as `carrierFrequencyMhz` or cellular tables) and careful query design (`DISTINCT` / `GROUP BY`) to avoid inflated counts.

### 3. Multi-signal anomaly/spoofing risk levels instead of binary "spoofed / not spoofed" flags
- **Decision:** Combine mock-provider flags, kinematic/timestamp checks, GNSS signal behavior, and radio context into risk levels (`NORMAL`, `SUSPICIOUS`, `HIGH_RISK`) and log events in Room.
- **Alternatives considered:** Relying solely on `Location.isMock` or triggering hard alerts on a single noisy reading.
- **Trade-offs:** Real-world multipath, urban canyons, or weak indoor signals can cause transient anomalies, so graduated risk levels and logged triggers are more informative and less prone to false certainty.

### 4. Dual-frequency satellite keys (`constellation + svid + carrierFrequencyMhz`)
- **Decision:** Distinguish satellite series in charts and history using constellation, SVID, and carrier frequency (`MHz`) rather than SVID alone.
- **Alternatives considered:** Grouping purely by `svid` or constellation + `svid`.
- **Trade-offs:** Prevents mixing distinct signals/bands on the same chart line, at the cost of extra key formatting and filtering logic across telemetry and history.

---

## A Challenge You Overcame

### Asynchronous Cellular Updates, Hung Sessions, and Locale Context Wrapping
- **Symptoms:**
  1. The `CellularCard` showed no data or lagged behind other sensors even when permissions were present.
  2. Force-closing or killing the app during an active recording left sessions marked as active in History.
  3. Switching language updated the toggle/preference, but `ComponentActivity` did not consistently apply the new `Configuration` across all resources before inflation.
- **Root Causes:**
  1. `AndroidLocationTelemetryRepository` read `cellularRepository.cellularState.value` synchronously inside callbacks/status refreshes instead of collecting `cellularRepository.cellularState` continuously, while `AndroidCellularRepository` gated updates on both `ACCESS_FINE_LOCATION` and `READ_PHONE_STATE`.
  2. Unstopped sessions remained with `isActive = true` in Room when the process terminated abruptly.
  3. Locale configuration was updated too late in `onCreate` without wrapping the base context in `attachBaseContext`.
- **Resolution:**
  - Subscribed to `cellularRepository.cellularState` in `AndroidLocationTelemetryRepository`, added `READ_PHONE_STATE` to permissions/status checks, and exposed recorded `cellular_samples` in History.
  - Added `cleanupHungSessions()` on startup/initialization to close leftover `isActive = 1` sessions and set `endedAtMs`.
  - Updated `LocaleHelper.updateConfiguration(...)` and wired it into `MainActivity.attachBaseContext(...)` before `recreate()`.

---

## Looking Back

- **What could be done differently:** Define exact UI spacing, chart styling, and string resource keys earlier before iterating on screens, and verify database schema changes and query aggregations on realistic multi-minute recordings from the start.
- **What to add with more time:**
  - Exportable session logs (CSV/JSON) for offline analysis in Python/GIS tools.
  - Map trajectory overlay comparing `FusedLocationProvider` vs. `GPS_PROVIDER` alongside anomaly markers.
  - Expanded unit/instrumentation tests for `SpoofingDetector`, `AndroidCellularRepository` parsing, and Room session lifecycle edge cases.

---

## AI Disclosure

- **Tools used:** AI coding/assistant tools were used during development to help draft/refactor Kotlin/Compose code, debug Android/Room/telephony issues, and structure documentation.
- **Concrete examples:**
  1. *Cellular & spoofing architecture:* Asked for help structuring cellular telemetry (`CellInfo`), anomaly/spoofing checks, and Room persistence; adapted the suggested models and queries to match existing project classes (`CellInfoSnapshot`, `RoomSessionRepository`, `SessionDao`) and sanitized sentinel values (`Int.MAX_VALUE` / `Long.MAX_VALUE`).
  2. *History satellite chart & swipe behavior:* Iteratively refined `SessionHistoryScreen` satellite dynamics—removing unwanted trend arrows/labels and extra dots, keeping outer navigation chevrons and compact horizontal padding, and coloring risk segments on the $C/N_0$ line; or revised intermediate versions where chip centering or layout padding did not match visual expectations.
  3. *Locale switching & hung session cleanup:* Diagnosed why language changes and unclosed sessions persisted across restarts, then applied `attachBaseContext` locale wrapping with `LocaleHelper` and startup hung-session cleanup.
- **Scope of AI-generated code:** AI assistance was used substantially for boilerplate, UI layout iterations, and debugging drafts, while architecture integration, device testing, edge-case fixes, and final code review were performed directly in the project. Every file and line included in the submission has been reviewed and understood.
