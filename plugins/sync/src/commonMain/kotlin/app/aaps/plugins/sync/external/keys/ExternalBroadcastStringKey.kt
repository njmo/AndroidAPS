package app.aaps.plugins.sync.external.keys

import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.StringPreferenceKey
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.plugins.sync.SyncStrings

enum class ExternalBroadcastStringKey(
    override val key: String,
    override val defaultValue: String,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val dependency: BooleanPreferenceKey? = null,
    override val isPassword: Boolean = false,
    override val isPin: Boolean = false,
    override val platforms: Set<AppPlatform> = AppPlatform.ANDROID_ONLY
) : StringPreferenceKey {

    Receivers(
        "external_broadcast_receivers", "",
        title = SyncStrings.external_broadcast_receivers_title,
        summary = SyncStrings.external_broadcast_receivers_message,
        dependency = ExternalBroadcastBooleanKey.Enabled
    ),
}
