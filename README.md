# DiCar International

English-first fork of [DiCar](https://github.com/tsix2019/dicar2), a local BYD DiLink vehicle dashboard and control application.

**Optional remote access:** Pair with a compatible v1 server in Settings and explicitly enable read-only telemetry sharing. Remote vehicle commands are disabled.

<p align="center">
  <img src="docs/images/main%20screen.png" width="100%" alt="English-language vehicle dashboard with mock data">
</p>

A local vehicle dashboard and control app for BYD DiLink head units: reads live vehicle data,
renders a digital-twin dashboard, controls climate and windows, and offers a configurable
floating overlay.

Vehicle data stays on-device unless you explicitly pair a server and enable remote sharing. The selected server operator can see decrypted telemetry and retains the latest snapshot. Sharing is off by default; stop it in Settings. Removing the local association does not revoke a server credential: remove the vehicle in the owner client as well. Location and device health sharing can be enabled separately; location also requires Android permission. VIN and hardware identifiers are not sent.

The update check asks GitHub for the latest release tag, manually by default; checking on launch is opt-in. The request carries no vehicle data or device identifier.

Everything the hardware page reads also stays on the device. Exported reports **redact serial
numbers, MAC addresses, IPs, the Android ID and similar device-identifying fields by default** —
there is a switch in the export dialog if you need them. That page also deliberately avoids
requesting location permission, at the cost of not being able to show the Wi-Fi SSID or BSSID
(Android has gated those behind location since 8.1).

> ⚠️ Personal project, not affiliated with BYD. All interfaces come from public
> reverse-engineering work and vary a lot across models and firmware — use at your own risk.
> Control features (windows, sunroof, climate) physically actuate the car.

## Features

Version 1.2.1 separates propulsion power from battery power and adds a dedicated charging view. **Hide unavailable options** is enabled by default and can be changed in Settings. It hides controls and readings when the head unit supplies no data for them.

| | |
|---|---|
| **Twin dashboard** | Three columns in landscape: a large RPM dial on the left; big speed readout plus a top-down car view (doors, window/sunroof position, tyre pressure and temperature, turn signals, parking radar — all live) in the middle; a bidirectional drive/regen power bar with battery and fuel levels on the right. A bottom strip carries the 3-minute trend chart (an engine-RPM series appears automatically once the engine kicks in) and climate/tyre/door status pills. Stacks vertically in portrait |
| **3D car model** | Optional, off by default. Swaps the twin view for a drag-to-rotate, pinch-to-zoom 3D car whose doors, windows, wheel rotation and turn signals all track live data. The mesh is generated procedurally in code — no 3D engine dependency and no external model files |
| **Card view** | Full readouts grouped into powertrain, battery, climate, body and misc |
| **Controls** | A/C power, temperature, fan, vent mode, recirculation, seat heating/ventilation, all four windows, sunroof, sunshade, windshield defrost |
| **Floating overlay** | Floats above other apps; which blocks to show (readout / gauges / chart / twin view / details) and the opacity are configurable, and it is draggable |
| **Foreground service** | Keeps polling in the background with a persistent "speed \| SoC \| A/C" notification. After the app has been opened once, it also attempts to start monitoring after a full head-unit boot without opening the dashboard; availability depends on Android and head-unit firmware |
| **Hardware info** | A full inventory of the head unit **itself**: SoC and big.LITTLE clusters, live per-core frequency and load, GPU limits and extensions, RAM/storage/partitions, displays, sensors, cameras, radios, audio, codecs and DRM, plus every system property (often well over a thousand). Searchable, filterable by category, and exportable as text |
| **Update check** | Compares against the latest GitHub release; opens the release page or the APK directly. Manual by default; "check on launch" is opt-in |
| **Interface probe** | One tap dumps every `android.hardware.bydauto.*` class, constant, method and current value from the head unit — the basis for porting to other models |

<p align="center">
  <img src="docs/images/cards.png" width="48%" alt="English-language vehicle data cards with mock data">
  <img src="docs/images/ev%20mode.png" width="48%" alt="English-language EV dashboard with mock data">
</p>

## Server integration

The [DiCar server implementation](https://github.com/IlyaKochetov/dicar_server) provides a server for remote integration. Consult its documentation for deployment and compatibility details.

In Settings, pair with a compatible v1 server and enable sharing to send telemetry. Location and device health sharing are separate options and are off by default. The server operator can read the shared data. Removing the association locally does not revoke the server credential; remove the vehicle in the owner client too. Remote vehicle commands are disabled.

<p align="center">
  <img src="docs/images/server%20screen.png" width="48%" alt="Server integration settings">
</p>

## How it gets the data

Vehicle data lives behind the head unit's `android.hardware.bydauto.*` framework, but reads and
writes are guarded by **signature-level** `BYDAUTO_*_GET/SET` permissions, so a third-party app
calling them directly is rejected by the vehicle service (`permission deny`). The app provides two
channels and picks whichever works:

1. **Wireless-debugging channel (primary)** — a built-in ADB client connects to the head unit's own
   `127.0.0.1:5555`, launches a helper process via `app_process` under the shell identity, and that
   helper talks to `BYDAutoDeviceManager`. The head unit shows its "allow debugging" prompt once.
   A full polling round costs a **single** round trip thanks to request batching.
2. **In-process channel (fallback)** — plain reflection, which works on more permissive firmware.

A DiPlus local HTTP API is supported as an alternative data source.

## Build

Requires JDK 17 and the Android SDK (platform 35 / build-tools 35); point `local.properties` at your SDK. The Gradle wrapper is included in the repository.

```bash
./gradlew assembleRelease   # output in app/build/outputs/apk/release/
./gradlew testDebugUnitTest
```

The upstream release signing key is not included in the repository. If no release keystore is configured, the build uses a debug signing key. To sign releases with your own key, create an ignored `keystore.properties` file at the repository root:

```properties
storeFile=/absolute/path/to/your-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

Do not commit passwords or keystores.

## Localization

Version 1.1 adds Russian labels and more compact card text. Choose the system language, English, or Russian in Settings → Language; the choice is saved on the device. The default UI strings are in `app/src/main/res/values/strings.xml`. To add a language, create a locale-qualified resource directory such as `values-fr`, copy the string and plural resource names, and translate their values. Keep positional placeholders such as `%1$s` and `%2$d` intact; Android falls back to the default resources for missing translations. Test the app with the device language set to the new locale and select Settings → Mock data for testing without a vehicle.

Vehicle protocol strings and values supplied by the head unit are not translations. Hardware reports retain their original collector labels so identifier redaction and shared diagnostics remain consistent; the hardware screen resolves known labels for display and search.

## Install

Download the APK from [Releases](https://github.com/IlyaKochetov/dicar2/releases) or build it from source.

```bash
adb connect <head-unit-ip>:5555
adb install -r app-release.apk
```

> If you previously side-loaded a self-built (debug-signed) build from before 0.1.0, installing over
> it fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` — Android does not allow a signing-key change.
> If you need to switch signing keys, uninstall the old app first with `adb uninstall com.dicar.vehicle` (this removes its app data). Subsequent in-place upgrades require the same package name and signing key.

### First run

1. Enable wireless ADB debugging on the head unit.
2. Open DiCar International and select **Auto** or **BYDAuto only** in Settings.
3. When prompted, authorize debugging; select **Always allow** if you trust the connection.
4. If no vehicle data appears, collect diagnostics:

```bash
adb logcat -s AdbTransport HelperSession BydAutoDataSource
```

The head unit may require model- or firmware-specific steps to enable ADB. Commands that control climate, windows and sunroof should only be tested while safely parked.

## Porting to other models

`BydApiMap.kt` holds every interface mapping (method names, FID symbols, value encodings) in one
place — porting to a different car is mostly editing that single file. Each entry carries a
provenance tag: `[D4]` confirmed present in a DiLink 4.0 probe report, `[D3]`/`[D5]` verified on a
real DiLink 3/5 car in public research, `[?]` guessed and needing verification via
**Settings → Probe BYDAuto interfaces**.

## Compatibility and scope

- Intended to run **on the BYD DiLink head unit**. Optional server sharing is read-only; remote control is not supported.
- The English-first fork retains the original BYDAuto / DiPlus communication interfaces. Chinese protocol command strings must not be translated.
- Window controls, window status, and cabin temperature depend on the interfaces and permissions exposed by the head unit. Exact compatibility varies by BYD model and DiLink firmware.
- The English UI localization is in progress; some technical diagnostic text may still appear in Chinese.

## License

Released under the MIT license. Forked from [tsix2019/dicar2](https://github.com/tsix2019/dicar2), with credit to its original contributors. Built on public research from [BYDMate](https://github.com/AndyShaman/BYDMate) and
[byd-apps](https://github.com/wheregoes/byd-apps).
