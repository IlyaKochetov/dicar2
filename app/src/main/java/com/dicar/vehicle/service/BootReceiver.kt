package com.dicar.vehicle.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Restarts monitoring after a full device boot, without opening the dashboard. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        try {
            VehicleMonitorService.start(context)
        } catch (e: IllegalStateException) {
            Log.w("BootReceiver", "Unable to start vehicle monitoring after boot", e)
        } catch (e: SecurityException) {
            Log.w("BootReceiver", "Unable to start vehicle monitoring after boot", e)
        }
    }
}
