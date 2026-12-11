package nl.nanartravel.app.data.remote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.util.toNlEpochMillis
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenOvGtfsRtClientTest {

    private val baseTime = LocalDateTime.of(2026, 12, 7, 17, 36)
    private val home = Station("home", "Van Vollenhovenlaan 655", "Home", isAddress = true)
    private val stopFrom = Station("stop-from", "Utrecht, Koningin Wilhelminalaan", "Wilhelminalaan", isBusStop = true, stopCode = "nl-OpenOV_3111012")
    private val stopTo = Station("stop-to", "Utrecht, Ina Boudier-Bakkerlaan", "IBB", isBusStop = true, stopCode = "nl-OpenOV_3111099")

    // --- Minimal protobuf wire encoder for test fixtures ---

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while ((v and -128L) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    private fun writeTag(out: ByteArrayOutputStream, fieldNumber: Int, wireType: Int) {
        writeVarint(out, ((fieldNumber shl 3) or wireType).toLong())
    }

    private fun writeBytes(out: ByteArrayOutputStream, fieldNumber: Int, payload: ByteArray) {
        writeTag(out, fieldNumber, 2)
        writeVarint(out, payload.size.toLong())
        out.write(payload)
    }

    private fun writeString(out: ByteArrayOutputStream, fieldNumber: Int, value: String) {
        writeBytes(out, fieldNumber, value.toByteArray(Charsets.UTF_8))
    }

    private fun encodeEvent(delaySec: Int? = null, timeEpochSec: Long? = null): ByteArray =
        ByteArrayOutputStream().apply {
            if (delaySec != null) {
                writeTag(this, 1, 0)
                // Protobuf int32 negative values are sign-extended to 64-bit two's complement varints.
                writeVarint(this, delaySec.toLong())
            }
            if (timeEpochSec != null) {
                writeTag(this, 2, 0)
                writeVarint(this, timeEpochSec)
            }
        }.toByteArray()

    private fun encodeStopUpdate(
        seq: Int? = null,
        stopId: String? = null,
        arrival: ByteArray? = null,
        departure: ByteArray? = null,
        schedRel: Int? = null,
    ): ByteArray = ByteArrayOutputStream().apply {
        if (seq != null) {
            writeTag(this, 1, 0)
            writeVarint(this, seq.toLong())
        }
        if (arrival != null) writeBytes(this, 2, arrival)
        if (departure != null) writeBytes(this, 3, departure)
        if (stopId != null) writeString(this, 4, stopId)
        if (schedRel != null) {
            writeTag(this, 5, 0)
            writeVarint(this, schedRel.toLong())
        }
    }.toByteArray()

    private fun encodeTripUpdate(
        tripId: String,
        startDate: String? = null,
        schedRel: Int? = null,
        tripDelaySec: Int? = null,
        stopUpdates: List<ByteArray> = emptyList(),
    ): ByteArray = ByteArrayOutputStream().apply {
        val td = ByteArrayOutputStream().apply {
            writeString(this, 1, tripId)
            if (startDate != null) writeString(this, 3, startDate)
            if (schedRel != null) {
                writeTag(this, 4, 0)
                writeVarint(this, schedRel.toLong())
            }
        }.toByteArray()
        writeBytes(this, 1, td)
        stopUpdates.forEach { writeBytes(this, 3, it) }
        if (tripDelaySec != null) {
            writeTag(this, 5, 0)
            writeVarint(this, tripDelaySec.toLong())
        }
    }.toByteArray()

    private fun encodeEntity(
        id: String,
        tripUpdate: ByteArray?,
        isDeleted: Boolean = false,
        includeUnknownFields: Boolean = false,
    ): ByteArray = ByteArrayOutputStream().apply {
        writeString(this, 1, id)
        if (isDeleted) {
            writeTag(this, 2, 0)
            writeVarint(this, 1L)
        }
        if (tripUpdate != null) writeBytes(this, 3, tripUpdate)
        if (includeUnknownFields) {
            // Fixed64 field 99 + Fixed32 field 100 to verify wire skipping
            writeTag(this, 99, 1)
            repeat(8) { write(0x11) }
            writeTag(this, 100, 5)
            repeat(4) { write(0x22) }
        }
    }.toByteArray()

    private fun encodeFeed(vararg entities: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        // FeedHeader (field 1, skipped)
        writeBytes(this, 1, ByteArrayOutputStream().apply { writeString(this, 1, "2.0") }.toByteArray())
        entities.forEach { writeBytes(this, 2, it) }
    }.toByteArray()

    private fun clientServing(
        payload: ByteArray,
        nowMs: () -> Long = { 100_000L },
        nowDateTime: () -> LocalDateTime = { LocalDateTime.of(2026, 12, 7, 17, 34) },
    ): OpenOvGtfsRtClient {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/x-protobuf".toMediaType()))
                    .build()
            }
            .build()
        return OpenOvGtfsRtClient(
            httpClient = client,
            url = "https://gtfs.test/tripUpdates.pb",
            nowMs = nowMs,
            nowDateTime = nowDateTime,
        )
    }

    @Test
    fun parsesSignedNegativeDelaysCanceledSkippedNoDataDeletedAndUnknownFields() {
        val feed = encodeFeed(
            encodeEntity(
                id = "e1",
                tripUpdate = encodeTripUpdate(
                    tripId = "295481920",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 10, stopId = "3111012", departure = encodeEvent(delaySec = -180)),
                        encodeStopUpdate(seq = 12, stopId = "3111050", departure = encodeEvent(delaySec = -54)),
                        encodeStopUpdate(seq = 15, stopId = "3111099", arrival = encodeEvent(delaySec = -66)),
                    ),
                ),
                includeUnknownFields = true,
            ),
            encodeEntity(
                id = "e-canceled",
                tripUpdate = encodeTripUpdate(tripId = "999", schedRel = TRIP_CANCELED),
            ),
            encodeEntity(
                id = "e-deleted",
                tripUpdate = encodeTripUpdate(tripId = "deleted-trip", tripDelaySec = 600),
                isDeleted = true,
            ),
            encodeEntity(
                id = "e-fallback",
                tripUpdate = encodeTripUpdate(
                    tripId = "777",
                    tripDelaySec = -120,
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 2, stopId = "3111012", schedRel = STOP_SKIPPED),
                        encodeStopUpdate(seq = 3, stopId = "3111099", schedRel = STOP_NO_DATA),
                    ),
                ),
            ),
        )

        val snapshot = parseGtfsRtTripUpdates(ByteArrayInputStream(feed))
        assertNull("Deleted entity must be ignored", snapshot.tripsById["deleted-trip"])

        val bus29 = snapshot.tripsById["295481920"]!!.single()
        assertEquals("20261207", bus29.startDate)
        assertEquals(-180, bus29.stopTimeUpdates[0].departure?.delaySec)
        assertEquals(-54, bus29.stopTimeUpdates[1].departure?.delaySec)
        assertEquals(-66, bus29.stopTimeUpdates[2].arrival?.delaySec)

        assertEquals(TRIP_CANCELED, snapshot.tripsById["999"]!!.single().scheduleRelationship)

        val fallback = snapshot.tripsById["777"]!!.single()
        assertEquals(-120, fallback.delaySec)
        assertEquals(STOP_SKIPPED, fallback.stopTimeUpdates[0].scheduleRelationship)
        assertEquals(STOP_NO_DATA, fallback.stopTimeUpdates[1].scheduleRelationship)
    }

    @Test
    fun enrichJourneysOverridesMotisZeroDelayWithEarlyOpenOvAndShiftsAccessWalk() = runBlocking {
        val depEpochSec = LocalDateTime.of(2026, 12, 7, 17, 33).toNlEpochMillis() / 1_000L
        val arrEpochSec = LocalDateTime.of(2026, 12, 7, 17, 41).toNlEpochMillis() / 1_000L
        val feed = encodeFeed(
            encodeEntity(
                id = "bus29",
                tripUpdate = encodeTripUpdate(
                    tripId = "295481920",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 5, stopId = "3111012", departure = encodeEvent(delaySec = -180, timeEpochSec = depEpochSec)),
                        encodeStopUpdate(seq = 9, stopId = "3111099", arrival = encodeEvent(delaySec = -180, timeEpochSec = arrEpochSec)),
                    ),
                ),
            ),
        )
        val walkLeg = JourneyLeg(
            tripId = "walk-0",
            mode = TransitMode.WALK,
            operator = null,
            lineName = "Lopen",
            direction = stopFrom.shortName,
            from = home,
            to = stopFrom,
            plannedDeparture = baseTime.minusMinutes(1),
            plannedArrival = baseTime,
        )
        // MOTIS falsely returned realTime=true with 0 delay; OpenOV GTFS-RT must override to -3 min.
        val busLeg = JourneyLeg(
            tripId = "20261207_17:36_nl-OpenOV_295481920",
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            lineName = "Bus 29",
            direction = "Bilthoven",
            from = stopFrom,
            to = stopTo,
            plannedDeparture = baseTime,
            plannedArrival = baseTime.plusMinutes(8),
            departureDelayMin = 0,
            arrivalDelayMin = 0,
            isRealTime = true,
        )
        val journey = Journey(id = "j-bus29", from = home, to = stopTo, legs = listOf(walkLeg, busLeg))

        val enriched = clientServing(feed).enrichJourneys(listOf(journey)).single()
        val updatedWalk = enriched.legs[0]
        val updatedBus = enriched.legs[1]
        assertEquals(-3, updatedBus.departureDelayMin)
        assertEquals(-3, updatedBus.arrivalDelayMin)
        assertTrue(updatedBus.isRealTime)
        assertEquals(-3, updatedWalk.departureDelayMin)
        assertEquals(-3, updatedWalk.arrivalDelayMin)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 32), enriched.departure)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 41), enriched.arrival)
    }

    @Test
    fun enrichJourneysPropagatesDelayDownstreamAndRespectsNoDataReset() = runBlocking {
        val feed = encodeFeed(
            encodeEntity(
                id = "prop",
                tripUpdate = encodeTripUpdate(
                    tripId = "1001",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 1, stopId = "3111012", departure = encodeEvent(delaySec = -180)),
                    ),
                ),
            ),
            encodeEntity(
                id = "nodata",
                tripUpdate = encodeTripUpdate(
                    tripId = "1002",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 1, stopId = "3111012", departure = encodeEvent(delaySec = -180)),
                        encodeStopUpdate(seq = 2, stopId = "3111050", schedRel = STOP_NO_DATA),
                    ),
                ),
            ),
        )
        val busProp = JourneyLeg(
            tripId = "20261207_17:36_nl-OpenOV_1001",
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            lineName = "Bus 29",
            direction = "Bilthoven",
            from = stopFrom,
            to = stopTo,
            plannedDeparture = baseTime,
            plannedArrival = baseTime.plusMinutes(8),
            isRealTime = false,
        )
        val busNoData = busProp.copy(tripId = "20261207_17:36_nl-OpenOV_1002")

        val client = clientServing(feed)
        val out = client.enrichJourneys(
            listOf(
                Journey("j1", stopFrom, stopTo, listOf(busProp)),
                Journey("j2", stopFrom, stopTo, listOf(busNoData)),
            ),
        )
        assertEquals(-3, out[0].legs.single().departureDelayMin)
        assertEquals("Unlisted downstream stop inherits -3 min delay", -3, out[0].legs.single().arrivalDelayMin)
        assertTrue(out[0].legs.single().isRealTime)

        assertEquals(-3, out[1].legs.single().departureDelayMin)
        assertEquals("Intermediate NO_DATA stops downstream propagation to arrival", 0, out[1].legs.single().arrivalDelayMin)
    }

    @Test
    fun enrichJourneysHandlesCanceledTripSkippedStopAndSkipsNsTrainWithoutHttpCall() = runBlocking {
        val calls = AtomicInteger(0)
        val feed = encodeFeed(
            encodeEntity("c1", encodeTripUpdate(tripId = "5001", schedRel = TRIP_CANCELED)),
            encodeEntity(
                "s1",
                encodeTripUpdate(
                    tripId = "5002",
                    stopUpdates = listOf(encodeStopUpdate(seq = 1, stopId = "3111012", schedRel = STOP_SKIPPED)),
                ),
            ),
        )
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(feed.toResponseBody("application/x-protobuf".toMediaType()))
                    .build()
            }
            .build()
        val client = OpenOvGtfsRtClient(httpClient = http, url = "https://gtfs.test/tripUpdates.pb")

        val nsTrain = JourneyLeg(
            tripId = "ns-3500",
            mode = TransitMode.INTERCITY,
            operator = Operator.NS,
            lineName = "IC 3500",
            direction = "Eindhoven",
            from = stopFrom,
            to = stopTo,
            plannedDeparture = baseTime,
            plannedArrival = baseTime.plusMinutes(20),
        )
        client.enrichJourneys(listOf(Journey("ns", stopFrom, stopTo, listOf(nsTrain))))
        assertEquals("Pure NS train journey must not trigger GTFS-RT fetch", 0, calls.get())

        val busCanceled = JourneyLeg(
            tripId = "20261207_17:36_nl-OpenOV_5001",
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            lineName = "Bus 29",
            direction = "Bilthoven",
            from = stopFrom,
            to = stopTo,
            plannedDeparture = baseTime,
            plannedArrival = baseTime.plusMinutes(8),
            isRealTime = false,
        )
        val busSkipped = busCanceled.copy(tripId = "20261207_17:36_nl-OpenOV_5002")
        val enriched = client.enrichJourneys(
            listOf(
                Journey("c", stopFrom, stopTo, listOf(busCanceled)),
                Journey("s", stopFrom, stopTo, listOf(busSkipped)),
            ),
        )
        assertTrue(enriched[0].isCancelled)
        assertTrue(enriched[0].legs.single().isRealTime)
        assertTrue(enriched[1].isCancelled)
        assertTrue(enriched[1].legs.single().isRealTime)
    }

    @Test
    fun enrichDeparturesAppliesSignedDelayDepartedFlagAndNearbyStopCodes() = runBlocking {
        val feed = encodeFeed(
            encodeEntity(
                id = "d1",
                tripUpdate = encodeTripUpdate(
                    tripId = "295481920",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 3, stopId = "3111012", departure = encodeEvent(delaySec = -180)),
                    ),
                ),
            ),
        )
        val gpsStation = Station(Station.CURRENT_LOCATION_ID, "Near me", "Near me", isCurrentLocation = true)
        val dep = Departure(
            tripId = "row-1",
            station = gpsStation,
            plannedTime = baseTime, // 17:36
            delayMin = 0,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "29",
            lineName = "Bus 29",
            destination = "Bilthoven",
            via = null,
            platform = "—",
            plannedPlatform = "—",
            crowd = null,
            rawTripId = "20261207_17:36_nl-OpenOV_295481920",
            isRealTime = false,
        )
        val client = clientServing(feed, nowDateTime = { LocalDateTime.of(2026, 12, 7, 17, 34) })
        val out = client.enrichDepartures(
            departures = listOf(dep),
            stopCode = null,
            stopCodesByTripId = mapOf("row-1" to "nl-OpenOV_3111012"),
        ).single()
        assertEquals(-3, out.delayMin)
        assertTrue(out.isRealTime)
        assertTrue("Actual 17:33 is before 17:34 so departed must be true", out.departed)
    }

    @Test
    fun enrichDeparturesTruncatesNowToMinutesSoCurrentMinuteBusIsNotMarkedDeparted() = runBlocking {
        val feed = encodeFeed(
            encodeEntity(
                id = "on-time",
                tripUpdate = encodeTripUpdate(
                    tripId = "3401",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 1, stopId = "3111012", departure = encodeEvent(delaySec = 0)),
                    ),
                ),
            ),
            encodeEntity(
                id = "early-past",
                tripUpdate = encodeTripUpdate(
                    tripId = "3402",
                    startDate = "20261207",
                    stopUpdates = listOf(
                        encodeStopUpdate(seq = 1, stopId = "3111012", departure = encodeEvent(delaySec = -130)),
                    ),
                ),
            ),
        )
        val onTimeAt1734 = Departure(
            tripId = "row-on-time",
            station = stopFrom,
            plannedTime = LocalDateTime.of(2026, 12, 7, 17, 34, 0),
            delayMin = 0,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "29",
            lineName = "Bus 29",
            destination = "Bilthoven",
            via = null,
            platform = "—",
            plannedPlatform = "—",
            crowd = null,
            rawTripId = "20261207_17:34_nl-OpenOV_3401",
            isRealTime = false,
        )
        // Planned 17:36:00, -130 s -> actual 17:33:50 (in previous minute relative to 17:34:05 -> departed=true)
        val earlyAt173350 = onTimeAt1734.copy(
            tripId = "row-early",
            plannedTime = LocalDateTime.of(2026, 12, 7, 17, 36, 0),
            rawTripId = "20261207_17:36_nl-OpenOV_3402",
        )
        val alreadyPassedFromKv78 = onTimeAt1734.copy(
            tripId = "row-passed",
            departed = true,
        )
        val client = clientServing(feed, nowDateTime = { LocalDateTime.of(2026, 12, 7, 17, 34, 5) })
        val out = client.enrichDepartures(listOf(onTimeAt1734, earlyAt173350, alreadyPassedFromKv78), stopCode = stopFrom.stopCode)

        assertFalse("On-time 17:34:00 bus at 17:34:05 must NOT be marked departed", out[0].departed)
        assertTrue(out[0].isRealTime)
        assertTrue("Early bus at 17:33:50 must be marked departed at 17:34:05", out[1].departed)
        assertEquals(-3, out[1].delayMin)
        assertTrue("Existing departed=true (e.g. KV78 PASSED) must be preserved", out[2].departed)
    }

    @Test
    fun httpCachingHandlesEtag304SoftRefreshNoManualGzipHeaderAnd429ExponentialBackoff() = runBlocking {
        var now = 1_000_000L
        val calls = AtomicInteger(0)
        var nextCode = 200
        var nextRetryAfter: String? = null
        val seenIfNoneMatch = mutableListOf<String?>()
        val seenAcceptEncoding = mutableListOf<String?>()

        val feed1 = encodeFeed(
            encodeEntity("e1", encodeTripUpdate(tripId = "29", stopUpdates = listOf(encodeStopUpdate(1, "3111012", departure = encodeEvent(delaySec = -180))))),
        )
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                calls.incrementAndGet()
                seenIfNoneMatch += req.header("If-None-Match")
                seenAcceptEncoding += req.header("Accept-Encoding")
                val builder = Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(nextCode)
                    .message("Status $nextCode")
                when (nextCode) {
                    200 -> builder
                        .header("ETag", "\"v1\"")
                        .header("Last-Modified", "Mon, 07 Dec 2026 16:34:00 GMT")
                        .body(feed1.toResponseBody("application/x-protobuf".toMediaType()))
                    304 -> builder.body(ByteArray(0).toResponseBody(null))
                    429 -> {
                        nextRetryAfter?.let { builder.header("Retry-After", it) }
                        builder.body(ByteArray(0).toResponseBody(null))
                    }
                    else -> builder.body(ByteArray(0).toResponseBody(null))
                }.build()
            }
            .build()

        val client = OpenOvGtfsRtClient(
            httpClient = http,
            url = "https://gtfs.test/tripUpdates.pb",
            nowMs = { now },
            nowDateTime = { LocalDateTime.of(2026, 12, 7, 17, 30) },
        )
        val dep = Departure(
            tripId = "row-29",
            station = stopFrom,
            plannedTime = baseTime,
            delayMin = 0,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "29",
            lineName = "Bus 29",
            destination = "Bilthoven",
            via = null,
            platform = "—",
            plannedPlatform = "—",
            crowd = null,
            rawTripId = "20261207_17:36_nl-OpenOV_29",
            isRealTime = false,
        )

        // 1. Initial 200 fetch
        assertEquals(-3, client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode).single().delayMin)
        assertEquals(1, calls.get())
        assertNull("Must NOT manually set Accept-Encoding header", seenAcceptEncoding.first())

        // 2. Within 45 s normal min interval -> served from cache without HTTP call
        now += 30_000L
        assertEquals(-3, client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode).single().delayMin)
        assertEquals(1, calls.get())

        // 3. Soft refresh lowers interval to 20 s -> sends conditional If-None-Match and reuses snapshot on 304
        client.requestSoftRefresh()
        nextCode = 304
        assertEquals(-3, client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode).single().delayMin)
        assertEquals(2, calls.get())
        assertEquals("\"v1\"", seenIfNoneMatch.last())

        // 4. After 45 s, server returns 429 with Retry-After: 90 -> backs off for 90 s while keeping cached snapshot
        now += 50_000L
        nextCode = 429
        nextRetryAfter = "90"
        assertEquals(-3, client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode).single().delayMin)
        assertEquals(3, calls.get())

        // Still inside 90 s Retry-After window -> no HTTP call even with forceRefresh=true
        now += 70_000L
        assertEquals(-3, client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode, forceRefresh = true).single().delayMin)
        assertEquals(3, calls.get())

        // After 90 s window expires -> second 429 triggers 120 s exponential backoff
        now += 25_000L
        nextRetryAfter = null
        client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode)
        assertEquals(4, calls.get())

        now += 100_000L
        client.enrichDepartures(listOf(dep), stopCode = stopFrom.stopCode)
        assertEquals("Must stay backed off during 120 s second-strike window", 4, calls.get())
    }

    @Test
    fun concurrentCallsCoalesceIntoSingleHttpFetch() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger(0)
        val feed = encodeFeed(
            encodeEntity("e1", encodeTripUpdate(tripId = "29", tripDelaySec = -180)),
        )
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                if (calls.incrementAndGet() == 1) {
                    started.complete(Unit)
                    runBlocking { gate.await() }
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(feed.toResponseBody("application/x-protobuf".toMediaType()))
                    .build()
            }
            .build()
        val client = OpenOvGtfsRtClient(httpClient = http, url = "https://gtfs.test/tripUpdates.pb")
        val dep = Departure(
            tripId = "row-29",
            station = stopFrom,
            plannedTime = baseTime,
            delayMin = 0,
            mode = TransitMode.BUS,
            operator = Operator.UOV,
            badgeLabel = "29",
            lineName = "Bus 29",
            destination = "Bilthoven",
            via = null,
            platform = "—",
            plannedPlatform = "—",
            crowd = null,
            rawTripId = "20261207_17:36_nl-OpenOV_29",
            isRealTime = false,
        )
        withTimeout(5_000L) {
            val a = async(Dispatchers.Default) { client.enrichDepartures(listOf(dep)) }
            started.await()
            val b = async(Dispatchers.Default) { client.enrichDepartures(listOf(dep)) }
            val c = async(Dispatchers.Default) { client.enrichDepartures(listOf(dep)) }
            kotlinx.coroutines.delay(25)
            gate.complete(Unit)
            val results = awaitAll(a, b, c)
            assertEquals(1, calls.get())
            assertTrue(results.all { it.single().delayMin == -3 })
        }
    }
}
