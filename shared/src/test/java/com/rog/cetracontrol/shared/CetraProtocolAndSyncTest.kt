package com.rog.cetracontrol.shared

import com.rog.cetracontrol.shared.model.AmbientLevel
import com.rog.cetracontrol.shared.model.AncIntensity
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.protocol.CetraRaceProtocol
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CetraProtocolAndSyncTest {

  @Test
  fun asusGaiaFrameRoundTrip_encodesAndParsesCleanly() {
    val packet = CetraRaceProtocol.buildNoiseModePacket(NoiseControlMode.AMBIENT)

    assertEquals(0xFF.toByte(), packet[0])
    assertEquals(0x01.toByte(), packet[1]) // 1-byte payload

    val frames = CetraRaceProtocol.parseGaiaFrames(packet)
    assertEquals(1, frames.size)
    val frame = frames.first()
    assertEquals(CetraRaceProtocol.FEATURE_SET_INFO, frame.feature)
    assertEquals(CetraRaceProtocol.TYPE_COMMAND, frame.packetType)
    assertEquals(CetraRaceProtocol.SET_ANC_MODE, frame.command)
    assertEquals(1, frame.payload.size)
    assertEquals(0x02.toByte(), frame.payload[0]) // 2 = AMBIENT
  }

  @Test
  fun hexConversion_roundTripsCleanly() {
    val hex = "FF 01 82 08 01"
    val bytes = CetraRaceProtocol.hexToByteArray(hex)
    val formatted = with(CetraRaceProtocol) { bytes.toHexString() }
    assertEquals(hex, formatted)
    assertArrayEquals(bytes, CetraRaceProtocol.hexToByteArray(formatted))
  }

  @Test
  fun stateAndCommandSerialization_roundTripsCleanly() {
    val state = CetraDeviceState(
      deviceName = "ROG CETRA TWS SN",
      isConnected = true,
      noiseMode = NoiseControlMode.AMBIENT,
      ambientLevel = AmbientLevel.AMPLIFIED,
      gamingLowLatencyMode = true
    )
    val jsonStr = CetraSyncContract.encodeState(state)
    val decoded = CetraSyncContract.decodeState(jsonStr)
    assertEquals(state, decoded)

    val cmd: CetraCommand = CetraCommand.SetNoiseMode(NoiseControlMode.ANC_ON)
    val cmdBytes = CetraSyncContract.encodeCommand(cmd)
    val decodedCmd = CetraSyncContract.decodeCommand(cmdBytes)
    assertEquals(cmd, decodedCmd)
  }

  @Test
  fun deviceNameDetection_matchesCetraVariants() {
    assertTrue(CetraRaceProtocol.isRogCetraDeviceName("ROG CETRA TWS SN"))
    assertTrue(CetraRaceProtocol.isRogCetraDeviceName("ROG Cetra Supernova"))
    assertTrue(CetraRaceProtocol.isRogCetraDeviceName("ASUS R55ES"))
  }
}
