package com.dicar.vehicle.data.remote

import com.dicar.vehicle.data.model.VehicleState
import org.junit.Assert.*
import org.junit.Test

class TelemetryChangesTest {
    @Test fun detectsImportantChangesAndIgnoresSmallFluctuations() {
        val sent = VehicleState(soc = 50f, power = 10f, acOn = false, chargeGunConnected = false)
        assertFalse(importantChange(sent, sent.copy(soc = 50.5f, power = 12f)))
        assertTrue(importantChange(sent, sent.copy(soc = 51f)))
        assertTrue(importantChange(sent, sent.copy(power = 15f)))
        assertTrue(importantChange(sent, sent.copy(acOn = true)))
        assertTrue(importantChange(sent, sent.copy(chargeGunConnected = true)))
        assertTrue(importantChange(sent, sent.copy(soc = null)))
    }

    @Test fun invalidNumbersAreTreatedAsUnavailable() {
        val sent = VehicleState(soc = null)
        assertFalse(importantChange(sent, sent.copy(soc = Float.NaN)))
        assertTrue(importantChange(sent, sent.copy(soc = 10f)))
    }
}
