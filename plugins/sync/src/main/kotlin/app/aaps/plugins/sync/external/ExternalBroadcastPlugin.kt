package app.aaps.plugins.sync.external

import android.content.Context
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.PluginBaseWithPreferences
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.rx.AapsSchedulers
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.events.Event
import app.aaps.core.interfaces.rx.events.EventDeviceStatusChange
import app.aaps.core.interfaces.rx.events.EventNewBG
import app.aaps.core.interfaces.rx.events.EventNewHistoryData
import app.aaps.core.interfaces.rx.events.EventPreferenceChange
import app.aaps.core.interfaces.rx.events.EventProfileSwitchChanged
import app.aaps.core.interfaces.rx.events.EventRunningModeChange
import app.aaps.core.interfaces.rx.events.EventTempTargetChange
import app.aaps.core.interfaces.rx.events.EventTherapyEventChange
import app.aaps.core.interfaces.sync.Sync
import app.aaps.core.interfaces.utils.fabric.FabricPrivacy
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.validators.DefaultEditTextValidator
import app.aaps.core.validators.preferences.AdaptiveStringPreference
import app.aaps.core.validators.preferences.AdaptiveSwitchPreference
import app.aaps.plugins.sync.R
import app.aaps.plugins.sync.external.keys.ExternalBroadcastBooleanKey
import app.aaps.plugins.sync.external.keys.ExternalBroadcastLongKey
import app.aaps.plugins.sync.external.keys.ExternalBroadcastStringKey
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.kotlin.plusAssign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalBroadcastPlugin @Inject constructor(
    aapsLogger: AAPSLogger,
    rh: ResourceHelper,
    preferences: Preferences,
    private val aapsSchedulers: AapsSchedulers,
    private val dataSelector: ExternalBroadcastDataSelector,
    private val fabricPrivacy: FabricPrivacy,
    private val rxBus: RxBus,
    private val sender: ExternalBroadcastSender
) : Sync, PluginBaseWithPreferences(
    pluginDescription = PluginDescription()
        .mainType(PluginType.SYNC)
        .pluginIcon(app.aaps.core.objects.R.drawable.ic_smartphone)
        .pluginName(R.string.external_broadcast)
        .shortName(R.string.external_broadcast_short)
        .description(R.string.external_broadcast_description)
        .preferencesId(PluginDescription.PREFERENCE_SCREEN),
    ownPreferences = listOf(
        ExternalBroadcastBooleanKey::class.java,
        ExternalBroadcastStringKey::class.java,
        ExternalBroadcastLongKey::class.java
    ),
    aapsLogger, rh, preferences
) {

    override val hasWritePermission: Boolean = true
    override val connected: Boolean = true
    override val status: String = ""

    private val disposable = CompositeDisposable()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val sync = Any()
    private var running = false
    private var pendingRequest = ExternalBroadcastRequest.Empty

    override fun onStart() {
        super.onStart()
        dataSelector.initializeCursorsToCurrent()
        disposable += rxBus
            .toObservable(EventNewBG::class.java)
            .observeOn(aapsSchedulers.io)
            .subscribe({ executeUpload(ExternalBroadcastRequest(glucose = true)) }, fabricPrivacy::logException)
        disposable += rxBus
            .toObservable(EventNewHistoryData::class.java)
            .observeOn(aapsSchedulers.io)
            .subscribe({ executeUpload(ExternalBroadcastRequest(glucose = true, treatments = true)) }, fabricPrivacy::logException)
        subscribeTreatmentChange(EventTempTargetChange::class.java)
        subscribeTreatmentChange(EventTherapyEventChange::class.java)
        subscribeTreatmentChange(EventProfileSwitchChanged::class.java)
        subscribeTreatmentChange(EventRunningModeChange::class.java)
        disposable += rxBus
            .toObservable(EventDeviceStatusChange::class.java)
            .observeOn(aapsSchedulers.io)
            .subscribe({ executeUpload(ExternalBroadcastRequest(deviceStatus = true)) }, fabricPrivacy::logException)
        disposable += rxBus
            .toObservable(EventPreferenceChange::class.java)
            .observeOn(aapsSchedulers.io)
            .subscribe({ onPreferenceChanged(it) }, fabricPrivacy::logException)
    }

    override fun onStop() {
        disposable.clear()
        super.onStop()
    }

    override fun addPreferenceScreen(preferenceManager: PreferenceManager, parent: PreferenceScreen, context: Context, requiredKey: String?) {
        if (requiredKey != null) return
        val category = PreferenceCategory(context)
        parent.addPreference(category)
        category.apply {
            key = "external_broadcast_settings"
            title = rh.gs(R.string.external_broadcast)
            initialExpandedChildrenCount = 0
            addPreference(AdaptiveSwitchPreference(ctx = context, booleanKey = ExternalBroadcastBooleanKey.Enabled, title = R.string.external_broadcast_enable_title))
            addPreference(
                AdaptiveStringPreference(
                    ctx = context,
                    stringKey = ExternalBroadcastStringKey.Receivers,
                    dialogMessage = R.string.external_broadcast_receivers_message,
                    summary = R.string.external_broadcast_receivers_summary,
                    title = R.string.external_broadcast_receivers_title,
                    validatorParams = DefaultEditTextValidator.Parameters(emptyAllowed = true)
                )
            )
            addPreference(AdaptiveSwitchPreference(ctx = context, booleanKey = ExternalBroadcastBooleanKey.Glucose, title = R.string.external_broadcast_glucose_title))
            addPreference(AdaptiveSwitchPreference(ctx = context, booleanKey = ExternalBroadcastBooleanKey.DeviceStatus, title = R.string.external_broadcast_device_status_title))
            addPreference(AdaptiveSwitchPreference(ctx = context, booleanKey = ExternalBroadcastBooleanKey.Treatments, title = R.string.external_broadcast_treatments_title))
        }
    }

    private fun executeUpload(request: ExternalBroadcastRequest) {
        scope.launch {
            synchronized(sync) {
                pendingRequest = pendingRequest.merge(request)
                if (running) return@launch
                running = true
            }
            while (true) {
                val nextRequest = synchronized(sync) {
                    if (pendingRequest.isEmpty) {
                        running = false
                        return@launch
                    }
                    pendingRequest.also { pendingRequest = ExternalBroadcastRequest.Empty }
                }
                try {
                    upload(nextRequest)
                } catch (exception: Exception) {
                    fabricPrivacy.logException(exception)
                }
            }
        }
    }

    private fun upload(request: ExternalBroadcastRequest) {
        val targets = targets()
        if (targets.isEmpty() || !preferences.get(ExternalBroadcastBooleanKey.Enabled)) return
        if (request.glucose && preferences.get(ExternalBroadcastBooleanKey.Glucose)) dataSelector.changedGlucosePayload()?.let { sender.send(targets, it) }
        if (request.treatments && preferences.get(ExternalBroadcastBooleanKey.Treatments)) dataSelector.changedTreatmentsPayload()?.let { sender.send(targets, it) }
        if (request.deviceStatus && preferences.get(ExternalBroadcastBooleanKey.DeviceStatus)) dataSelector.changedDeviceStatusPayloads().forEach { sender.send(targets, it) }
    }

    private fun onPreferenceChanged(event: EventPreferenceChange) {
        when (event.changedKey) {
            ExternalBroadcastBooleanKey.Enabled.key -> if (preferences.get(ExternalBroadcastBooleanKey.Enabled)) dataSelector.initializeCursorsToCurrent(force = true)
            ExternalBroadcastBooleanKey.Glucose.key -> if (preferences.get(ExternalBroadcastBooleanKey.Glucose)) dataSelector.initializeGlucoseCursor(force = true)
            ExternalBroadcastBooleanKey.DeviceStatus.key -> if (preferences.get(ExternalBroadcastBooleanKey.DeviceStatus)) dataSelector.initializeDeviceStatusCursor(force = true)
            ExternalBroadcastBooleanKey.Treatments.key -> if (preferences.get(ExternalBroadcastBooleanKey.Treatments)) dataSelector.initializeTreatmentCursors(force = true)
            ExternalBroadcastStringKey.Receivers.key -> if (preferences.get(ExternalBroadcastBooleanKey.Enabled) && targets().isNotEmpty()) dataSelector.initializeCursorsToCurrent(force = true)
        }
    }

    private fun targets(): List<ExternalBroadcastTarget> =
        ExternalBroadcastTarget.parse(preferences.get(ExternalBroadcastStringKey.Receivers))

    private fun <T : Event> subscribeTreatmentChange(eventClass: Class<T>) {
        disposable += rxBus
            .toObservable(eventClass)
            .observeOn(aapsSchedulers.io)
            .subscribe({ executeUpload(ExternalBroadcastRequest(treatments = true)) }, fabricPrivacy::logException)
    }
}
