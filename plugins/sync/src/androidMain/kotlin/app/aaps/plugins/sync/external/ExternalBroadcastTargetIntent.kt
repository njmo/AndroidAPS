package app.aaps.plugins.sync.external

import android.content.Intent

fun ExternalBroadcastTarget.applyTo(intent: Intent): Intent =
    Intent(intent).also { copy ->
        componentClassName?.let { copy.setClassName(packageName, it) } ?: copy.setPackage(packageName)
    }
