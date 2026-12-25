package com.rog.cetracontrol.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicReference

/**
 * Optional Accessibility bridge for ASUS Armoury Crate (`com.asus.armourycrate`).
 *
 * If ASUS pushes a firmware update that encrypts or locks direct BLE/RFCOMM RACE packets,
 * the user can toggle "Armoury Crate UI Bridge" in the Phone companion app so Watch commands
 * seamlessly click the corresponding ANC / Ambient / Off / Gaming controls in Armoury Crate.
 */
class ArmouryCrateBridgeService : AccessibilityService() {

  companion object {
    @Volatile
    private var activeService: ArmouryCrateBridgeService? = null
    private val pendingTargetLabel = AtomicReference<String?>(null)

    fun isRunning(): Boolean = activeService != null

    fun triggerArmouryAction(targetText: String): Boolean {
      val svc = activeService ?: return false
      pendingTargetLabel.set(targetText)
      return svc.performClickByLabel(targetText)
    }
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    activeService = this
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val target = pendingTargetLabel.get() ?: return
    if (performClickByLabel(target)) {
      pendingTargetLabel.set(null)
    }
  }

  override fun onInterrupt() = Unit

  override fun onDestroy() {
    if (activeService === this) activeService = null
    super.onDestroy()
  }

  private fun performClickByLabel(label: String): Boolean {
    val root = rootInActiveWindow ?: return false
    val matches = root.findAccessibilityNodeInfosByText(label)
    for (node in matches) {
      var clickable: AccessibilityNodeInfo? = node
      while (clickable != null && !clickable.isClickable) {
        clickable = clickable.parent
      }
      if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
        return true
      }
    }
    return false
  }
}
