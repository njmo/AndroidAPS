package app.aaps.plugins.sync.external.keys

import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.plugins.sync.SyncStrings

enum class ExternalBroadcastBooleanKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val title: TextRef,
    override val dependency: BooleanPreferenceKey? = null,
    override val platforms: Set<AppPlatform> = AppPlatform.ANDROID_ONLY
) : BooleanPreferenceKey {

    Enabled("external_broadcast_enabled", false, title = SyncStrings.external_broadcast_enable_title),
    Glucose("external_broadcast_glucose", false, title = SyncStrings.external_broadcast_glucose_title, dependency = Enabled),
    DeviceStatus("external_broadcast_device_status", false, title = SyncStrings.external_broadcast_device_status_title, dependency = Enabled),
    Treatments("external_broadcast_treatments", false, title = SyncStrings.external_broadcast_treatments_title, dependency = Enabled),
}
