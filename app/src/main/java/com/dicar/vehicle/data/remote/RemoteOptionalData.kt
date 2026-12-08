package com.dicar.vehicle.data.remote

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.dicar.vehicle.data.hardware.HardwareMonitor
import org.json.JSONObject
import java.time.Instant

/** Only the fields defined by the remote protocol are collected. */
internal class RemoteOptionalData(private val context: Context) {
    private val monitor = HardwareMonitor(context)

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("MissingPermission") // Permission is checked here and revocation is caught below.
    fun gps(): JSONObject? {
        if (!hasLocationPermission()) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val fix = runCatching {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull() ?: return null
        if (!fix.latitude.isFinite() || fix.latitude !in -90.0..90.0 ||
            !fix.longitude.isFinite() || fix.longitude !in -180.0..180.0 ||
            fix.time <= 0 || fix.time > System.currentTimeMillis() + 5000) return null
        return JSONObject().put("observed_at", Instant.ofEpochMilli(fix.time).toString())
            .put("latitude_deg", fix.latitude).put("longitude_deg", fix.longitude).apply {
                if (fix.hasAccuracy() && fix.accuracy.isFinite() && fix.accuracy >= 0) put("accuracy_m", fix.accuracy.toDouble())
            }
    }

    fun hardware(): JSONObject {
        val stats = monitor.sample()
        return JSONObject().put("observed_at", Instant.now().toString()).apply {
            Build.MODEL?.takeIf { it.isNotBlank() }?.let { put("device_model", it.take(128)) }
            stats.cores.firstNotNullOfOrNull { it.model }?.take(128)?.let { put("cpu_model", it) }
            stats.totalLoad?.takeIf { it.isFinite() && it in 0f..100f }?.let { put("cpu_usage_percent", it.toDouble()) }
            stats.memTotal?.takeIf { it >= 0 }?.let { put("ram_total_bytes", it) }
            stats.memAvailable?.takeIf { it >= 0 }?.let { put("ram_available_bytes", it) }
            stats.thermal.mapNotNull { it.celsius?.takeIf(Float::isFinite) }.maxOrNull()?.let { put("max_temperature_c", it.toDouble()) }
            put("uptime_s", stats.uptimeMs / 1000)
        }
    }
}
