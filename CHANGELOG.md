# Changelog

## 1.2.1

- Hide unavailable vehicle controls and readings by default. Change this in Settings with **Hide unavailable options**.
- Show propulsion power separately from battery power so stationary loads such as the heater do not appear as driving or regeneration.
- Add a dedicated charging view in the Twin dashboard.
- Add BYDAuto fallbacks for individual window controls, window status, and cabin temperature. Availability depends on model and firmware.
- Attempt to start vehicle monitoring in the background after a full head-unit boot, without opening the dashboard. Startup depends on Android and head-unit firmware.

## 1.2.0

- Add optional pairing and telemetry sharing with a compatible v1 server.
- Add separate opt-in sharing for location and device health information.
- Improve remote telemetry updates and dashboard display.

## 1.1.1

- Improve theme switching and dashboard appearance.
- Add an EV-only dashboard setting.
- Refine dashboard labels and layout.

## 1.1

- Add Russian localization and a language selector.
- Shorten Russian card labels and allow metric labels to wrap.
- Enable Android resources for unit tests to support Compose Preview.

## 1.0

- Present the dashboard, vehicle controls, floating window, settings, notifications, and hardware information in English.
- Translate vehicle status and hardware descriptions while preserving the Chinese commands required by the DiPlus protocol.
- Add English localization regression tests and an installable APK build workflow.
- Document the data sources, privacy defaults, build and setup instructions, and architecture for contributors.

Vehicle interface availability varies by model and firmware. Some technical diagnostic text and source comments remain in Chinese. Test physical controls only while safely parked.
