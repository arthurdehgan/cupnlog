package app.cupnlog.data

import androidx.compose.runtime.Composable

/**
 * One-shot local wireless exchange for phase 4. The Android actual wraps
 * Nearby Connections (P2P_STAR host + guests); the iOS actual reports
 * unavailability so the screens fall back to QR, which stays the
 * always-available transport on both platforms. The payload is the existing
 * [ShareCodec] output, well under the size cap, so there is no chunking.
 * Nothing here auto-applies anything: received payloads are handed to the
 * view model, which routes them through the same confirm preview as a QR.
 */
interface NearbyExchange {

    /** Receives connection + payload events. Callbacks may arrive on any thread. */
    interface Listener {
        /** A peer is connected (host: a guest joined; guest: connected to the host). */
        fun onEndpointConnected(endpointId: String, name: String) {}
        fun onEndpointDisconnected(endpointId: String) {}
        /** A BYTES payload arrived from a connected peer. */
        fun onPayload(endpointId: String, bytes: ByteArray) {}
        /** Advertising / discovery / connection failed; show the QR fallback. */
        fun onFailure(message: String) {}
    }

    /** Host role: advertises for [sessionId] so guests can connect and send ratings. */
    fun startHosting(displayName: String, sessionId: String, listener: Listener)

    /** Guest role: searches for a host for [sessionId]; on connect, reply with [send]. */
    fun startDiscovery(displayName: String, sessionId: String, listener: Listener)

    /** Sends a payload to every connected peer (the host's merged results). */
    fun broadcast(bytes: ByteArray)

    /** Sends a payload to one connected endpoint. No-op over the size cap. */
    fun send(endpointId: String, bytes: ByteArray)

    /** Tears everything down (leaving the screen, or before switching role). */
    fun stop()

    companion object {
        /**
         * Payload cap in bytes. Nearby's BYTES limit is 32 KB; our payloads are
         * far smaller; the guard just refuses anything pathological.
         */
        const val MAX_BYTES = 32 * 1024
    }
}

/** Creates the platform exchange and remembers it for this composition. */
@Composable
expect fun rememberNearbyExchange(): NearbyExchange

/**
 * The dangerous runtime permissions the wireless exchange needs on this
 * device (Android actual; empty on iOS where the exchange is unavailable).
 * Normal (auto-granted) permissions are declared in the manifest but not
 * requested. The QR fallback works regardless of what's granted.
 */
expect fun nearbyRuntimePermissions(): List<String>
