package com.rog.cetracontrol.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.rog.cetracontrol.shared.model.CetraDeviceState
import com.rog.cetracontrol.shared.sync.CetraSyncContract
import com.rog.cetracontrol.wear.R

/**
 * Watch Face Complication exposing the active ROG Cetra mode (ANC / AMB / OFF) and battery %.
 * Tapping the complication cycles ANC -> Ambient -> Off right on the watch face!
 */
class CetraComplicationService : SuspendingComplicationDataSourceService() {

  override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
    val state = CetraSyncContract.readLocalState(applicationContext)
    return buildComplicationData(request.complicationType, state)
  }

  override fun getPreviewData(type: ComplicationType): ComplicationData? {
    return buildComplicationData(type, CetraDeviceState(isConnected = true))
  }

  private fun buildComplicationData(
    type: ComplicationType,
    state: CetraDeviceState
  ): ComplicationData? {
    val tapIntent = Intent(this, CetraQuickToggleReceiver::class.java).apply {
      action = CetraQuickToggleReceiver.ACTION_CYCLE_NOISE_MODE
    }
    val tapPendingIntent = PendingIntent.getBroadcast(
      this,
      1001,
      tapIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val monoIcon = MonochromaticImage.Builder(
      Icon.createWithResource(this, R.drawable.ic_cetra_headset)
    ).build()

    val shortMode = state.noiseMode.shortLabel
    val battery = state.minEarbudBattery
    val desc = PlainComplicationText.Builder(
      "ROG Cetra ${state.noiseMode.label}, Battery $battery%"
    ).build()

    return when (type) {
      ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
        text = PlainComplicationText.Builder(shortMode).build(),
        contentDescription = desc
      )
        .setTitle(PlainComplicationText.Builder("$battery%").build())
        .setMonochromaticImage(monoIcon)
        .setTapAction(tapPendingIntent)
        .build()

      ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
        text = PlainComplicationText.Builder("${state.activeModeSummary} • $battery%").build(),
        contentDescription = desc
      )
        .setTitle(PlainComplicationText.Builder("ROG Cetra").build())
        .setMonochromaticImage(monoIcon)
        .setTapAction(tapPendingIntent)
        .build()

      ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
        value = battery.toFloat(),
        min = 0f,
        max = 100f,
        contentDescription = desc
      )
        .setText(PlainComplicationText.Builder(shortMode).build())
        .setTitle(PlainComplicationText.Builder("$battery%").build())
        .setMonochromaticImage(monoIcon)
        .setTapAction(tapPendingIntent)
        .build()

      else -> null
    }
  }
}
