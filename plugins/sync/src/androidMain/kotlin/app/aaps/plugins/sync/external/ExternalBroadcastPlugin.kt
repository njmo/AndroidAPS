package app.aaps.plugins.sync.external

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Smartphone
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
import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginBaseWithPreferences
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.rx.collectResilient
import app.aaps.core.interfaces.sync.Sync
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.plugins.sync.SyncStrings
import app.aaps.plugins.sync.external.keys.ExternalBroadcastBooleanKey
import app.aaps.plugins.sync.external.keys.ExternalBroadcastStringKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntKey
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlin.reflect.KClass

@ContributesIntoMap(AppScope::class, binding = binding<PluginBase>())
@IntKey(365)
@SingleIn(AppScope::class)
@Inject
class ExternalBroadcastPlugin(
    aapsLogger: AAPSLogger,
    rh: TextResolver,
    preferences: Preferences,
    serializer: ExternalBroadcastSerializer,
    private val persistenceLayer: PersistenceLayer,
    sender: ExternalBroadcastSender,
    notificationManager: NotificationManager
) : Sync, PluginBaseWithPreferences(
    pluginDescription = PluginDescription()
        .mainType(PluginType.SYNC)
        .icon(Icons.Default.Smartphone)
        .pluginName(SyncStrings.external_broadcast)
        .description(SyncStrings.external_broadcast_description),
    ownPreferences = ExternalBroadcastBooleanKey.entries + ExternalBroadcastStringKey.entries,
    aapsLogger, rh, preferences, notificationManager
) {

    override val hasWritePermission: Boolean = true
    override val connected: Boolean = true
    override val status: String = ""

    private var scopeJob: Job? = null
    private val feed = ExternalBroadcastFeed(
        serializer = serializer,
        currentConfiguration = { ExternalBroadcastConfiguration.read(preferences) },
        send = { targets, payload, maySend -> sender.send(targets, payload, maySend) },
        onFailure = { collection -> aapsLogger.error(LTag.CORE, "External broadcast failed for $collection") }
    )

    override suspend fun onStart() {
        super.onStart()
        val job = SupervisorJob()
        scopeJob = job
        val scope = CoroutineScope(Dispatchers.IO + job)
        observe(GV::class, scope, feed::glucose)
        observe(DS::class, scope, feed::deviceStatus)
        observe(BS::class, scope, feed::treatments)
        observe(CA::class, scope, feed::treatments)
        observe(BCR::class, scope, feed::treatments)
        observe(TT::class, scope, feed::treatments)
        observe(TE::class, scope, feed::treatments)
        observe(TB::class, scope, feed::treatments)
        observe(EB::class, scope, feed::treatments)
        observe(PS::class, scope, feed::treatments)
        observe(EPS::class, scope, feed::treatments)
        observe(RM::class, scope, feed::treatments)
    }

    override suspend fun onStop() {
        scopeJob?.cancelAndJoin()
        scopeJob = null
        super.onStop()
    }

    override fun getPreferenceScreenContent() = PreferenceSubScreenDef(
        key = "external_broadcast_settings",
        title = SyncStrings.external_broadcast,
        items = listOf(
            ExternalBroadcastBooleanKey.Enabled,
            ExternalBroadcastStringKey.Receivers,
            ExternalBroadcastBooleanKey.Glucose,
            ExternalBroadcastBooleanKey.DeviceStatus,
            ExternalBroadcastBooleanKey.Treatments
        ),
        icon = pluginDescription.icon
    )

    private fun <T : Any> observe(type: KClass<T>, scope: CoroutineScope, onChanges: suspend (List<T>) -> Unit) {
        persistenceLayer.observeChanges(type)
            .collectResilient(scope, aapsLogger, LTag.CORE, start = CoroutineStart.UNDISPATCHED) { records -> onChanges(records) }
    }
}
