package com.dicar.vehicle.data.remote

import com.dicar.vehicle.data.model.DataSourceType

/** Safety evidence must come from individually timestamped physical source readings. */
internal data class RemoteSafetyReading<T>(
    val value: T?,
    val measuredAtElapsedMs: Long?,
    val measured: Boolean,
)

internal fun remoteTemperatureSafety(
    source: DataSourceType?,
    gear: RemoteSafetyReading<String>,
    speed: RemoteSafetyReading<Float>,
    nowElapsedMs: Long,
    maxAgeMs: Long = 3_000,
): String? {
    if (source == null || source == DataSourceType.MOCK) return "stale"
    fun fresh(timestamp: Long?, measured: Boolean): Boolean =
        measured && timestamp != null && nowElapsedMs - timestamp in 0..maxAgeMs
    if (!fresh(gear.measuredAtElapsedMs, gear.measured) ||
        !fresh(speed.measuredAtElapsedMs, speed.measured) ||
        gear.value == null || speed.value == null || !speed.value.isFinite()) return "stale"
    return if (gear.value != "P" || speed.value < 0f || speed.value >= 1f) "moving" else null
}
