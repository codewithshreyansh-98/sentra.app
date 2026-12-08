package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedIncidentEntity
import com.example.data.local.SentraLocalDatabase
import com.example.data.model.ActivationMethod
import com.example.data.model.DeliveryStatus
import com.example.data.model.IncidentStatus
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.UserProfile
import com.example.location.LocationTracker
import com.example.voice.VoiceSosBus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SentraCoreTest {

    @Test
    fun `voice phrase matcher normalizes punctuation and casing`() {
        assertTrue(VoiceSosBus.matchesPhrase("Hey, SENTRA I need help right now!", "Sentra, I need help"))
        assertTrue(VoiceSosBus.matchesPhrase("activate my sos", "Activate my SOS."))
        assertFalse(VoiceSosBus.matchesPhrase("hello world", "Sentra emergency"))
    }

    @Test
    fun `haversine distance and formatting return accurate values`() {
        val dist = LocationTracker.haversineMeters(28.6139, 77.2090, 28.6200, 77.2150)
        assertTrue(dist in 800.0..1000.0)
        assertEquals("850 m", LocationTracker.formatDistance(850.0))
        assertEquals("2.5 km", LocationTracker.formatDistance(2500.0))
    }

    @Test
    fun `enum safe parsers fall back cleanly on unknown values`() {
        assertEquals(IncidentStatus.CREATED, IncidentStatus.fromString("UNKNOWN_FUTURE_STATUS"))
        assertEquals(ActivationMethod.MANUAL_HOLD, ActivationMethod.fromString(null))
        assertEquals(DeliveryStatus.UNCONFIRMED, DeliveryStatus.fromString("INVALID"))
        assertEquals(LocationStatus.UNAVAILABLE, LocationStatus.fromString("BAD"))
    }

    @Test
    fun `offline room cache preserves incident when network is unavailable`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SentraLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.cacheDao()
            val inc = CachedIncidentEntity(
                id = "inc_offline_1",
                userId = "user_1",
                activationMethod = ActivationMethod.MANUAL_HOLD.name,
                status = IncidentStatus.ALERT_PREPARED.name,
                locationStatus = LocationStatus.CAPTURED.name,
                latitude = 28.6139,
                longitude = 77.2090,
                accuracyMeters = 10.0,
                readableAddress = "New Delhi",
                emergencyMessage = UserProfile.DEFAULT_SOS_TEMPLATE,
                shareLink = "https://maps.google.com/?q=28.6139,77.2090",
                notes = null,
                createdAtMillis = 1000L,
                updatedAtMillis = 1000L,
                pendingCloudSync = true
            )
            dao.upsertIncident(inc)
            val saved = dao.observeIncidents("user_1").first()
            assertEquals(1, saved.size)
            assertEquals("inc_offline_1", saved.first().id)
            assertTrue(saved.first().pendingCloudSync)

            val pending = dao.getPendingSyncIncidents("user_1")
            assertEquals(1, pending.size)
            dao.markIncidentSynced("inc_offline_1")
            assertTrue(dao.getPendingSyncIncidents("user_1").isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `location snapshot honors unavailable state honestly`() {
        val unavailable = LocationSnapshot(
            status = LocationStatus.PERMISSION_DENIED,
            diagnosticMessage = "Denied"
        )
        assertEquals(LocationStatus.PERMISSION_DENIED, unavailable.status)
        assertEquals(null, unavailable.latitude)
    }
}
