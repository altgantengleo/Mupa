package com.xeno.mupa.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

enum class NetworkHealth {
    ONLINE,
    DEGRADED,
    OFFLINE,
    RECOVERING,
}

enum class TransportKind {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    NONE,
}

enum class TransitionKind {
    HANDOVER,
    RESTORED,
    LOST,
}

data class NetworkSnapshot(
    val health: NetworkHealth,
    val activeNetworkHandle: Long,
    val networkEpoch: Long,
    val isMetered: Boolean,
    val isOsDataSaverOn: Boolean,
    val transport: TransportKind,
    val isValidated: Boolean = false,
    val isVpn: Boolean = false,
)

data class NetworkTransitionEvent(
    val kind: TransitionKind,
    val epoch: Long,
    val snapshot: NetworkSnapshot,
)

/**
 * Pure capability observation fed into [MupaNetworkStateMachine] by Android's
 * [ConnectivityManager] or deterministic unit tests.
 */
data class NetworkCapabilitiesObservation(
    val handle: Long,
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val isMetered: Boolean,
    val isOsDataSaverOn: Boolean,
    val transport: TransportKind,
    val isVpn: Boolean = false,
) {
    val isValidatedOnline: Boolean
        get() = hasInternet && isValidated
}

interface CancellableNetworkTimer {
    fun cancel()
}

interface NetworkTimerScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): CancellableNetworkTimer
}

/**
 * Pure Kotlin single network state machine (zero Android framework calls).
 *
 * Enforces Mupa V8.2 network invariants:
 * - [NetworkHealth.ONLINE] requires BOTH INTERNET and VALIDATED capabilities (captive portals
 *   without VALIDATED stay [NetworkHealth.DEGRADED] and never become [NetworkHealth.ONLINE]).
 * - [onCapabilitiesChanged] is a strict NO-OP when handle, validated, metered, transport, and
 *   osDataSaver are all unchanged (eliminates RSSI/link-speed tick storms).
 * - [onLost] ignores stale network handles that are not the current default handle.
 * - Active network loss enters [NetworkHealth.DEGRADED] and transitions to [NetworkHealth.OFFLINE]
 *   after [LOST_GRACE_MS] (1,200 ms) if unrecovered.
 * - Validation rising edge or handle switch enters [NetworkHealth.RECOVERING] for [RECOVERING_SETTLE_MS]
 *   (400 ms) settle debounce, then transitions to [NetworkHealth.ONLINE] with `networkEpoch + 1`
 *   and emits a single [NetworkTransitionEvent].
 * - Consecutive transport network errors (`>= 2`) degrade [NetworkHealth.ONLINE] to
 *   [NetworkHealth.DEGRADED]; transport success recovers [NetworkHealth.DEGRADED] -> [NetworkHealth.ONLINE]
 *   without incrementing `networkEpoch`.
 */
class MupaNetworkStateMachine(
    private val timerScheduler: NetworkTimerScheduler,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    initialObservation: NetworkCapabilitiesObservation? = null,
    initialOsDataSaverOn: Boolean = false,
) {
    private val lock = Any()

    private var currentHandle: Long = NO_NETWORK_HANDLE
    private var lastValidatedHandle: Long = NO_NETWORK_HANDLE
    private var wasValidated: Boolean = false
    private var wasMetered: Boolean = false
    private var wasOsDataSaverOn: Boolean = initialOsDataSaverOn
    private var wasTransport: TransportKind = TransportKind.NONE
    private var wasVpn: Boolean = false
    private var consecutiveNetworkErrors: Int = 0
    private var lostGraceTimer: CancellableNetworkTimer? = null
    private var settleTimer: CancellableNetworkTimer? = null
    private var transportDegradedResetJob: CancellableNetworkTimer? = null
    private var pendingTransitionKind: TransitionKind? = null
    private var lastStableHealth: NetworkHealth = NetworkHealth.OFFLINE
    private var lastTransitionAtMs: Long = 0L

    private val _snapshot: MutableStateFlow<NetworkSnapshot>
    val snapshot: StateFlow<NetworkSnapshot>

    private val _isOnline: MutableStateFlow<Boolean>
    val isOnline: StateFlow<Boolean>

    private val _isMetered: MutableStateFlow<Boolean>
    val isMetered: StateFlow<Boolean>

    private val _transitions = MutableSharedFlow<NetworkTransitionEvent>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val transitions: SharedFlow<NetworkTransitionEvent> = _transitions.asSharedFlow()

    val currentEpoch: Long
        get() = _snapshot.value.networkEpoch

    init {
        val initialSnap = buildInitialSnapshot(initialObservation, initialOsDataSaverOn)
        _snapshot = MutableStateFlow(initialSnap)
        snapshot = _snapshot.asStateFlow()
        _isOnline = MutableStateFlow(
            initialSnap.health == NetworkHealth.ONLINE ||
                (initialSnap.health == NetworkHealth.DEGRADED && initialSnap.isValidated),
        )
        isOnline = _isOnline.asStateFlow()
        _isMetered = MutableStateFlow(initialSnap.isMetered)
        isMetered = _isMetered.asStateFlow()
    }

    private fun buildInitialSnapshot(
        obs: NetworkCapabilitiesObservation?,
        defaultOsDataSaverOn: Boolean,
    ): NetworkSnapshot {
        if (obs == null) {
            lastStableHealth = NetworkHealth.OFFLINE
            return NetworkSnapshot(
                health = NetworkHealth.OFFLINE,
                activeNetworkHandle = NO_NETWORK_HANDLE,
                networkEpoch = 0L,
                isMetered = false,
                isOsDataSaverOn = defaultOsDataSaverOn,
                transport = TransportKind.NONE,
                isValidated = false,
                isVpn = false,
            )
        }
        currentHandle = obs.handle
        wasValidated = obs.isValidatedOnline
        wasMetered = obs.isMetered
        wasOsDataSaverOn = obs.isOsDataSaverOn
        wasTransport = obs.transport
        wasVpn = obs.isVpn
        val health = when {
            obs.isValidatedOnline -> {
                lastValidatedHandle = obs.handle
                lastStableHealth = NetworkHealth.ONLINE
                NetworkHealth.ONLINE
            }
            obs.hasInternet -> {
                // Captive portal or unvalidated link: never ONLINE.
                lastStableHealth = NetworkHealth.DEGRADED
                NetworkHealth.DEGRADED
            }
            else -> {
                currentHandle = NO_NETWORK_HANDLE
                wasTransport = TransportKind.NONE
                wasMetered = false
                wasVpn = false
                lastStableHealth = NetworkHealth.OFFLINE
                NetworkHealth.OFFLINE
            }
        }
        return NetworkSnapshot(
            health = health,
            activeNetworkHandle = if (health == NetworkHealth.OFFLINE) NO_NETWORK_HANDLE else obs.handle,
            networkEpoch = 0L,
            isMetered = if (health == NetworkHealth.OFFLINE) false else obs.isMetered,
            isOsDataSaverOn = obs.isOsDataSaverOn,
            transport = if (health == NetworkHealth.OFFLINE) TransportKind.NONE else obs.transport,
            isValidated = obs.isValidatedOnline,
            isVpn = if (health == NetworkHealth.OFFLINE) false else obs.isVpn,
        )
    }

    fun onAvailable(handle: Long, observation: NetworkCapabilitiesObservation? = null) {
        if (observation != null) {
            onCapabilitiesChanged(observation)
            return
        }
        synchronized(lock) {
            if (handle == currentHandle) return
            cancelSettleTimerLocked()
            cancelTransportDegradedResetLocked()
            currentHandle = handle
            wasValidated = false
            wasVpn = false
            // Never declare ONLINE before INTERNET && VALIDATED is observed.
            if (_snapshot.value.health == NetworkHealth.ONLINE || _snapshot.value.health == NetworkHealth.RECOVERING) {
                updateSnapshotLocked(
                    _snapshot.value.copy(
                        health = NetworkHealth.DEGRADED,
                        activeNetworkHandle = handle,
                        isValidated = false,
                        isVpn = false,
                    ),
                )
            }
        }
    }

    fun onCapabilitiesChanged(observation: NetworkCapabilitiesObservation) {
        synchronized(lock) {
            val validated = observation.isValidatedOnline
            // Strict NO-OP invariant: ignore RSSI/link-speed/bandwidth ticks when key properties did not change.
            if (
                observation.handle == currentHandle &&
                validated == wasValidated &&
                observation.isMetered == wasMetered &&
                observation.transport == wasTransport &&
                observation.isVpn == wasVpn &&
                observation.isOsDataSaverOn == wasOsDataSaverOn
            ) {
                return
            }

            if (validated) {
                cancelLostGraceTimerLocked()
                cancelTransportDegradedResetLocked()
                consecutiveNetworkErrors = 0

                val isRisingEdge = !wasValidated
                val isHandleSwitch = observation.handle != lastValidatedHandle
                val isPhysicalTransportSwitch = wasValidated &&
                    observation.isValidated &&
                    _snapshot.value.transport != TransportKind.NONE &&
                    observation.transport != TransportKind.NONE &&
                    _snapshot.value.transport != observation.transport
                val wasAlreadySettling = _snapshot.value.health == NetworkHealth.RECOVERING

                currentHandle = observation.handle
                wasValidated = true
                wasMetered = observation.isMetered
                wasOsDataSaverOn = observation.isOsDataSaverOn
                wasTransport = observation.transport
                wasVpn = observation.isVpn

                if (!isRisingEdge && !isHandleSwitch && !isPhysicalTransportSwitch && !wasAlreadySettling) {
                    // Metadata-only update (e.g. OS Data Saver / metered / VPN flag flip on same validated handle & physical transport).
                    updateSnapshotLocked(
                        _snapshot.value.copy(
                            activeNetworkHandle = observation.handle,
                            isMetered = observation.isMetered,
                            isOsDataSaverOn = observation.isOsDataSaverOn,
                            transport = observation.transport,
                            isValidated = true,
                            isVpn = observation.isVpn,
                        ),
                    )
                    return
                }

                val transitionKind = when {
                    wasAlreadySettling && pendingTransitionKind == TransitionKind.HANDOVER -> TransitionKind.HANDOVER
                    lastValidatedHandle != NO_NETWORK_HANDLE &&
                        (isHandleSwitch || isPhysicalTransportSwitch) &&
                        lastStableHealth != NetworkHealth.OFFLINE -> TransitionKind.HANDOVER
                    else -> TransitionKind.RESTORED
                }
                val recoveringSnap = _snapshot.value.copy(
                    health = NetworkHealth.RECOVERING,
                    activeNetworkHandle = observation.handle,
                    isMetered = observation.isMetered,
                    isOsDataSaverOn = observation.isOsDataSaverOn,
                    transport = observation.transport,
                    isValidated = true,
                    isVpn = observation.isVpn,
                )
                updateSnapshotLocked(recoveringSnap)
                scheduleSettleLocked(
                    expectedHandle = observation.handle,
                    transitionKind = transitionKind,
                )
            } else {
                // Captive portal (hasInternet && !isValidated) or no internet at all.
                cancelSettleTimerLocked()
                cancelTransportDegradedResetLocked()
                val previousHealth = _snapshot.value.health
                currentHandle = observation.handle
                wasValidated = false
                wasMetered = observation.isMetered
                wasOsDataSaverOn = observation.isOsDataSaverOn
                wasTransport = observation.transport
                wasVpn = observation.isVpn

                if (observation.hasInternet) {
                    // Captive portal without VALIDATED stays DEGRADED and never enters ONLINE.
                    cancelLostGraceTimerLocked()
                    lastStableHealth = NetworkHealth.DEGRADED
                    updateSnapshotLocked(
                        _snapshot.value.copy(
                            health = NetworkHealth.DEGRADED,
                            activeNetworkHandle = observation.handle,
                            isMetered = observation.isMetered,
                            isOsDataSaverOn = observation.isOsDataSaverOn,
                            transport = observation.transport,
                            isValidated = false,
                            isVpn = observation.isVpn,
                        ),
                    )
                } else {
                    if (previousHealth == NetworkHealth.OFFLINE) {
                        updateSnapshotLocked(
                            _snapshot.value.copy(
                                isOsDataSaverOn = observation.isOsDataSaverOn,
                                isValidated = false,
                            ),
                        )
                    } else {
                        updateSnapshotLocked(
                            _snapshot.value.copy(
                                health = NetworkHealth.DEGRADED,
                                activeNetworkHandle = observation.handle,
                                isMetered = observation.isMetered,
                                isOsDataSaverOn = observation.isOsDataSaverOn,
                                transport = observation.transport,
                                isValidated = false,
                                isVpn = observation.isVpn,
                            ),
                        )
                        scheduleLostGraceLocked()
                    }
                }
            }
        }
    }

    fun onLost(handle: Long) {
        synchronized(lock) {
            // Critical invariant: ignore lost events for old/non-default network handles.
            if (handle != currentHandle) return

            cancelSettleTimerLocked()
            cancelTransportDegradedResetLocked()
            wasValidated = false
            wasVpn = false
            if (_snapshot.value.health == NetworkHealth.OFFLINE) return

            updateSnapshotLocked(
                _snapshot.value.copy(
                    health = NetworkHealth.DEGRADED,
                    activeNetworkHandle = handle,
                    isValidated = false,
                ),
            )
            scheduleLostGraceLocked()
        }
    }

    fun onUnavailable() {
        var lostEvent: NetworkTransitionEvent? = null
        synchronized(lock) {
            cancelSettleTimerLocked()
            cancelLostGraceTimerLocked()
            cancelTransportDegradedResetLocked()
            currentHandle = NO_NETWORK_HANDLE
            wasValidated = false
            wasMetered = false
            wasTransport = TransportKind.NONE
            wasVpn = false
            consecutiveNetworkErrors = 0
            val wasOffline = _snapshot.value.health == NetworkHealth.OFFLINE
            lastStableHealth = NetworkHealth.OFFLINE
            val offlineSnap = _snapshot.value.copy(
                health = NetworkHealth.OFFLINE,
                activeNetworkHandle = NO_NETWORK_HANDLE,
                isMetered = false,
                transport = TransportKind.NONE,
                isValidated = false,
                isVpn = false,
            )
            updateSnapshotLocked(offlineSnap)
            if (!wasOffline) {
                lastTransitionAtMs = clockMs()
                lostEvent = NetworkTransitionEvent(
                    kind = TransitionKind.LOST,
                    epoch = offlineSnap.networkEpoch,
                    snapshot = offlineSnap,
                )
            }
        }
        lostEvent?.let { _transitions.tryEmit(it) }
    }

    fun reportTransportError(isNetworkError: Boolean) {
        if (!isNetworkError) return
        synchronized(lock) {
            consecutiveNetworkErrors += 1
            if (
                consecutiveNetworkErrors >= CONSECUTIVE_ERROR_THRESHOLD &&
                _snapshot.value.health == NetworkHealth.ONLINE
            ) {
                updateSnapshotLocked(
                    _snapshot.value.copy(
                        health = NetworkHealth.DEGRADED,
                        isValidated = wasValidated,
                    ),
                )
                if (wasValidated) {
                    scheduleTransportDegradedResetLocked()
                }
            }
        }
    }

    fun reportTransportSuccess() {
        synchronized(lock) {
            consecutiveNetworkErrors = 0
            cancelTransportDegradedResetLocked()
            if (
                _snapshot.value.health == NetworkHealth.DEGRADED &&
                wasValidated &&
                currentHandle != NO_NETWORK_HANDLE &&
                currentHandle == lastValidatedHandle
            ) {
                // Recover DEGRADED -> ONLINE without bumping networkEpoch when handle did not change.
                lastStableHealth = NetworkHealth.ONLINE
                updateSnapshotLocked(
                    _snapshot.value.copy(
                        health = NetworkHealth.ONLINE,
                        isValidated = true,
                    ),
                )
            }
        }
    }

    fun cancelPendingTimers() {
        synchronized(lock) {
            cancelSettleTimerLocked()
            cancelLostGraceTimerLocked()
            cancelTransportDegradedResetLocked()
        }
    }

    private fun scheduleSettleLocked(
        expectedHandle: Long,
        transitionKind: TransitionKind,
    ) {
        cancelSettleTimerLocked()
        pendingTransitionKind = transitionKind
        settleTimer = timerScheduler.schedule(RECOVERING_SETTLE_MS) {
            var eventToEmit: NetworkTransitionEvent? = null
            synchronized(lock) {
                if (
                    currentHandle == expectedHandle &&
                    wasValidated &&
                    _snapshot.value.health == NetworkHealth.RECOVERING
                ) {
                    val newEpoch = _snapshot.value.networkEpoch + 1L
                    val kind = pendingTransitionKind ?: transitionKind
                    pendingTransitionKind = null
                    settleTimer = null
                    lastValidatedHandle = expectedHandle
                    lastStableHealth = NetworkHealth.ONLINE
                    lastTransitionAtMs = clockMs()
                    val onlineSnap = _snapshot.value.copy(
                        health = NetworkHealth.ONLINE,
                        networkEpoch = newEpoch,
                        isValidated = true,
                    )
                    updateSnapshotLocked(onlineSnap)
                    eventToEmit = NetworkTransitionEvent(
                        kind = kind,
                        epoch = newEpoch,
                        snapshot = onlineSnap,
                    )
                }
            }
            eventToEmit?.let { _transitions.tryEmit(it) }
        }
    }

    private fun scheduleLostGraceLocked() {
        cancelLostGraceTimerLocked()
        lostGraceTimer = timerScheduler.schedule(LOST_GRACE_MS) {
            var lostEvent: NetworkTransitionEvent? = null
            synchronized(lock) {
                if (
                    !wasValidated &&
                    _snapshot.value.health == NetworkHealth.DEGRADED
                ) {
                    lostGraceTimer = null
                    currentHandle = NO_NETWORK_HANDLE
                    wasMetered = false
                    wasTransport = TransportKind.NONE
                    wasVpn = false
                    consecutiveNetworkErrors = 0
                    lastStableHealth = NetworkHealth.OFFLINE
                    lastTransitionAtMs = clockMs()
                    val offlineSnap = _snapshot.value.copy(
                        health = NetworkHealth.OFFLINE,
                        activeNetworkHandle = NO_NETWORK_HANDLE,
                        isMetered = false,
                        transport = TransportKind.NONE,
                        isValidated = false,
                        isVpn = false,
                    )
                    updateSnapshotLocked(offlineSnap)
                    lostEvent = NetworkTransitionEvent(
                        kind = TransitionKind.LOST,
                        epoch = offlineSnap.networkEpoch,
                        snapshot = offlineSnap,
                    )
                }
            }
            lostEvent?.let { _transitions.tryEmit(it) }
        }
    }

    private fun scheduleTransportDegradedResetLocked() {
        cancelTransportDegradedResetLocked()
        transportDegradedResetJob = timerScheduler.schedule(TRANSPORT_DEGRADED_AUTO_RESET_MS) {
            synchronized(lock) {
                transportDegradedResetJob = null
                if (
                    wasValidated &&
                    _snapshot.value.health == NetworkHealth.DEGRADED &&
                    currentHandle != NO_NETWORK_HANDLE
                ) {
                    consecutiveNetworkErrors = 0
                    lastStableHealth = NetworkHealth.ONLINE
                    updateSnapshotLocked(
                        _snapshot.value.copy(
                            health = NetworkHealth.ONLINE,
                            isValidated = true,
                        ),
                    )
                }
            }
        }
    }

    private fun cancelSettleTimerLocked() {
        settleTimer?.cancel()
        settleTimer = null
        pendingTransitionKind = null
    }

    private fun cancelLostGraceTimerLocked() {
        lostGraceTimer?.cancel()
        lostGraceTimer = null
    }

    private fun cancelTransportDegradedResetLocked() {
        transportDegradedResetJob?.cancel()
        transportDegradedResetJob = null
    }

    private fun updateSnapshotLocked(next: NetworkSnapshot) {
        _snapshot.value = next
        _isOnline.value = next.health == NetworkHealth.ONLINE ||
            (next.health == NetworkHealth.DEGRADED && next.isValidated)
        _isMetered.value = next.isMetered
    }

    companion object {
        const val NO_NETWORK_HANDLE: Long = -1L
        const val LOST_GRACE_MS: Long = 1_200L
        const val RECOVERING_SETTLE_MS: Long = 400L
        const val TRANSPORT_DEGRADED_AUTO_RESET_MS: Long = 10_000L
        const val CONSECUTIVE_ERROR_THRESHOLD: Int = 2
    }
}

/**
 * Single app-wide Android [ConnectivityManager] coordinator wrapping ONE
 * `registerDefaultNetworkCallback` and delegating all transition rules to
 * [MupaNetworkStateMachine].
 */
@Singleton
class MupaNetworkStateCoordinator @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)

    private val handlerTimerScheduler = object : NetworkTimerScheduler {
        override fun schedule(delayMs: Long, action: () -> Unit): CancellableNetworkTimer {
            val runnable = Runnable { action() }
            mainHandler.postDelayed(runnable, delayMs)
            return object : CancellableNetworkTimer {
                override fun cancel() {
                    mainHandler.removeCallbacks(runnable)
                }
            }
        }
    }

    private val stateMachine = MupaNetworkStateMachine(
        timerScheduler = handlerTimerScheduler,
        initialObservation = readCurrentObservation(),
        initialOsDataSaverOn = readOsDataSaverEnabled(),
    )

    val snapshot: StateFlow<NetworkSnapshot> = stateMachine.snapshot
    val transitions: SharedFlow<NetworkTransitionEvent> = stateMachine.transitions
    val isOnline: StateFlow<Boolean> = stateMachine.isOnline
    val isMetered: StateFlow<Boolean> = stateMachine.isMetered
    val currentEpoch: Long
        get() = stateMachine.currentEpoch

    val isWifi: Boolean
        get() = snapshot.value.transport == TransportKind.WIFI

    val isCellular: Boolean
        get() = snapshot.value.transport == TransportKind.CELLULAR

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val cm = connectivityManager ?: return
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
            val obs = caps?.let { toObservation(network, it) }
            stateMachine.onAvailable(network.networkHandle, obs)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            stateMachine.onCapabilitiesChanged(toObservation(network, networkCapabilities))
        }

        override fun onLost(network: Network) {
            stateMachine.onLost(network.networkHandle)
        }

        override fun onUnavailable() {
            stateMachine.onUnavailable()
        }
    }

    init {
        start()
    }

    fun start() {
        val cm = connectivityManager ?: return
        if (!started.compareAndSet(false, true)) return
        try {
            cm.registerDefaultNetworkCallback(networkCallback)
            readCurrentObservation()?.let { stateMachine.onCapabilitiesChanged(it) }
        } catch (t: Throwable) {
            started.set(false)
            Log.w(TAG, "Failed to register default network callback", t)
        }
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        stateMachine.cancelPendingTimers()
        val cm = connectivityManager ?: return
        try {
            cm.unregisterNetworkCallback(networkCallback)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to unregister default network callback", t)
        }
    }

    fun reportTransportError(isNetworkError: Boolean) {
        stateMachine.reportTransportError(isNetworkError)
    }

    fun reportTransportSuccess() {
        stateMachine.reportTransportSuccess()
    }

    /**
     * Live check used by legacy callers via [NetworkConnectivityMonitor.checkCurrentlyOnline].
     * Always enforces BOTH INTERNET and VALIDATED capabilities.
     */
    fun isCurrentlyOnline(): Boolean {
        if (started.get()) {
            val snap = snapshot.value
            return snap.health == NetworkHealth.ONLINE ||
                (snap.health == NetworkHealth.DEGRADED && snap.isValidated)
        }
        return readCurrentObservation()?.isValidatedOnline ?: false
    }

    private fun readCurrentObservation(): NetworkCapabilitiesObservation? {
        val cm = connectivityManager ?: return null
        val net = runCatching { cm.activeNetwork }.getOrNull() ?: return null
        val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: return null
        return toObservation(net, caps)
    }

    private fun readOsDataSaverEnabled(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)
    }

    private fun toObservation(
        network: Network,
        caps: NetworkCapabilities,
    ): NetworkCapabilitiesObservation {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> TransportKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TransportKind.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> TransportKind.ETHERNET
            isVpn -> TransportKind.VPN
            else -> TransportKind.NONE
        }
        return NetworkCapabilitiesObservation(
            handle = network.networkHandle,
            hasInternet = hasInternet,
            isValidated = isValidated,
            isMetered = isMetered,
            isOsDataSaverOn = readOsDataSaverEnabled(),
            transport = transport,
            isVpn = isVpn,
        )
    }

    companion object {
        private const val TAG = "MupaNetworkCoordinator"
    }
}
