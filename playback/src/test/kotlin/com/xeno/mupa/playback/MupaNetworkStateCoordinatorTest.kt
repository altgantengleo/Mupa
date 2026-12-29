package com.xeno.mupa.playback

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaNetworkStateCoordinatorTest {

    private class FakeNetworkTimerScheduler : NetworkTimerScheduler {
        private data class ScheduledTask(
            val id: Long,
            val runAtMs: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false,
        )

        var nowMs: Long = 0L
            private set

        private var nextId: Long = 1L
        private val tasks = mutableListOf<ScheduledTask>()

        override fun schedule(delayMs: Long, action: () -> Unit): CancellableNetworkTimer {
            val task = ScheduledTask(
                id = nextId++,
                runAtMs = nowMs + delayMs,
                action = action,
            )
            tasks.add(task)
            return object : CancellableNetworkTimer {
                override fun cancel() {
                    task.cancelled = true
                }
            }
        }

        fun advanceBy(deltaMs: Long) {
            val targetMs = nowMs + deltaMs
            while (true) {
                val next = tasks
                    .filter { !it.cancelled && it.runAtMs <= targetMs }
                    .minByOrNull { it.runAtMs }
                    ?: break
                tasks.remove(next)
                nowMs = next.runAtMs
                next.action()
            }
            nowMs = targetMs
        }

        fun activeTimerCount(): Int = tasks.count { !it.cancelled }
    }

    private fun wifiValidated(
        handle: Long = 100L,
        metered: Boolean = false,
        osDataSaver: Boolean = false,
    ) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = true,
        isMetered = metered,
        isOsDataSaverOn = osDataSaver,
        transport = TransportKind.WIFI,
    )

    private fun cellularValidated(
        handle: Long = 200L,
        metered: Boolean = true,
        osDataSaver: Boolean = false,
    ) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = true,
        isMetered = metered,
        isOsDataSaverOn = osDataSaver,
        transport = TransportKind.CELLULAR,
    )

    private fun captivePortalWifi(handle: Long = 101L) = NetworkCapabilitiesObservation(
        handle = handle,
        hasInternet = true,
        isValidated = false,
        isMetered = false,
        isOsDataSaverOn = false,
        transport = TransportKind.WIFI,
    )

    private fun collectTransitions(
        machine: MupaNetworkStateMachine,
        block: (List<NetworkTransitionEvent>) -> Unit,
    ): List<NetworkTransitionEvent> = runBlocking {
        val events = mutableListOf<NetworkTransitionEvent>()
        val job = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            machine.transitions.collect { events.add(it) }
        }
        try {
            block(events)
        } finally {
            job.cancel()
        }
        events
    }

    @Test
    fun `captive portal with INTERNET but without VALIDATED stays DEGRADED and never becomes ONLINE`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = null,
        )

        val events = collectTransitions(machine) {
            machine.onCapabilitiesChanged(captivePortalWifi(handle = 101L))
            scheduler.advanceBy(5_000L)
        }

        assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
        assertFalse(machine.isOnline.value)
        assertEquals(101L, machine.snapshot.value.activeNetworkHandle)
        assertEquals(0L, machine.currentEpoch)
        assertTrue("Captive portal must not emit RESTORED/HANDOVER", events.isEmpty())
    }

    @Test
    fun `initial captive portal starts DEGRADED and never ONLINE`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = captivePortalWifi(handle = 55L),
        )

        assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
        assertFalse(machine.isOnline.value)
        assertEquals(0L, machine.currentEpoch)
    }

    @Test
    fun `RSSI and bandwidth capability ticks with unchanged fields are strict NO-OP`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) {
            repeat(10) {
                machine.onCapabilitiesChanged(wifiValidated(handle = 100L))
            }
            scheduler.advanceBy(2_000L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertTrue(machine.isOnline.value)
        assertEquals(0L, machine.currentEpoch)
        assertTrue("Unchanged capability ticks must never emit transition events", events.isEmpty())
        assertEquals(0, scheduler.activeTimerCount())
    }

    @Test
    fun `old Wi-Fi onLost after cellular becomes default is ignored and does not flip offline`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) {
            // Switch default network from Wi-Fi (100) to Cellular (200)
            machine.onCapabilitiesChanged(cellularValidated(handle = 200L))
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)

            // Old Wi-Fi (100) drops during handover settle -> MUST be ignored!
            machine.onLost(100L)
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)

            scheduler.advanceBy(400L)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertEquals(1L, machine.currentEpoch)

            // Stale onLost for old Wi-Fi (100) after cellular is settled -> MUST still be ignored!
            machine.onLost(100L)
            scheduler.advanceBy(2_000L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertTrue(machine.isOnline.value)
        assertEquals(200L, machine.snapshot.value.activeNetworkHandle)
        assertEquals(TransportKind.CELLULAR, machine.snapshot.value.transport)
        assertTrue(machine.isMetered.value)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.HANDOVER, events.single().kind)
        assertEquals(1L, events.single().epoch)
    }

    @Test
    fun `active network onLost enters DEGRADED then transitions to OFFLINE after 1200ms grace`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) { collected ->
            machine.onLost(100L)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
            assertFalse(machine.isOnline.value)

            scheduler.advanceBy(1_199L)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
            assertTrue(collected.isEmpty())

            scheduler.advanceBy(1L)
        }

        assertEquals(NetworkHealth.OFFLINE, machine.snapshot.value.health)
        assertFalse(machine.isOnline.value)
        assertEquals(MupaNetworkStateMachine.NO_NETWORK_HANDLE, machine.snapshot.value.activeNetworkHandle)
        assertEquals(TransportKind.NONE, machine.snapshot.value.transport)
        assertFalse(machine.isMetered.value)
        assertEquals(0L, machine.currentEpoch)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.LOST, events.single().kind)
    }

    @Test
    fun `rising edge from OFFLINE enters RECOVERING then settles to ONLINE after 400ms with epoch bump`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = null,
        )

        val events = collectTransitions(machine) { collected ->
            machine.onCapabilitiesChanged(wifiValidated(handle = 300L))
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)
            assertFalse(machine.isOnline.value)
            assertEquals(0L, machine.currentEpoch)

            scheduler.advanceBy(399L)
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)
            assertTrue(collected.isEmpty())

            scheduler.advanceBy(1L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertTrue(machine.isOnline.value)
        assertEquals(300L, machine.snapshot.value.activeNetworkHandle)
        assertEquals(1L, machine.currentEpoch)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.RESTORED, events.single().kind)
        assertEquals(1L, events.single().epoch)
    }

    @Test
    fun `handover during 1200ms lost grace cancels OFFLINE timer and emits single HANDOVER with epoch bump`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) {
            machine.onLost(100L)
            scheduler.advanceBy(500L)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)

            // Cellular arrives before 1200ms grace expires
            machine.onCapabilitiesChanged(cellularValidated(handle = 200L))
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)

            scheduler.advanceBy(400L)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertEquals(1L, machine.currentEpoch)

            // Advance well past original 1200ms lost grace to ensure it was cancelled
            scheduler.advanceBy(2_000L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertEquals(200L, machine.snapshot.value.activeNetworkHandle)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.HANDOVER, events.single().kind)
        assertEquals(1L, events.single().epoch)
    }

    @Test
    fun `two consecutive transport network errors degrade ONLINE and transport success recovers without epoch bump`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) {
            // Non-network error does not count
            machine.reportTransportError(isNetworkError = false)
            machine.reportTransportError(isNetworkError = false)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)

            // First network error does not degrade yet
            machine.reportTransportError(isNetworkError = true)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)

            // Second consecutive network error degrades ONLINE -> DEGRADED while keeping validated online state!
            machine.reportTransportError(isNetworkError = true)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
            assertTrue(machine.snapshot.value.isValidated)
            assertTrue("Transport errors on OS-validated link must never flip isOnline to false", machine.isOnline.value)
            assertEquals(0L, machine.currentEpoch)

            // RSSI tick while transport-degraded stays strict NO-OP
            machine.onCapabilitiesChanged(wifiValidated(handle = 100L))
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)

            // Transport success recovers DEGRADED -> ONLINE without bumping epoch
            machine.reportTransportSuccess()
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertTrue(machine.isOnline.value)
            assertEquals(0L, machine.currentEpoch)
        }

        assertTrue("Transport-only degrade/recover must not emit handover/restored transitions", events.isEmpty())
    }

    @Test
    fun `transport degraded on validated link auto-recovers to ONLINE after 10 seconds`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L),
        )

        val events = collectTransitions(machine) {
            machine.reportTransportError(isNetworkError = true)
            machine.reportTransportError(isNetworkError = true)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)
            assertTrue(machine.isOnline.value)

            scheduler.advanceBy(9_999L)
            assertEquals(NetworkHealth.DEGRADED, machine.snapshot.value.health)

            scheduler.advanceBy(1L)
            assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
            assertTrue(machine.isOnline.value)
            assertEquals(0L, machine.currentEpoch)
        }

        assertTrue(events.isEmpty())
    }

    @Test
    fun `VPN underlying physical transport switch on same handle triggers HANDOVER and bumps epoch`() {
        val scheduler = FakeNetworkTimerScheduler()
        val vpnOverWifi = NetworkCapabilitiesObservation(
            handle = 500L,
            hasInternet = true,
            isValidated = true,
            isMetered = false,
            isOsDataSaverOn = false,
            transport = TransportKind.WIFI,
            isVpn = true,
        )
        val vpnOverCellular = NetworkCapabilitiesObservation(
            handle = 500L,
            hasInternet = true,
            isValidated = true,
            isMetered = true,
            isOsDataSaverOn = false,
            transport = TransportKind.CELLULAR,
            isVpn = true,
        )
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = vpnOverWifi,
        )

        val events = collectTransitions(machine) {
            machine.onCapabilitiesChanged(vpnOverCellular)
            assertEquals(NetworkHealth.RECOVERING, machine.snapshot.value.health)
            assertTrue(machine.snapshot.value.isVpn)
            assertEquals(TransportKind.CELLULAR, machine.snapshot.value.transport)

            scheduler.advanceBy(MupaNetworkStateMachine.RECOVERING_SETTLE_MS)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertEquals(1L, machine.currentEpoch)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.HANDOVER, events.single().kind)
        assertEquals(1L, events.single().epoch)
    }

    @Test
    fun `onAvailable without capabilities never declares ONLINE until validated`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = null,
        )

        val events = collectTransitions(machine) {
            machine.onAvailable(handle = 400L, observation = null)
            scheduler.advanceBy(2_000L)
            assertFalse(machine.isOnline.value)
            assertEquals(0L, machine.currentEpoch)

            machine.onCapabilitiesChanged(wifiValidated(handle = 400L))
            scheduler.advanceBy(400L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertEquals(1L, machine.currentEpoch)
        assertEquals(1, events.size)
        assertEquals(TransitionKind.RESTORED, events.single().kind)
    }

    @Test
    fun `metadata-only change on same validated handle updates snapshot without bumping epoch`() {
        val scheduler = FakeNetworkTimerScheduler()
        val machine = MupaNetworkStateMachine(
            timerScheduler = scheduler,
            clockMs = { scheduler.nowMs },
            initialObservation = wifiValidated(handle = 100L, osDataSaver = false),
        )

        val events = collectTransitions(machine) {
            machine.onCapabilitiesChanged(wifiValidated(handle = 100L, osDataSaver = true))
            scheduler.advanceBy(1_000L)
        }

        assertEquals(NetworkHealth.ONLINE, machine.snapshot.value.health)
        assertTrue(machine.snapshot.value.isOsDataSaverOn)
        assertEquals(0L, machine.currentEpoch)
        assertTrue(events.isEmpty())
    }
}
