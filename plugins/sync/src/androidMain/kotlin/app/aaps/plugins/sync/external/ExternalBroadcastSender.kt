package app.aaps.plugins.sync.external

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException

@SingleIn(AppScope::class)
@Inject
class ExternalBroadcastSender(
    private val context: Context
) {

    fun send(targets: List<ExternalBroadcastTarget>, payload: ExternalBroadcastPayload, maySend: () -> Boolean = { true }) {
        require(targets.isNotEmpty()) { "External broadcast requires an explicit receiver" }
        require(payload.payload.length <= ExternalBroadcastLimits.MAX_PAYLOAD_CHARS) { "External broadcast payload is too large" }
        val intent = Intent(payload.action)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtras(
                Bundle().apply {
                    putString(ExternalBroadcastIntents.EXTRA_COLLECTION, payload.collection)
                    putString(ExternalBroadcastIntents.EXTRA_PAYLOAD, payload.payload)
                    putString(payload.extraName, payload.payload)
                }
            )
        val intents = targets.map { target ->
            require(target.packageName.isNotBlank()) { "External broadcast requires an explicit package" }
            target.applyTo(intent).also { scopedIntent ->
                val parcel = Parcel.obtain()
                try {
                    scopedIntent.writeToParcel(parcel, 0)
                    require(parcel.dataSize() <= 64 * 1024) { "External broadcast intent is too large" }
                } finally {
                    parcel.recycle()
                }
            }
        }
        var failure: Exception? = null
        intents.forEach { scopedIntent ->
            check(maySend()) { "External broadcast settings changed" }
            try {
                context.sendBroadcast(scopedIntent)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (failure == null) failure = exception
            }
        }
        failure?.let { throw it }
    }
}
