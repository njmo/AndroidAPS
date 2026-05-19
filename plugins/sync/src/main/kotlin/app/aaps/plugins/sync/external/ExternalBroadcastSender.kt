package app.aaps.plugins.sync.external

import android.content.Context
import android.content.Intent
import android.os.Bundle
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalBroadcastSender @Inject constructor(
    private val context: Context
) {

    fun send(targets: List<ExternalBroadcastTarget>, payload: ExternalBroadcastPayload) {
        val intent = Intent(payload.action)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtras(
                Bundle().apply {
                    putString(ExternalBroadcastIntents.EXTRA_COLLECTION, payload.collection)
                    putString(ExternalBroadcastIntents.EXTRA_PAYLOAD, payload.payload)
                    putString(payload.extraName, payload.payload)
                }
            )
        targets.forEach { target ->
            context.sendBroadcast(target.applyTo(intent))
        }
    }
}
