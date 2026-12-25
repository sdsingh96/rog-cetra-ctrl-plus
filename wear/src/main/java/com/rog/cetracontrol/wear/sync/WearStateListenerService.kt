package com.rog.cetracontrol.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Listens for live ROG Cetra state updates pushed from the Phone Companion and immediately
 * updates DataStore, the Watch Quick-Toggle Tile, and the Watch Face Complication.
 */
class WearStateListenerService : WearableListenerService() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    super.onDataChanged(dataEvents)
    for (event in dataEvents) {
      if (event.type == DataEvent.TYPE_CHANGED) {
        val state = CetraSyncContract.decodeStateFromDataItem(event.dataItem)
        if (state != null) {
          scope.launch {
            WatchCetraRepository.onRemoteStateReceived(applicationContext, state)
          }
        }
      }
    }
  }

  override fun onMessageReceived(messageEvent: MessageEvent) {
    super.onMessageReceived(messageEvent)
    if (messageEvent.path == CetraSyncContract.PATH_STATE_SNAPSHOT_MSG) {
      val state = CetraSyncContract.decodeState(messageEvent.data.decodeToString())
      if (state != null) {
        scope.launch {
          WatchCetraRepository.onRemoteStateReceived(applicationContext, state)
        }
      }
    }
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }
}
