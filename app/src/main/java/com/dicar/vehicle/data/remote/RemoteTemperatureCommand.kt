package com.dicar.vehicle.data.remote

import org.json.JSONObject
import java.time.Instant
import java.util.UUID

/** Validated v1 temperature request; no vehicle operation is performed by parsing. */
internal data class RemoteTemperatureCommand(
    val id: String,
    val zone: String,
    val celsius: Int,
    val expiresAt: Instant,
)

internal fun parseRemoteTemperatureCommand(message: JSONObject, now: Instant): RemoteTemperatureCommand? {
    return try {
        if (message.getInt("version") != 1 || message.getString("type") != "command.execute") return null
        UUID.fromString(message.getString("message_id"))
        Instant.parse(message.getString("timestamp"))
        val payload = message.getJSONObject("payload")
        val id = payload.getString("command_id")
        UUID.fromString(id)
        if (payload.getString("action") != "climate.temperature") return null
        val expiry = Instant.parse(payload.getString("expires_at"))
        if (!expiry.isAfter(now)) return null
        val parameters = payload.getJSONObject("parameters")
        if (parameters.length() != 2 || !parameters.has("zone") || !parameters.has("celsius")) return null
        val zone = parameters.get("zone") as? String ?: return null
        if (zone != "driver" && zone != "passenger") return null
        val value = parameters.get("celsius") as? Number ?: return null
        val degrees = value.toDouble()
        if (!degrees.isFinite() || degrees !in 17.0..33.0 || degrees != kotlin.math.floor(degrees)) return null
        RemoteTemperatureCommand(id, zone, degrees.toInt(), expiry)
    } catch (_: Exception) {
        null
    }
}
