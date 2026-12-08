package com.dicar.vehicle.data.remote

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class RemoteTemperatureCommandTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private fun message(parameters: String, expires: String = "2026-01-01T00:00:10Z") =
        JSONObject("""{"version":1,"type":"command.execute","message_id":"c4a66767-0764-455e-88ad-8e36920b8969","timestamp":"2026-01-01T00:00:00Z","payload":{"command_id":"4ed70919-087a-431f-af0b-ea37783f48d4","action":"climate.temperature","parameters":$parameters,"expires_at":"$expires"}}""")

    @Test fun validatesParametersAndExpiry() {
        assertEquals(22, parseRemoteTemperatureCommand(message("""{"zone":"driver","celsius":22}"""), now)?.celsius)
        assertNull(parseRemoteTemperatureCommand(message("""{"zone":"driver","celsius":22.5}"""), now))
        assertNull(parseRemoteTemperatureCommand(message("""{"zone":"driver","celsius":"22"}"""), now))
        assertNull(parseRemoteTemperatureCommand(message("""{"zone":"driver","celsius":22,"extra":1}"""), now))
        assertNull(parseRemoteTemperatureCommand(message("""{"zone":"driver","celsius":22}""", "2026-01-01T00:00:00Z"), now))
    }
}
