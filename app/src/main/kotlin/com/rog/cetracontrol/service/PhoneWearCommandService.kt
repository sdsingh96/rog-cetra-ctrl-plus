package com.rog.cetracontrol.service

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.rog.cetracontrol.bluetooth.CetraHardwareController
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Background WearableListenerService on the Phone that wakes up automatically whenever
 * the user taps a toggle on the Wear OS Watch Tile, Complication, or Watch App.
 */
class PhoneWearCommandService : WearableListenerService() {

  companion object {
    private const val TAG = "PhoneWearCommandSvc"
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onMessageReceived(messageEvent: MessageEvent) {
    super.onMessageReceived(messageEvent)
    if (messageEvent.path == CetraSyncContract.PATH_COMMAND) {
      val command = CetraSyncContract.decodeCommand(messageEvent.data)
      if (command != null) {
        Log.d(TAG, "Executing Watch command: $command")
        val controller = CetraHardwareController.getInstance(applicationContext)
        serviceScope.launch {
          controller.executeCommand(command)
        }
      }
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }
}
