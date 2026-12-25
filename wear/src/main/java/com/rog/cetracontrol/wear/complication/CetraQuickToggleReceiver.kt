package com.rog.cetracontrol.wear.complication

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rog.cetracontrol.shared.model.CetraCommand
import com.rog.cetracontrol.wear.sync.WatchCetraRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles one-tap cycling of ANC -> Ambient -> Off directly from a Watch Face Complication!
 */
class CetraQuickToggleReceiver : BroadcastReceiver() {

  companion object {
    const val ACTION_CYCLE_NOISE_MODE = "com.rog.cetracontrol.wear.ACTION_CYCLE_NOISE_MODE"
  }

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == ACTION_CYCLE_NOISE_MODE) {
      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          WatchCetraRepository.dispatchCommandFromWatch(context, CetraCommand.CycleNoiseMode)
        } finally {
          pendingResult.finish()
        }
      }
    }
  }
}
