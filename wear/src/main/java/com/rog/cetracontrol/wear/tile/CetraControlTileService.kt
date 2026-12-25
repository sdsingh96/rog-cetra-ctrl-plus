package com.rog.cetracontrol.wear.tile

import android.content.ComponentName
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.material3.ButtonDefaults.filledButtonColors
import androidx.wear.protolayout.material3.ButtonDefaults.filledTonalButtonColors
import androidx.wear.protolayout.material3.ButtonDefaults.filledVariantButtonColors
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.buttonGroup
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textButton
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.loadAction
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.tile
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import com.rog.cetracontrol.wear.MainActivity
import com.rog.cetracontrol.wear.sync.WatchCetraRepository

/**
 * Interactive Wear OS Quick-Toggle Widget (Material 3 Expressive Tile) for ROG Cetra Supernova / SpeedNova.
 *
 * Swipe once from your watch face to immediately:
 * - Tap [ANC], [AMB], or [OFF] to switch Noise Cancelling / Ambient Sound / Off
 * - Tap [GAME] to toggle Ultra-Low Latency Gaming Mode
 * - Tap [DIRAC] to toggle Dirac Opteo™ acoustics
 * - Tap [EQ] to cycle audio presets (Gaming -> FPS -> Music -> Bass -> Flat)
 * - Tap the bottom [ALL SETTINGS] edge button to open full granular tuning (ANC intensity,
 *   Ambient level 1-3, 8-band EQ, Aura RGB lighting, Wear Detection, Multipoint, Volume).
 */
class CetraControlTileService : Material3TileService(
  allowDynamicTheme = true,
  defaultColorScheme = ColorScheme(
    primary = 0xFFFF003C.toInt().argb,
    onPrimary = 0xFFFFFFFF.toInt().argb,
    primaryContainer = 0xFF5C0017.toInt().argb,
    onPrimaryContainer = 0xFFFFD9DD.toInt().argb,
    secondary = 0xFF00E5FF.toInt().argb,
    onSecondary = 0xFF002026.toInt().argb,
    secondaryContainer = 0xFF1E2634.toInt().argb,
    onSecondaryContainer = 0xFFD6E4FF.toInt().argb,
    tertiary = 0xFFB388FF.toInt().argb,
    onTertiary = 0xFF1E004A.toInt().argb
  )
) {

  companion object {
    const val ID_MODE_ANC = "click_mode_anc"
    const val ID_MODE_AMBIENT = "click_mode_ambient"
    const val ID_MODE_OFF = "click_mode_off"
    const val ID_TOGGLE_GAMING = "click_toggle_gaming"
    const val ID_TOGGLE_DIRAC = "click_toggle_dirac"
    const val ID_CYCLE_EQ = "click_cycle_eq"

    private val QUICK_EQ_CYCLE = listOf(
      EqPreset.GAMING,
      EqPreset.FPS,
      EqPreset.MUSIC,
      EqPreset.BASS_BOOST,
      EqPreset.FLAT
    )
  }

  override suspend fun MaterialScope.tileResponse(requestParams: TileRequest): Tile {
    val clickedId = requestParams.currentState.lastClickableId
    var state = CetraSyncContract.readLocalState(applicationContext)

    if (clickedId.isNotEmpty()) {
      state = handleTileInteraction(clickedId, state)
    }

    val openFullSettingsAction = ActionBuilders.launchAction(
      ComponentName(applicationContext, MainActivity::class.java)
    )

    val titleText = if (state.isConnected) {
      "L${state.batteryLeftPercent}% R${state.batteryRightPercent}% C${state.batteryCasePercent}%"
    } else {
      "CETRA CTRL+"
    }

    val layout = primaryLayout(
      titleSlot = {
        text(
          text = titleText.layoutString,
          typography = Typography.LABEL_SMALL,
          color = colorScheme.secondary
        )
      },
      mainSlot = {
        LayoutElementBuilders.Column.Builder()
          .setWidth(expand())
          .setHeight(wrap())
          .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
          // Row 1: Primary Noise Control Toggles [ANC] [AMB] [OFF]
          .addContent(
            buttonGroup(
              width = expand(),
              height = dp(48f),
              spacing = 4f
            ) {
              buttonGroupItem {
                val active = state.noiseMode == NoiseControlMode.ANC_ON
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_MODE_ANC),
                  width = expand(),
                  height = expand(),
                  colors = if (active) filledButtonColors() else filledTonalButtonColors(),
                  labelContent = {
                    text(
                      text = "ANC".layoutString,
                      typography = Typography.LABEL_MEDIUM
                    )
                  }
                )
              }
              buttonGroupItem {
                val active = state.noiseMode == NoiseControlMode.AMBIENT
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_MODE_AMBIENT),
                  width = expand(),
                  height = expand(),
                  colors = if (active) {
                    filledButtonColors().copy(
                      containerColor = colorScheme.secondary,
                      labelColor = colorScheme.onSecondary
                    )
                  } else {
                    filledTonalButtonColors()
                  },
                  labelContent = {
                    text(
                      text = "AMB".layoutString,
                      typography = Typography.LABEL_MEDIUM
                    )
                  }
                )
              }
              buttonGroupItem {
                val active = state.noiseMode == NoiseControlMode.OFF
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_MODE_OFF),
                  width = expand(),
                  height = expand(),
                  colors = if (active) filledVariantButtonColors() else filledTonalButtonColors(),
                  labelContent = {
                    text(
                      text = "OFF".layoutString,
                      typography = Typography.LABEL_MEDIUM
                    )
                  }
                )
              }
            }
          )
          .addContent(
            LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build()
          )
          // Row 2: Quick Acoustic & Gaming Toggles [GAME] [DIRAC] [EQ]
          .addContent(
            buttonGroup(
              width = expand(),
              height = dp(42f),
              spacing = 4f
            ) {
              buttonGroupItem {
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_TOGGLE_GAMING),
                  width = expand(),
                  height = expand(),
                  colors = if (state.gamingLowLatencyMode) filledButtonColors() else filledTonalButtonColors(),
                  labelContent = {
                    text(
                      text = (if (state.gamingLowLatencyMode) "GAME★" else "GAME").layoutString,
                      typography = Typography.LABEL_SMALL
                    )
                  }
                )
              }
              buttonGroupItem {
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_TOGGLE_DIRAC),
                  width = expand(),
                  height = expand(),
                  colors = if (state.diracOpteoEnabled) {
                    filledButtonColors().copy(
                      containerColor = colorScheme.tertiary,
                      labelColor = colorScheme.onTertiary
                    )
                  } else {
                    filledTonalButtonColors()
                  },
                  labelContent = {
                    text(
                      text = "DIRAC".layoutString,
                      typography = Typography.LABEL_SMALL
                    )
                  }
                )
              }
              buttonGroupItem {
                textButton(
                  onClick = clickable(action = loadAction(), id = ID_CYCLE_EQ),
                  width = expand(),
                  height = expand(),
                  colors = filledTonalButtonColors(),
                  labelContent = {
                    text(
                      text = state.eqPreset.shortLabel.uppercase().layoutString,
                      typography = Typography.LABEL_SMALL
                    )
                  }
                )
              }
            }
          )
          .build()
      },
      bottomSlot = {
        textEdgeButton(
          onClick = clickable(action = openFullSettingsAction, id = "open_settings"),
          colors = filledTonalButtonColors(),
          labelContent = {
            text(
              text = "${state.activeModeSummary} • More".layoutString,
              typography = Typography.LABEL_MEDIUM
            )
          }
        )
      }
    )

    return tile(
      timeline = Timeline.fromLayoutElement(layout)
    )
  }

  private suspend fun handleTileInteraction(
    clickedId: String,
    current: CetraDeviceState
  ): CetraDeviceState {
    val command: CetraCommand? = when (clickedId) {
      ID_MODE_ANC -> CetraCommand.SetNoiseMode(NoiseControlMode.ANC_ON)
      ID_MODE_AMBIENT -> CetraCommand.SetNoiseMode(NoiseControlMode.AMBIENT)
      ID_MODE_OFF -> CetraCommand.SetNoiseMode(NoiseControlMode.OFF)
      ID_TOGGLE_GAMING -> CetraCommand.SetGamingMode(!current.gamingLowLatencyMode)
      ID_TOGGLE_DIRAC -> CetraCommand.SetDiracOpteo(!current.diracOpteoEnabled)
      ID_CYCLE_EQ -> {
        val idx = QUICK_EQ_CYCLE.indexOf(current.eqPreset)
        val nextPreset = QUICK_EQ_CYCLE[(idx + 1) % QUICK_EQ_CYCLE.size]
        CetraCommand.SetEqPreset(nextPreset)
      }
      else -> null
    }

    return if (command != null) {
      WatchCetraRepository.dispatchCommandFromWatch(applicationContext, command)
    } else {
      current
    }
  }
}
