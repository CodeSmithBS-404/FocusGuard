package com.focusguard.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Optional DeviceAdminReceiver preventing impulsive uninstall strictly while Extreme Mode is active.
 * Users can disable it anytime via the 1-tap shortcut in Guard when Extreme Mode is inactive.
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Extreme Uninstall Lock enabled", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Extreme Uninstall Lock disabled", Toast.LENGTH_SHORT).show()
    }
}
