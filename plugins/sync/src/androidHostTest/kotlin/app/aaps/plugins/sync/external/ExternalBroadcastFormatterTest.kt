package app.aaps.plugins.sync.external

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.junit.jupiter.api.Test

class ExternalBroadcastFormatterTest {

    @Test
    fun glucoseEventUsesBoundedArraysWithExactWireFields() = runTest {
        val payloads = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()

        ExternalBroadcastFormatter.emitArrays(
            records = (1..85).toList(),
            action = ExternalBroadcastIntents.ACTION_NEW_GLUCOSE,
            collection = "entries",
            extraName = ExternalBroadcastIntents.EXTRA_ENTRIES,
            serialize = { """{"id":$it}""" },
            send = { payloads += it },
            onFailure = failures::add
        )

        assertThat(payloads.map { JSONArray(it.payload).length() }).containsExactly(40, 40, 5).inOrder()
        assertThat(payloads.flatMap(::payloadIds)).containsExactlyElementsIn(1..85).inOrder()
        payloads.forEach {
            assertThat(it.action).isEqualTo("app.aaps.intent.action.NEW_GLUCOSE")
            assertThat(it.collection).isEqualTo("entries")
            assertThat(it.extraName).isEqualTo("entries")
            assertThat(it.payload.length).isAtMost(ExternalBroadcastLimits.MAX_PAYLOAD_CHARS)
        }
        assertThat(failures).isEmpty()
    }

    @Test
    fun treatmentArraysRespectUtf16CharacterLimitIncludingSeparatorsAndBrackets() = runTest {
        val payloads = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()

        ExternalBroadcastFormatter.emitArrays(
            records = (1..10).toList(),
            action = ExternalBroadcastIntents.ACTION_NEW_TREATMENTS,
            collection = "treatments",
            extraName = ExternalBroadcastIntents.EXTRA_TREATMENTS,
            serialize = { """{"id":$it,"notes":"${"\uD83E\uDE7A".repeat(1_500)}"}""" },
            send = { payloads += it },
            onFailure = failures::add
        )

        assertThat(payloads.map { JSONArray(it.payload).length() }).containsExactly(3, 3, 3, 1).inOrder()
        assertThat(payloads.flatMap(::payloadIds)).containsExactlyElementsIn(1..10).inOrder()
        payloads.forEach {
            assertThat(it.action).isEqualTo("app.aaps.intent.action.NEW_TREATMENTS")
            assertThat(it.collection).isEqualTo("treatments")
            assertThat(it.extraName).isEqualTo("treatments")
            assertThat(it.payload.length).isAtMost(ExternalBroadcastLimits.MAX_PAYLOAD_CHARS)
            assertThat(JSONArray(it.payload).length()).isAtMost(ExternalBroadcastLimits.MAX_RECORDS)
        }
        assertThat(failures).isEmpty()
    }

    @Test
    fun invalidNullAndOversizedRecordsDoNotBlockValidRecordsOrExposeTheirContents() = runTest {
        val payloads = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()

        ExternalBroadcastFormatter.emitArrays(
            records = (1..5).toList(),
            action = ExternalBroadcastIntents.ACTION_NEW_TREATMENTS,
            collection = "treatments",
            extraName = ExternalBroadcastIntents.EXTRA_TREATMENTS,
            serialize = {
                when (it) {
                    2    -> throw IllegalArgumentException("private treatment contents")
                    3    -> null
                    4    -> """{"notes":"${"a".repeat(ExternalBroadcastLimits.MAX_PAYLOAD_CHARS)}"}"""
                    else -> """{"id":$it}"""
                }
            },
            send = { payloads += it },
            onFailure = failures::add
        )

        assertThat(payloads.single().payload).isEqualTo("""[{"id":1},{"id":5}]""")
        assertThat(failures).containsExactly(
            "External broadcast record cannot be serialized",
            "External broadcast record cannot be serialized",
            "External broadcast record exceeds the payload limit"
        ).inOrder()
    }

    @Test
    fun deviceStatusesRemainIndividualObjectsAndOversizedObjectDoesNotBlockNextOne() = runTest {
        val first = """{"created_at":"2026-11-02T12:00:00Z","uploaderBattery":80}"""
        val oversized = """{"notes":"${"a".repeat(ExternalBroadcastLimits.MAX_PAYLOAD_CHARS)}"}"""
        val last = """{"created_at":"2026-11-02T12:05:00Z","uploaderBattery":79}"""
        val payloads = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()

        ExternalBroadcastFormatter.emitObjects(
            records = listOf(first, oversized, last),
            action = ExternalBroadcastIntents.ACTION_NEW_DEVICE_STATUS,
            collection = "devicestatus",
            extraName = ExternalBroadcastIntents.EXTRA_DEVICE_STATUS,
            serialize = { it },
            send = { payloads += it },
            onFailure = failures::add
        )

        assertThat(payloads).containsExactly(
            ExternalBroadcastPayload("app.aaps.intent.action.NEW_DEVICE_STATUS", "devicestatus", "devicestatus", first),
            ExternalBroadcastPayload("app.aaps.intent.action.NEW_DEVICE_STATUS", "devicestatus", "devicestatus", last)
        ).inOrder()
        assertThat(failures).containsExactly("External broadcast record exceeds the payload limit")
    }

    @Test
    fun failedBatchIsAttemptedOnceAndLaterBatchStillSends() = runTest {
        val attempts = mutableListOf<ExternalBroadcastPayload>()
        val delivered = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()
        val serialized = mutableListOf<Int>()

        ExternalBroadcastFormatter.emitArrays(
            records = (1..45).toList(),
            action = ExternalBroadcastIntents.ACTION_NEW_GLUCOSE,
            collection = "entries",
            extraName = ExternalBroadcastIntents.EXTRA_ENTRIES,
            serialize = { serialized += it; """{"id":$it}""" },
            send = {
                attempts += it
                if (attempts.size == 1) throw IllegalStateException("private failed payload")
                delivered += it
            },
            onFailure = failures::add
        )

        assertThat(attempts.map { JSONArray(it.payload).length() }).containsExactly(40, 5).inOrder()
        assertThat(delivered.flatMap(::payloadIds)).containsExactlyElementsIn(41..45).inOrder()
        assertThat(serialized).containsExactlyElementsIn(1..45).inOrder()
        assertThat(failures).containsExactly("External broadcast delivery failed")
    }

    @Test
    fun cancellationStopsTheEventWithoutReportingOrSendingLaterRecords() = runTest {
        val cancellation = CancellationException("stopped")
        val serialized = mutableListOf<Int>()
        val sent = mutableListOf<ExternalBroadcastPayload>()
        val failures = mutableListOf<String>()

        val failure = runCatching {
            ExternalBroadcastFormatter.emitObjects(
                records = listOf(1, 2),
                action = ExternalBroadcastIntents.ACTION_NEW_DEVICE_STATUS,
                collection = "devicestatus",
                extraName = ExternalBroadcastIntents.EXTRA_DEVICE_STATUS,
                serialize = { serialized += it; """{"id":$it}""" },
                send = { sent += it; throw cancellation },
                onFailure = failures::add
            )
        }.exceptionOrNull()

        assertThat(failure).isSameInstanceAs(cancellation)
        assertThat(serialized).containsExactly(1)
        assertThat(sent).hasSize(1)
        assertThat(failures).isEmpty()
    }

    private fun payloadIds(payload: ExternalBroadcastPayload): List<Int> {
        val array = JSONArray(payload.payload)
        return (0 until array.length()).map { array.getJSONObject(it).getInt("id") }
    }
}
