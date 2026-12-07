package com.dicar.vehicle.data.remote

import com.dicar.vehicle.data.model.DataSourceType
import com.dicar.vehicle.data.model.VehicleState
import org.junit.Assert.*
import org.junit.Test

class RemoteSnapshotTest {
    @Test fun excludesRestrictedAndUnknownSafetyReadings() {
        val json = snapshot(VehicleState(source = DataSourceType.MOCK, timestamp = 1000,
            speed = 0f, gear = "P", altitude = 123f, tripMileage = 10f,
            soc = 42f, acOn = false))
        assertEquals("mock", json.getString("source"))
        assertEquals(42.0, json.getDouble("soc_percent"), 0.001)
        assertFalse(json.getBoolean("climate_on"))
        listOf("speed_kmh", "gear", "altitude_m", "trip_distance_km",
            "trip_electric_kwh_per_100km", "trip_fuel_l_per_100km").forEach {
            assertFalse(json.has(it))
        }
    }

    @Test fun doesNotSerializeInvalidOrMissingNumbers() {
        val json = snapshot(VehicleState(source = DataSourceType.BYD_AUTO, timestamp = 1000,
            soc = Float.NaN, insideTemp = Float.POSITIVE_INFINITY))
        assertFalse(json.has("soc_percent"))
        assertFalse(json.has("inside_temp_c"))
        assertFalse(json.has("climate_on"))
    }
}
