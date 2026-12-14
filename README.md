# GNSS Monitor (`com.example.gnssmonitor`)

**Author:** Andrii Viktorovych Vynokurov  
**Location:** Dnipro, Ukraine  
**Course:** Harvard CS50x — Final Project  
**Video Presentation:** https://drive.google.com/file/d/18ZCFL1Cou4fTQu2dbrWoysfUGKeUbrxo/view?usp=sharing

---

## Overview

**GNSS Monitor** is an Android application written in **Kotlin** with **Jetpack Compose** and **Room (KSP)** that collects, visualizes, and persists real-time satellite (GNSS), location provider, cellular tower, and positioning anomaly/spoofing telemetry.

It is designed for engineers, researchers, field operators, and enthusiasts who need more than a basic map pin—specifically:
- monitoring raw satellite constellations, signal-to-noise ratio ($C/N_0$), elevation, azimuth, and carrier frequencies;
- comparing `FusedLocationProvider` against `GPS_PROVIDER` fixes;
- inspecting registered and neighboring cellular base stations (`LTE (4G)`, `NR (5G)`, `WCDMA (3G)`, `GSM (2G)`) via `TelephonyManager`;
- detecting mock providers, kinematic/timestamp jumps, GNSS anomalies, and radio-context shifts, with historical review in a local SQLite/Room database;
- switching UI language between **English (`en`)** and **Ukrainian (`uk`)**.

---

## Key Features

1. **Live Telemetry & Satellite Inspection**
   - Displays `FusedLocationProvider` and `GPS_PROVIDER` coordinates, accuracy, altitude, speed, bearing, and mock indicators.
   - Tracks visible and fix-used satellites, constellation counts, $C/N_0$ bar chart, and satellite table with carrier frequency support.
2. **Cellular Network Telemetry**
   - Reads registered and neighboring cell information (`MCC/MNC`, cell/area IDs, `PCI`/`TAC`/`CI`, `EARFCN`/`NRARFCN`/`UARFCN`, `dBm`, `RSRP`, `RSRQ`, `SINR`, `Timing Advance`) and records samples during active sessions.
3. **Spoofing & Anomaly Detection**
   - Evaluates live telemetry for mock location flags, implausible position jumps/kinematics, GNSS signal anomalies, and cellular context shifts, assigning a risk level (`NORMAL`, `SUSPICIOUS`, `HIGH_RISK`) and logging events to Room.
4. **Session Recording & History**
   - Manages recording sessions with start/elapsed timers, automatic cleanup of unclosed ("hung") sessions after app termination, expandable session cards, anomaly summaries, and per-satellite $C/N_0$ history dynamics.
5. **Localization (EN / UK)**
   - Uses Android string resources (`values/strings.xml` and `values-uk/strings.xml`) and locale configuration persistence so labels and messages switch between English and Ukrainian.

---

## Requirements & Environment

- **Operating System (Development):** Linux, macOS, or Windows with **Android Studio** (or Android SDK + JDK 17+ configured via CLI).
- **Language & Build Stack:** Kotlin, Jetpack Compose, Room with KSP, Android Gradle Plugin, Gradle wrapper (`./gradlew`).
- **Target / Min Android SDK:** `minSdk = 31` (Android 12), `targetSdk = 37`.
- **Test Device / Emulator:** Physical Android device running Android 12+ with GNSS/location and cellular radio (an emulator can test UI, Room storage, and mock locations, though live cellular/multi-constellation GNSS telemetry is best verified on a real phone).
- **Runtime Permissions:**
  - `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` (for GNSS/location fixes and `CellInfo` on modern Android versions);
  - `READ_PHONE_STATE` (for cellular telemetry access where required by device/OS policy).

---

## Installation, Setup & Running

### 1. Clone the repository
```bash
git clone <your-repository-url>
cd <your-repository-folder>
```

### 2. Configure SDK & environment
Open the project in Android Studio and let Gradle sync dependencies, or ensure `ANDROID_HOME` (or `local.properties` with `sdk.dir=...`) points to your installed Android SDK platform/build-tools.

No external secret API keys or remote backend servers are required; all recorded sessions, satellite samples, cellular snapshots, and spoofing events are stored locally on-device in Room.

### 3. Build and install debug APK
From the project root:
```bash
./gradlew assembleDebug
```
Or install directly to a connected Android device/emulator:
```bash
./gradlew installDebug
```

---

## Usage Guide

1. **Grant permissions & enable location:** Open the app on the Telemetry tab, tap the permission action if needed, and allow location (and phone state) permissions with device location enabled.
2. **Inspect live signals:** Review the top status indicators, provider fix cards, GNSS satellite list/$C/N_0$ chart, spoofing risk status, and cellular tower card.
3. **Record a session:** Start a session from the bottom action bar, observe live updates and recorded samples, and stop the session once the minimum recording window completes.
4. **Review history:** Switch to the History tab, expand a recorded session to inspect start/end times, provider coordinates, recorded anomalies, cellular records, and satellite $C/N_0$ dynamics.
5. **Switch language:** Toggle between English (`en`) and Ukrainian (`uk`) using the language control in the app header/navigation.
