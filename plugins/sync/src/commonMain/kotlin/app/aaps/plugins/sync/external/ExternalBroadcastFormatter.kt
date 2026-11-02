package app.aaps.plugins.sync.external

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Formats only the supplied live event. Failed records and sends are never queued or retried. */
object ExternalBroadcastFormatter {

    suspend fun <T> emitArrays(
        records: List<T>,
        action: String,
        collection: String,
        extraName: String,
        serialize: suspend (T) -> String?,
        send: suspend (ExternalBroadcastPayload) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val batch = mutableListOf<String>()
        var payloadChars = 2 // Opening and closing array brackets.

        suspend fun flush() {
            if (batch.isEmpty()) return
            val payload = ExternalBroadcastPayload(action, collection, extraName, batch.joinToString(separator = ",", prefix = "[", postfix = "]"))
            batch.clear()
            payloadChars = 2
            sendOnce(payload, send, onFailure)
        }

        for (record in records) {
            currentCoroutineContext().ensureActive()
            val json = serializeRecord(record, serialize, onFailure) ?: continue
            if (json.length > ExternalBroadcastLimits.MAX_PAYLOAD_CHARS - 2) {
                onFailure("External broadcast record exceeds the payload limit")
                continue
            }
            val separatorChars = if (batch.isEmpty()) 0 else 1
            if (batch.size == ExternalBroadcastLimits.MAX_RECORDS || payloadChars + separatorChars + json.length > ExternalBroadcastLimits.MAX_PAYLOAD_CHARS) flush()
            if (batch.isNotEmpty()) payloadChars++
            batch += json
            payloadChars += json.length
        }
        flush()
    }

    suspend fun <T> emitObjects(
        records: List<T>,
        action: String,
        collection: String,
        extraName: String,
        serialize: suspend (T) -> String?,
        send: suspend (ExternalBroadcastPayload) -> Unit,
        onFailure: (String) -> Unit
    ) {
        for (record in records) {
            currentCoroutineContext().ensureActive()
            val json = serializeRecord(record, serialize, onFailure) ?: continue
            if (json.length > ExternalBroadcastLimits.MAX_PAYLOAD_CHARS) {
                onFailure("External broadcast record exceeds the payload limit")
                continue
            }
            sendOnce(ExternalBroadcastPayload(action, collection, extraName, json), send, onFailure)
        }
    }

    private suspend fun <T> serializeRecord(record: T, serialize: suspend (T) -> String?, onFailure: (String) -> Unit): String? =
        try {
            serialize(record).also {
                if (it == null) onFailure("External broadcast record cannot be serialized")
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            onFailure("External broadcast record cannot be serialized")
            null
        }

    private suspend fun sendOnce(payload: ExternalBroadcastPayload, send: suspend (ExternalBroadcastPayload) -> Unit, onFailure: (String) -> Unit) {
        currentCoroutineContext().ensureActive()
        try {
            send(payload)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            onFailure("External broadcast delivery failed")
        }
    }
}
