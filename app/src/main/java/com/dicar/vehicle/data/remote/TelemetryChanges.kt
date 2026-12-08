package com.dicar.vehicle.data.remote

import com.dicar.vehicle.data.model.VehicleState
import kotlin.math.abs

/** Compare with the last transmitted snapshot, so small changes accumulate. */
internal fun importantChange(previous: VehicleState?, current: VehicleState): Boolean {
    if (previous == null) return true
    fun changed(a: Float?, b: Float?, threshold: Float): Boolean {
        val x = a?.takeIf { it.isFinite() }
        val y = b?.takeIf { it.isFinite() }
        return if (x == null || y == null) x != y else abs(x - y) >= threshold
    }
    return previous.source != current.source ||
        previous.chargeGunConnected != current.chargeGunConnected ||
        previous.acOn != current.acOn ||
        previous.acAuto != current.acAuto ||
        previous.acFanLevel != current.acFanLevel ||
        changed(previous.acTempDriver, current.acTempDriver, 0.5f) ||
        changed(previous.acTempPassenger, current.acTempPassenger, 0.5f) ||
        changed(previous.soc, current.soc, 1f) ||
        changed(previous.power, current.power, 5f) ||
        changed(previous.batteryCurrent, current.batteryCurrent, 5f)
}
