package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.example.model.GnssSummary
import com.example.model.GpsLocationState
import com.example.model.SatelliteInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class GpsManager(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Default)

    private val _locationState = MutableStateFlow(GpsLocationState())
    val locationState: StateFlow<GpsLocationState> = _locationState.asStateFlow()

    private val _gnssSummary = MutableStateFlow(GnssSummary())
    val gnssSummary: StateFlow<GnssSummary> = _gnssSummary.asStateFlow()

    private val _isGpsActive = MutableStateFlow(false)
    val isGpsActive: StateFlow<Boolean> = _isGpsActive.asStateFlow()

    private val _isSimulationMode = MutableStateFlow(false)
    val isSimulationMode: StateFlow<Boolean> = _isSimulationMode.asStateFlow()

    private val _isSimulatedSignalLost = MutableStateFlow(false)
    val isSimulatedSignalLost: StateFlow<Boolean> = _isSimulatedSignalLost.asStateFlow()

    private var simulationJob: Job? = null
    private var watchdogJob: Job? = null

    private var recordedTtff: Int? = null
    private var searchingStartTime: Long = System.currentTimeMillis()
    private var lastLocationUpdateTime: Long = 0L
    private var coldStartCountdown: Int = 0

    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (_isSimulationMode.value) return
            updateFromLocation(location)
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            if (provider == LocationManager.GPS_PROVIDER && status != 2) { // 2 = AVAILABLE
                markFixLost()
            }
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                searchingStartTime = System.currentTimeMillis()
            }
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                markFixLost()
            }
        }
    }

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onStarted() {
            _isGpsActive.value = true
            if (!_locationState.value.isFixed) {
                searchingStartTime = System.currentTimeMillis()
            }
        }

        override fun onStopped() {
            _isGpsActive.value = false
            markFixLost()
        }

        override fun onFirstFix(ttffMillis: Int) {
            recordedTtff = ttffMillis
            val now = System.currentTimeMillis()
            _locationState.value = _locationState.value.copy(
                isFixed = true,
                ttffMillis = ttffMillis,
                fixTimestampUtc = now,
                fixTimeString = timeFormat.format(Date(now))
            )
        }

        override fun onSatelliteStatusChanged(status: GnssStatus) {
            if (_isSimulationMode.value) return
            processGnssStatus(status)
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening() {
        searchingStartTime = System.currentTimeMillis()
        if (_isSimulationMode.value) {
            startSimulation()
            return
        }

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    locationListener,
                    Looper.getMainLooper()
                )
            }
            locationManager.registerGnssStatusCallback(gnssStatusCallback, mainHandler)
            _isGpsActive.value = true
            startWatchdog()
        } catch (_: SecurityException) {
            _isGpsActive.value = false
        } catch (_: Exception) {
            _isGpsActive.value = false
        }
    }

    fun stopListening() {
        try {
            locationManager.removeUpdates(locationListener)
            locationManager.unregisterGnssStatusCallback(gnssStatusCallback)
        } catch (_: Exception) {}

        stopSimulation()
        stopWatchdog()
        _isGpsActive.value = false
        markFixLost()
    }

    fun setSimulationMode(enabled: Boolean) {
        _isSimulationMode.value = enabled
        _isSimulatedSignalLost.value = false
        if (enabled) {
            try {
                locationManager.removeUpdates(locationListener)
                locationManager.unregisterGnssStatusCallback(gnssStatusCallback)
            } catch (_: Exception) {}
            stopWatchdog()
            startSimulation()
        } else {
            stopSimulation()
            startListening()
        }
    }

    /**
     * Toggles simulated signal loss (e.g. entering a tunnel or shielded building)
     * so user can immediately observe TTFF cleared, then re-acquired with new TTFF and fix time.
     */
    fun toggleSimulatedSignalLoss() {
        val willBeLost = !_isSimulatedSignalLost.value
        _isSimulatedSignalLost.value = willBeLost
        if (willBeLost) {
            markFixLost()
        } else {
            searchingStartTime = System.currentTimeMillis()
        }
    }

    /**
     * Clear AGPS assistance data and force a true cold start.
     * Clears all in-memory fix data, sends delete_aiding_data extra command to GPS hardware,
     * and drops stale location updates so GNSS re-acquires satellites from scratch.
     */
    fun clearAgpsColdStart() {
        coldStartCountdown = 7
        recordedTtff = null
        searchingStartTime = System.currentTimeMillis()

        _locationState.value = _locationState.value.copy(
            isFixed = false,
            ttffMillis = null,
            fixTimeString = "--",
            fixTimestampUtc = 0L
        )

        val unUsedSats = _gnssSummary.value.satellites.map { it.copy(usedInFix = false) }
        _gnssSummary.value = _gnssSummary.value.copy(
            satellitesUsedInFix = 0,
            satellites = unUsedSats
        )

        if (!_isSimulationMode.value) {
            try {
                val bundle = Bundle().apply {
                    putBoolean("all", true)
                    putBoolean("ephemeris", true)
                    putBoolean("almanac", true)
                    putBoolean("position", true)
                    putBoolean("time", true)
                    putBoolean("iono", true)
                    putBoolean("utc", true)
                    putBoolean("health", true)
                    putBoolean("svdir", true)
                    putBoolean("svsteer", true)
                    putBoolean("sadata", true)
                    putBoolean("rti", true)
                    putBoolean("celldb-info", true)
                }
                locationManager.sendExtraCommand(LocationManager.GPS_PROVIDER, "delete_aiding_data", bundle)
            } catch (_: Exception) {}

            try {
                locationManager.removeUpdates(locationListener)
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        1000L,
                        0f,
                        locationListener,
                        Looper.getMainLooper()
                    )
                }
            } catch (_: Exception) {}
        }
    }

    /**
     * Mark fix as lost: clears TTFF (null) and resets fix time to "--".
     * Preserves searchingStartTime so cold-start TTFF accurately reflects total elapsed time.
     */
    fun markFixLost(resetStartTime: Boolean = false) {
        if (_locationState.value.isFixed || recordedTtff != null) {
            recordedTtff = null
            if (resetStartTime) {
                searchingStartTime = System.currentTimeMillis()
            }
            _locationState.value = _locationState.value.copy(
                isFixed = false,
                ttffMillis = null,
                fixTimeString = "--",
                fixTimestampUtc = 0L
            )
        }
    }

    private fun updateFromLocation(location: Location) {
        if (coldStartCountdown > 0) {
            coldStartCountdown--
            return
        }
        val fixTime = location.time
        lastLocationUpdateTime = System.currentTimeMillis()

        val wasFixed = _locationState.value.isFixed
        val ttff = if (!wasFixed || recordedTtff == null) {
            val elapsed = (System.currentTimeMillis() - searchingStartTime).toInt().coerceAtLeast(100)
            recordedTtff = elapsed
            elapsed
        } else {
            recordedTtff
        }

        _locationState.value = _locationState.value.copy(
            isFixed = true,
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = location.altitude,
            accuracyMeters = location.accuracy,
            speedMetersPerSec = location.speed,
            bearingDegrees = location.bearing,
            provider = location.provider ?: "gps",
            fixTimestampUtc = fixTime,
            fixTimeString = timeFormat.format(Date(fixTime)),
            ttffMillis = ttff,
            isSimulated = false
        )
    }

    private fun processGnssStatus(status: GnssStatus) {
        val count = status.satelliteCount
        val satellites = ArrayList<SatelliteInfo>(count)
        var usedCount = 0
        var cn0Sum = 0.0f
        var maxCn0 = 0.0f

        for (i in 0 until count) {
            val cn0 = status.getCn0DbHz(i)
            val used = status.usedInFix(i)
            if (used) usedCount++
            cn0Sum += cn0
            if (cn0 > maxCn0) maxCn0 = cn0

            val constType = status.getConstellationType(i)
            val constName = getConstellationName(constType)
            val svid = status.getSvid(i)
            val az = status.getAzimuthDegrees(i)
            val el = status.getElevationDegrees(i)

            val hasCarrierFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                status.hasCarrierFrequencyHz(i)
            } else false

            val carrierFreqHz = if (hasCarrierFreq && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                status.getCarrierFrequencyHz(i).toLong()
            } else null

            val basebandCn0 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && status.hasBasebandCn0DbHz(i)) {
                status.getBasebandCn0DbHz(i)
            } else null

            satellites.add(
                SatelliteInfo(
                    svid = svid,
                    constellationType = constType,
                    constellationName = constName,
                    cn0DbHz = cn0,
                    elevationDegrees = el,
                    azimuthDegrees = az,
                    usedInFix = used,
                    hasCarrierFrequency = hasCarrierFreq,
                    carrierFrequencyHz = carrierFreqHz,
                    basebandCn0DbHz = basebandCn0
                )
            )
        }

        val avg = if (count > 0) cn0Sum / count else 0.0f
        _gnssSummary.value = GnssSummary(
            satellitesInView = count,
            satellitesUsedInFix = usedCount,
            avgCn0 = avg,
            maxCn0 = maxCn0,
            satellites = satellites.sortedByDescending { it.cn0DbHz }
        )
    }

    private fun startWatchdog() {
        stopWatchdog()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(1500L)
                if (!_isSimulationMode.value && _locationState.value.isFixed) {
                    val timeSinceLastLocation = System.currentTimeMillis() - lastLocationUpdateTime
                    if (lastLocationUpdateTime > 0 && timeSinceLastLocation > 4500L) {
                        // Loss of GPS fix detected (timeout)
                        markFixLost()
                    }
                }
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun startSimulation() {
        stopSimulation()
        _isGpsActive.value = true
        searchingStartTime = System.currentTimeMillis()

        simulationJob = scope.launch {
            var step = 0
            val baseLat = 31.2304
            val baseLon = 121.4737

            val simSats = listOf(
                SimSat(1, GnssStatus.CONSTELLATION_GPS, 42.5f, 65f, 130f, true),
                SimSat(3, GnssStatus.CONSTELLATION_GPS, 39.8f, 48f, 210f, true),
                SimSat(8, GnssStatus.CONSTELLATION_GPS, 36.2f, 32f, 85f, true),
                SimSat(14, GnssStatus.CONSTELLATION_GPS, 28.4f, 18f, 305f, false),
                SimSat(22, GnssStatus.CONSTELLATION_GPS, 41.1f, 72f, 45f, true),
                SimSat(1, GnssStatus.CONSTELLATION_BEIDOU, 46.2f, 78f, 160f, true),
                SimSat(3, GnssStatus.CONSTELLATION_BEIDOU, 44.8f, 62f, 195f, true),
                SimSat(6, GnssStatus.CONSTELLATION_BEIDOU, 43.1f, 55f, 230f, true),
                SimSat(11, GnssStatus.CONSTELLATION_BEIDOU, 38.6f, 40f, 120f, true),
                SimSat(19, GnssStatus.CONSTELLATION_BEIDOU, 35.0f, 26f, 310f, false),
                SimSat(7, GnssStatus.CONSTELLATION_GLONASS, 37.9f, 51f, 275f, true),
                SimSat(12, GnssStatus.CONSTELLATION_GLONASS, 34.2f, 38f, 15f, true),
                SimSat(18, GnssStatus.CONSTELLATION_GLONASS, 29.5f, 22f, 180f, false),
                SimSat(2, GnssStatus.CONSTELLATION_GALILEO, 41.8f, 68f, 95f, true),
                SimSat(9, GnssStatus.CONSTELLATION_GALILEO, 38.2f, 44f, 240f, true),
                SimSat(193, GnssStatus.CONSTELLATION_QZSS, 42.0f, 75f, 170f, true)
            )

            while (isActive) {
                step++
                val isLost = _isSimulatedSignalLost.value

                if (isLost) {
                    // Under signal loss: clear TTFF and set not fixed
                    markFixLost()

                    // Simulated degraded satellites (no lock)
                    val degradedSats = simSats.map { sat ->
                        SatelliteInfo(
                            svid = sat.svid,
                            constellationType = sat.constType,
                            constellationName = getConstellationName(sat.constType),
                            cn0DbHz = (sat.baseCn0 - 24f).coerceAtLeast(10f),
                            elevationDegrees = sat.elevation,
                            azimuthDegrees = sat.azimuth,
                            usedInFix = false,
                            hasCarrierFrequency = true,
                            carrierFrequencyHz = 1575420000L
                        )
                    }

                    _gnssSummary.value = GnssSummary(
                        satellitesInView = degradedSats.size,
                        satellitesUsedInFix = 0,
                        avgCn0 = 15.2f,
                        maxCn0 = 19.5f,
                        satellites = degradedSats
                    )

                } else if (coldStartCountdown > 0) {
                    // Under cold start simulation: countdown remaining seconds
                    coldStartCountdown--
                    markFixLost()

                    // Simulated cold start: satellites visible, but ephemeris downloading; NONE used in fix yet
                    val coldSats = simSats.mapIndexed { idx, sat ->
                        val isDetected = idx < (simSats.size - coldStartCountdown).coerceAtLeast(4)
                        SatelliteInfo(
                            svid = sat.svid,
                            constellationType = sat.constType,
                            constellationName = getConstellationName(sat.constType),
                            cn0DbHz = if (isDetected) (sat.baseCn0 - (coldStartCountdown * 1.2f)).coerceAtLeast(15f) else (sat.baseCn0 - 20f).coerceAtLeast(10f),
                            elevationDegrees = sat.elevation,
                            azimuthDegrees = sat.azimuth,
                            usedInFix = false,
                            hasCarrierFrequency = true,
                            carrierFrequencyHz = 1575420000L
                        )
                    }

                    _gnssSummary.value = GnssSummary(
                        satellitesInView = coldSats.size,
                        satellitesUsedInFix = 0,
                        avgCn0 = (coldSats.map { it.cn0DbHz }.average().toFloat() * 10f).roundToInt() / 10f,
                        maxCn0 = coldSats.maxOfOrNull { it.cn0DbHz } ?: 0f,
                        satellites = coldSats
                    )

                } else {
                    // Signal is active / re-acquiring
                    val now = System.currentTimeMillis()
                    val angle = step * 0.05
                    val currentLat = baseLat + sin(angle) * 0.001
                    val currentLon = baseLon + cos(angle) * 0.001

                    // Re-calculate TTFF if it was lost
                    val ttff = if (!_locationState.value.isFixed || recordedTtff == null) {
                        val computed = (now - searchingStartTime).toInt().coerceAtLeast(1200)
                        recordedTtff = computed
                        computed
                    } else {
                        recordedTtff
                    }

                    _locationState.value = GpsLocationState(
                        isFixed = true,
                        latitude = currentLat,
                        longitude = currentLon,
                        altitudeMeters = 24.5 + sin(step * 0.1) * 2.0,
                        accuracyMeters = 1.2f + (sin(step * 0.2).toFloat() * 0.4f),
                        speedMetersPerSec = 4.2f + (cos(step * 0.1).toFloat() * 0.8f),
                        bearingDegrees = ((angle * 180.0 / Math.PI) % 360.0).toFloat(),
                        provider = "gps-simulated",
                        fixTimestampUtc = now,
                        fixTimeString = timeFormat.format(Date(now)),
                        ttffMillis = ttff,
                        isSimulated = true
                    )

                    val updatedSats = simSats.map { sat ->
                        val jitter = ((sin((step + sat.svid).toDouble()) * 1.5).toFloat())
                        val curCn0 = (sat.baseCn0 + jitter).coerceIn(15f, 50f)
                        SatelliteInfo(
                            svid = sat.svid,
                            constellationType = sat.constType,
                            constellationName = getConstellationName(sat.constType),
                            cn0DbHz = ((curCn0 * 10).roundToInt() / 10f),
                            elevationDegrees = sat.elevation,
                            azimuthDegrees = sat.azimuth,
                            usedInFix = sat.usedInFix,
                            hasCarrierFrequency = true,
                            carrierFrequencyHz = 1575420000L
                        )
                    }

                    val usedCount = updatedSats.count { it.usedInFix }
                    val avg = updatedSats.map { it.cn0DbHz }.average().toFloat()
                    val max = updatedSats.maxOfOrNull { it.cn0DbHz } ?: 0f

                    _gnssSummary.value = GnssSummary(
                        satellitesInView = updatedSats.size,
                        satellitesUsedInFix = usedCount,
                        avgCn0 = ((avg * 10).roundToInt() / 10f),
                        maxCn0 = max,
                        satellites = updatedSats.sortedByDescending { it.cn0DbHz }
                    )
                }

                delay(1000L)
            }
        }
    }

    private fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
    }

    companion object {
        fun getConstellationName(type: Int): String {
            return when (type) {
                GnssStatus.CONSTELLATION_GPS -> "GPS"
                GnssStatus.CONSTELLATION_SBAS -> "SBAS"
                GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
                GnssStatus.CONSTELLATION_QZSS -> "QZSS"
                GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
                GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
                GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
                else -> "Unknown"
            }
        }
    }

    private data class SimSat(
        val svid: Int,
        val constType: Int,
        val baseCn0: Float,
        val elevation: Float,
        val azimuth: Float,
        val usedInFix: Boolean
    )
}
