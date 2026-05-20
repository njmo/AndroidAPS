package app.aaps.plugins.sync.external

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.EB
import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.PS
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TE
import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.DecimalFormatter
import app.aaps.core.keys.interfaces.LongNonPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.sync.external.keys.ExternalBroadcastLongKey
import app.aaps.plugins.sync.nsclient.extensions.toJson
import app.aaps.plugins.sync.xdrip.extensions.toXdripJson
import io.reactivex.rxjava3.core.Maybe
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalBroadcastDataSelector @Inject constructor(
    private val preferences: Preferences,
    private val persistenceLayer: PersistenceLayer,
    private val dateUtil: DateUtil,
    private val decimalFormatter: DecimalFormatter,
    private val profileFunction: ProfileFunction,
    private val profileUtil: ProfileUtil
) {

    fun initializeCursorsToCurrent(force: Boolean = false) {
        initializeGlucoseCursor(force)
        initializeDeviceStatusCursor(force)
        initializeTreatmentCursors(force)
    }

    fun initializeGlucoseCursor(force: Boolean = false) {
        initializeCursor(ExternalBroadcastLongKey.GlucoseValueLastBroadcastId, persistenceLayer.getLastGlucoseValueId(), force)
    }

    fun initializeDeviceStatusCursor(force: Boolean = false) {
        initializeCursor(ExternalBroadcastLongKey.DeviceStatusLastBroadcastId, persistenceLayer.getLastDeviceStatusId(), force)
    }

    fun initializeTreatmentCursors(force: Boolean = false) {
        initializeCursor(ExternalBroadcastLongKey.BolusLastBroadcastId, persistenceLayer.getLastBolusId(), force)
        initializeCursor(ExternalBroadcastLongKey.CarbsLastBroadcastId, persistenceLayer.getLastCarbsId(), force)
        initializeCursor(ExternalBroadcastLongKey.BolusCalculatorLastBroadcastId, persistenceLayer.getLastBolusCalculatorResultId(), force)
        initializeCursor(ExternalBroadcastLongKey.TemporaryTargetLastBroadcastId, persistenceLayer.getLastTemporaryTargetId(), force)
        initializeCursor(ExternalBroadcastLongKey.TherapyEventLastBroadcastId, persistenceLayer.getLastTherapyEventId(), force)
        initializeCursor(ExternalBroadcastLongKey.TemporaryBasalLastBroadcastId, persistenceLayer.getLastTemporaryBasalId(), force)
        initializeCursor(ExternalBroadcastLongKey.ExtendedBolusLastBroadcastId, persistenceLayer.getLastExtendedBolusId(), force)
        initializeCursor(ExternalBroadcastLongKey.ProfileSwitchLastBroadcastId, persistenceLayer.getLastProfileSwitchId(), force)
        initializeCursor(ExternalBroadcastLongKey.EffectiveProfileSwitchLastBroadcastId, persistenceLayer.getLastEffectiveProfileSwitchId(), force)
        initializeCursor(ExternalBroadcastLongKey.RunningModeLastBroadcastId, persistenceLayer.getLastRunningModeId(), force)
    }

    fun changedGlucosePayload(): ExternalBroadcastPayload? {
        val array = JSONArray()
        var lastSynced = preferences.get(ExternalBroadcastLongKey.GlucoseValueLastBroadcastId)
        while (true) {
            val lastDbId = persistenceLayer.getLastGlucoseValueId() ?: 0L
            if (lastSynced > lastDbId) {
                lastSynced = 0
                preferences.put(ExternalBroadcastLongKey.GlucoseValueLastBroadcastId, lastSynced)
            }
            persistenceLayer.getNextSyncElementGlucoseValue(lastSynced).blockingGet()?.let { gv ->
                gv.first.toXdripJson().also { array.put(it) }
                lastSynced = gv.second.id
                preferences.put(ExternalBroadcastLongKey.GlucoseValueLastBroadcastId, lastSynced)
            } ?: break
        }
        return array.toPayload(ExternalBroadcastIntents.ACTION_NEW_GLUCOSE, "entries", ExternalBroadcastIntents.EXTRA_ENTRIES)
    }

    fun changedDeviceStatusPayloads(): List<ExternalBroadcastPayload> {
        val payloads = mutableListOf<ExternalBroadcastPayload>()
        var lastSynced = preferences.get(ExternalBroadcastLongKey.DeviceStatusLastBroadcastId)
        while (true) {
            val lastDbId = persistenceLayer.getLastDeviceStatusId() ?: 0L
            if (lastSynced > lastDbId) {
                lastSynced = 0
                preferences.put(ExternalBroadcastLongKey.DeviceStatusLastBroadcastId, lastSynced)
            }
            persistenceLayer.getNextDeviceStatusAfter(lastSynced).blockingGet()?.let { deviceStatus ->
                payloads += ExternalBroadcastPayload(
                    action = ExternalBroadcastIntents.ACTION_NEW_DEVICE_STATUS,
                    collection = "devicestatus",
                    extraName = ExternalBroadcastIntents.EXTRA_DEVICE_STATUS,
                    payload = deviceStatus.toJson(dateUtil).toString()
                )
                lastSynced = deviceStatus.id
                preferences.put(ExternalBroadcastLongKey.DeviceStatusLastBroadcastId, lastSynced)
            } ?: break
        }
        return payloads
    }

    fun changedTreatmentsPayload(): ExternalBroadcastPayload? {
        val array = JSONArray()
        processBoluses(array)
        processCarbs(array)
        processBolusCalculatorResults(array)
        processTemporaryTargets(array)
        processTherapyEvents(array)
        processTemporaryBasals(array)
        processExtendedBoluses(array)
        processProfileSwitches(array)
        processEffectiveProfileSwitches(array)
        processRunningModes(array)
        return array.toPayload(ExternalBroadcastIntents.ACTION_NEW_TREATMENTS, "treatments", ExternalBroadcastIntents.EXTRA_TREATMENTS)
    }

    private fun initializeCursor(key: LongNonPreferenceKey, lastId: Long?, force: Boolean) {
        if (force || preferences.get(key) == -1L) preferences.put(key, lastId ?: 0L)
    }

    private fun processBoluses(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.BolusLastBroadcastId, persistenceLayer::getLastBolusId, persistenceLayer::getNextSyncElementBolus, BS::id) {
            array.put(it.toJson(true, dateUtil))
        }

    private fun processCarbs(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.CarbsLastBroadcastId, persistenceLayer::getLastCarbsId, persistenceLayer::getNextSyncElementCarbs, CA::id) {
            array.put(it.toJson(true, dateUtil))
        }

    private fun processBolusCalculatorResults(array: JSONArray) =
        processPair(
            ExternalBroadcastLongKey.BolusCalculatorLastBroadcastId,
            persistenceLayer::getLastBolusCalculatorResultId,
            persistenceLayer::getNextSyncElementBolusCalculatorResult,
            BCR::id
        ) {
            array.put(it.toJson(true, dateUtil, profileUtil))
        }

    private fun processTemporaryTargets(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.TemporaryTargetLastBroadcastId, persistenceLayer::getLastTemporaryTargetId, persistenceLayer::getNextSyncElementTemporaryTarget, TT::id) {
            array.put(it.toJson(true, dateUtil, profileUtil))
        }

    private fun processTherapyEvents(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.TherapyEventLastBroadcastId, persistenceLayer::getLastTherapyEventId, persistenceLayer::getNextSyncElementTherapyEvent, TE::id) {
            array.put(it.toJson(true, dateUtil))
        }

    private fun processTemporaryBasals(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.TemporaryBasalLastBroadcastId, persistenceLayer::getLastTemporaryBasalId, persistenceLayer::getNextSyncElementTemporaryBasal, TB::id) {
            it.toJson(true, profileFunction.getProfile(it.timestamp), dateUtil)?.let(array::put)
        }

    private fun processExtendedBoluses(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.ExtendedBolusLastBroadcastId, persistenceLayer::getLastExtendedBolusId, persistenceLayer::getNextSyncElementExtendedBolus, EB::id) {
            it.toJson(true, profileFunction.getProfile(it.timestamp), dateUtil)?.let(array::put)
        }

    private fun processProfileSwitches(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.ProfileSwitchLastBroadcastId, persistenceLayer::getLastProfileSwitchId, persistenceLayer::getNextSyncElementProfileSwitch, PS::id) {
            array.put(it.toJson(true, dateUtil, decimalFormatter))
        }

    private fun processEffectiveProfileSwitches(array: JSONArray) =
        processPair(
            ExternalBroadcastLongKey.EffectiveProfileSwitchLastBroadcastId,
            persistenceLayer::getLastEffectiveProfileSwitchId,
            persistenceLayer::getNextSyncElementEffectiveProfileSwitch,
            EPS::id
        ) {
            array.put(it.toJson(true, dateUtil))
        }

    private fun processRunningModes(array: JSONArray) =
        processPair(ExternalBroadcastLongKey.RunningModeLastBroadcastId, persistenceLayer::getLastRunningModeId, persistenceLayer::getNextSyncElementRunningMode, RM::id) {
            array.put(it.toJson(true, dateUtil))
        }

    private fun <T : Any> processPair(
        key: LongNonPreferenceKey,
        lastId: () -> Long?,
        next: (Long) -> Maybe<Pair<T, T>>,
        id: (T) -> Long,
        add: (T) -> Unit
    ) {
        var lastSynced = preferences.get(key)
        while (true) {
            val lastDbId = lastId() ?: 0L
            if (lastSynced > lastDbId) {
                lastSynced = 0
                preferences.put(key, lastSynced)
            }
            next(lastSynced).blockingGet()?.let { pair ->
                add(pair.first)
                lastSynced = id(pair.second)
                preferences.put(key, lastSynced)
            } ?: break
        }
    }

    private fun JSONArray.toPayload(action: String, collection: String, extraName: String): ExternalBroadcastPayload? =
        if (length() == 0) null
        else ExternalBroadcastPayload(action = action, collection = collection, extraName = extraName, payload = toString())
}
