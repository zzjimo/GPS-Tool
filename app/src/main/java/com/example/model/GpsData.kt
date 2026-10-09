package com.example.model

/**
 * Real-time GPS location and fix status.
 */
data class GpsLocationState(
    val isFixed: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeMeters: Double = 0.0,
    val accuracyMeters: Float = 0.0f,
    val speedMetersPerSec: Float = 0.0f,
    val bearingDegrees: Float = 0.0f,
    val provider: String = "gps",
    val fixTimestampUtc: Long = 0L,
    val fixTimeString: String = "--",
    val ttffMillis: Int? = null,
    val isSimulated: Boolean = false
) {
    val speedKmH: Float
        get() = speedMetersPerSec * 3.6f
}

/**
 * Detailed satellite state including C/N0 (Carrier-to-Noise density ratio in dB-Hz).
 */
data class SatelliteInfo(
    val svid: Int,
    val constellationType: Int, // GnssStatus.CONSTELLATION_*
    val constellationName: String,
    val cn0DbHz: Float, // C/N0 signal strength in dB-Hz
    val elevationDegrees: Float, // 0 - 90 deg
    val azimuthDegrees: Float, // 0 - 360 deg
    val usedInFix: Boolean,
    val hasCarrierFrequency: Boolean = false,
    val carrierFrequencyHz: Long? = null,
    val basebandCn0DbHz: Float? = null
)

/**
 * Aggregate summary of the current GNSS status.
 */
data class GnssSummary(
    val satellitesInView: Int = 0,
    val satellitesUsedInFix: Int = 0,
    val avgCn0: Float = 0.0f,
    val maxCn0: Float = 0.0f,
    val satellites: List<SatelliteInfo> = emptyList()
)

/**
 * Current status and metrics of the embedded TCP server.
 */
data class TcpServerInfo(
    val isRunning: Boolean = false,
    val port: Int = 8088,
    val hostAddresses: List<String> = emptyList(),
    val activeClientsCount: Int = 0,
    val totalConnectionsServed: Long = 0L,
    val bytesSent: Long = 0L,
    val bytesReceived: Long = 0L
)

/**
 * Information about an active connected TCP client.
 */
data class TcpClientInfo(
    val id: String,
    val remoteAddress: String,
    val connectedAtMillis: Long,
    val isStreaming: Boolean = false,
    val lastCommand: String = "--"
)

enum class LogLevel {
    INFO, SUCCESS, WARNING, ERROR, DATA
}

/**
 * Real-time event log for TCP Server and GPS telemetry.
 */
data class TcpLogMessage(
    val id: Long = System.currentTimeMillis() + (0..999).random(),
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel = LogLevel.INFO,
    val tag: String,
    val message: String
)
