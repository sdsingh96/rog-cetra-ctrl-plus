package com.rog.cetracontrol.shared.model

import kotlinx.serialization.Serializable

/**
 * Primary Noise Control mode on the ROG Cetra True Wireless SpeedNova / Supernova.
 */
@Serializable
enum class NoiseControlMode(val label: String, val shortLabel: String) {
  ANC_ON("Noise Cancelling", "ANC"),
  AMBIENT("Ambient Sound", "AMB"),
  OFF("Off (Passive)", "OFF");

  fun next(): NoiseControlMode = when (this) {
    ANC_ON -> AMBIENT
    AMBIENT -> OFF
    OFF -> ANC_ON
  }
}

/**
 * Granular ANC intensity / Adaptive Auto mode supported on ROG Cetra SpeedNova / Supernova.
 */
@Serializable
enum class AncIntensity(val label: String, val shortLabel: String) {
  ADAPTIVE_AUTO("Adaptive Auto", "Auto"),
  HEAVY("Heavy ANC", "High"),
  MEDIUM("Balanced ANC", "Med"),
  LIGHT("Light ANC", "Low");
}

/**
 * Ambient / Transparency pass-through tuning level.
 */
@Serializable
enum class AmbientLevel(val label: String, val value: Int) {
  SUBTLE("Subtle (Lv 1)", 1),
  NATURAL("Natural (Lv 2)", 2),
  AMPLIFIED("Voice Boost (Lv 3)", 3);
}

/**
 * Armoury Crate audio equalizer presets + Custom 8-band profile.
 */
@Serializable
enum class EqPreset(
  val label: String,
  val shortLabel: String,
  /** 8-band dB offsets at [60Hz, 150Hz, 400Hz, 1kHz, 2.4kHz, 6kHz, 10kHz, 15kHz] (-6..+6 dB) */
  val defaultBands: List<Int>
) {
  FLAT("Flat / Reference", "Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0)),
  GAMING("ROG Gaming", "Game", listOf(3, 2, 0, 1, 2, 3, 2, 1)),
  FPS("FPS Footsteps", "FPS", listOf(-2, -1, 1, 3, 5, 4, 2, 0)),
  RPG("RPG / Immersive", "RPG", listOf(4, 3, 1, 0, 1, 2, 3, 2)),
  MOVIE("Cinema / Movie", "Movie", listOf(4, 3, 0, 1, 2, 2, 3, 3)),
  MUSIC("Music / Hi-Fi", "Music", listOf(2, 2, 0, 0, 1, 2, 3, 2)),
  BASS_BOOST("Bass Boost", "Bass", listOf(6, 5, 2, 0, 0, 1, 1, 0)),
  COMMUNICATION("Voice / Clear", "Voice", listOf(-3, -2, 2, 5, 4, 2, -1, -2)),
  CUSTOM("Custom 8-Band", "Cust", listOf(0, 0, 0, 0, 0, 0, 0, 0));

  companion object {
    val BAND_LABELS = listOf("60", "150", "400", "1k", "2.4k", "6k", "10k", "15k")
  }
}

/**
 * Aura RGB lighting effect modes on the ROG Cetra earbuds and case.
 */
@Serializable
enum class RgbLightingMode(val label: String, val shortLabel: String) {
  OFF("Off (Battery Saver)", "Off"),
  STATIC("Static ROG Red", "Static"),
  BREATHING("Breathing", "Breath"),
  COLOR_CYCLE("Aura Color Cycle", "Cycle"),
  STROBING("Strobing", "Strobe");
}

/**
 * Auto power-off idle timer.
 */
@Serializable
enum class AutoOffTimer(val label: String, val minutes: Int) {
  NEVER("Never", 0),
  MIN_5("5 Minutes", 5),
  MIN_15("15 Minutes", 15),
  MIN_30("30 Minutes", 30);
}

/**
 * Transport method used by the phone companion to control the ROG Cetra earbuds.
 */
@Serializable
enum class TransportState(val label: String) {
  DISCONNECTED("Disconnected"),
  SCANNING("Searching for ROG Cetra..."),
  BLUETOOTH_CLASSIC_HFP("Connected (Bluetooth Audio)"),
  BLE_GATT_RACE("Connected (BLE RACE Protocol)"),
  RFCOMM_RACE("Connected (RFCOMM RACE Protocol)"),
  ARMOURY_ACCESSIBILITY_BRIDGE("Connected (Armoury Crate Sync)"),
  DEMO_SIMULATOR("Demo / Simulator Mode");

  val isActive: Boolean
    get() = this != DISCONNECTED && this != SCANNING
}

/**
 * Complete synchronized state between Phone and Wear OS Watch.
 */
@Serializable
data class CetraDeviceState(
  val deviceName: String = "ROG Cetra SpeedNova",
  val deviceAddress: String = "",
  val isConnected: Boolean = false,
  val transportState: TransportState = TransportState.DISCONNECTED,

  // Primary Noise Cancelling & Ambient Settings
  val noiseMode: NoiseControlMode = NoiseControlMode.ANC_ON,
  val ancIntensity: AncIntensity = AncIntensity.ADAPTIVE_AUTO,
  val windNoiseReduction: Boolean = true,
  val ambientLevel: AmbientLevel = AmbientLevel.NATURAL,
  val voiceFocusInAmbient: Boolean = false,

  // Acoustic, Gaming & Dirac Settings
  val gamingLowLatencyMode: Boolean = false,
  val diracOpteoEnabled: Boolean = true,
  val spatialAudioEnabled: Boolean = false,
  val eqPreset: EqPreset = EqPreset.GAMING,
  val customEqBands: List<Int> = EqPreset.GAMING.defaultBands,

  // Hardware, RGB, Sensors & Multipoint
  val rgbMode: RgbLightingMode = RgbLightingMode.COLOR_CYCLE,
  val rgbColorHex: Long = 0xFFFF003C, // ROG Signature Crimson Red
  val inEarWearDetection: Boolean = true,
  val touchControlsEnabled: Boolean = true,
  val hybridMultipointEnabled: Boolean = true,
  val voicePromptsEnabled: Boolean = true,
  val autoOffTimer: AutoOffTimer = AutoOffTimer.MIN_15,

  // Battery & Audio Diagnostics
  val batteryLeftPercent: Int = 95,
  val batteryRightPercent: Int = 92,
  val batteryCasePercent: Int = 80,
  val isChargingLeft: Boolean = false,
  val isChargingRight: Boolean = false,
  val isChargingCase: Boolean = false,
  val volumePercent: Int = 65,

  val statusMessage: String = "Waiting for ROG Cetra connection",
  val lastUpdatedEpochMs: Long = 0L
) {
  val minEarbudBattery: Int
    get() = minOf(batteryLeftPercent, batteryRightPercent).coerceIn(0, 100)

  val activeModeSummary: String
    get() = when (noiseMode) {
      NoiseControlMode.ANC_ON -> "ANC • ${ancIntensity.shortLabel}"
      NoiseControlMode.AMBIENT -> "Ambient • Lv${ambientLevel.value}"
      NoiseControlMode.OFF -> "Noise Control Off"
    }
}

/**
 * Commands sent from the Wear OS Watch (Tile, Complication, or Watch App) to the Phone Companion.
 */
@Serializable
sealed interface CetraCommand {
  @Serializable
  data class SetNoiseMode(val mode: NoiseControlMode) : CetraCommand

  @Serializable
  data object CycleNoiseMode : CetraCommand

  @Serializable
  data class SetAncIntensity(val intensity: AncIntensity) : CetraCommand

  @Serializable
  data class SetWindNoiseReduction(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetAmbientLevel(val level: AmbientLevel) : CetraCommand

  @Serializable
  data class SetVoiceFocus(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetGamingMode(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetDiracOpteo(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetSpatialAudio(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetEqPreset(val preset: EqPreset) : CetraCommand

  @Serializable
  data class SetCustomEqBand(val bandIndex: Int, val gainDb: Int) : CetraCommand

  @Serializable
  data class SetRgbMode(val mode: RgbLightingMode) : CetraCommand

  @Serializable
  data class SetWearDetection(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetTouchControls(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetHybridMultipoint(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetVoicePrompts(val enabled: Boolean) : CetraCommand

  @Serializable
  data class SetAutoOffTimer(val timer: AutoOffTimer) : CetraCommand

  @Serializable
  data class SetVolume(val percent: Int) : CetraCommand

  @Serializable
  data class SendRawHexCommand(val hexPayload: String) : CetraCommand

  @Serializable
  data object RequestSync : CetraCommand

  @Serializable
  data object OpenArmouryCrateOnPhone : CetraCommand
}
