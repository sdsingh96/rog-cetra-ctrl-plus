package com.rog.cetracontrol.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.rog.cetracontrol.accessibility.ArmouryCrateBridgeService
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.model.EqPreset
import com.rog.cetracontrol.shared.model.NoiseControlMode
import com.rog.cetracontrol.shared.model.TransportState
import com.rog.cetracontrol.shared.protocol.CetraRaceProtocol
import com.rog.cetracontrol.shared.protocol.CetraRaceProtocol.toHexString
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.UUID

/**
 * Singleton Phone-side controller managing the live connection to the ROG Cetra True Wireless
 * SpeedNova / Supernova earbuds and synchronizing state with the Wear OS Watch.
 *
 * Transport priority:
 * 1. Custom GATT / RACE BLE GATT (`5052494D-2DAB-0341-6972-6F6861424C45` or user custom UUID)
 * 2. Bluetooth Classic RFCOMM RACE (`00000000-0000-0000-0099-AABBCCDDEEFF` / SPP)
 * 3. Optional Armoury Crate Accessibility automation fallback
 * 4. Standard Android AudioManager / Bluetooth battery monitoring + Simulator mode
 */
@SuppressLint("MissingPermission")
class CetraHardwareController private constructor(private val appContext: Context) {

  companion object {
    private const val TAG = "CetraHardwareCtrl"
    private const val ACTION_BATTERY_LEVEL_CHANGED =
      "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    private const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
    private const val ARMOURY_CRATE_PACKAGE = "com.asus.rog.roggamingcenter3"
    private const val ARMOURY_CRATE_FALLBACK_PACKAGE = "com.asus.armourycrate"

    @Volatile
    private var instance: CetraHardwareController? = null

    fun getInstance(context: Context): CetraHardwareController {
      return instance ?: synchronized(this) {
        instance ?: CetraHardwareController(context.applicationContext).also { instance = it }
      }
    }
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val bluetoothManager =
    appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter?
    get() = bluetoothManager?.adapter
  private val audioManager =
    appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private val _state = MutableStateFlow(CetraDeviceState())
  val state: StateFlow<CetraDeviceState> = _state.asStateFlow()

  private val _packetLogs = MutableStateFlow<List<String>>(emptyList())
  val packetLogs: StateFlow<List<String>> = _packetLogs.asStateFlow()

  private var activeDevice: BluetoothDevice? = null
  private var activeGatt: BluetoothGatt? = null
  private var gattWriteChar: BluetoothGattCharacteristic? = null
  private var rfcommSocket: BluetoothSocket? = null
  private var receiverRegistered = false
  private val connectMutex = Mutex()

  init {
    scope.launch {
      val cached = CetraSyncContract.readLocalState(appContext)
      _state.value = cached.copy(
        volumePercent = readSystemVolumePercent()
      )
      registerBluetoothReceivers()
      scanAndConnectPairedCetra()
    }
  }

  private fun appendLog(entry: String) {
    val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
      .format(java.util.Date())
    val updated = (listOf("[$timestamp] $entry") + _packetLogs.value).take(40)
    _packetLogs.value = updated
  }

  private fun registerBluetoothReceivers() {
    if (receiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
      addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
      addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
      addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
      addAction(ACTION_BATTERY_LEVEL_CHANGED)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      appContext.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
    } else {
      appContext.registerReceiver(btReceiver, filter)
    }
    receiverRegistered = true
  }

  private val btReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
      }
      when (intent.action) {
        BluetoothDevice.ACTION_ACL_CONNECTED,
        BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
        BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
          if (device != null && CetraRaceProtocol.isRogCetraDeviceName(safeDeviceName(device))) {
            appendLog("Detected ROG Cetra event: ${safeDeviceName(device)}")
            scope.launch { connectToCetraDevice(device) }
          }
        }
        BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
          if (device != null && device.address == activeDevice?.address) {
            appendLog("ROG Cetra disconnected (${device.address})")
            disconnectActiveTransports()
            scope.launch {
              updateAndSyncState {
                copy(
                  isConnected = false,
                  transportState = TransportState.DISCONNECTED,
                  statusMessage = "ROG Cetra disconnected"
                )
              }
            }
          }
        }
        ACTION_BATTERY_LEVEL_CHANGED -> {
          if (device != null && device.address == activeDevice?.address) {
            val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
            if (level in 0..100) {
              scope.launch {
                updateAndSyncState {
                  copy(
                    batteryLeftPercent = level,
                    batteryRightPercent = level
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  private fun safeDeviceName(device: BluetoothDevice): String? =
    runCatching { device.name }.getOrNull()

  private fun readBluetoothBatteryLevel(device: BluetoothDevice): Int? {
    return runCatching {
      val method = device.javaClass.getMethod("getBatteryLevel")
      val level = method.invoke(device) as? Int ?: -1
      if (level in 0..100) level else null
    }.getOrNull()
  }

  private fun readSystemVolumePercent(): Int {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    return ((cur * 100f) / max).toInt().coerceIn(0, 100)
  }

  private fun applySystemVolumePercent(percent: Int) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
  }

  /**
   * Scans paired (bonded) Bluetooth devices for ROG Cetra (or user-selected device)
   * and connects over BLE GATT + RFCOMM RACE.
   */
  suspend fun scanAndConnectPairedCetra(explicitAddress: String? = null) {
    val adapter = bluetoothAdapter
    if (adapter == null || !adapter.isEnabled) {
      appendLog("Bluetooth adapter disabled or unavailable")
      updateAndSyncState {
        copy(
          isConnected = false,
          transportState = TransportState.DISCONNECTED,
          statusMessage = "Enable Bluetooth on phone"
        )
      }
      return
    }

    val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
    val target = when {
      !explicitAddress.isNullOrBlank() ->
        bonded.firstOrNull { it.address.equals(explicitAddress, ignoreCase = true) }
      else ->
        bonded.firstOrNull { CetraRaceProtocol.isRogCetraDeviceName(safeDeviceName(it)) }
          ?: bonded.firstOrNull { it.address == _state.value.deviceAddress && _state.value.deviceAddress.isNotBlank() }
    }

    if (target != null) {
      connectToCetraDevice(target)
    } else {
      appendLog("No bonded ROG Cetra found (${bonded.size} paired devices checked)")
      if (_state.value.transportState != TransportState.DEMO_SIMULATOR) {
        updateAndSyncState {
          copy(
            isConnected = false,
            transportState = TransportState.DISCONNECTED,
            statusMessage = "Pair ROG Cetra via Bluetooth or enable Demo Mode"
          )
        }
      }
    }
  }

  fun listBondedDevices(): List<Pair<String, String>> {
    val bonded = runCatching { bluetoothAdapter?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
    return bonded.map { (safeDeviceName(it) ?: "Unknown Device") to it.address }
  }

  fun enableSimulatorMode() {
    disconnectActiveTransports()
    appendLog("Enabled Demo / Simulator mode for live Watch testing")
    scope.launch {
      updateAndSyncState {
        copy(
          deviceName = "ROG Cetra Supernova (Sim)",
          deviceAddress = "AA:BB:CC:DD:EE:FF",
          isConnected = true,
          transportState = TransportState.DEMO_SIMULATOR,
          batteryLeftPercent = 96,
          batteryRightPercent = 94,
          batteryCasePercent = 85,
          volumePercent = readSystemVolumePercent(),
          statusMessage = "Ready • Watch & Tile synced"
        )
      }
    }
  }

  suspend fun connectToCetraDevice(device: BluetoothDevice, forceReconnect: Boolean = false) {
    connectMutex.withLock {
      if (!forceReconnect &&
        activeDevice?.address == device.address &&
        rfcommSocket?.isConnected == true
      ) {
        appendLog("Already connected to ${safeDeviceName(device)} on RFCOMM SPP")
        return
      }
      disconnectActiveTransports()
      activeDevice = device
      val devName = safeDeviceName(device) ?: "ROG Cetra SpeedNova"
      val btBattery = readBluetoothBatteryLevel(device)

      updateAndSyncState {
        copy(
          deviceName = devName,
          deviceAddress = device.address,
          isConnected = true,
          transportState = TransportState.SCANNING,
          batteryLeftPercent = btBattery ?: batteryLeftPercent,
          batteryRightPercent = btBattery ?: batteryRightPercent,
          volumePercent = readSystemVolumePercent(),
          statusMessage = "Connecting to $devName..."
        )
      }

      // 1. Connect over Bluetooth Classic RFCOMM SPP / GAIA (official R55ES channel)
      val rfcommConnected = connectRfcomm(device)
      if (rfcommConnected) return

      // 2. Fallback: standard Bluetooth Audio (A2DP/HFP) + optional Armoury Crate bridge
      val overrides = CetraSyncContract.observeProtocolOverrides(appContext).first()
      val fallbackTransport = if (overrides.useArmouryCrateAccessibilityFallback &&
        ArmouryCrateBridgeService.isRunning()
      ) {
        TransportState.ARMOURY_ACCESSIBILITY_BRIDGE
      } else {
        TransportState.BLUETOOTH_CLASSIC_HFP
      }

      appendLog("Connected to $devName via ${fallbackTransport.label}")
      updateAndSyncState {
        copy(
          isConnected = true,
          transportState = fallbackTransport,
          statusMessage = "$devName active"
        )
      }
    }
  }

  private fun connectBleGatt(device: BluetoothDevice): Boolean {
    return runCatching {
      activeGatt = device.connectGatt(
        appContext,
        false,
        gattCallback,
        BluetoothDevice.TRANSPORT_LE
      )
      activeGatt != null
    }.getOrDefault(false)
  }

  private suspend fun connectRfcomm(device: BluetoothDevice): Boolean = withContext(Dispatchers.IO) {
    // ROG CETRA TWS SN (R55ES) uses ONLY standard SPP (00001101) / GAIA (00001107) RFCOMM!
    // Never fall back to Airoha channel 21 or vendor channel 27, which ignore GAIA commands.
    val candidateUuids = listOf(
      CetraRaceProtocol.STANDARD_SPP_UUID,
      CetraRaceProtocol.GAIA_RFCOMM_UUID
    )
    for (uuid in candidateUuids) {
      val connected = runCatching {
        appendLog("Trying RFCOMM UUID $uuid...")
        val socket = runCatching {
          device.createRfcommSocketToServiceRecord(uuid)
        }.getOrElse {
          device.createInsecureRfcommSocketToServiceRecord(uuid)
        }
        bluetoothAdapter?.cancelDiscovery()
        socket.connect()
        rfcommSocket = socket
        appendLog("ASUS GAIA RFCOMM connected via $uuid")
        startRfcommReader(socket)
        updateAndSyncState {
          copy(
            isConnected = true,
            transportState = TransportState.RFCOMM_RACE,
            statusMessage = "Connected to ROG Cetra (GAIA SPP)"
          )
        }
        // Subscribe to live notifications & query real hardware state + L/R/Case battery
        queryInitialHardwareState()
        true
      }.onFailure { e ->
        appendLog("RFCOMM $uuid failed: ${e.message}")
      }.getOrDefault(false)
      if (connected) return@withContext true
    }
    false
  }

  private suspend fun queryInitialHardwareState() {
    sendRawPacket(CetraRaceProtocol.buildRegisterNotificationsPacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildBatteryQueryPacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetAncModePacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetAncLevelPacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetGamingModePacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetDiracPacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetProximityPacket())
    kotlinx.coroutines.delay(80)
    sendRawPacket(CetraRaceProtocol.buildGetLedSwitchPacket())
  }

  private fun startRfcommReader(socket: BluetoothSocket) {
    scope.launch(Dispatchers.IO) {
      val buffer = ByteArray(256)
      try {
        val input = socket.inputStream
        while (socket.isConnected) {
          val read = input.read(buffer)
          if (read > 0) {
            val packet = buffer.copyOf(read)
            handleIncomingDevicePacket(packet)
          }
        }
      } catch (_: IOException) {
        appendLog("RFCOMM stream closed")
      }
    }
  }

  private val gattCallback = object : BluetoothGattCallback() {
    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
      if (newState == BluetoothProfile.STATE_CONNECTED) {
        appendLog("BLE GATT link established, discovering services...")
        gatt.discoverServices()
      } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
        appendLog("BLE GATT link closed (status=$status)")
        gattWriteChar = null
        scope.launch {
          val dev = activeDevice
          if (dev != null && rfcommSocket?.isConnected != true) {
            if (!connectRfcomm(dev)) {
              updateAndSyncState {
                copy(
                  isConnected = true,
                  transportState = TransportState.BLUETOOTH_CLASSIC_HFP,
                  statusMessage = "${safeDeviceName(dev) ?: "ROG Cetra"} connected (BT Audio)"
                )
              }
            }
          }
        }
      }
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
      if (status != BluetoothGatt.GATT_SUCCESS) return
      scope.launch {
        val overrides = CetraSyncContract.observeProtocolOverrides(appContext).first()
        val customSvcUuid = overrides.customServiceUuid.takeIf { it.isNotBlank() }
          ?.let { runCatching { UUID.fromString(it.trim()) }.getOrNull() }
        val customCharUuid = overrides.customWriteCharUuid.takeIf { it.isNotBlank() }
          ?.let { runCatching { UUID.fromString(it.trim()) }.getOrNull() }

        val service = (customSvcUuid?.let { gatt.getService(it) })
          ?: gatt.getService(CetraRaceProtocol.AIROHA_GATT_SERVICE_UUID)
          ?: gatt.getService(CetraRaceProtocol.VENDOR_ALT_GATT_SERVICE_UUID)
          ?: gatt.services.firstOrNull { svc ->
            val u = svc.uuid.toString().uppercase()
            !u.startsWith("00001800") && !u.startsWith("00001801") && !u.startsWith("0000180A") && !u.startsWith("0000180F")
          }

        val writeChar = service?.let { svc ->
          (customCharUuid?.let { svc.getCharacteristic(it) })
            ?: svc.getCharacteristic(CetraRaceProtocol.AIROHA_GATT_WRITE_CHAR_UUID)
            ?: svc.characteristics.firstOrNull { ch ->
              (ch.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
            }
        }

        val notifyChar = service?.let { svc ->
          svc.getCharacteristic(CetraRaceProtocol.AIROHA_GATT_NOTIFY_CHAR_UUID)
            ?: svc.characteristics.firstOrNull { ch ->
              (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
            }
        }

        if (writeChar != null) {
          gattWriteChar = writeChar
          appendLog("Bound BLE control characteristic: ${writeChar.uuid}")
          if (notifyChar != null) {
            gatt.setCharacteristicNotification(notifyChar, true)
            notifyChar.getDescriptor(CetraRaceProtocol.CLIENT_CHARACTERISTIC_CONFIG_UUID)?.let { desc ->
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
              } else {
                @Suppress("DEPRECATION")
                desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(desc)
              }
            }
          }
          updateAndSyncState {
            copy(
              isConnected = true,
              transportState = TransportState.BLE_GATT_RACE,
              statusMessage = "Connected via BLE RACE GATT"
            )
          }
          sendRawPacket(CetraRaceProtocol.buildBatteryQueryPacket())
        } else {
          appendLog("BLE GATT has ${gatt.services.size} services, falling back to RFCOMM/Classic")
          activeDevice?.let { connectRfcomm(it) }
        }

        // Also read standard BLE Battery Service if exposed
        gatt.getService(CetraRaceProtocol.BLE_BATTERY_SERVICE_UUID)
          ?.getCharacteristic(CetraRaceProtocol.BLE_BATTERY_LEVEL_CHAR_UUID)
          ?.let { gatt.readCharacteristic(it) }
      }
    }

    override fun onCharacteristicChanged(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray
    ) {
      handleIncomingDevicePacket(value)
    }

    @Deprecated("Fallback for API < 33")
    override fun onCharacteristicChanged(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic
    ) {
      @Suppress("DEPRECATION")
      characteristic.value?.let { handleIncomingDevicePacket(it) }
    }
  }

  private fun handleIncomingDevicePacket(bytes: ByteArray) {
    appendLog("RX <- ${bytes.toHexString()}")
    val frames = CetraRaceProtocol.parseGaiaFrames(bytes)
    for (frame in frames) {
      if (frame.feature != CetraRaceProtocol.FEATURE_GET_INFO) continue
      val p = frame.payload
      scope.launch {
        when (frame.command) {
          CetraRaceProtocol.NOTIFY_BATTERY_LEVEL,
          CetraRaceProtocol.GET_POWER_INFO -> {
            // R55ES Payload order: [case, left, right] (0..100, or 255 if bud disconnected)
            if (p.size >= 3) {
              val caseBat = p[0].toInt() and 0xFF
              val left = p[1].toInt() and 0xFF
              val right = p[2].toInt() and 0xFF
              updateAndSyncState {
                copy(
                  batteryCasePercent = if (caseBat in 0..100) caseBat else batteryCasePercent,
                  batteryLeftPercent = if (left in 0..100) left else batteryLeftPercent,
                  batteryRightPercent = if (right in 0..100) right else batteryRightPercent
                )
              }
            }
          }
          CetraRaceProtocol.GET_ANC_MODE -> {
            if (p.isNotEmpty()) {
              val mode = when (p[0].toInt() and 0xFF) {
                0 -> NoiseControlMode.OFF
                1 -> NoiseControlMode.ANC_ON
                2 -> NoiseControlMode.AMBIENT
                else -> null
              }
              if (mode != null) {
                updateAndSyncState { copy(noiseMode = mode, statusMessage = "Mode: ${mode.label}") }
              }
            }
          }
          CetraRaceProtocol.GET_ANC_LEVEL -> {
            if (p.isNotEmpty()) {
              val level = when (p[0].toInt() and 0xFF) {
                0 -> com.rog.cetracontrol.shared.model.AncIntensity.ADAPTIVE_AUTO
                1 -> com.rog.cetracontrol.shared.model.AncIntensity.LIGHT
                2 -> com.rog.cetracontrol.shared.model.AncIntensity.MEDIUM
                3 -> com.rog.cetracontrol.shared.model.AncIntensity.HEAVY
                else -> null
              }
              if (level != null) {
                updateAndSyncState { copy(ancIntensity = level) }
              }
            }
          }
          CetraRaceProtocol.GET_GAMING_MODE -> {
            if (p.isNotEmpty()) {
              val enabled = (p[0].toInt() and 0xFF) != 0
              updateAndSyncState { copy(gamingLowLatencyMode = enabled) }
            }
          }
          CetraRaceProtocol.GET_DIRAC_STATUS -> {
            if (p.isNotEmpty()) {
              val enabled = (p[0].toInt() and 0xFF) != 0
              updateAndSyncState { copy(diracOpteoEnabled = enabled) }
            }
          }
          CetraRaceProtocol.GET_PROXIMITY_STATUS -> {
            if (p.isNotEmpty()) {
              val enabled = (p[0].toInt() and 0xFF) != 0
              updateAndSyncState { copy(inEarWearDetection = enabled) }
            }
          }
        }
      }
    }
  }

  private suspend fun sendRawPacket(packet: ByteArray): Boolean = withContext(Dispatchers.IO) {
    // Auto-reconnect RFCOMM SPP if socket dropped while phone was idle
    if (rfcommSocket?.isConnected != true && activeDevice != null && _state.value.transportState != TransportState.DEMO_SIMULATOR) {
      activeDevice?.let { connectToCetraDevice(it) }
    }
    appendLog("TX -> ${packet.toHexString()}")
    val gatt = activeGatt
    val char = gattWriteChar
    if (gatt != null && char != null) {
      val ok = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          val writeType = if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
          } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
          }
          gatt.writeCharacteristic(char, packet, writeType) == BluetoothGatt.GATT_SUCCESS
        } else {
          @Suppress("DEPRECATION")
          char.value = packet
          @Suppress("DEPRECATION")
          gatt.writeCharacteristic(char)
        }
      }.getOrDefault(false)
      if (ok) return@withContext true
    }

    val sock = rfcommSocket
    if (sock != null && sock.isConnected) {
      val ok = runCatching {
        sock.outputStream.write(packet)
        sock.outputStream.flush()
        true
      }.getOrDefault(false)
      if (ok) return@withContext true
    }

    false
  }

  /**
   * Executes a [CetraCommand] originating either from the Wear OS Watch (Tile, Complication, or App)
   * or from the Phone Companion UI, transmits the hardware packet (or Accessibility automation),
   * and immediately broadcasts the updated [CetraDeviceState] back to the Watch.
   */
  suspend fun executeCommand(command: CetraCommand) {
    val overrides = CetraSyncContract.observeProtocolOverrides(appContext).first()
    val current = _state.value

    when (command) {
      is CetraCommand.CycleNoiseMode -> {
        executeCommand(CetraCommand.SetNoiseMode(current.noiseMode.next()))
      }

      is CetraCommand.SetNoiseMode -> {
        val customHex = when (command.mode) {
          NoiseControlMode.ANC_ON -> overrides.customAncHex
          NoiseControlMode.AMBIENT -> overrides.customAmbientHex
          NoiseControlMode.OFF -> overrides.customOffHex
        }
        val packet = if (customHex.isNotBlank()) {
          runCatching { CetraRaceProtocol.hexToByteArray(customHex) }.getOrNull()
        } else null

        sendRawPacket(packet ?: CetraRaceProtocol.buildNoiseModePacket(command.mode))
        if (overrides.useArmouryCrateAccessibilityFallback) {
          ArmouryCrateBridgeService.triggerArmouryAction(command.mode.label)
        }
        updateAndSyncState {
          copy(
            noiseMode = command.mode,
            statusMessage = "Mode: ${command.mode.label}"
          )
        }
      }

      is CetraCommand.SetAncIntensity -> {
        sendRawPacket(CetraRaceProtocol.buildNoiseModePacket(NoiseControlMode.ANC_ON))
        kotlinx.coroutines.delay(50)
        sendRawPacket(
          CetraRaceProtocol.buildAdaptiveAncPacket(
            command.intensity == com.rog.cetracontrol.shared.model.AncIntensity.ADAPTIVE_AUTO
          )
        )
        kotlinx.coroutines.delay(50)
        sendRawPacket(CetraRaceProtocol.buildAncLevelPacket(command.intensity))
        updateAndSyncState {
          copy(
            noiseMode = NoiseControlMode.ANC_ON,
            ancIntensity = command.intensity,
            statusMessage = "ANC: ${command.intensity.label}"
          )
        }
      }

      is CetraCommand.SetWindNoiseReduction -> {
        sendRawPacket(CetraRaceProtocol.buildAdaptiveAncPacket(command.enabled))
        updateAndSyncState {
          copy(
            windNoiseReduction = command.enabled,
            statusMessage = "Wind Reduction: ${if (command.enabled) "On" else "Off"}"
          )
        }
      }

      is CetraCommand.SetAmbientLevel -> {
        sendRawPacket(CetraRaceProtocol.buildNoiseModePacket(NoiseControlMode.AMBIENT))
        updateAndSyncState {
          copy(
            noiseMode = NoiseControlMode.AMBIENT,
            ambientLevel = command.level,
            statusMessage = "Ambient: ${command.level.label}"
          )
        }
      }

      is CetraCommand.SetVoiceFocus -> {
        sendRawPacket(CetraRaceProtocol.buildNoiseModePacket(NoiseControlMode.AMBIENT))
        updateAndSyncState {
          copy(
            voiceFocusInAmbient = command.enabled,
            statusMessage = "Voice Focus: ${if (command.enabled) "On" else "Off"}"
          )
        }
      }

      is CetraCommand.SetGamingMode -> {
        val customHex = if (command.enabled) overrides.customGamingOnHex else overrides.customGamingOffHex
        val packet = customHex.takeIf { it.isNotBlank() }
          ?.let { runCatching { CetraRaceProtocol.hexToByteArray(it) }.getOrNull() }
          ?: CetraRaceProtocol.buildGamingModePacket(command.enabled)
        sendRawPacket(packet)
        updateAndSyncState {
          copy(
            gamingLowLatencyMode = command.enabled,
            statusMessage = "Gaming Mode: ${if (command.enabled) "ON (Low Latency)" else "OFF"}"
          )
        }
      }

      is CetraCommand.SetDiracOpteo -> {
        sendRawPacket(CetraRaceProtocol.buildDiracOpteoPacket(command.enabled))
        updateAndSyncState {
          copy(
            diracOpteoEnabled = command.enabled,
            statusMessage = "Dirac Opteo: ${if (command.enabled) "Enabled" else "Disabled"}"
          )
        }
      }

      is CetraCommand.SetSpatialAudio -> {
        sendRawPacket(CetraRaceProtocol.buildDiracOpteoPacket(command.enabled))
        updateAndSyncState {
          copy(
            spatialAudioEnabled = command.enabled,
            statusMessage = "Spatial Audio: ${if (command.enabled) "Enabled" else "Disabled"}"
          )
        }
      }

      is CetraCommand.SetEqPreset -> {
        val bands = if (command.preset == EqPreset.CUSTOM) current.customEqBands else command.preset.defaultBands
        sendRawPacket(CetraRaceProtocol.buildEqSwitchPacket(command.preset != EqPreset.FLAT))
        kotlinx.coroutines.delay(50)
        sendRawPacket(CetraRaceProtocol.buildEqGainsPacket(command.preset, bands))
        updateAndSyncState {
          copy(
            eqPreset = command.preset,
            customEqBands = bands,
            statusMessage = "EQ: ${command.preset.label}"
          )
        }
      }

      is CetraCommand.SetCustomEqBand -> {
        val updatedBands = current.customEqBands.toMutableList().apply {
          while (size < 8) add(0)
          if (command.bandIndex in 0..7) {
            this[command.bandIndex] = command.gainDb.coerceIn(-6, 6)
          }
        }
        sendRawPacket(CetraRaceProtocol.buildEqSwitchPacket(true))
        kotlinx.coroutines.delay(40)
        sendRawPacket(CetraRaceProtocol.buildSingleEqGainPacket(command.bandIndex, command.gainDb))
        updateAndSyncState {
          copy(
            eqPreset = EqPreset.CUSTOM,
            customEqBands = updatedBands,
            statusMessage = "Custom EQ (${EqPreset.BAND_LABELS.getOrElse(command.bandIndex) { "" }}Hz: ${command.gainDb}dB)"
          )
        }
      }

      is CetraCommand.SetRgbMode -> {
        if (command.mode == com.rog.cetracontrol.shared.model.RgbLightingMode.OFF) {
          sendRawPacket(CetraRaceProtocol.buildLedSwitchPacket(false))
        } else {
          sendRawPacket(CetraRaceProtocol.buildLedSwitchPacket(true))
          kotlinx.coroutines.delay(50)
          sendRawPacket(CetraRaceProtocol.buildRgbLightingPacket(command.mode))
        }
        updateAndSyncState {
          copy(
            rgbMode = command.mode,
            statusMessage = "Aura RGB: ${command.mode.label}"
          )
        }
      }

      is CetraCommand.SetWearDetection -> {
        sendRawPacket(CetraRaceProtocol.buildWearDetectionPacket(command.enabled))
        updateAndSyncState {
          copy(
            inEarWearDetection = command.enabled,
            statusMessage = "In-Ear Detection: ${if (command.enabled) "On" else "Off"}"
          )
        }
      }

      is CetraCommand.SetTouchControls -> {
        sendRawPacket(CetraRaceProtocol.buildTouchControlsPacket(command.enabled))
        updateAndSyncState {
          copy(
            touchControlsEnabled = command.enabled,
            statusMessage = "Earbud Touch: ${if (command.enabled) "Unlocked" else "Locked"}"
          )
        }
      }

      is CetraCommand.SetHybridMultipoint -> {
        updateAndSyncState {
          copy(
            hybridMultipointEnabled = command.enabled,
            statusMessage = "Hybrid Multipoint: ${if (command.enabled) "On" else "Off"}"
          )
        }
      }

      is CetraCommand.SetVoicePrompts -> {
        updateAndSyncState {
          copy(
            voicePromptsEnabled = command.enabled,
            statusMessage = "Voice Prompts: ${if (command.enabled) "On" else "Off"}"
          )
        }
      }

      is CetraCommand.SetAutoOffTimer -> {
        sendRawPacket(CetraRaceProtocol.buildAutoOffPacket(command.timer))
        updateAndSyncState {
          copy(
            autoOffTimer = command.timer,
            statusMessage = "Auto-Off: ${command.timer.label}"
          )
        }
      }

      is CetraCommand.SetVolume -> {
        val clamped = command.percent.coerceIn(0, 100)
        applySystemVolumePercent(clamped)
        updateAndSyncState {
          copy(
            volumePercent = clamped,
            statusMessage = "Volume: $clamped%"
          )
        }
      }

      is CetraCommand.SendRawHexCommand -> {
        runCatching {
          val bytes = CetraRaceProtocol.hexToByteArray(command.hexPayload)
          sendRawPacket(bytes)
        }.onFailure { e ->
          appendLog("Invalid hex payload: ${e.message}")
        }
      }

      is CetraCommand.RequestSync -> {
        queryInitialHardwareState()
        updateAndSyncState {
          copy(volumePercent = readSystemVolumePercent())
        }
      }

      is CetraCommand.OpenArmouryCrateOnPhone -> {
        launchArmouryCrateApp()
      }
    }
  }

  fun launchArmouryCrateApp(): Boolean {
    val pm = appContext.packageManager
    val launchIntent = pm.getLaunchIntentForPackage(ARMOURY_CRATE_PACKAGE)
      ?: pm.getLaunchIntentForPackage(ARMOURY_CRATE_FALLBACK_PACKAGE)
    return if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      appContext.startActivity(launchIntent)
      appendLog("Launched ASUS Armoury Crate on phone")
      true
    } else {
      appendLog("ASUS Armoury Crate is not installed")
      false
    }
  }

  private suspend fun updateAndSyncState(reducer: CetraDeviceState.() -> CetraDeviceState) {
    val next = _state.value.reducer()
    _state.value = next
    CetraSyncContract.publishStateToWearNetwork(appContext, next)
  }

  private fun disconnectActiveTransports() {
    runCatching { activeGatt?.close() }
    activeGatt = null
    gattWriteChar = null
    runCatching { rfcommSocket?.close() }
    rfcommSocket = null
  }
}
