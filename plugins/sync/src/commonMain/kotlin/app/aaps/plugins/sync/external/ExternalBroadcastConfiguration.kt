package app.aaps.plugins.sync.external

import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.sync.external.keys.ExternalBroadcastBooleanKey
import app.aaps.plugins.sync.external.keys.ExternalBroadcastStringKey

data class ExternalBroadcastConfiguration(
    val enabled: Boolean,
    val glucose: Boolean,
    val treatments: Boolean,
    val deviceStatus: Boolean,
    val targets: List<ExternalBroadcastTarget>
) {

    companion object {

        fun read(preferences: Preferences): ExternalBroadcastConfiguration = ExternalBroadcastConfiguration(
            enabled = preferences.get(ExternalBroadcastBooleanKey.Enabled),
            glucose = preferences.get(ExternalBroadcastBooleanKey.Glucose),
            treatments = preferences.get(ExternalBroadcastBooleanKey.Treatments),
            deviceStatus = preferences.get(ExternalBroadcastBooleanKey.DeviceStatus),
            targets = ExternalBroadcastTarget.parse(preferences.get(ExternalBroadcastStringKey.Receivers))
        )
    }
}
