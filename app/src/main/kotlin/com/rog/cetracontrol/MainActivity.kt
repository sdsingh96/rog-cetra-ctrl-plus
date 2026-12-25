package com.rog.cetracontrol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rog.cetracontrol.bluetooth.CetraHardwareController
import com.rog.cetracontrol.shared.model.AmbientLevel
import com.rog.cetracontrol.shared.model.AncIntensity
import com.rog.cetracontrol.shared.model.AutoOffTimer
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.model.RgbLightingMode
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import com.rog.cetracontrol.ui.theme.CetraControlTheme
import com.rog.cetracontrol.ui.theme.RogBackground
import com.rog.cetracontrol.ui.theme.RogCyan
import com.rog.cetracontrol.ui.theme.RogRed
import com.rog.cetracontrol.ui.theme.RogSurface
import com.rog.cetracontrol.ui.theme.RogSurfaceVariant
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val controller = CetraHardwareController.getInstance(applicationContext)
    setContent {
      CetraControlTheme(darkTheme = true, dynamicColor = false) {
        PhoneCompanionScreen(controller = controller)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhoneCompanionScreen(controller: CetraHardwareController) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val state by controller.state.collectAsState()
  val logs by controller.packetLogs.collectAsState()
  val overrides by CetraSyncContract.observeProtocolOverrides(context)
    .collectAsState(initial = CetraSyncContract.ProtocolOverrides())

  var showProtocolTuner by remember { mutableStateOf(false) }
  var showDevicePicker by remember { mutableStateOf(false) }
  var bondedDevices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

  val requiredBtPermissions = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN
      )
    } else {
      arrayOf(Manifest.permission.BLUETOOTH)
    }
  }

  var hasBtPermission by remember {
    mutableStateOf(
      requiredBtPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      }
    )
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { result ->
    hasBtPermission = result.values.all { it }
    if (hasBtPermission) {
      scope.launch { controller.scanAndConnectPairedCetra() }
    }
  }

  LaunchedEffect(Unit) {
    if (!hasBtPermission) {
      permissionLauncher.launch(requiredBtPermissions)
    } else {
      controller.scanAndConnectPairedCetra()
    }
  }

  Scaffold(
    containerColor = RogBackground,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = RogBackground,
          titleContentColor = Color.White
        ),
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Headphones,
              contentDescription = null,
              tint = RogRed,
              modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
              Text(
                text = "ROG CETRA CTRL+",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                letterSpacing = 1.2.sp
              )
              Text(
                text = "Wear OS Watch Bridge & Companion",
                fontSize = 11.sp,
                color = RogCyan
              )
            }
          }
        },
        actions = {
          IconButton(onClick = {
            scope.launch { controller.scanAndConnectPairedCetra() }
          }) {
            Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = Color.White)
          }
          IconButton(onClick = { showProtocolTuner = !showProtocolTuner }) {
            Icon(
              Icons.Default.Terminal,
              contentDescription = "Protocol & Sniffer",
              tint = if (showProtocolTuner) RogCyan else Color.LightGray
            )
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (!hasBtPermission) {
        PermissionBanner(onGrant = { permissionLauncher.launch(requiredBtPermissions) })
      }

      // 1. Connection & Battery Hero Card
      ConnectionHeroCard(
        state = state,
        onScanClick = { scope.launch { controller.scanAndConnectPairedCetra() } },
        onPickDeviceClick = {
          bondedDevices = controller.listBondedDevices()
          showDevicePicker = !showDevicePicker
        },
        onDemoModeClick = { controller.enableSimulatorMode() },
        onSyncWatchClick = { scope.launch { controller.executeCommand(CetraCommand.RequestSync) } }
      )

      if (showDevicePicker) {
        DevicePickerCard(
          devices = bondedDevices,
          onSelect = { addr ->
            showDevicePicker = false
            scope.launch { controller.scanAndConnectPairedCetra(addr) }
          }
        )
      }

      // 2. Primary ANC / Ambient / Off Selector + Sub-settings
      NoiseControlSection(
        state = state,
        onSend = { cmd -> scope.launch { controller.executeCommand(cmd) } }
      )

      // 3. Gaming Mode, Dirac Opteo, Spatial Audio & Volume
      GamingAndAcousticsSection(
        state = state,
        onSend = { cmd -> scope.launch { controller.executeCommand(cmd) } }
      )

      // 4. Equalizer Presets & 8-Band Customizer
      EqualizerSection(
        state = state,
        onSend = { cmd -> scope.launch { controller.executeCommand(cmd) } }
      )

      // 5. Aura RGB Lighting, Wear Detection, Multipoint & Auto-Off
      HardwareSettingsSection(
        state = state,
        onSend = { cmd -> scope.launch { controller.executeCommand(cmd) } },
        onOpenArmoury = { controller.launchArmouryCrateApp() }
      )

      // 6. Advanced Protocol Overrides, Armoury Accessibility Bridge & Live Hex Console
      if (showProtocolTuner) {
        ProtocolTunerCard(
          overrides = overrides,
          logs = logs,
          onSaveOverrides = { updated ->
            scope.launch { CetraSyncContract.saveProtocolOverrides(context, updated) }
          },
          onSendRawHex = { hex ->
            scope.launch { controller.executeCommand(CetraCommand.SendRawHexCommand(hex)) }
          },
          onOpenAccessibilitySettings = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
          }
        )
      }

      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun PermissionBanner(onGrant: () -> Unit) {
  Card(
    colors = CardDefaults.cardColors(containerColor = Color(0xFF3D0A17)),
    shape = RoundedCornerShape(16.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Bluetooth Permission Required", fontWeight = FontWeight.Bold, color = Color.White)
        Text(
          "Grant Nearby Devices access so your watch can control ROG Cetra.",
          fontSize = 12.sp,
          color = Color.LightGray
        )
      }
      Spacer(Modifier.width(8.dp))
      Button(
        onClick = onGrant,
        colors = ButtonDefaults.buttonColors(containerColor = RogRed)
      ) {
        Text("Grant")
      }
    }
  }
}

@Composable
private fun ConnectionHeroCard(
  state: CetraDeviceState,
  onScanClick: () -> Unit,
  onPickDeviceClick: () -> Unit,
  onDemoModeClick: () -> Unit,
  onSyncWatchClick: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = RogSurface),
    shape = RoundedCornerShape(20.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(
        width = 1.dp,
        color = if (state.isConnected) RogRed.copy(alpha = 0.6f) else RogSurfaceVariant,
        shape = RoundedCornerShape(20.dp)
      )
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(42.dp)
              .clip(CircleShape)
              .background(if (state.isConnected) RogRed.copy(alpha = 0.2f) else RogSurfaceVariant),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (state.isConnected) Icons.Default.BluetoothConnected else Icons.Default.Bluetooth,
              contentDescription = null,
              tint = if (state.isConnected) RogRed else Color.Gray
            )
          }
          Spacer(Modifier.width(12.dp))
          Column {
            Text(
              text = state.deviceName,
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp,
              color = Color.White
            )
            Text(
              text = state.transportState.label,
              fontSize = 12.sp,
              color = if (state.isConnected) RogCyan else Color.Gray
            )
          }
        }

        IconButton(onClick = onSyncWatchClick) {
          Icon(Icons.Default.Watch, contentDescription = "Push State to Watch", tint = RogCyan)
        }
      }

      Spacer(Modifier.height(14.dp))

      // Battery Meters: L, R, Case
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        BatteryPill("LEFT", state.batteryLeftPercent, Modifier.weight(1f))
        BatteryPill("RIGHT", state.batteryRightPercent, Modifier.weight(1f))
        BatteryPill("CASE", state.batteryCasePercent, Modifier.weight(1f))
      }

      Spacer(Modifier.height(12.dp))
      Text(
        text = state.statusMessage,
        fontSize = 12.sp,
        color = Color(0xFFB0B6C6)
      )

      Spacer(Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onScanClick,
          colors = ButtonDefaults.buttonColors(containerColor = RogRed),
          modifier = Modifier.weight(1f)
        ) {
          Text("Auto-Connect", fontSize = 12.sp)
        }
        OutlinedButton(
          onClick = onPickDeviceClick,
          modifier = Modifier.weight(1f)
        ) {
          Text("Select Device", fontSize = 12.sp, color = Color.White)
        }
        OutlinedButton(
          onClick = onDemoModeClick
        ) {
          Text("Sim", fontSize = 12.sp, color = RogCyan)
        }
      }
    }
  }
}

@Composable
private fun BatteryPill(label: String, percent: Int, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(RogSurfaceVariant)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.LightGray)
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        Icons.Default.BatteryChargingFull,
        contentDescription = null,
        tint = if (percent > 20) RogCyan else RogRed,
        modifier = Modifier.size(14.dp)
      )
      Text(
        text = "$percent%",
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White
      )
    }
  }
}

@Composable
private fun DevicePickerCard(
  devices: List<Pair<String, String>>,
  onSelect: (String) -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = RogSurface),
    shape = RoundedCornerShape(16.dp)
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text("Select Paired Bluetooth Device", fontWeight = FontWeight.Bold, color = Color.White)
      Spacer(Modifier.height(8.dp))
      if (devices.isEmpty()) {
        Text("No paired Bluetooth devices found.", fontSize = 12.sp, color = Color.Gray)
      } else {
        devices.forEach { (name, address) ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelect(address) }
              .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(name, color = Color.White, fontSize = 14.sp)
            Text(address, color = Color.Gray, fontSize = 12.sp)
          }
          HorizontalDivider(color = RogSurfaceVariant)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoiseControlSection(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  SectionCard(title = "NOISE CANCELLING & AMBIENT", icon = Icons.Default.Hearing) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      NoiseControlMode.entries.forEach { mode ->
        val selected = state.noiseMode == mode
        val activeColor = when (mode) {
          NoiseControlMode.ANC_ON -> RogRed
          NoiseControlMode.AMBIENT -> RogCyan
          NoiseControlMode.OFF -> Color(0xFF6E768A)
        }
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) activeColor else RogSurfaceVariant)
            .clickable { onSend(CetraCommand.SetNoiseMode(mode)) }
            .padding(vertical = 14.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = mode.shortLabel,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
              color = if (selected && mode == NoiseControlMode.AMBIENT) Color.Black else Color.White
            )
            Text(
              text = mode.label,
              fontSize = 10.sp,
              color = if (selected && mode == NoiseControlMode.AMBIENT) Color.DarkGray else Color.LightGray
            )
          }
        }
      }
    }

    Spacer(Modifier.height(14.dp))

    if (state.noiseMode == NoiseControlMode.ANC_ON) {
      Text("ANC Intensity / Adaptive Mode", fontSize = 12.sp, color = Color.LightGray)
      Spacer(Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AncIntensity.entries.forEach { level ->
          FilterChip(
            selected = state.ancIntensity == level,
            onClick = { onSend(CetraCommand.SetAncIntensity(level)) },
            label = { Text(level.label, fontSize = 12.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = RogRed,
              selectedLabelColor = Color.White
            )
          )
        }
      }
      SettingToggleRow(
        title = "Wind Noise Reduction",
        subtitle = "Suppress outdoor wind turbulence on microphones",
        checked = state.windNoiseReduction,
        onCheckedChange = { onSend(CetraCommand.SetWindNoiseReduction(it)) }
      )
    } else if (state.noiseMode == NoiseControlMode.AMBIENT) {
      Text("Ambient Pass-Through Level", fontSize = 12.sp, color = Color.LightGray)
      Spacer(Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AmbientLevel.entries.forEach { level ->
          FilterChip(
            selected = state.ambientLevel == level,
            onClick = { onSend(CetraCommand.SetAmbientLevel(level)) },
            label = { Text(level.label, fontSize = 12.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = RogCyan,
              selectedLabelColor = Color.Black
            )
          )
        }
      }
      SettingToggleRow(
        title = "Voice Focus Enhancement",
        subtitle = "Clarify human speech while in Ambient Sound mode",
        checked = state.voiceFocusInAmbient,
        onCheckedChange = { onSend(CetraCommand.SetVoiceFocus(it)) }
      )
    }
  }
}

@Composable
private fun GamingAndAcousticsSection(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  SectionCard(title = "GAMING & DIRAC ACOUSTICS", icon = Icons.Default.SportsEsports) {
    SettingToggleRow(
      title = "Gaming Mode (Ultra-Low Latency)",
      subtitle = "Synchronize audio & video for competitive mobile gaming",
      checked = state.gamingLowLatencyMode,
      onCheckedChange = { onSend(CetraCommand.SetGamingMode(it)) }
    )
    SettingToggleRow(
      title = "Dirac Opteo™ Sound Optimization",
      subtitle = "Digital acoustic staging & clarity correction",
      checked = state.diracOpteoEnabled,
      onCheckedChange = { onSend(CetraCommand.SetDiracOpteo(it)) }
    )
    SettingToggleRow(
      title = "Virtual Spatial Audio",
      subtitle = "Wide 3D positional soundstage",
      checked = state.spatialAudioEnabled,
      onCheckedChange = { onSend(CetraCommand.SetSpatialAudio(it)) }
    )

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text("Headset Volume", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Medium)
      Text("${state.volumePercent}%", fontSize = 13.sp, color = RogCyan, fontWeight = FontWeight.Bold)
    }
    Slider(
      value = state.volumePercent.toFloat(),
      onValueChange = { onSend(CetraCommand.SetVolume(it.toInt())) },
      valueRange = 0f..100f
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualizerSection(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit
) {
  SectionCard(title = "8-BAND EQUALIZER & PRESETS", icon = Icons.Default.Equalizer) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      EqPreset.entries.forEach { preset ->
        FilterChip(
          selected = state.eqPreset == preset,
          onClick = { onSend(CetraCommand.SetEqPreset(preset)) },
          label = { Text(preset.label, fontSize = 12.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = RogRed,
            selectedLabelColor = Color.White
          )
        )
      }
    }

    Spacer(Modifier.height(10.dp))
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      EqPreset.BAND_LABELS.forEachIndexed { idx, freq ->
        val gain = state.customEqBands.getOrElse(idx) { 0 }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(RogSurfaceVariant)
            .padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
          Text(
            text = if (gain > 0) "+${gain}dB" else "${gain}dB",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = RogCyan
          )
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "−",
              modifier = Modifier
                .clip(CircleShape)
                .background(RogBackground)
                .clickable { onSend(CetraCommand.SetCustomEqBand(idx, (gain - 1).coerceAtLeast(-6))) }
                .padding(horizontal = 7.dp, vertical = 2.dp),
              color = Color.White,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = "+",
              modifier = Modifier
                .clip(CircleShape)
                .background(RogBackground)
                .clickable { onSend(CetraCommand.SetCustomEqBand(idx, (gain + 1).coerceAtMost(6))) }
                .padding(horizontal = 7.dp, vertical = 2.dp),
              color = Color.White,
              fontWeight = FontWeight.Bold
            )
          }
          Spacer(Modifier.height(4.dp))
          Text("${freq}Hz", fontSize = 10.sp, color = Color.LightGray)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HardwareSettingsSection(
  state: CetraDeviceState,
  onSend: (CetraCommand) -> Unit,
  onOpenArmoury: () -> Unit
) {
  SectionCard(title = "AURA RGB, SENSORS & POWER", icon = Icons.Default.Palette) {
    Text("Aura Sync RGB Lighting", fontSize = 12.sp, color = Color.LightGray)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      RgbLightingMode.entries.forEach { mode ->
        FilterChip(
          selected = state.rgbMode == mode,
          onClick = { onSend(CetraCommand.SetRgbMode(mode)) },
          label = { Text(mode.shortLabel, fontSize = 12.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = RogRed,
            selectedLabelColor = Color.White
          )
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    SettingToggleRow(
      title = "In-Ear Wear Detection",
      subtitle = "Auto-pause audio when removing an earbud",
      checked = state.inEarWearDetection,
      onCheckedChange = { onSend(CetraCommand.SetWearDetection(it)) }
    )
    SettingToggleRow(
      title = "Earbud Touch Controls",
      subtitle = "Disable to prevent accidental touches while lying down",
      checked = state.touchControlsEnabled,
      onCheckedChange = { onSend(CetraCommand.SetTouchControls(it)) }
    )
    SettingToggleRow(
      title = "Hybrid Multipoint (BT + 2.4GHz SpeedNova)",
      subtitle = "Stay paired to phone Bluetooth & USB-C SpeedNova dongle",
      checked = state.hybridMultipointEnabled,
      onCheckedChange = { onSend(CetraCommand.SetHybridMultipoint(it)) }
    )
    SettingToggleRow(
      title = "Voice Prompts",
      subtitle = "Spoken mode & battery status announcements",
      checked = state.voicePromptsEnabled,
      onCheckedChange = { onSend(CetraCommand.SetVoicePrompts(it)) }
    )

    Spacer(Modifier.height(8.dp))
    Text("Auto Power-Off Idle Timer", fontSize = 12.sp, color = Color.LightGray)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AutoOffTimer.entries.forEach { timer ->
        FilterChip(
          selected = state.autoOffTimer == timer,
          onClick = { onSend(CetraCommand.SetAutoOffTimer(timer)) },
          label = { Text(timer.label, fontSize = 12.sp) }
        )
      }
    }

    Spacer(Modifier.height(10.dp))
    OutlinedButton(
      onClick = onOpenArmoury,
      modifier = Modifier.fillMaxWidth()
    ) {
      Icon(Icons.Default.Settings, contentDescription = null, tint = RogCyan)
      Spacer(Modifier.width(8.dp))
      Text("Open Official ASUS Armoury Crate", color = Color.White)
    }
  }
}

@Composable
private fun ProtocolTunerCard(
  overrides: CetraSyncContract.ProtocolOverrides,
  logs: List<String>,
  onSaveOverrides: (CetraSyncContract.ProtocolOverrides) -> Unit,
  onSendRawHex: (String) -> Unit,
  onOpenAccessibilitySettings: () -> Unit
) {
  var svcUuid by remember(overrides) { mutableStateOf(overrides.customServiceUuid) }
  var charUuid by remember(overrides) { mutableStateOf(overrides.customWriteCharUuid) }
  var ancHex by remember(overrides) { mutableStateOf(overrides.customAncHex) }
  var ambHex by remember(overrides) { mutableStateOf(overrides.customAmbientHex) }
  var offHex by remember(overrides) { mutableStateOf(overrides.customOffHex) }
  var rawHex by remember { mutableStateOf("05 5A 0B 00 06 0E 00 0A 04 00 01 01 01 00 00") }

  SectionCard(title = "PROTOCOL OVERRIDES & PACKET CONSOLE", icon = Icons.Default.GraphicEq) {
    Text(
      text = "Defaults use Airoha RACE over BLE GATT / RFCOMM. If your firmware uses custom GATT UUIDs or hex frames captured from btsnoop_hci.log, override them below.",
      fontSize = 11.sp,
      color = Color.LightGray
    )
    Spacer(Modifier.height(8.dp))

    SettingToggleRow(
      title = "Armoury Crate Accessibility Bridge Fallback",
      subtitle = "Also mirror Watch toggles into official Armoury Crate UI",
      checked = overrides.useArmouryCrateAccessibilityFallback,
      onCheckedChange = {
        onSaveOverrides(overrides.copy(useArmouryCrateAccessibilityFallback = it))
      }
    )
    OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
      Text("Configure Accessibility Service", fontSize = 12.sp, color = RogCyan)
    }

    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
      value = svcUuid,
      onValueChange = { svcUuid = it },
      label = { Text("Custom BLE Service UUID (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
      value = charUuid,
      onValueChange = { charUuid = it },
      label = { Text("Custom BLE Write Characteristic UUID (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
      value = ancHex,
      onValueChange = { ancHex = it },
      label = { Text("Custom ANC On Hex Payload (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
      value = ambHex,
      onValueChange = { ambHex = it },
      label = { Text("Custom Ambient Mode Hex Payload (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
      value = offHex,
      onValueChange = { offHex = it },
      label = { Text("Custom Noise Off Hex Payload (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    Button(
      onClick = {
        onSaveOverrides(
          overrides.copy(
            customServiceUuid = svcUuid.trim(),
            customWriteCharUuid = charUuid.trim(),
            customAncHex = ancHex.trim(),
            customAmbientHex = ambHex.trim(),
            customOffHex = offHex.trim()
          )
        )
      },
      colors = ButtonDefaults.buttonColors(containerColor = RogRed),
      modifier = Modifier.fillMaxWidth()
    ) {
      Text("Save Protocol Overrides")
    }

    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
      value = rawHex,
      onValueChange = { rawHex = it },
      label = { Text("Test Raw Hex Packet") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(6.dp))
    OutlinedButton(
      onClick = { onSendRawHex(rawHex) },
      modifier = Modifier.fillMaxWidth()
    ) {
      Text("Transmit Raw Hex to Earbuds", color = RogCyan)
    }

    Spacer(Modifier.height(10.dp))
    Text("Live Transport Log", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(Color.Black)
        .padding(10.dp)
    ) {
      Text(
        text = if (logs.isEmpty()) "No packets logged yet." else logs.take(12).joinToString("\n"),
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        color = Color(0xFF80FF95)
      )
    }
  }
}

@Composable
private fun SectionCard(
  title: String,
  icon: ImageVector,
  content: @Composable () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = RogSurface),
    shape = RoundedCornerShape(20.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = RogRed, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = title,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          letterSpacing = 0.9.sp,
          color = Color.White
        )
      }
      Spacer(Modifier.height(12.dp))
      content()
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
      Text(subtitle, fontSize = 11.sp, color = Color.Gray)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
