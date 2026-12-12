package com.ofit.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Answers are matched by shape, not only by command (found comparing with qdomyos-zwift and
 * Stride's notes, 2026-12-11): polls and writes share command 0x02, so a late poll answer must
 * never confirm a write (a Stop above all), and a status-only answer must never stand for a poll.
 */
class SessionReplyTest {

    /** A console that answers each request with whatever the test lines up, after an optional delay. */
    private class ScriptedConsole(private val scope: CoroutineScope) : Transport {
        override val connectionState: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.CONNECTED)
        val inbound = MutableSharedFlow<ByteArray>(extraBufferCapacity = 16)
        override val notifications = inbound
        /** For each request, in order: the frames to send back, each after its delay. */
        val answers = ArrayDeque<List<Pair<Long, ByteArray>>>()
        val written = mutableListOf<ByteArray>()

        override suspend fun write(payload: ByteArray) {
            written += payload
            val replies = answers.removeFirstOrNull() ?: return
            scope.launch { for ((wait, frame) in replies) { delay(wait); inbound.emit(frame) } }
        }

        override suspend fun connect() = Unit
        override suspend fun disconnect() = Unit
    }

    private fun reply(vararg content: Int) =
        Command.encode(EquipmentId.TREADMILL, CommandId.READ_WRITE_DATA, ByteArray(content.size) { content[it].toByte() })

    private fun session(console: ScriptedConsole, scope: CoroutineScope) =
        Session(console, TreadmillStateHolder(), CapturedUnlock(ByteArray(0)), { SafetyLimits.DEFAULT }, scope = scope)
            .also { it.start() }

    private fun withSession(block: suspend (ScriptedConsole, Session) -> Unit) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val console = ScriptedConsole(scope)
            val s = session(console, scope)
            delay(50) // let the session start listening
            block(console, s)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a poll-shaped answer does not confirm a write, the status-only one does`() = withSession { console, s ->
        // A stray poll answer (status + 2 bytes of speed) arrives first, then the write's FAILED.
        console.answers += listOf(0L to reply(CommandStatus.DONE, 0x2C, 0x01), 10L to reply(CommandStatus.FAILED))
        assertFalse(s.writeField(FieldId.KPH, FieldValue.Speed(5.0)))
        console.answers += listOf(0L to reply(CommandStatus.DONE))
        assertTrue(s.writeField(FieldId.KPH, FieldValue.Speed(5.0)))
    }

    @Test
    fun `a status-only answer does not stand for a poll's values`() = withSession { console, s ->
        // A late write ack (status only) comes first, then the real answer: status + KPH (5.00 km/h).
        console.answers += listOf(0L to reply(CommandStatus.DONE), 10L to reply(CommandStatus.DONE, 0xF4, 0x01))
        val values = s.readFields(listOf(FieldId.KPH.id))
        assertEquals(5.0, (values[FieldId.KPH] as FieldValue.Speed).kmh, 1e-9)
    }

    @Test
    fun `a late answer to a timed-out request is dropped, not taken for the next one`() = withSession { console, s ->
        // The first request gets its DONE only after its 200 ms time-out.
        console.answers += listOf(400L to reply(CommandStatus.DONE))
        assertThrows(SessionTimeout::class.java) {
            runBlocking { s.request(CommandId.READ_WRITE_DATA, byteArrayOf(0x00), timeoutMillis = 200, expect = { it.content.size == 1 }) }
        }
        // The next write is refused by the console; the late DONE must not make it look accepted.
        console.answers += listOf(0L to reply(CommandStatus.FAILED))
        assertFalse(s.writeField(FieldId.KPH, FieldValue.Speed(5.0)))
    }

    @Test
    fun `warm-up, cool-down and resume count as the belt moving`() {
        for (mode in listOf(WorkoutMode.RUNNING, WorkoutMode.PAUSE, WorkoutMode.WARM_UP, WorkoutMode.COOL_DOWN, WorkoutMode.RESUME)) {
            assertTrue(mode.beltActive, "$mode")
        }
        for (mode in listOf(WorkoutMode.IDLE, WorkoutMode.RESULTS, WorkoutMode.SLEEP, WorkoutMode.UNKNOWN)) {
            assertFalse(mode.beltActive, "$mode")
        }
        // Someone warming up by hand is hand use: OpenFit keeps its hands off.
        val gate = ControlGate()
        assertEquals(ControlGate.Observation.MANUAL_USE, gate.observe(WorkoutMode.WARM_UP, 0))
        // And the app's own run is not over while the console cools down.
        val own = ControlGate(startGraceMillis = 0)
        own.onAppStart(0)
        assertEquals(ControlGate.Observation.NONE, own.observe(WorkoutMode.COOL_DOWN, 10_000))
        assertTrue(own.ownsRun)
    }

    @Test
    fun `the console's address comes from its device-info answer`() {
        fun frame(hex: String) = Command.decode(hex.split(" ").map { it.toInt(16).toByte() }.toByteArray())
        // The NordicTrack T 6.5 (I_TL) capture: stamped 0x04, the address OpenFit always used.
        val itl = frame("04 1d 81 02 51 01 03 00 00 00 00 00 0f db fe fb db fc fb fb 0c e7 1f 38 c0 d3 18 18 b6")
        assertEquals(0x04, consoleAddressFrom(itl))
        // An incline trainer such as the X22i stamps 0x05 (Clancey/stride's notes).
        assertEquals(0x05, consoleAddressFrom(Command.decode(Command.encode(0x05, 0x81, byteArrayOf(0x02)))))
        // An answer that only echoes the general address keeps the treadmill address.
        assertEquals(0x04, consoleAddressFrom(Command.decode(Command.encode(0x02, 0x81, byteArrayOf(0x02)))))
    }
}
