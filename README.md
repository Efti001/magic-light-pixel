# Magic Light for Pixel

A lightweight native Android app for **Magic Lantern** Bluetooth LE lights (`MELK-*`, `ELK-BLEDOM`, `ELK-BLEDOB`, `LEDBLE`) built for Google Pixel phones.

## Features
- **Interactive HSV Color Wheel** — drag smoothly around the full 360° color circle for any RGB shade, with live hex preview + quick favorite dots
- **3 Home Screen Widget Styles**:
  1. **Compact Pill (3×1)** — one-tap Power Toggle, Warm White, and Voice Mic button
  2. **Quick Bar (4×2)** — ON/OFF pills, 6 colors, and Voice Mic button
  3. **Palette & Dimmer (4×3)** — ON/OFF, 4 brightness steps (`25% / 50% / 75% / 100%`), 12-color palette, and Voice Mic button
- **Working Voice Control on Pixel (No Play Store Needed)**:
  - **Google Assistant / Gemini Launcher Triggers**: say *"Hey Google, open Light On"*, *"Hey Google, open Light Off"*, *"Hey Google, open Light Warm"*, or *"Hey Google, open Light Toggle"* (or bind any custom phrase via **Google Home → Routines → Open app**).
  - **Built-in Mic Button** (in the app and on every widget): tap and say *"red"*, *"warm white"*, *"brightness 50%"*, *"dim"*, *"on"*, *"off"*, etc.
- **Pixel Quick Settings Tile** — one-tap toggle from the notification shade
- **BLE Auto-Discovery & Multi-Protocol Support** (`MELK / ELK-BLEDOM`, `ELK-BLEDOB`, `LEDBLE`)

## Install
Download [`MagicLight-Pixel.apk`](./MagicLight-Pixel.apk) directly onto your Pixel and install it.

## Build from Source
```bash
gradle assembleDebug
```
