package com.rog.cetracontrol.shared.sync

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.shared.model.CetraDeviceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json

private val Context.cetraDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "cetra_control_store"
)

/**
 * Shared persistence (DataStore) and Wearable Data Layer transport paths used by both
 * the Phone Companion (`:app`) and the Wear OS Watch App + Tile + Complication (`:wear`).
 */
object CetraSyncContract {
  private const val TAG = "CetraSyncContract"

  // Wearable Data Layer Paths
  const val PATH_DEVICE_STATE = "/cetra/device_state"
  const val PATH_COMMAND = "/cetra/command"
  const val PATH_STATE_SNAPSHOT_MSG = "/cetra/state_snapshot"

  // DataMap Keys
  const val KEY_STATE_JSON = "state_json"
  const val KEY_TIMESTAMP = "timestamp"

  // Local Preferences Keys
  private val PREF_STATE_JSON = stringPreferencesKey("cached_device_state_json")
  private val PREF_PROTOCOL_OVERRIDES = stringPreferencesKey("protocol_overrides_json")

  val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
  }

  fun encodeState(state: CetraDeviceState): String =
    json.encodeToString(CetraDeviceState.serializer(), state)

  fun decodeState(raw: String?): CetraDeviceState? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
      json.decodeFromString(CetraDeviceState.serializer(), raw)
    }.getOrNull()
  }

  fun encodeCommand(command: CetraCommand): ByteArray =
    json.encodeToString(CetraCommand.serializer(), command).encodeToByteArray()

  fun decodeCommand(bytes: ByteArray): CetraCommand? =
    runCatching {
      json.decodeFromString(CetraCommand.serializer(), bytes.decodeToString())
    }.getOrNull()

  fun decodeStateFromDataItem(item: DataItem): CetraDeviceState? {
    if (item.uri.path != PATH_DEVICE_STATE) return null
    val dataMap = DataMapItem.fromDataItem(item).dataMap
    return decodeState(dataMap.getString(KEY_STATE_JSON))
  }

  /**
   * Observes locally cached state (for instant Wear Tile / Complication / UI loads).
   */
  fun observeLocalState(context: Context): Flow<CetraDeviceState> =
    context.applicationContext.cetraDataStore.data.map { prefs ->
      decodeState(prefs[PREF_STATE_JSON]) ?: CetraDeviceState()
    }

  suspend fun readLocalState(context: Context): CetraDeviceState =
    observeLocalState(context).first()

  suspend fun saveLocalState(context: Context, state: CetraDeviceState) {
    val stamped = state.copy(lastUpdatedEpochMs = System.currentTimeMillis())
    context.applicationContext.cetraDataStore.edit { prefs ->
      prefs[PREF_STATE_JSON] = encodeState(stamped)
    }
  }

  /**
   * Publishes updated [CetraDeviceState] to the Wearable Data Layer (DataClient + MessageClient
   * for zero-latency updates while the watch screen or tile is active).
   */
  suspend fun publishStateToWearNetwork(context: Context, state: CetraDeviceState) {
    val stamped = state.copy(lastUpdatedEpochMs = System.currentTimeMillis())
    saveLocalState(context, stamped)
    val encoded = encodeState(stamped)

    runCatching {
      val putReq = PutDataMapRequest.create(PATH_DEVICE_STATE).apply {
        dataMap.putString(KEY_STATE_JSON, encoded)
        dataMap.putLong(KEY_TIMESTAMP, stamped.lastUpdatedEpochMs)
      }.asPutDataRequest().setUrgent()

      Wearable.getDataClient(context).putDataItem(putReq).await()

      // Also push immediate message to connected watch nodes for sub-100ms UI responsiveness
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      val msgClient = Wearable.getMessageClient(context)
      val payloadBytes = encoded.encodeToByteArray()
      for (node in nodes) {
        msgClient.sendMessage(node.id, PATH_STATE_SNAPSHOT_MSG, payloadBytes).await()
      }
    }.onFailure { e ->
      Log.w(TAG, "Wearable Data Layer publish skipped or unavailable: ${e.message}")
    }
  }

  /**
   * Sends a [CetraCommand] from the Watch to all connected Phone nodes.
   * Returns true if at least one phone node received the command.
   */
  suspend fun sendCommandToPhone(context: Context, command: CetraCommand): Boolean {
    return runCatching {
      val nodes = Wearable.getNodeClient(context).connectedNodes.await()
      if (nodes.isEmpty()) return false
      val msgClient = Wearable.getMessageClient(context)
      val bytes = encodeCommand(command)
      for (node in nodes) {
        msgClient.sendMessage(node.id, PATH_COMMAND, bytes).await()
      }
      true
    }.getOrElse { e ->
      Log.w(TAG, "Failed to send command to phone: ${e.message}")
      false
    }
  }

  /**
   * Custom protocol hex overrides (optional power-user customization from Phone app).
   */
  @kotlinx.serialization.Serializable
  data class ProtocolOverrides(
    val customServiceUuid: String = "",
    val customWriteCharUuid: String = "",
    val customAncHex: String = "",
    val customAmbientHex: String = "",
    val customOffHex: String = "",
    val customGamingOnHex: String = "",
    val customGamingOffHex: String = "",
    val useArmouryCrateAccessibilityFallback: Boolean = false
  )

  fun observeProtocolOverrides(context: Context): Flow<ProtocolOverrides> =
    context.applicationContext.cetraDataStore.data.map { prefs ->
      prefs[PREF_PROTOCOL_OVERRIDES]?.let {
        runCatching { json.decodeFromString(ProtocolOverrides.serializer(), it) }.getOrNull()
      } ?: ProtocolOverrides()
    }

  suspend fun saveProtocolOverrides(context: Context, overrides: ProtocolOverrides) {
    context.applicationContext.cetraDataStore.edit { prefs ->
      prefs[PREF_PROTOCOL_OVERRIDES] = json.encodeToString(ProtocolOverrides.serializer(), overrides)
    }
  }
}
