package app.aaps.plugins.sync.external

import app.aaps.core.data.model.BS
import app.aaps.core.data.model.DS
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.IDs
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TrendArrow
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class ExternalBroadcastFeedTest {

    private val serializer: ExternalBroadcastSerializer = mock()
    private val target = ExternalBroadcastTarget("com.example.receiver")
    private var configuration = ExternalBroadcastConfiguration(true, true, true, true, listOf(target))
    private val sent = mutableListOf<Pair<List<ExternalBroadcastTarget>, ExternalBroadcastPayload>>()
    private val failures = mutableListOf<String>()

    private fun feed(
        sender: (List<ExternalBroadcastTarget>, ExternalBroadcastPayload, () -> Boolean) -> Unit = { targets, payload, maySend ->
            check(maySend())
            sent += targets to payload
        }
    ) = ExternalBroadcastFeed(serializer, { configuration }, sender, failures::add)

    @Test
    fun addingAReceiverWaitsForNewDataAndNeverReplaysASkippedEvent() = runTest {
        val previous = liveGlucose(1000L)
        val next = liveGlucose(2000L)
        val feed = feed()
        configuration = configuration.copy(targets = emptyList())
        feed.glucose(listOf(previous))

        configuration = configuration.copy(targets = listOf(target))
        assertThat(sent).isEmpty()
        whenever(serializer.serialize(next)).thenReturn("{\"mills\":2000}")
        feed.glucose(listOf(next))

        verify(serializer, never()).serialize(previous)
        assertThat(sent.single().second.payload).isEqualTo("[{\"mills\":2000}]")
    }

    @Test
    fun aNewFeedHasNoEventsToReplay() = runTest {
        val previous = liveGlucose(1000L)
        whenever(serializer.serialize(previous)).thenReturn("{\"mills\":1000}")
        feed().glucose(listOf(previous))
        sent.clear()

        val restarted = feed()
        assertThat(sent).isEmpty()
        val next = liveGlucose(2000L)
        whenever(serializer.serialize(next)).thenReturn("{\"mills\":2000}")
        restarted.glucose(listOf(next))

        assertThat(sent.single().second.payload).isEqualTo("[{\"mills\":2000}]")
    }

    @Test
    fun disabledBroadcastingAndDisabledCollectionsDoNotSerializeData() = runTest {
        val feed = feed()
        configuration = configuration.copy(enabled = false)
        feed.glucose(listOf(liveGlucose(1000L)))
        feed.deviceStatus(listOf(deviceStatus(1000L)))
        feed.treatments(listOf(basal(null)))
        configuration = configuration.copy(enabled = true, glucose = false, treatments = false, deviceStatus = false)
        feed.glucose(listOf(liveGlucose(1000L)))
        feed.deviceStatus(listOf(deviceStatus(1000L)))
        feed.treatments(listOf(basal(null)))

        verifyNoInteractions(serializer)
        assertThat(sent).isEmpty()
    }

    @Test
    fun revocationDuringSuspendedSerializationPreventsDelivery() = runTest {
        val record = basal(123L)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        whenever(serializer.serialize(record)).doSuspendableAnswer {
            entered.complete(Unit)
            withTimeout(5_000) { release.await() }
            "{}"
        }
        val feed = feed()
        val result = async { feed.treatments(listOf(record)) }
        withTimeout(5_000) { entered.await() }

        configuration = configuration.copy(enabled = false)
        release.complete(Unit)
        withTimeout(5_000) { result.await() }

        assertThat(sent).isEmpty()
        assertThat(failures).isEmpty()
    }

    @Test
    fun aFailedEventIsNotRetriedAndTheNextEventIsSent() = runTest {
        val first = liveGlucose(1000L)
        val second = liveGlucose(2000L)
        whenever(serializer.serialize(first)).thenReturn("{\"mills\":1000}")
        whenever(serializer.serialize(second)).thenReturn("{\"mills\":2000}")
        val attempts = mutableListOf<String>()
        val feed = feed { targets, payload, maySend ->
            check(maySend())
            attempts += payload.payload
            if (attempts.size == 1) error("Sensitive failure details")
            sent += targets to payload
        }

        feed.glucose(listOf(first))
        feed.glucose(listOf(second))

        assertThat(attempts).containsExactly("[{\"mills\":1000}]", "[{\"mills\":2000}]").inOrder()
        assertThat(sent.single().second.payload).isEqualTo("[{\"mills\":2000}]")
        assertThat(failures).containsExactly("entries")
    }

    @Test
    fun historicalVersionsAreSkippedAndCurrentInvalidationsAreSent() = runTest {
        val historical = liveGlucose(1000L).copy(referenceId = 100L)
        val invalidated = liveGlucose(2000L).copy(isValid = false)
        whenever(serializer.serialize(invalidated)).thenReturn("{\"isValid\":false}")

        feed().glucose(listOf(historical, invalidated))

        verify(serializer, never()).serialize(historical)
        verify(serializer).serialize(invalidated)
        assertThat(sent.single().second.payload).isEqualTo("[{\"isValid\":false}]")
    }

    @Test
    fun unconfirmedInsulinAndPrimingAreNotPublishedAsDeliveredTreatments() = runTest {
        val pendingBolus = bolus(null)
        val priming = bolus(1L, BS.Type.PRIMING)
        val confirmed = bolus(2L)
        val pendingBasal = basal(null)
        val confirmedBasal = basal(3L)
        whenever(serializer.serialize(confirmed)).thenReturn("{\"insulin\":1}")
        whenever(serializer.serialize(confirmedBasal)).thenReturn("{\"absolute\":0.5}")

        feed().treatments(listOf(pendingBolus, priming, confirmed, pendingBasal, confirmedBasal))

        verify(serializer, never()).serialize(pendingBolus)
        verify(serializer, never()).serialize(priming)
        verify(serializer, never()).serialize(pendingBasal)
        assertThat(sent.single().second.payload).isEqualTo("[{\"insulin\":1},{\"absolute\":0.5}]")
    }

    @Test
    fun deviceStatusStillUsesOneObjectPerBroadcast() = runTest {
        val first = deviceStatus(1000L)
        val second = deviceStatus(2000L)
        whenever(serializer.serialize(first)).thenReturn("{\"device\":\"first\"}")
        whenever(serializer.serialize(second)).thenReturn("{\"device\":\"second\"}")

        feed().deviceStatus(listOf(first, second))

        assertThat(sent.map { it.second.payload }).containsExactly("{\"device\":\"first\"}", "{\"device\":\"second\"}").inOrder()
    }

    private fun basal(pumpId: Long?) = TB(
        timestamp = 1000L, utcOffset = 0, ids = IDs(pumpId = pumpId), type = TB.Type.NORMAL,
        isAbsolute = true, rate = 0.5, duration = 60_000L
    )

    private fun bolus(pumpId: Long?, type: BS.Type = BS.Type.NORMAL) = BS(
        timestamp = 1000L, utcOffset = 0, ids = IDs(pumpId = pumpId), amount = 1.0, type = type,
        iCfg = ICfg("Test insulin", 75, 5.0, 1.0)
    )

    private fun deviceStatus(timestamp: Long) = DS(timestamp = timestamp, utcOffset = 0, uploaderBattery = 80, isCharging = false)
}

internal fun liveGlucose(timestamp: Long) = GV(
    timestamp = timestamp, utcOffset = 0, raw = null, value = 123.0, trendArrow = TrendArrow.FORTY_FIVE_UP,
    noise = null, sourceSensor = SourceSensor.DEXCOM_G6
)
