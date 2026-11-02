package app.aaps.plugins.sync.external

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.DS
import app.aaps.core.data.model.EB
import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.HasIDs
import app.aaps.core.data.model.PS
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TE
import app.aaps.core.data.model.TT
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Consumes each incoming change once. No history, cursors, retry queue or retained configuration. */
class ExternalBroadcastFeed(
    private val serializer: ExternalBroadcastSerializer,
    private val currentConfiguration: () -> ExternalBroadcastConfiguration,
    private val send: (List<ExternalBroadcastTarget>, ExternalBroadcastPayload, () -> Boolean) -> Unit,
    private val onFailure: (String) -> Unit
) {

    suspend fun glucose(records: List<GV>) = deliver(
        records, { it.glucose }, ExternalBroadcastIntents.ACTION_NEW_GLUCOSE, "entries", ExternalBroadcastIntents.EXTRA_ENTRIES,
        serialize = { serializer.serialize(it) }
    )

    suspend fun deviceStatus(records: List<DS>) = deliver(
        records, { it.deviceStatus }, ExternalBroadcastIntents.ACTION_NEW_DEVICE_STATUS, "devicestatus", ExternalBroadcastIntents.EXTRA_DEVICE_STATUS,
        objects = true, serialize = { serializer.serialize(it) }
    )

    suspend fun treatments(records: List<HasIDs>) = deliver(
        records, { it.treatments }, ExternalBroadcastIntents.ACTION_NEW_TREATMENTS, "treatments", ExternalBroadcastIntents.EXTRA_TREATMENTS,
        serialize = { serializeTreatment(it) }
    )

    private suspend fun <T : Any> deliver(
        records: List<T>,
        enabled: (ExternalBroadcastConfiguration) -> Boolean,
        action: String,
        collection: String,
        extraName: String,
        objects: Boolean = false,
        serialize: suspend (T) -> String?
    ) {
        val configuration = currentConfiguration()
        if (!configuration.enabled || configuration.targets.isEmpty() || !enabled(configuration)) return
        val context = currentCoroutineContext()
        val maySend = {
            context.ensureActive()
            currentConfiguration() == configuration
        }
        val currentRecords = records.filter { it !is HasIDs || (it.referenceId == null && isConfirmedTreatment(it)) }
        val deliverPayload: suspend (ExternalBroadcastPayload) -> Unit = { payload ->
            if (maySend()) send(configuration.targets, payload, maySend)
        }
        val failure: (String) -> Unit = { onFailure(collection) }
        if (objects) ExternalBroadcastFormatter.emitObjects(currentRecords, action, collection, extraName, serialize, deliverPayload, failure)
        else ExternalBroadcastFormatter.emitArrays(currentRecords, action, collection, extraName, serialize, deliverPayload, failure)
    }

    private fun isConfirmedTreatment(value: HasIDs): Boolean = when (value) {
        is BS -> value.ids.pumpId != null && value.type != BS.Type.PRIMING
        is TB -> value.ids.pumpId != null
        else  -> true
    }

    private suspend fun serializeTreatment(value: HasIDs): String? = when (value) {
        is BS  -> serializer.serialize(value)
        is CA  -> serializer.serialize(value)
        is BCR -> serializer.serialize(value)
        is TT  -> serializer.serialize(value)
        is TE  -> serializer.serialize(value)
        is TB  -> serializer.serialize(value)
        is EB  -> serializer.serialize(value)
        is PS  -> serializer.serialize(value)
        is EPS -> serializer.serialize(value)
        is RM  -> serializer.serialize(value)
        else   -> error("Unsupported external broadcast treatment")
    }
}
