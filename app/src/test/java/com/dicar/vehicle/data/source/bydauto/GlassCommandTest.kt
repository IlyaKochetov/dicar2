package com.dicar.vehicle.data.source.bydauto

import com.dicar.vehicle.data.model.GlassZone
import com.dicar.vehicle.data.model.VehicleCommand
import com.dicar.vehicle.data.source.bydauto.BydDevice.CallResult
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassCommandTest {
    @Test
    fun `supported target position keeps the existing percentage encoding`() {
        val access = RecordingAccess()

        assertEquals(CallResult.Value(0), access.sendGlassCommand(VehicleCommand.Glass(GlassZone.WINDOW_FL, true)) {
            if (it == "Bodywork.BODYWORK_LF_WINDOW_TARGET_POSITION_SET") 10 else null
        })
        assertEquals(listOf(listOf(1001, 10, 100)), access.writes)
        assertEquals(emptyList<List<Int>>(), access.windowCalls)
    }

    @Test
    fun `missing target position falls back to the named setter for the selected window`() {
        val access = RecordingAccess(setterResult = CallResult.Value(0))

        assertEquals(CallResult.Value(0), access.sendGlassCommand(VehicleCommand.Glass(GlassZone.WINDOW_RR, false)) { null })
        assertEquals(listOf(listOf(4, 2)), access.windowCalls)
        assertEquals(emptyList<List<Int>>(), access.writes)
    }

    @Test
    fun `missing named setter falls back to the window control feature ID`() {
        val access = RecordingAccess()

        assertEquals(CallResult.Value(0), access.sendGlassCommand(VehicleCommand.Glass(GlassZone.WINDOW_RL, true)) {
            if (it == "Bodywork.BODYWORK_LR_WINDOW_CTRL_SET") 20 else null
        })
        assertEquals(listOf(listOf(3, 1)), access.windowCalls)
        assertEquals(listOf(listOf(1001, 20, 1)), access.writes)
    }

    @Test
    fun `failure to write an existing target position does not retry the command`() {
        val denied = CallResult.Error(SecurityException("denied"))
        val access = RecordingAccess(writeResult = denied)

        assertEquals(denied, access.sendGlassCommand(VehicleCommand.Glass(GlassZone.WINDOW_FR, false)) { 10 })
        assertEquals(listOf(listOf(1001, 10, 0)), access.writes)
        assertEquals(emptyList<List<Int>>(), access.windowCalls)
    }

    @Test
    fun `unsupported sunroof does not use door window fallbacks`() {
        val access = RecordingAccess()

        assertEquals(CallResult.Missing, access.sendGlassCommand(VehicleCommand.Glass(GlassZone.SUNROOF, true)) { null })
        assertEquals(emptyList<List<Int>>(), access.windowCalls)
        assertEquals(emptyList<List<Int>>(), access.writes)
    }

    private class RecordingAccess(
        private val writeResult: CallResult = CallResult.Value(0),
        private val setterResult: CallResult = CallResult.Missing,
    ) : BydAccess {
        override val label = "Test"
        val writes = mutableListOf<List<Int>>()
        val windowCalls = mutableListOf<List<Int>>()

        override fun probeAvailable() = true
        override fun ensureReady() = Unit
        override fun readGetter(className: String, method: String, args: IntArray) = CallResult.Missing
        override fun readFid(devId: Int, fid: Int, isFloat: Boolean) = CallResult.Missing

        override fun writeFid(devId: Int, fid: Int, value: Int): CallResult {
            writes += listOf(devId, fid, value)
            return writeResult
        }

        override fun callSetter(className: String, method: String, args: IntArray): CallResult {
            assertEquals(BydApiMap.Dev.BODYWORK.className, className)
            assertEquals("setBodyWindowCtrlState", method)
            windowCalls += args.toList()
            return setterResult
        }
    }
}
