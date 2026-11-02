package app.aaps.plugins.sync.external

import android.content.Context
import android.content.Intent
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExternalBroadcastSenderCompatibilityTest {

    @Test
    fun mixedReceiversGetSeparateExplicitIntents() {
        val context: Context = mock()
        val sender = ExternalBroadcastSender(context)
        val targets = ExternalBroadcastTarget.parse("com.example.first/.Receiver com.example.second com.example.third/.Listener")
        val payload = ExternalBroadcastPayload(ExternalBroadcastIntents.ACTION_NEW_GLUCOSE, "entries", ExternalBroadcastIntents.EXTRA_ENTRIES, "[]")

        sender.send(targets, payload)

        val captor = argumentCaptor<Intent>()
        verify(context, times(3)).sendBroadcast(captor.capture())
        val intents = captor.allValues
        assertThat(intents[0].component?.packageName).isEqualTo("com.example.first")
        assertThat(intents[0].component?.className).isEqualTo("com.example.first.Receiver")
        assertThat(intents[1].`package`).isEqualTo("com.example.second")
        assertThat(intents[1].component).isNull()
        assertThat(intents[2].component?.packageName).isEqualTo("com.example.third")
        assertThat(intents[2].component?.className).isEqualTo("com.example.third.Listener")
        assertThat(intents[0]).isNotSameInstanceAs(intents[1])
        assertThat(intents[1]).isNotSameInstanceAs(intents[2])
    }

    @Test
    fun everyCollectionKeepsTheLegacyActionAndExtras() {
        val context: Context = mock()
        val sender = ExternalBroadcastSender(context)
        val targets = listOf(ExternalBroadcastTarget("com.example.receiver"))
        val glucose = "[{\"mills\":1000,\"mgdl\":123.0}]"
        val treatments = "[{\"eventType\":\"Carb Correction\",\"carbs\":12.0}]"
        val deviceStatus = "{\"device\":\"test\",\"created_at\":\"2026-11-02T12:00:00Z\"}"

        sender.send(targets, ExternalBroadcastPayload(ExternalBroadcastIntents.ACTION_NEW_GLUCOSE, "entries", ExternalBroadcastIntents.EXTRA_ENTRIES, glucose))
        sender.send(targets, ExternalBroadcastPayload(ExternalBroadcastIntents.ACTION_NEW_TREATMENTS, "treatments", ExternalBroadcastIntents.EXTRA_TREATMENTS, treatments))
        sender.send(targets, ExternalBroadcastPayload(ExternalBroadcastIntents.ACTION_NEW_DEVICE_STATUS, "devicestatus", ExternalBroadcastIntents.EXTRA_DEVICE_STATUS, deviceStatus))

        val captor = argumentCaptor<Intent>()
        verify(context, times(3)).sendBroadcast(captor.capture())
        val expectedActions = listOf("app.aaps.intent.action.NEW_GLUCOSE", "app.aaps.intent.action.NEW_TREATMENTS", "app.aaps.intent.action.NEW_DEVICE_STATUS")
        val expectedCollections = listOf("entries", "treatments", "devicestatus")
        val expectedPayloads = listOf(glucose, treatments, deviceStatus)
        captor.allValues.forEachIndexed { index, intent ->
            assertThat(intent.action).isEqualTo(expectedActions[index])
            assertThat(intent.`package`).isEqualTo("com.example.receiver")
            assertThat(intent.flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES).isNotEqualTo(0)
            assertThat(intent.getStringExtra("collection")).isEqualTo(expectedCollections[index])
            assertThat(intent.getStringExtra("payload")).isEqualTo(expectedPayloads[index])
            assertThat(intent.getStringExtra(expectedCollections[index])).isEqualTo(expectedPayloads[index])
            assertThat(intent.extras?.keySet()).containsExactly("collection", "payload", expectedCollections[index])
        }
    }
}
