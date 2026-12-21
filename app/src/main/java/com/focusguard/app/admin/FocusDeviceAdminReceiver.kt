package com.focusguard.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Optional DeviceAdminReceiver preventing accidental uninstall strictly while the user keeps it enabled
 * for Extreme Mode. Can be deactivated normally once Extreme Mode ends.
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(
            context,
            "FocusGuard Extreme Uninstall Shield enabled",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(
            context,
            "FocusGuard Extreme Uninstall Shield disabled",
            Toast.LENGTH_SHORT
        ).show()
    }
}
