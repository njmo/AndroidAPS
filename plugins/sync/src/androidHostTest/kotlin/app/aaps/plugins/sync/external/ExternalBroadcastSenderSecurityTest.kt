package app.aaps.plugins.sync.external

import android.content.Context
import android.content.Intent
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExternalBroadcastSenderSecurityTest {

    private val context: Context = mock()
    private val sender = ExternalBroadcastSender(context)
    private val targets = listOf(ExternalBroadcastTarget("com.example.receiver"))

    @Test
    fun oversizedPayloadIsRejectedBeforeCallingAndroid() {
        val payload = glucosePayload("x".repeat(ExternalBroadcastLimits.MAX_PAYLOAD_CHARS + 1))

        assertFailsWith<IllegalArgumentException> { sender.send(targets, payload) }

        verifyNoInteractions(context)
    }

    @Test
    fun actualParcelLimitIncludesReceiverAndBothPayloadExtras() {
        val oversizedTarget = ExternalBroadcastTarget("com.example.receiver", "com.example." + "R".repeat(64 * 1024))

        assertFailsWith<IllegalArgumentException> { sender.send(listOf(oversizedTarget), glucosePayload("[]")) }

        verifyNoInteractions(context)
    }

    @Test
    fun emptyTargetsCannotBeReportedAsASuccessfulSend() {
        assertFailsWith<IllegalArgumentException> { sender.send(emptyList(), glucosePayload("[]")) }
        assertFailsWith<IllegalArgumentException> { sender.send(listOf(ExternalBroadcastTarget("")), glucosePayload("[]")) }

        verifyNoInteractions(context)
    }

    @Test
    fun senderFailureStillAttemptsOtherReceiversAndRemainsAFailure() {
        val targets = listOf(ExternalBroadcastTarget("com.example.first"), ExternalBroadcastTarget("com.example.second"))
        doAnswer { invocation ->
            if (invocation.getArgument<Intent>(0).`package` == "com.example.first") throw SecurityException("Rejected")
            null
        }.`when`(context).sendBroadcast(any())

        assertFailsWith<SecurityException> { sender.send(targets, glucosePayload("[]")) }

        val captor = argumentCaptor<Intent>()
        verify(context, times(2)).sendBroadcast(captor.capture())
        assertThat(captor.allValues.map { it.`package` }).containsExactly("com.example.first", "com.example.second").inOrder()
    }

    @Test
    fun revocationAfterFirstRecipientPreventsSendingToTheNextOne() {
        var allowed = true
        doAnswer {
            allowed = false
            null
        }.`when`(context).sendBroadcast(any())
        val targets = listOf(ExternalBroadcastTarget("com.example.first"), ExternalBroadcastTarget("com.example.second"))

        assertFailsWith<IllegalStateException> { sender.send(targets, glucosePayload("[]")) { allowed } }

        verify(context, times(1)).sendBroadcast(any())
    }

    private fun glucosePayload(json: String) =
        ExternalBroadcastPayload(ExternalBroadcastIntents.ACTION_NEW_GLUCOSE, "entries", ExternalBroadcastIntents.EXTRA_ENTRIES, json)
}
