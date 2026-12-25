package com.rog.cetracontrol.shared.protocol

import com.rog.cetracontrol.shared.model.AmbientLevel
import com.rog.cetracontrol.shared.model.AncIntensity
import com.rog.cetracontrol.shared.model.AutoOffTimer
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.model.RgbLightingMode
import java.util.UUID

/**
 * Official wire protocol encoder & parser for ASUS ROG Cetra True Wireless SpeedNova / Supernova (`R55ES`).
 *
 * Transport: Bluetooth Classic RFCOMM over standard SPP (`00001101-0000-1000-8000-00805F9B34FB`)
 * or GAIA (`00001107-D102-11E1-9B23-00025B00A5A5`).
 *
 * Frame layout (`com.qualcomm.qti.gaiaclient.core.gaia.core.rfcomm.Format`):
 *   [0]      0xFF (SOF)
 *   [1]      payload.size (0..254)
 *   [2..3]   commandValue (16-bit Big-Endian) = (feature << 9) | (packetType << 7) | command
 *   [4..N]   payload bytes
 */
object CetraRaceProtocol {

  // RFCOMM Service UUIDs used by ROG CETRA TWS SN (R55ES)
  val STANDARD_SPP_UUID: UUID =
    UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
  val GAIA_RFCOMM_UUID: UUID =
    UUID.fromString("00001107-D102-11E1-9B23-00025B00A5A5")
  val ASUS_VENDOR_RFCOMM_UUID: UUID =
    UUID.fromString("00001101-0000-1000-8000-00805F9BCDAB")
  val AIROHA_RFCOMM_UUID: UUID =
    UUID.fromString("00000000-0000-0000-0099-AABBCCDDEEFF")

  // Optional BLE fallback UUIDs
  val AIROHA_GATT_SERVICE_UUID: UUID =
    UUID.fromString("5052494D-2DAB-0341-6972-6F6861424C45")
  val AIROHA_GATT_WRITE_CHAR_UUID: UUID =
    UUID.fromString("43484152-2DAB-3141-6972-6F6861424C45")
  val AIROHA_GATT_NOTIFY_CHAR_UUID: UUID =
    UUID.fromString("43484152-2DAB-3241-6972-6F6861424C45")
  val VENDOR_ALT_GATT_SERVICE_UUID: UUID =
    UUID.fromString("0000FD2D-0000-1000-8000-00805F9B34FB")
  val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID =
    UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
  val BLE_BATTERY_SERVICE_UUID: UUID =
    UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")
  val BLE_BATTERY_LEVEL_CHAR_UUID: UUID =
    UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")

  // ASUS GAIA RFCOMM Framing Constants
  const val SOF: Byte = 0xFF.toByte()

  // AsusPacketType
  const val TYPE_COMMAND: Int = 0
  const val TYPE_NOTIFICATION: Int = 1
  const val TYPE_RESPONSE: Int = 2
  const val TYPE_ERROR: Int = 3

  // QTILFeature IDs
  const val FEATURE_GET_INFO: Int = 0x12
  const val FEATURE_SET_INFO: Int = 0x41
  const val FEATURE_SET_FLASH: Int = 0x50
  const val FEATURE_SAVE_DEVICE: Int = 0x51
  const val FEATURE_MULTI_POINT: Int = 0x71

  // GET_INFO (0x12) Command IDs
  const val GET_DEVICE_INFO: Int = 0x00
  const val GET_CONNECTION_STATUS: Int = 0x01
  const val GET_EFFECT_STATUS: Int = 0x03
  const val GET_POWER_INFO: Int = 0x07
  const val GET_CHARGING_STATUS: Int = 0x08
  const val NOTIFY_BATTERY_LEVEL: Int = 0x09
  const val REGISTER_NOTIFICATION: Int = 0x0A
  const val UNREGISTER_NOTIFICATION: Int = 0x0B
  const val GET_LED_SWITCH: Int = 0x13
  const val GET_DIRAC_STATUS: Int = 0x17
  const val GET_EQ_STATUS: Int = 0x21
  const val GET_GAMING_MODE: Int = 0x23
  const val GET_ANC_MODE: Int = 0x25
  const val GET_PROXIMITY_STATUS: Int = 0x26
  const val GET_ANC_LEVEL: Int = 0x2B
  const val GET_ADAPTIVE_ANC: Int = 0x2C

  // SET_INFO (0x41) Command IDs
  const val SET_EQ_SWITCH: Int = 0x03
  const val SET_EQ_GAINS: Int = 0x04
  const val SET_DIRAC: Int = 0x05
  const val SET_EQ_SINGLE_GAIN: Int = 0x06
  const val SET_GAMING_MODE: Int = 0x07
  const val SET_ANC_MODE: Int = 0x08
  const val SET_PROXIMITY: Int = 0x09
  const val SET_GESTURE_MODE: Int = 0x0B
  const val SET_ANC_LEVEL: Int = 0x0C
  const val SET_ADAPTIVE_ANC: Int = 0x0D

  // SAVE_DEVICE (0x51) Command IDs
  const val SAVE_LED_SWITCH: Int = 0x10
  const val SAVE_LIGHTING_EFFECT: Int = 0x28
  const val SAVE_POWER_SAVING: Int = 0x37

  private val CETRA_KEYWORDS = listOf(
    "rog cetra",
    "cetra",
    "speednova",
    "supernova",
    "rctwsn",
    "r55es"
  )

  fun isRogCetraDeviceName(name: String?): Boolean {
    if (name.isNullOrBlank()) return false
    val lower = name.lowercase()
    return CETRA_KEYWORDS.any { lower.contains(it) }
  }

  /**
   * Encodes an official ASUS R55ES GAIA RFCOMM frame:
   * `[0xFF] [payload.size] [cmdVal >> 8] [cmdVal & 0xFF] [payload...]`
   */
  fun buildAsusGaiaFrame(
    feature: Int,
    command: Int,
    payload: ByteArray = byteArrayOf(),
    packetType: Int = TYPE_COMMAND
  ): ByteArray {
    val cmdValue = ((feature and 0x7F) shl 9) or ((packetType and 0x03) shl 7) or (command and 0x7F)
    val frame = ByteArray(4 + payload.size)
    frame[0] = SOF
    frame[1] = (payload.size and 0xFF).toByte()
    frame[2] = ((cmdValue ushr 8) and 0xFF).toByte()
    frame[3] = (cmdValue and 0xFF).toByte()
    if (payload.isNotEmpty()) {
      System.arraycopy(payload, 0, frame, 4, payload.size)
    }
    return frame
  }

  // --- Query & Subscription Packets ---

  fun buildRegisterNotificationsPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, REGISTER_NOTIFICATION)

  fun buildBatteryQueryPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_POWER_INFO)

  fun buildGetAncModePacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_ANC_MODE)

  fun buildGetAncLevelPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_ANC_LEVEL)

  fun buildGetAdaptiveAncPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_ADAPTIVE_ANC)

  fun buildGetGamingModePacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_GAMING_MODE)

  fun buildGetDiracPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_DIRAC_STATUS)

  fun buildGetProximityPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_PROXIMITY_STATUS)

  fun buildGetLedSwitchPacket(): ByteArray =
    buildAsusGaiaFrame(FEATURE_GET_INFO, GET_LED_SWITCH)

  // --- Control Set Packets ---

  /**
   * ANCModeStatus: 0 = OFF, 1 = ANC, 2 = AMBIENT
   */
  fun buildNoiseModePacket(mode: NoiseControlMode): ByteArray {
    val code: Byte = when (mode) {
      NoiseControlMode.OFF -> 0x00
      NoiseControlMode.ANC_ON -> 0x01
      NoiseControlMode.AMBIENT -> 0x02
    }
    return buildAsusGaiaFrame(FEATURE_SET_INFO, SET_ANC_MODE, byteArrayOf(code))
  }

  /**
   * ANCLevelStatus: 0 = AUTO, 1 = LOW, 2 = MEDIUM, 3 = HIGH
   */
  fun buildAncLevelPacket(intensity: AncIntensity): ByteArray {
    val code: Byte = when (intensity) {
      AncIntensity.ADAPTIVE_AUTO -> 0x00
      AncIntensity.LIGHT -> 0x01
      AncIntensity.MEDIUM -> 0x02
      AncIntensity.HEAVY -> 0x03
    }
    return buildAsusGaiaFrame(FEATURE_SET_INFO, SET_ANC_LEVEL, byteArrayOf(code))
  }

  /**
   * AdaptiveANCStatus: 0 = OFF, 1 = ON
   */
  fun buildAdaptiveAncPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_ADAPTIVE_ANC, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * GamingModeStatus: 0 = OFF, 1 = ON
   */
  fun buildGamingModePacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_GAMING_MODE, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * DiracStatus: 0 = OFF, 1 = ON
   */
  fun buildDiracOpteoPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_DIRAC, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * EQSwitch: 0 = OFF, 1 = ON
   */
  fun buildEqSwitchPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_EQ_SWITCH, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * EQ Gains: 8-band dB offsets (-6..+6)
   */
  fun buildEqGainsPacket(preset: EqPreset, customBands: List<Int>): ByteArray {
    val bands = (if (preset == EqPreset.CUSTOM) customBands else preset.defaultBands)
      .take(8)
      .map { it.coerceIn(-6, 6).toByte() }
      .toByteArray()
    return buildAsusGaiaFrame(FEATURE_SET_INFO, SET_EQ_GAINS, bands)
  }

  fun buildSingleEqGainPacket(bandIndex: Int, gainDb: Int): ByteArray =
    buildAsusGaiaFrame(
      FEATURE_SET_INFO,
      SET_EQ_SINGLE_GAIN,
      byteArrayOf(bandIndex.toByte(), gainDb.coerceIn(-6, 6).toByte())
    )

  /**
   * ProximityStatus (In-Ear Wear Detection): 0 = OFF, 1 = ON
   */
  fun buildWearDetectionPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_PROXIMITY, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * GestureModeStatus (Earbud Touch Controls): 0 = OFF, 1 = ON
   */
  fun buildTouchControlsPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(FEATURE_SET_INFO, SET_GESTURE_MODE, byteArrayOf(if (enabled) 0x01 else 0x00))

  /**
   * LED Switch & Lighting Effect (SAVE_DEVICE feature 0x51) on R55ES:
   * - LedAreaStatus: 0 = All, 1 = ONE (earbud LED zone used by R55ES)
   * - LedSwitchStatus: 0 = OFF, 1 = ON -> payload [area(0x01), switch(0x00|0x01)]
   * - ValidR55ESLighting: 1 = STATIC, 2 = BREATHING, 3 = STROBING, 4 = COLOR_CYCLE
   *   -> payload [area(0x01), effectCode, R, G, B]
   */
  fun buildLedSwitchPacket(enabled: Boolean): ByteArray =
    buildAsusGaiaFrame(
      FEATURE_SAVE_DEVICE,
      SAVE_LED_SWITCH,
      byteArrayOf(0x01, if (enabled) 0x01 else 0x00)
    )

  fun buildRgbLightingPacket(
    mode: RgbLightingMode,
    red: Int = 0xFF,
    green: Int = 0x00,
    blue: Int = 0x3C
  ): ByteArray {
    if (mode == RgbLightingMode.OFF) {
      return buildLedSwitchPacket(false)
    }
    val effectCode: Byte = when (mode) {
      RgbLightingMode.STATIC -> 0x01
      RgbLightingMode.BREATHING -> 0x02
      RgbLightingMode.STROBING -> 0x03
      RgbLightingMode.COLOR_CYCLE -> 0x04
      RgbLightingMode.OFF -> 0x00
    }
    return buildAsusGaiaFrame(
      FEATURE_SAVE_DEVICE,
      SAVE_LIGHTING_EFFECT,
      byteArrayOf(
        0x01, // LedAreaStatus.ONE
        effectCode,
        (red and 0xFF).toByte(),
        (green and 0xFF).toByte(),
        (blue and 0xFF).toByte()
      )
    )
  }

  fun buildAutoOffPacket(timer: AutoOffTimer): ByteArray {
    val enabled: Byte = if (timer.minutes > 0) 0x01 else 0x00
    return buildAsusGaiaFrame(
      FEATURE_SAVE_DEVICE,
      SAVE_POWER_SAVING,
      byteArrayOf(enabled, timer.minutes.toByte())
    )
  }

  /**
   * Decoded incoming ASUS GAIA frame.
   */
  data class ParsedGaiaFrame(
    val feature: Int,
    val packetType: Int,
    val command: Int,
    val payload: ByteArray
  )

  /**
   * Parses one or more concatenated ASUS GAIA frames from a raw RFCOMM stream buffer.
   */
  fun parseGaiaFrames(stream: ByteArray): List<ParsedGaiaFrame> {
    val results = mutableListOf<ParsedGaiaFrame>()
    var i = 0
    while (i + 4 <= stream.size) {
      if (stream[i] != SOF) {
        i++
        continue
      }
      val payloadLen = stream[i + 1].toInt() and 0xFF
      val totalLen = 4 + payloadLen
      if (i + totalLen > stream.size) break

      val cmdValue = ((stream[i + 2].toInt() and 0xFF) shl 8) or (stream[i + 3].toInt() and 0xFF)
      val feature = (cmdValue ushr 9) and 0x7F
      val packetType = (cmdValue ushr 7) and 0x03
      val command = cmdValue and 0x7F
      val payload = stream.copyOfRange(i + 4, i + totalLen)
      results.add(ParsedGaiaFrame(feature, packetType, command, payload))
      i += totalLen
    }
    return results
  }

  fun ByteArray.toHexString(): String =
    joinToString(" ") { "%02X".format(it) }

  fun hexToByteArray(hex: String): ByteArray {
    val clean = hex.replace("0x", "", ignoreCase = true)
      .replace(Regex("[^0-9A-Fa-f]"), "")
    require(clean.length % 2 == 0) { "Hex string must have an even number of hex digits" }
    return ByteArray(clean.length / 2) { i ->
      clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
  }
}
