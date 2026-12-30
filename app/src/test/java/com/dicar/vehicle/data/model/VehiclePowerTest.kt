package com.dicar.vehicle.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehiclePowerTest {
    @Test
    fun `parked battery draw is vehicle load even with a negative drive reading`() {
        val state = VehicleState(speed = 0f, power = -1f, batteryPower = 1f, acOn = true)

        assertEquals(0f, state.drivePower)
        assertEquals(1f, state.batteryPower)
        assertEquals("Battery → vehicle systems", state.energyFlow)
    }

    @Test
    fun `parked battery charge is not regeneration`() {
        val state = VehicleState(gear = "P", batteryPower = -1f)

        assertEquals("Stationary / no significant energy flow", state.energyFlow)
    }

    @Test
    fun `propulsion power determines regeneration even when accessories draw battery power`() {
        val state = VehicleState(speed = 30f, power = -3f, batteryPower = 1f)

        assertEquals(-3f, state.drivePower)
        assertEquals("Wheels → Motor → Battery (regen)", state.energyFlow)
    }

    @Test
    fun `battery power alone does not establish wheel regeneration`() {
        val state = VehicleState(speed = 30f, batteryPower = -3f)

        assertNull(state.drivePower)
        assertNull(state.energyFlow)
    }

    @Test
    fun `parked charging reports the available charging source`() {
        val charging = VehicleState(speed = 0f, batteryPower = -2f)

        assertEquals("External power → Battery", charging.copy(chargeGunConnected = true).energyFlow)
        assertEquals("Engine → Battery (charging)", charging.copy(engineRpm = 1_000).energyFlow)
    }
}
