package com.rog.cetracontrol.wear.sync

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import com.rog.cetracontrol.wear.complication.CetraComplicationService
import com.rog.cetracontrol.wear.tile.CetraControlTileService

/**
 * Watch-side state manager that:
 * 1. Applies optimistic UI state updates locally so the Watch App, Tile, and Complication
 *    respond immediately on tap (zero lag on wrist).
 * 2. Dispatches the [CetraCommand] to the Phone Companion via Wearable MessageClient.
 * 3. Refreshes the active Wear OS Tile and Watch Face Complication whenever new state arrives.
 */
object WatchCetraRepository {

  suspend fun dispatchCommandFromWatch(context: Context, command: CetraCommand): CetraDeviceState {
    val appCtx = context.applicationContext
    val current = CetraSyncContract.readLocalState(appCtx)
    val optimistic = applyOptimisticUpdate(current, command)
    if (optimistic != current) {
      CetraSyncContract.saveLocalState(appCtx, optimistic)
      refreshSurfaces(appCtx)
    }
    val sent = CetraSyncContract.sendCommandToPhone(appCtx, command)
    if (!sent && command !is CetraCommand.RequestSync) {
      val updated = optimistic.copy(
        statusMessage = "Phone unreachable • Queued locally"
      )
      CetraSyncContract.saveLocalState(appCtx, updated)
      return updated
    }
    return optimistic
  }

  suspend fun onRemoteStateReceived(context: Context, state: CetraDeviceState) {
    val appCtx = context.applicationContext
    CetraSyncContract.saveLocalState(appCtx, state)
    refreshSurfaces(appCtx)
  }

  fun refreshSurfaces(context: Context) {
    val appCtx = context.applicationContext
    runCatching {
      TileService.getUpdater(appCtx).requestUpdate(CetraControlTileService::class.java)
    }
    runCatching {
      ComplicationDataSourceUpdateRequester.create(
        appCtx,
        ComponentName(appCtx, CetraComplicationService::class.java)
      ).requestUpdateAll()
    }
  }

  private fun applyOptimisticUpdate(
    state: CetraDeviceState,
    command: CetraCommand
  ): CetraDeviceState = when (command) {
    is CetraCommand.CycleNoiseMode -> {
      val nextMode = state.noiseMode.next()
      state.copy(noiseMode = nextMode, statusMessage = "Mode: ${nextMode.label}")
    }
    is CetraCommand.SetNoiseMode ->
      state.copy(noiseMode = command.mode, statusMessage = "Mode: ${command.mode.label}")
    is CetraCommand.SetAncIntensity ->
      state.copy(
        noiseMode = com.rog.cetracontrol.shared.model.NoiseControlMode.ANC_ON,
        ancIntensity = command.intensity,
        statusMessage = "ANC: ${command.intensity.label}"
      )
    is CetraCommand.SetWindNoiseReduction ->
      state.copy(windNoiseReduction = command.enabled)
    is CetraCommand.SetAmbientLevel ->
      state.copy(
        noiseMode = com.rog.cetracontrol.shared.model.NoiseControlMode.AMBIENT,
        ambientLevel = command.level,
        statusMessage = "Ambient: ${command.level.label}"
      )
    is CetraCommand.SetVoiceFocus ->
      state.copy(voiceFocusInAmbient = command.enabled)
    is CetraCommand.SetGamingMode ->
      state.copy(
        gamingLowLatencyMode = command.enabled,
        statusMessage = "Gaming: ${if (command.enabled) "ON" else "OFF"}"
      )
    is CetraCommand.SetDiracOpteo ->
      state.copy(diracOpteoEnabled = command.enabled)
    is CetraCommand.SetSpatialAudio ->
      state.copy(spatialAudioEnabled = command.enabled)
    is CetraCommand.SetEqPreset ->
      state.copy(
        eqPreset = command.preset,
        customEqBands = if (command.preset == EqPreset.CUSTOM) state.customEqBands else command.preset.defaultBands
      )
    is CetraCommand.SetCustomEqBand -> {
      val bands = state.customEqBands.toMutableList().apply {
        while (size < 8) add(0)
        if (command.bandIndex in 0..7) this[command.bandIndex] = command.gainDb.coerceIn(-6, 6)
      }
      state.copy(eqPreset = EqPreset.CUSTOM, customEqBands = bands)
    }
    is CetraCommand.SetRgbMode ->
      state.copy(rgbMode = command.mode)
    is CetraCommand.SetWearDetection ->
      state.copy(inEarWearDetection = command.enabled)
    is CetraCommand.SetTouchControls ->
      state.copy(touchControlsEnabled = command.enabled)
    is CetraCommand.SetHybridMultipoint ->
      state.copy(hybridMultipointEnabled = command.enabled)
    is CetraCommand.SetVoicePrompts ->
      state.copy(voicePromptsEnabled = command.enabled)
    is CetraCommand.SetAutoOffTimer ->
      state.copy(autoOffTimer = command.timer)
    is CetraCommand.SetVolume ->
      state.copy(volumePercent = command.percent.coerceIn(0, 100))
    is CetraCommand.SendRawHexCommand,
    is CetraCommand.RequestSync,
    is CetraCommand.OpenArmouryCrateOnPhone -> state
  }
}
