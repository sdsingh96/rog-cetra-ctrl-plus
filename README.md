# ROG Cetra Ctrl+ — Wear OS Watch Widget, App & Phone Bridge

Control your **ASUS ROG Cetra True Wireless SpeedNova / Supernova (`R55ES` / `ROG CETRA TWS SN`)** directly from your **Wear OS Smartwatch** while your earbuds are connected to your Android phone.

> Built with **Wear Compose Material 3**, **Wear OS ProtoLayout Material 3 Tiles**, **Google Play Services Wearable Data Layer**, and the reverse-engineered **ASUS `R55ES` GAIA RFCOMM SPP protocol**.

---

## Architecture

- **`:wear` (Wear OS Watch App, Tile Widget & Complication)**
  - **Quick-Toggle Watch Widget (`CetraControlTileService`)**: Material 3 Expressive Wear OS Tile accessible with one swipe from your watch face.
  - **Watch Face Complication (`CetraComplicationService`)**: Supports `SHORT_TEXT`, `LONG_TEXT`, and `RANGED_VALUE` slots showing active mode (`ANC` / `AMB` / `OFF`) + battery %, with **1-tap mode cycling** right from your watch face.
  - **Full Wrist App (`wear/MainActivity.kt`)**: Complete Wear Compose Material 3 app covering Noise Control, ANC Intensity, Ambient Levels, Gaming Mode, Dirac Opteo™, Spatial Audio, 8-Band Equalizer, Aura RGB Lighting, Volume, Wear Detection, Touch Controls, Multipoint, and Auto-Off Timer.
- **`:app` (Android Phone Companion & Bluetooth Bridge)**
  - **`CetraHardwareController`**: Connects directly to `ROG CETRA TWS SN` (`R55ES`) over **Bluetooth Classic RFCOMM SPP** (`00001101-0000-1000-8000-00805F9B34FB`) / **GAIA** (`00001107-D102-11E1-9B23-00025B00A5A5`) using the official ASUS GAIA binary framing.
  - **`PhoneWearCommandService`**: Background `WearableListenerService` that wakes automatically when you tap a button on your watch—no need to open the phone app.
  - **`ArmouryCrateBridgeService`**: Optional Accessibility fallback bridge targeting `com.asus.rog.roggamingcenter3`.
  - **Protocol Overrides & Live Packet Console**: Tap the terminal (`>_`) icon in the phone app to inspect live `TX`/`RX` hex packets or send custom raw hex frames.
- **`:shared` (Protocol & Sync Library)**
  - Shared `CetraDeviceState` & `CetraCommand` models, `CetraRaceProtocol` (ASUS R55ES GAIA encoder/parser), and `CetraSyncContract` (`DataClient` + `MessageClient` + `DataStore`).

---

## Soft Buttons & Watch UI Mappings

### 1. Wear OS Quick-Toggle Tile Widget (`CetraControlTileService`)
- **Top Battery Banner**: Live `L% R% C%` readout (Left bud, Right bud, and Charging Case) in ROG Cyan.

| Soft Button | Clickable ID | Action / `CetraCommand` | Target Hardware Command |
| :--- | :--- | :--- | :--- |
| **`ANC`** | `click_mode_anc` | `SetNoiseMode(ANC_ON)` | `SET_INFO (0x41)` cmd `0x08`, payload `01` |
| **`AMB`** | `click_mode_ambient` | `SetNoiseMode(AMBIENT)` | `SET_INFO (0x41)` cmd `0x08`, payload `02` |
| **`OFF`** | `click_mode_off` | `SetNoiseMode(OFF)` | `SET_INFO (0x41)` cmd `0x08`, payload `00` |
| **`GAME` / `GAME★`** | `click_toggle_gaming` | `SetGamingMode(!enabled)` | `SET_INFO (0x41)` cmd `0x07`, payload `01`/`00` |
| **`DIRAC`** | `click_toggle_dirac` | `SetDiracOpteo(!enabled)` | `SET_INFO (0x41)` cmd `0x05`, payload `01`/`00` |
| **EQ Preset (`GAME` / `FPS` / `MUSIC` / `BASS` / `FLAT`)** | `click_cycle_eq` | `SetEqPreset(next)` | `SET_INFO (0x41)` cmd `0x03` + cmd `0x04` (8-band gains) |
| **Bottom Edge Button (`... • More`)** | `open_settings` | Launch `wear.MainActivity` | Opens full Wear OS settings app |

### 2. Watch Face Complication (`CetraComplicationService`)
| Surface | Tap Action | `CetraCommand` | Behavior |
| :--- | :--- | :--- | :--- |
| `SHORT_TEXT` / `LONG_TEXT` / `RANGED_VALUE` | `ACTION_CYCLE_NOISE_MODE` | `CycleNoiseMode` | Cycles `ANC_ON → AMBIENT → OFF → ANC_ON` and updates battery % |

### 3. Wear OS App & Phone Companion Soft Buttons
| Screen / Section | Soft Button / Control | `CetraCommand` | Transport / Hardware Effect |
| :--- | :--- | :--- | :--- |
| **Dashboard** | `ANC` / `AMB` / `OFF` pills | `SetNoiseMode` | `SET_INFO (0x41)` cmd `0x08` (`01`/`02`/`00`) |
| **Dashboard** | `Gaming Mode` switch | `SetGamingMode` | `SET_INFO (0x41)` cmd `0x07` (`01`/`00`) |
| **Dashboard** | `Dirac Opteo™` switch | `SetDiracOpteo` | `SET_INFO (0x41)` cmd `0x05` (`01`/`00`) |
| **Dashboard** | `Spatial Audio` switch | `SetSpatialAudio` | `SET_INFO (0x41)` cmd `0x05` (`01`/`00`) |
| **Dashboard** | Volume `−` / `+` / Slider | `SetVolume(percent)` | Android `AudioManager.setStreamVolume(STREAM_MUSIC)` |
| **Dashboard** | `Sync with Phone` button | `RequestSync` | Queries battery + ANC + Gaming + Dirac + Proximity + LED over RFCOMM |
| **ANC & Ambient Levels** | `Adaptive Auto` / `Heavy` / `Balanced` / `Light` | `SetAncIntensity` | `SET_INFO` cmd `0x08 (01)` + `0x0D (adaptive)` + `0x0C (level 0..3)` |
| **ANC & Ambient Levels** | `Wind Reduction` switch | `SetWindNoiseReduction` | `SET_INFO (0x41)` cmd `0x0D` (`01`/`00`) |
| **ANC & Ambient Levels** | `Subtle (Lv 1)` / `Natural (Lv 2)` / `Voice Boost (Lv 3)` | `SetAmbientLevel` | `SET_INFO (0x41)` cmd `0x08` (`02`) |
| **ANC & Ambient Levels** | `Voice Focus` switch | `SetVoiceFocus` | `SET_INFO (0x41)` cmd `0x08` (`02`) |
| **Equalizer & 8-Band** | Preset chips (`Flat`, `ROG Gaming`, `FPS`, `RPG`, `Movie`, `Music`, `Bass Boost`, `Voice`, `Custom`) | `SetEqPreset` | `SET_INFO` cmd `0x03 (switch)` + cmd `0x04 (8 signed dB bytes)` |
| **Equalizer & 8-Band** | Individual Band `−` / `+` (`60Hz`–`15kHz`, `-6..+6 dB`) | `SetCustomEqBand` | `SET_INFO` cmd `0x03 (01)` + cmd `0x06 ([bandIndex, gainByte])` |
| **Aura RGB Lighting** | `Off`, `Static ROG Red`, `Breathing`, `Aura Color Cycle`, `Strobing` | `SetRgbMode` | `SAVE_DEVICE (0x51)` cmd `0x10 (switch)` + cmd `0x28 (effect + RGB)` |
| **Sensors & System** | `In-Ear Detection` switch | `SetWearDetection` | `SET_INFO (0x41)` cmd `0x09` (`01`/`00`) |
| **Sensors & System** | `Touch Controls` switch | `SetTouchControls` | `SET_INFO (0x41)` cmd `0x0B` (`01`/`00`) |
| **Sensors & System** | `Hybrid Multipoint` switch | `SetHybridMultipoint` | Local state sync (no direct GAIA toggle mapped yet) |
| **Sensors & System** | `Voice Prompts` switch | `SetVoicePrompts` | Local state sync (language uses `SET_INFO` cmd `0x0A`) |
| **Sensors & System** | `Auto-Off Idle Timer` (`Never`, `5m`, `15m`, `30m`) | `SetAutoOffTimer` | `SAVE_DEVICE (0x51)` cmd `0x37` (`[enabled, minutes]`) |
| **Sensors & System** | `Open Armoury on Phone` | `OpenArmouryCrateOnPhone` | Launches `com.asus.rog.roggamingcenter3` on phone |

---

## Bluetooth RFCOMM Protocol Reference (`R55ES` / ROG Cetra TWS SN)

### Transport & Framing
- **Transport**: Bluetooth Classic BR/EDR RFCOMM
  - Primary UUID: `00001101-0000-1000-8000-00805F9B34FB` (Standard SPP)
  - Secondary UUID: `00001107-D102-11E1-9B23-00025B00A5A5` (GAIA)
- **Wire Frame Format** (`[4 + payload.size]` bytes):
  ```text
  Byte 0     : 0xFF                                  (SOF - Start of Frame)
  Byte 1     : payload.size                          (Unsigned 0..254)
  Byte 2..3  : commandValue (16-bit Big-Endian)      ((feature & 0x7F) << 9) | ((type & 0x03) << 7) | (cmd & 0x7F)
  Byte 4..N  : payload bytes
  ```
- **Packet Types (`type`)**: `0 = COMMAND`, `1 = NOTIFICATION`, `2 = RESPONSE`, `3 = ERROR`
- **Feature IDs (`feature`)**:
  - `0x12` — `GET_INFO` (Queries & Live Notifications)
  - `0x41` — `SET_INFO` (Live Settings Control)
  - `0x50` — `SET_FLASH`
  - `0x51` — `SAVE_DEVICE` (LED / Power Saving Persistence)
  - `0x71` — `MULTI_POINT`

### Exact Command Hex Reference
| Action | Feature | Cmd ID | Example Wire Hex (TX) | Payload Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Register Live Notifications** | `0x12` | `0x0A` | `FF 00 24 0A` | Subscribes to battery, ANC, gaming notifications |
| **Get Power / Battery Info** | `0x12` | `0x07` | `FF 00 24 07` | RX payload `[case%, left%, right%]` (`0xFF` if bud disconnected) |
| **Get ANC Mode** | `0x12` | `0x25` | `FF 00 24 25` | RX payload `[00=Off, 01=ANC, 02=Ambient]` |
| **Get ANC Level** | `0x12` | `0x2B` | `FF 00 24 2B` | RX payload `[00=Auto, 01=Low, 02=Med, 03=High]` |
| **Get Gaming Mode** | `0x12` | `0x23` | `FF 00 24 23` | RX payload `[00=Off, 01=On]` |
| **Get Dirac Opteo** | `0x12` | `0x17` | `FF 00 24 17` | RX payload `[00=Off, 01=On]` |
| **Get Proximity (Wear Detect)** | `0x12` | `0x26` | `FF 00 24 26` | RX payload `[00=Off, 01=On]` |
| **Get LED Switch** | `0x12` | `0x13` | `FF 00 24 13` | RX payload `[00=Off, 01=On]` |
| **Set Noise Control: OFF** | `0x41` | `0x08` | `FF 01 82 08 00` | `00` = Off |
| **Set Noise Control: ANC ON** | `0x41` | `0x08` | `FF 01 82 08 01` | `01` = Active Noise Cancelling |
| **Set Noise Control: AMBIENT** | `0x41` | `0x08` | `FF 01 82 08 02` | `02` = Ambient Sound |
| **Set ANC Level** | `0x41` | `0x0C` | `FF 01 82 0C <lvl>` | `00`=Auto, `01`=Low, `02`=Medium, `03`=High |
| **Set Adaptive ANC** | `0x41` | `0x0D` | `FF 01 82 0D <00\|01>` | `00`=Off, `01`=On |
| **Set Gaming Mode** | `0x41` | `0x07` | `FF 01 82 07 <00\|01>` | `00`=Off, `01`=On |
| **Set Dirac Opteo** | `0x41` | `0x05` | `FF 01 82 05 <00\|01>` | `00`=Off, `01`=On |
| **Set EQ Switch** | `0x41` | `0x03` | `FF 01 82 03 <00\|01>` | `00`=Off (Flat), `01`=On |
| **Set 8-Band EQ Gains** | `0x41` | `0x04` | `FF 08 82 04 <b0..b7>` | 8 signed bytes (`-6..+6` dB) |
| **Set Single EQ Band** | `0x41` | `0x06` | `FF 02 82 06 <idx> <dB>` | Band `0..7`, signed gain `-6..+6` |
| **Set Proximity (Wear Detect)** | `0x41` | `0x09` | `FF 01 82 09 <00\|01>` | `00`=Off, `01`=On |
| **Set Gesture / Touch Mode** | `0x41` | `0x0B` | `FF 01 82 0B <00\|01>` | `00`=Locked, `01`=Enabled |
| **Set LED Switch** | `0x51` | `0x10` | `FF 02 A2 10 01 <00\|01>` | `[LedAreaStatus.ONE (0x01), 00=Off \| 01=On]` |
| **Set LED Lighting Effect** | `0x51` | `0x28` | `FF 05 A2 28 01 <eff> FF 00 3C` | `[01, eff (01=Static, 02=Breathing, 03=Strobing, 04=Color Cycle), R, G, B]` |
| **Set Power Saving / Auto-Off** | `0x51` | `0x37` | `FF 02 A2 37 <on> <min>` | `[enabled, minutes]` |

---

## Verification Status (Live Hardware Testing on `ROG CETRA TWS SN`)

### Verified Working
- **Watch ↔ Phone Wearable Data Layer Bridge** (`MessageClient` + `DataClient` instant bidirectional sync, background-awake)
- **Bluetooth RFCOMM SPP Connection** (`00001101-0000-1000-8000-00805F9B34FB` to `ROG CETRA TWS SN`, mutex-locked to prevent channel collisions + auto-reconnect on wake)
- **Battery Reporting (Case, Left Bud, Right Bud)** — verified `[p[0]=Case, p[1]=Left, p[2]=Right]` on Phone, Watch App, and Watch Tile (`L% R% C%` top banner)
- **Headset Volume Control (`−` / `+` / Slider)** via Android `AudioManager`
- **Noise Control Mode Switching (`ANC` / `AMB` / `OFF`)** via `SET_INFO 0x08`
- **Aura RGB Lighting Switch & Effects** (`Off`, `Static`, `Breathing`, `Color Cycle`, `Strobing`) via `SAVE_DEVICE 0x10` & `0x28` with `LedAreaStatus.ONE (0x01)` prefix
- **Wear OS Quick-Toggle Tile Widget (`ROG Cetra Ctrl+`)** — renders cleanly and toggles modes from wrist without dropping RFCOMM connection

### Not Yet Verified (Implemented per `com.asus.rog.roggamingcenter3` GAIA Spec — Needs On-Ear Confirmation)
- **ANC Intensity Levels** (`Adaptive Auto`, `Heavy`, `Balanced`, `Light`) — `SET_INFO 0x0C` & `0x0D`
- **Wind Noise Reduction** — currently mapped to `SET_INFO 0x0D` (Adaptive ANC)
- **Ambient Pass-Through Levels (Lv 1–3) & Voice Focus** — currently sends `SET_INFO 0x08 (02)` only (R55ES may not expose separate gain levels over GAIA)
- **Gaming Mode (Low Latency)** — `SET_INFO 0x07`
- **Dirac Opteo™** — `SET_INFO 0x05`
- **Virtual Spatial Audio** — currently shares `SET_INFO 0x05` with Dirac Opteo
- **Equalizer Presets & 8-Band Custom EQ** — `SET_INFO 0x03`, `0x04`, `0x06` (verify exact band count / gain byte scaling on firmware)
- **In-Ear Wear Detection (Proximity)** — `SET_INFO 0x09`
- **Touch Controls Lock/Unlock (Gesture Mode)** — `SET_INFO 0x0B`
- **Auto-Off Idle Timer (Power Saving)** — `SAVE_DEVICE 0x37` (verify exact byte order for timeout value)
- **Hybrid Multipoint Toggle** — UI state only (`MULTI_POINT` feature `0x71` pairing/connection commands not yet wired)
- **Voice Prompts On/Off** — UI state only (Armoury Crate exposes Voice Prompt Language via `SET_INFO 0x0A`)
- **Watch Face Complication 1-Tap Mode Cycling** (`CetraComplicationService`)

---

## Building & Installing

> **Important:** Both `:app` (Phone) and `:wear` (Watch) share the same `applicationId` (`com.rog.cetracontrol`) and persistent signing keystore (`cetra-debug.keystore`) so the Google Play Services **Wearable Data Layer** routes messages between them automatically.

### Build Debug APKs
```powershell
.\gradlew.bat assembleDebug
```

- **Phone APK**: `app/build/outputs/apk/debug/app-debug.apk`
- **Watch APK**: `wear/build/outputs/apk/debug/wear-debug.apk`

### Install via ADB
```powershell
# Install on connected Android Phone
adb -s <PHONE_SERIAL> install -r -g app\build\outputs\apk\debug\app-debug.apk

# Install on paired Wear OS Watch (over Wi-Fi debugging / ADB)
adb -s <WATCH_SERIAL> install -r wear\build\outputs\apk\debug\wear-debug.apk
```

### Add the Widget (Tile) on Your Watch
1. Swipe left/right on your Wear OS watch face to open the Tiles carousel.
2. Long-press any tile and tap **Add (+)**.
3. Select **ROG Cetra Ctrl+**.
4. *(Optional)* Long-press your watch face → **Customize** → **Complications** → pick **ROG Cetra Ctrl+ Mode & Battery** for 1-tap mode cycling right on your watch face.
