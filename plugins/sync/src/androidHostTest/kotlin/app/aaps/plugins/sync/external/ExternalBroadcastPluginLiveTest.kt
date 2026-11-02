package app.aaps.plugins.sync.external

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.DS
import app.aaps.core.data.model.EB
import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.PS
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TE
import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.sync.external.keys.ExternalBroadcastStringKey
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import kotlin.reflect.KClass

class ExternalBroadcastPluginLiveTest {

    private val persistence: PersistenceLayer = mock()
    private val preferences: Preferences = mock()
    private val serializer: ExternalBroadcastSerializer = mock()
    private val sender: ExternalBroadcastSender = mock()

    private fun plugin() = ExternalBroadcastPlugin(mock(), mock(), preferences, serializer, persistence, sender, mock())

    @Test
    fun startAndRestartSubscribeToAllTwelveLiveTypesWithoutQueryingHistory() = runBlocking {
        whenever(persistence.observeChanges(any<KClass<Any>>())).thenReturn(emptyFlow())
        val plugin = plugin()

        plugin.onStart()
        plugin.onStop()
        plugin.onStart()
        plugin.onStop()

        verify(persistence, times(2)).observeChanges(GV::class)
        verify(persistence, times(2)).observeChanges(DS::class)
        verify(persistence, times(2)).observeChanges(BS::class)
        verify(persistence, times(2)).observeChanges(CA::class)
        verify(persistence, times(2)).observeChanges(BCR::class)
        verify(persistence, times(2)).observeChanges(TT::class)
        verify(persistence, times(2)).observeChanges(TE::class)
        verify(persistence, times(2)).observeChanges(TB::class)
        verify(persistence, times(2)).observeChanges(EB::class)
        verify(persistence, times(2)).observeChanges(PS::class)
        verify(persistence, times(2)).observeChanges(EPS::class)
        verify(persistence, times(2)).observeChanges(RM::class)
        verifyNoMoreInteractions(persistence)
        verifyNoInteractions(sender, serializer)
    }

    @Test
    fun eventsFromBeforeStartOrWhileStoppedAreNotReplayed() = runBlocking {
        val changes = MutableSharedFlow<List<GV>>()
        whenever(persistence.observeChanges(any<KClass<Any>>())).thenReturn(emptyFlow())
        whenever(persistence.observeChanges(GV::class)).thenReturn(changes)
        whenever(preferences.get(any<BooleanPreferenceKey>())).thenReturn(true)
        whenever(preferences.get(ExternalBroadcastStringKey.Receivers)).thenReturn("com.example.receiver")
        val old = liveGlucose(1000L)
        val whileStopped = liveGlucose(2000L)
        val next = liveGlucose(3000L)
        whenever(serializer.serialize(next)).thenReturn("{\"mills\":3000}")
        val delivered = CompletableDeferred<ExternalBroadcastPayload>()
        doAnswer {
            delivered.complete(it.getArgument(1))
            null
        }.whenever(sender).send(any(), any(), any())
        val plugin = plugin()

        changes.emit(listOf(old))
        plugin.onStart()
        plugin.onStop()
        changes.emit(listOf(whileStopped))
        plugin.onStart()
        try {
            verifyNoInteractions(serializer, sender)
            changes.emit(listOf(next))
            val payload = withTimeout(5_000) { delivered.await() }
            assertThat(payload.payload).isEqualTo("[{\"mills\":3000}]")
        } finally {
            plugin.onStop()
        }

        verify(serializer).serialize(next)
        verifyNoMoreInteractions(serializer)
    }
}
