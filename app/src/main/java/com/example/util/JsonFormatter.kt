package com.example.util

import com.example.model.GpsLocationState
import com.example.model.GnssSummary
import com.example.model.SatelliteInfo
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object JsonFormatter {

    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun formatIsoTimestamp(millis: Long): String {
        return if (millis > 0) isoDateFormat.format(Date(millis)) else "--"
    }

    /**
     * Builds full telemetry JSON including GPS location, TTFF, success fix time, and satellite C/N0 data.
     */
    fun buildFullTelemetryJson(
        location: GpsLocationState,
        gnss: GnssSummary,
        pretty: Boolean = false
    ): String {
        val root = JSONObject()
        root.put("type", "GPS_FULL_TELEMETRY")
        root.put("serverTimeUtc", formatIsoTimestamp(System.currentTimeMillis()))

        // GPS Location Object
        val locObj = JSONObject()
        locObj.put("isFixed", location.isFixed)
        locObj.put("latitude", location.latitude)
        locObj.put("longitude", location.longitude)
        locObj.put("altitudeMeters", location.altitudeMeters)
        locObj.put("accuracyMeters", location.accuracyMeters.toDouble())
        locObj.put("speedMps", location.speedMetersPerSec.toDouble())
        locObj.put("speedKmh", (location.speedMetersPerSec * 3.6f).toDouble())
        locObj.put("bearingDegrees", location.bearingDegrees.toDouble())
        locObj.put("provider", location.provider)
        locObj.put("fixTimestampUtc", location.fixTimestampUtc)
        locObj.put("fixTimeString", location.fixTimeString)
        locObj.put("ttffMillis", location.ttffMillis ?: -1)
        locObj.put("isSimulated", location.isSimulated)
        root.put("location", locObj)

        // GNSS Summary Object
        val gnssObj = JSONObject()
        gnssObj.put("satellitesInView", gnss.satellitesInView)
        gnssObj.put("satellitesUsedInFix", gnss.satellitesUsedInFix)
        gnssObj.put("avgCn0", gnss.avgCn0.toDouble())
        gnssObj.put("maxCn0", gnss.maxCn0.toDouble())

        // Satellites Array with C/N0 details
        val satsArray = JSONArray()
        for (sat in gnss.satellites) {
            val satObj = JSONObject()
            satObj.put("svid", sat.svid)
            satObj.put("constellation", sat.constellationName)
            satObj.put("constellationId", sat.constellationType)
            satObj.put("cn0", sat.cn0DbHz.toDouble())
            satObj.put("elevationDeg", sat.elevationDegrees.toDouble())
            satObj.put("azimuthDeg", sat.azimuthDegrees.toDouble())
            satObj.put("usedInFix", sat.usedInFix)
            if (sat.hasCarrierFrequency && sat.carrierFrequencyHz != null) {
                satObj.put("carrierFreqHz", sat.carrierFrequencyHz)
            }
            satsArray.put(satObj)
        }
        gnssObj.put("satellites", satsArray)
        root.put("gnss", gnssObj)

        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds GPS location only JSON.
     */
    fun buildGpsLocationJson(location: GpsLocationState, pretty: Boolean = false): String {
        val root = JSONObject()
        root.put("type", "GPS_LOCATION")
        root.put("isFixed", location.isFixed)
        root.put("latitude", location.latitude)
        root.put("longitude", location.longitude)
        root.put("altitudeMeters", location.altitudeMeters)
        root.put("accuracyMeters", location.accuracyMeters.toDouble())
        root.put("speedMps", location.speedMetersPerSec.toDouble())
        root.put("speedKmh", (location.speedMetersPerSec * 3.6f).toDouble())
        root.put("bearingDegrees", location.bearingDegrees.toDouble())
        root.put("provider", location.provider)
        root.put("fixTimestampUtc", location.fixTimestampUtc)
        root.put("fixTimeString", location.fixTimeString)
        root.put("ttffMillis", location.ttffMillis ?: -1)
        root.put("isSimulated", location.isSimulated)
        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds query response for Fix Status only.
     */
    fun buildFixStatusJson(location: GpsLocationState, pretty: Boolean = false): String {
        val root = JSONObject()
        root.put("type", "FIX_STATUS")
        root.put("isFixed", location.isFixed)
        root.put("statusText", if (location.isFixed) "FIXED" else "SEARCHING")
        root.put("provider", location.provider)
        root.put("isSimulated", location.isSimulated)
        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds query response for Fix Time and TTFF.
     */
    fun buildFixTimeJson(location: GpsLocationState, pretty: Boolean = false): String {
        val root = JSONObject()
        root.put("type", "FIX_TIME")
        root.put("isFixed", location.isFixed)
        root.put("fixTimeString", location.fixTimeString)
        root.put("fixTimestampUtc", location.fixTimestampUtc)
        root.put("ttffMillis", location.ttffMillis ?: -1)
        if (location.ttffMillis != null) {
            root.put("ttffSeconds", String.format(Locale.US, "%.2f", location.ttffMillis / 1000f).toDouble())
        }
        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds query response for Positioning Accuracy & Altitude.
     */
    fun buildAccuracyJson(location: GpsLocationState, pretty: Boolean = false): String {
        val root = JSONObject()
        root.put("type", "ACCURACY")
        root.put("isFixed", location.isFixed)
        root.put("accuracyMeters", location.accuracyMeters.toDouble())
        root.put("altitudeMeters", location.altitudeMeters)
        root.put("speedMps", location.speedMetersPerSec.toDouble())
        root.put("bearingDegrees", location.bearingDegrees.toDouble())
        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds query response for a specific constellation's C/N0 and satellite details.
     */
    fun buildConstellationCn0Json(
        gnss: GnssSummary,
        constellationName: String,
        pretty: Boolean = false
    ): String {
        val matchingSats = gnss.satellites.filter {
            it.constellationName.equals(constellationName, ignoreCase = true)
        }

        val root = JSONObject()
        root.put("type", "CN0_${constellationName.uppercase(Locale.US)}")
        root.put("constellation", constellationName)
        root.put("satellitesInView", matchingSats.size)
        root.put("satellitesUsedInFix", matchingSats.count { it.usedInFix })

        val avg = if (matchingSats.isNotEmpty()) matchingSats.map { it.cn0DbHz }.average() else 0.0
        val max = if (matchingSats.isNotEmpty()) matchingSats.maxOf { it.cn0DbHz }.toDouble() else 0.0
        root.put("avgCn0", ((avg * 10).roundToInt() / 10.0))
        root.put("maxCn0", ((max * 10).roundToInt() / 10.0))

        val satsArray = JSONArray()
        for (sat in matchingSats) {
            val satObj = JSONObject()
            satObj.put("svid", sat.svid)
            satObj.put("cn0", sat.cn0DbHz.toDouble())
            satObj.put("usedInFix", sat.usedInFix)
            satObj.put("elevationDeg", sat.elevationDegrees.toDouble())
            satObj.put("azimuthDeg", sat.azimuthDegrees.toDouble())
            satsArray.put(satObj)
        }
        root.put("satellites", satsArray)

        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds Satellites and C/N0 only JSON for all constellations.
     */
    fun buildSatellitesJson(gnss: GnssSummary, pretty: Boolean = false): String {
        val root = JSONObject()
        root.put("type", "GNSS_SATELLITES")
        root.put("satellitesInView", gnss.satellitesInView)
        root.put("satellitesUsedInFix", gnss.satellitesUsedInFix)
        root.put("avgCn0", gnss.avgCn0.toDouble())
        root.put("maxCn0", gnss.maxCn0.toDouble())

        val satsArray = JSONArray()
        for (sat in gnss.satellites) {
            val satObj = JSONObject()
            satObj.put("svid", sat.svid)
            satObj.put("constellation", sat.constellationName)
            satObj.put("cn0", sat.cn0DbHz.toDouble())
            satObj.put("elevationDeg", sat.elevationDegrees.toDouble())
            satObj.put("azimuthDeg", sat.azimuthDegrees.toDouble())
            satObj.put("usedInFix", sat.usedInFix)
            satsArray.put(satObj)
        }
        root.put("satellites", satsArray)
        return if (pretty) root.toString(2) else root.toString()
    }

    /**
     * Builds response for CLEAR_FIX command.
     */
    fun buildClearFixJson(message: String = "GPS fix cleared. Recalculating TTFF upon new fix acquisition."): String {
        val root = JSONObject()
        root.put("type", "CLEAR_FIX")
        root.put("status", "OK")
        root.put("message", message)
        root.put("timestampUtc", formatIsoTimestamp(System.currentTimeMillis()))
        return root.toString()
    }

    /**
     * Returns human-readable help information for TCP terminal clients.
     */
    fun buildHelpText(): String {
        return buildString {
            appendLine("=== GPS TCP Server Commands (Query-Only Mode) ===")
            appendLine(" [Location & Fix Status]")
            appendLine("  GET_FIX_STATUS or FIX_STATUS : Query if fix is successful (true/false)")
            appendLine("  GET_FIX_TIME or FIX_TIME     : Query fix time string and TTFF")
            appendLine("  GET_ACCURACY or ACCURACY     : Query horizontal accuracy (meters) & altitude")
            appendLine("  GET_GPS or GPS               : Query complete location (lat, lon, alt, speed, acc)")
            appendLine("  CLEAR_FIX or RESET_FIX       : Clear current fix & start recalculating TTFF")
            appendLine("")
            appendLine(" [Constellation C/N0 Queries]")
            appendLine("  GET_CN0_GPS or CN0_GPS       : Query GPS satellites C/N0 values")
            appendLine("  GET_CN0_BEIDOU or CN0_BEIDOU : Query BeiDou (BDS) satellites C/N0 values")
            appendLine("  GET_CN0_GLONASS or CN0_GLO   : Query GLONASS satellites C/N0 values")
            appendLine("  GET_CN0_GALILEO or CN0_GAL   : Query Galileo satellites C/N0 values")
            appendLine("  GET_SATS or SATS             : Query all constellations C/N0 and satellite details")
            appendLine("")
            appendLine(" [General]")
            appendLine("  GET_ALL or ALL               : Query full GPS location + all satellites (JSON)")
            appendLine("  PING                         : Returns PONG")
            appendLine("  HELP                         : Display this command list")
            appendLine("  EXIT                         : Disconnect client")
            appendLine("==================================================")
        }
    }
}
