package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.location.GpsManager
import com.example.model.GnssSummary
import com.example.model.GpsLocationState
import com.example.model.SatelliteInfo
import com.example.util.AppLanguage
import com.example.util.JsonFormatter
import com.example.util.StringsEn
import com.example.util.StringsZh
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("GPS 工具", appName)
    }

    @Test
    fun `test bilingual strings coverage`() {
        assertEquals("GPS 工具", StringsZh.appTitle)
        assertEquals("GPS Tool", StringsEn.appTitle)
        assertFalse(StringsZh.appTitle.isEmpty())
        assertFalse(StringsEn.appTitle.isEmpty())

        assertEquals("仪表盘", StringsZh.tabDashboard)
        assertEquals("Dashboard", StringsEn.tabDashboard)

        assertEquals("C/N0 卫星", StringsZh.tabSatellites)
        assertEquals("C/N0 Sats", StringsEn.tabSatellites)

        assertEquals("TCP 服务端", StringsZh.tabServer)
        assertEquals("TCP Server", StringsEn.tabServer)

        assertEquals("使用中", StringsZh.usedInFix)
        assertEquals("可见", StringsZh.inView)
    }

    @Test
    fun `test GPS fix loss clears TTFF and fix time`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gpsManager = GpsManager(context)

        // Initial state
        assertFalse(gpsManager.locationState.value.isFixed)
        assertNull(gpsManager.locationState.value.ttffMillis)
        assertEquals("--", gpsManager.locationState.value.fixTimeString)

        // Mark fix lost explicitly
        gpsManager.markFixLost()
        assertFalse(gpsManager.locationState.value.isFixed)
        assertNull(gpsManager.locationState.value.ttffMillis)
        assertEquals("--", gpsManager.locationState.value.fixTimeString)
    }

    @Test
    fun `test JsonFormatter builds valid telemetry json`() {
        val location = GpsLocationState(
            isFixed = true,
            latitude = 31.2304,
            longitude = 121.4737,
            altitudeMeters = 24.5,
            accuracyMeters = 1.8f,
            speedMetersPerSec = 5.0f,
            ttffMillis = 2800,
            fixTimeString = "2026-09-30 08:00:00 UTC"
        )

        val satellites = listOf(
            SatelliteInfo(
                svid = 1,
                constellationType = 1,
                constellationName = "GPS",
                cn0DbHz = 42.5f,
                elevationDegrees = 65f,
                azimuthDegrees = 130f,
                usedInFix = true
            ),
            SatelliteInfo(
                svid = 3,
                constellationType = 5,
                constellationName = "BeiDou",
                cn0DbHz = 44.8f,
                elevationDegrees = 50f,
                azimuthDegrees = 180f,
                usedInFix = true
            )
        )

        val gnss = GnssSummary(
            satellitesInView = 2,
            satellitesUsedInFix = 2,
            avgCn0 = 43.65f,
            maxCn0 = 44.8f,
            satellites = satellites
        )

        val jsonStr = JsonFormatter.buildFullTelemetryJson(location, gnss)
        assertNotNull(jsonStr)

        val json = JSONObject(jsonStr)
        assertEquals("GPS_FULL_TELEMETRY", json.getString("type"))

        val locJson = json.getJSONObject("location")
        assertEquals(31.2304, locJson.getDouble("latitude"), 0.0001)
        assertEquals(121.4737, locJson.getDouble("longitude"), 0.0001)
        assertEquals(2800, locJson.getInt("ttffMillis"))

        val gnssJson = json.getJSONObject("gnss")
        assertEquals(2, gnssJson.getInt("satellitesInView"))
        val satsArray = gnssJson.getJSONArray("satellites")
        assertEquals(2, satsArray.length())
        assertEquals(42.5, satsArray.getJSONObject(0).getDouble("cn0"), 0.1)
    }

    @Test
    fun `test categorized query JSON formats`() {
        val location = GpsLocationState(
            isFixed = true,
            latitude = 31.2304,
            longitude = 121.4737,
            altitudeMeters = 24.5,
            accuracyMeters = 1.8f,
            speedMetersPerSec = 5.0f,
            ttffMillis = 2500,
            fixTimeString = "2026-09-30 08:00:00 UTC"
        )

        val satellites = listOf(
            SatelliteInfo(1, 1, "GPS", 42.5f, 65f, 130f, true),
            SatelliteInfo(3, 5, "BeiDou", 45.0f, 50f, 180f, true),
            SatelliteInfo(6, 5, "BeiDou", 43.2f, 45f, 210f, true)
        )
        val gnss = GnssSummary(3, 3, 43.5f, 45.0f, satellites)

        // Fix Status
        val statusJson = JSONObject(JsonFormatter.buildFixStatusJson(location))
        assertEquals("FIX_STATUS", statusJson.getString("type"))
        assertTrue(statusJson.getBoolean("isFixed"))

        // Fix Time
        val timeJson = JSONObject(JsonFormatter.buildFixTimeJson(location))
        assertEquals("FIX_TIME", timeJson.getString("type"))
        assertEquals("2026-09-30 08:00:00 UTC", timeJson.getString("fixTimeString"))
        assertEquals(2500, timeJson.getInt("ttffMillis"))

        // Accuracy
        val accJson = JSONObject(JsonFormatter.buildAccuracyJson(location))
        assertEquals("ACCURACY", accJson.getString("type"))
        assertEquals(1.8, accJson.getDouble("accuracyMeters"), 0.01)

        // BeiDou CN0 query
        val bdsJson = JSONObject(JsonFormatter.buildConstellationCn0Json(gnss, "BeiDou"))
        assertEquals("CN0_BEIDOU", bdsJson.getString("type"))
        assertEquals(2, bdsJson.getInt("satellitesInView"))
        assertEquals(2, bdsJson.getInt("satellitesUsedInFix"))

        // Clear Fix response
        val clearJson = JSONObject(JsonFormatter.buildClearFixJson())
        assertEquals("CLEAR_FIX", clearJson.getString("type"))
        assertEquals("OK", clearJson.getString("status"))
    }
}
