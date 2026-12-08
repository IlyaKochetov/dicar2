package com.dicar.vehicle.data.remote

import com.dicar.vehicle.data.model.DataSourceType
import org.junit.Assert.*
import org.junit.Test

class RemoteTemperatureSafetyTest {
    private val parked = RemoteSafetyReading("P", 10_000L, true)
    private val stopped = RemoteSafetyReading(0f, 10_000L, true)

    @Test fun requiresFreshMeasuredPhysicalReadings() {
        assertNull(remoteTemperatureSafety(DataSourceType.BYD_AUTO, parked, stopped, 11_000))
        assertEquals("stale", remoteTemperatureSafety(DataSourceType.MOCK, parked, stopped, 11_000))
        assertEquals("stale", remoteTemperatureSafety(DataSourceType.BYD_AUTO, parked, stopped, 13_001))
        assertEquals("stale", remoteTemperatureSafety(DataSourceType.BYD_AUTO, parked, stopped.copy(measured = false), 11_000))
        assertEquals("stale", remoteTemperatureSafety(DataSourceType.BYD_AUTO, parked, stopped.copy(value = Float.NaN), 11_000))
        assertEquals("stale", remoteTemperatureSafety(DataSourceType.BYD_AUTO, parked, stopped, 9_999))
    }

    @Test fun rejectsMovementAndNonPark() {
        assertEquals("moving", remoteTemperatureSafety(DataSourceType.DI_PLUS, parked.copy(value = "D"), stopped, 11_000))
        assertEquals("moving", remoteTemperatureSafety(DataSourceType.DI_PLUS, parked, stopped.copy(value = 1f), 11_000))
        assertEquals("moving", remoteTemperatureSafety(DataSourceType.DI_PLUS, parked, stopped.copy(value = -1f), 11_000))
    }
}
