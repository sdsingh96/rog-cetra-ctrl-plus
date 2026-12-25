package com.rog.cetracontrol.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.rog.cetracontrol.shared.model.AmbientLevel
import com.rog.cetracontrol.shared.model.AncIntensity
import com.rog.cetracontrol.shared.model.AutoOffTimer
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.model.RgbLightingMode
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import com.rog.cetracontrol.wear.sync.WatchCetraRepository
import kotlinx.coroutines.launch

private val RogWatchColorScheme = ColorScheme(
  primary = Color(0xFFFF003C),
  onPrimary = Color.White,
  primaryContainer = Color(0xFF5A0016),
  onPrimaryContainer = Color(0xFFFFD9DD),
  secondary = Color(0xFF00E5FF),
  onSecondary = Color(0xFF002026),
  secondaryContainer = Color(0xFF1D2533),
  onSecondaryContainer = Color(0xFFD6E4FF),
  tertiary = Color(0xFFB388FF),
  onTertiary = Color(0xFF1D0048),
  surfaceContainer = Color(0xFF181A24),
  onSurface = Color.White,
  onSurfaceVariant = Color(0xFFB4BAC8)
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      MaterialTheme(colorScheme = RogWatchColorScheme) {
        WearCetraApp()
      }
    }
  }
}

@Composable
fun WearCetraApp() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val state by CetraSyncContract.observeLocalState(context)
    .collectAsState(initial = CetraDeviceState())
  val navController = rememberSwipeDismissableNavController()

  LaunchedEffect(Unit) {
    WatchCetraRepository.dispatchCommandFromWatch(context, CetraCommand.RequestSync)
  }

  val send: (CetraCommand) -> Unit = { cmd ->
    scope.launch {
      WatchCetraRepository.dispatchCommandFromWatch(context, cmd)
    }
  }

  AppScaffold(modifier = Modifier.background(Color.Black)) {
    SwipeDismissableNavHost(
      navController = navController,
      startDestination = "dashboard"
    ) {
      composable("dashboard") {
        DashboardWatchScreen(
          state = state,
          onSend = send,
          onNavigate = { route -> navController.navigate(route) }
        )
      }
      composable("noise_tuning") {
        NoiseTuningWatchScreen(state = state, onSend = send)
      }
      composable("equalizer") {
        EqualizerWatchScreen(
          state = state,
          onSend = send,
          onOpenCustomBands = { navController.navigate("custom_eq") }
        )
      }
      composable("custom_eq") {
        CustomEqBandsWatchScreen(state = state, onSend = send)
      }
      composable("rgb_lighting") {
        RgbLightingWatchScreen(state = state, onSend = send)
      }
      composable("device_system") {
        DeviceSystemWatchScreen(state = state, onSend = send)
      }
    }
  }
}

@Composable
private fun DashboardWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit,
  onNavigate: (String) -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      // Header + Battery Readout
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Headphones,
              contentDescription = null,
              tint = Color(0xFFFF003C),
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = "CETRA CTRL+",
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp,
              color = Color.White
            )
          }
          Text(
            text = "L ${state.batteryLeftPercent}% • R ${state.batteryRightPercent}% • C ${state.batteryCasePercent}%",
            fontSize = 10.sp,
            color = Color(0xFF00E5FF),
            textAlign = TextAlign.Center
          )
        }
      }

      // Primary Quick Mode Row: [ANC] [AMB] [OFF]
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          NoiseModePillButton(
            label = "ANC",
            selected = state.noiseMode == NoiseControlMode.ANC_ON,
            activeColor = Color(0xFFFF003C),
            activeTextColor = Color.White,
            modifier = Modifier.weight(1f),
            onClick = { onSend(CetraCommand.SetNoiseMode(NoiseControlMode.ANC_ON)) }
          )
          NoiseModePillButton(
            label = "AMB",
            selected = state.noiseMode == NoiseControlMode.AMBIENT,
            activeColor = Color(0xFF00E5FF),
            activeTextColor = Color.Black,
            modifier = Modifier.weight(1f),
            onClick = { onSend(CetraCommand.SetNoiseMode(NoiseControlMode.AMBIENT)) }
          )
          NoiseModePillButton(
            label = "OFF",
            selected = state.noiseMode == NoiseControlMode.OFF,
            activeColor = Color(0xFF6B7385),
            activeTextColor = Color.White,
            modifier = Modifier.weight(1f),
            onClick = { onSend(CetraCommand.SetNoiseMode(NoiseControlMode.OFF)) }
          )
        }
      }

      // Granular ANC / Ambient Tuning Sub-screen
      item {
        Button(
          onClick = { onNavigate("noise_tuning") },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.filledTonalButtonColors(),
          icon = { Icon(Icons.Default.Hearing, contentDescription = null) },
          label = { Text("ANC & Ambient Levels", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          secondaryLabel = { Text(state.activeModeSummary, maxLines = 1) }
        )
      }

      // Gaming Mode Switch
      item {
        SwitchButton(
          checked = state.gamingLowLatencyMode,
          onCheckedChange = { onSend(CetraCommand.SetGamingMode(it)) },
          modifier = Modifier.fillMaxWidth(),
          icon = { Icon(Icons.Default.SportsEsports, contentDescription = null) },
          label = { Text("Gaming Mode", maxLines = 1) },
          secondaryLabel = { Text("Ultra-low latency", maxLines = 1) }
        )
      }

      // Dirac Opteo Switch
      item {
        SwitchButton(
          checked = state.diracOpteoEnabled,
          onCheckedChange = { onSend(CetraCommand.SetDiracOpteo(it)) },
          modifier = Modifier.fillMaxWidth(),
          icon = { Icon(Icons.Default.Tune, contentDescription = null) },
          label = { Text("Dirac Opteo™", maxLines = 1) },
          secondaryLabel = { Text("Acoustic staging", maxLines = 1) }
        )
      }

      // Spatial Audio Switch
      item {
        SwitchButton(
          checked = state.spatialAudioEnabled,
          onCheckedChange = { onSend(CetraCommand.SetSpatialAudio(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Spatial Audio", maxLines = 1) },
          secondaryLabel = { Text("3D surround stage", maxLines = 1) }
        )
      }

      // Equalizer & 8-Band Customizer
      item {
        Button(
          onClick = { onNavigate("equalizer") },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.filledTonalButtonColors(),
          icon = { Icon(Icons.Default.Equalizer, contentDescription = null) },
          label = { Text("Equalizer & 8-Band", maxLines = 1) },
          secondaryLabel = { Text(state.eqPreset.label, maxLines = 1) }
        )
      }

      // Volume Stepper Row
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF181A24))
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          FilledIconButton(
            onClick = { onSend(CetraCommand.SetVolume((state.volumePercent - 8).coerceAtLeast(0))) },
            modifier = Modifier.size(34.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors()
          ) {
            Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Volume Down", modifier = Modifier.size(18.dp))
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("VOLUME", fontSize = 9.sp, color = Color.Gray)
            Text("${state.volumePercent}%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
          }
          FilledIconButton(
            onClick = { onSend(CetraCommand.SetVolume((state.volumePercent + 8).coerceAtMost(100))) },
            modifier = Modifier.size(34.dp),
            colors = IconButtonDefaults.filledIconButtonColors()
          ) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume Up", modifier = Modifier.size(18.dp))
          }
        }
      }

      // Aura RGB Lighting Sub-screen
      item {
        Button(
          onClick = { onNavigate("rgb_lighting") },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.filledTonalButtonColors(),
          icon = { Icon(Icons.Default.LightMode, contentDescription = null) },
          label = { Text("Aura RGB Lighting", maxLines = 1) },
          secondaryLabel = { Text(state.rgbMode.label, maxLines = 1) }
        )
      }

      // System, Wear Detection, Multipoint & Auto-Off Sub-screen
      item {
        Button(
          onClick = { onNavigate("device_system") },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.filledTonalButtonColors(),
          icon = { Icon(Icons.Default.Settings, contentDescription = null) },
          label = { Text("Sensors & System", maxLines = 1) },
          secondaryLabel = { Text("Wear detect, Multipoint, Timer", maxLines = 1) }
        )
      }

      // Sync Now Action
      item {
        Button(
          onClick = { onSend(CetraCommand.RequestSync) },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.outlinedButtonColors(),
          icon = { Icon(Icons.Default.Refresh, contentDescription = null) },
          label = { Text("Sync with Phone", maxLines = 1) }
        )
      }
    }
  }
}

@Composable
private fun NoiseModePillButton(
  label: String,
  selected: Boolean,
  activeColor: Color,
  activeTextColor: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Button(
    onClick = onClick,
    modifier = modifier.height(44.dp),
    colors = if (selected) {
      ButtonDefaults.buttonColors(
        containerColor = activeColor,
        contentColor = activeTextColor
      )
    } else {
      ButtonDefaults.filledTonalButtonColors()
    },
    label = {
      Text(
        text = label,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    }
  )
}

@Composable
private fun NoiseTuningWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      item {
        ListHeader {
          Text("ANC Intensity", fontWeight = FontWeight.Bold)
        }
      }
      AncIntensity.entries.forEach { level ->
        item {
          RadioButton(
            selected = state.noiseMode == NoiseControlMode.ANC_ON && state.ancIntensity == level,
            onSelect = { onSend(CetraCommand.SetAncIntensity(level)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(level.label, maxLines = 1) }
          )
        }
      }
      item {
        SwitchButton(
          checked = state.windNoiseReduction,
          onCheckedChange = { onSend(CetraCommand.SetWindNoiseReduction(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Wind Reduction", maxLines = 1) },
          secondaryLabel = { Text("Outdoor mic filter", maxLines = 1) }
        )
      }

      item {
        ListHeader {
          Text("Ambient Level", fontWeight = FontWeight.Bold)
        }
      }
      AmbientLevel.entries.forEach { level ->
        item {
          RadioButton(
            selected = state.noiseMode == NoiseControlMode.AMBIENT && state.ambientLevel == level,
            onSelect = { onSend(CetraCommand.SetAmbientLevel(level)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(level.label, maxLines = 1) }
          )
        }
      }
      item {
        SwitchButton(
          checked = state.voiceFocusInAmbient,
          onCheckedChange = { onSend(CetraCommand.SetVoiceFocus(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Voice Focus", maxLines = 1) },
          secondaryLabel = { Text("Boost speech clarity", maxLines = 1) }
        )
      }
    }
  }
}

@Composable
private fun EqualizerWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit,
  onOpenCustomBands: () -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      item {
        ListHeader {
          Text("EQ Presets", fontWeight = FontWeight.Bold)
        }
      }
      item {
        Button(
          onClick = onOpenCustomBands,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(),
          icon = { Icon(Icons.Default.Tune, contentDescription = null) },
          label = { Text("Tune 8-Band Custom EQ", maxLines = 1) }
        )
      }
      EqPreset.entries.forEach { preset ->
        item {
          RadioButton(
            selected = state.eqPreset == preset,
            onSelect = { onSend(CetraCommand.SetEqPreset(preset)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(preset.label, maxLines = 1) }
          )
        }
      }
    }
  }
}

@Composable
private fun CustomEqBandsWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      item {
        ListHeader {
          Text("8-Band EQ (-6..+6 dB)", fontWeight = FontWeight.Bold)
        }
      }
      EqPreset.BAND_LABELS.forEachIndexed { idx, freqLabel ->
        val gain = state.customEqBands.getOrElse(idx) { 0 }
        item {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(22.dp))
              .background(Color(0xFF181A24))
              .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            FilledIconButton(
              onClick = { onSend(CetraCommand.SetCustomEqBand(idx, (gain - 1).coerceAtLeast(-6))) },
              modifier = Modifier.size(32.dp),
              colors = IconButtonDefaults.filledTonalIconButtonColors()
            ) {
              Text("−", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("${freqLabel} Hz", fontSize = 11.sp, color = Color.LightGray)
              Text(
                text = if (gain > 0) "+${gain} dB" else "${gain} dB",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00E5FF)
              )
            }
            FilledIconButton(
              onClick = { onSend(CetraCommand.SetCustomEqBand(idx, (gain + 1).coerceAtMost(6))) },
              modifier = Modifier.size(32.dp),
              colors = IconButtonDefaults.filledIconButtonColors()
            ) {
              Text("+", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RgbLightingWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      item {
        ListHeader {
          Text("Aura RGB Lighting", fontWeight = FontWeight.Bold)
        }
      }
      RgbLightingMode.entries.forEach { mode ->
        item {
          RadioButton(
            selected = state.rgbMode == mode,
            onSelect = { onSend(CetraCommand.SetRgbMode(mode)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(mode.label, maxLines = 1) }
          )
        }
      }
    }
  }
}

@Composable
private fun DeviceSystemWatchScreen(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  val listState = rememberTransformingLazyColumnState()

  ScreenScaffold(scrollState = listState) { contentPadding ->
    TransformingLazyColumn(
      state = listState,
      contentPadding = contentPadding,
      modifier = Modifier.fillMaxSize()
    ) {
      item {
        ListHeader {
          Text("Sensors & Multipoint", fontWeight = FontWeight.Bold)
        }
      }
      item {
        SwitchButton(
          checked = state.inEarWearDetection,
          onCheckedChange = { onSend(CetraCommand.SetWearDetection(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("In-Ear Detection", maxLines = 1) },
          secondaryLabel = { Text("Auto-pause on remove", maxLines = 1) }
        )
      }
      item {
        SwitchButton(
          checked = state.touchControlsEnabled,
          onCheckedChange = { onSend(CetraCommand.SetTouchControls(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Touch Controls", maxLines = 1) },
          secondaryLabel = { Text("Earbud tap gestures", maxLines = 1) }
        )
      }
      item {
        SwitchButton(
          checked = state.hybridMultipointEnabled,
          onCheckedChange = { onSend(CetraCommand.SetHybridMultipoint(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Hybrid Multipoint", maxLines = 1) },
          secondaryLabel = { Text("BT + 2.4GHz SpeedNova", maxLines = 1) }
        )
      }
      item {
        SwitchButton(
          checked = state.voicePromptsEnabled,
          onCheckedChange = { onSend(CetraCommand.SetVoicePrompts(it)) },
          modifier = Modifier.fillMaxWidth(),
          label = { Text("Voice Prompts", maxLines = 1) }
        )
      }

      item {
        ListHeader {
          Text("Auto-Off Idle Timer", fontWeight = FontWeight.Bold)
        }
      }
      AutoOffTimer.entries.forEach { timer ->
        item {
          RadioButton(
            selected = state.autoOffTimer == timer,
            onSelect = { onSend(CetraCommand.SetAutoOffTimer(timer)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(timer.label, maxLines = 1) }
          )
        }
      }

      item {
        Spacer(Modifier.height(4.dp))
      }
      item {
        Button(
          onClick = { onSend(CetraCommand.OpenArmouryCrateOnPhone) },
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.filledTonalButtonColors(),
          label = { Text("Open Armoury on Phone", maxLines = 1) }
        )
      }
    }
  }
}
