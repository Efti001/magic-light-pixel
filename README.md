# Magic Light for Pixel

A lightweight native Android app for **Magic Lantern** Bluetooth LE lights (`MELK-*`, `ELK-BLEDOM`, `ELK-BLEDOB`, `LEDBLE`) built for Google Pixel phones.

## Features
- **BLE Auto-Discovery & Multi-Protocol Support** (`MELK / ELK-BLEDOM`, `ELK-BLEDOB`, `LEDBLE`)
- **Pixel Home Screen Widget** — ON/OFF pills + 4 quick color dots (Warm White, Red, Blue, Purple)
- **Pixel Quick Settings Tile** — one-tap toggle from the notification shade
- **Voice Commands & App Shortcuts** — Google Assistant / Gemini App Shortcuts + `magiclight://` deep links (`magiclight://on`, `magiclight://off`, `magiclight://toggle`, `magiclight://color/warm`, etc.)

## Install
Download [`MagicLight-Pixel.apk`](./MagicLight-Pixel.apk) (or grab it from Releases) onto your Pixel and install it.

1. Close the original **Magic Lantern** app completely (BLE strips only accept one connection at a time).
2. Open **Magic Light**, grant **Nearby devices** permission, and tap **Scan & Pair Magic Lantern Light**.
3. If your light doesn't respond on the default protocol, switch the **Controller Protocol** dropdown to `ELK-BLEDOB` or `LEDBLE`.
4. Tap **Add Home Screen Widget** or add the **Magic Light** tile from Quick Settings.

## Build from Source
```bash
gradle assembleDebug
```
The compiled APK is output to `app/build/outputs/apk/debug/app-debug.apk`.
