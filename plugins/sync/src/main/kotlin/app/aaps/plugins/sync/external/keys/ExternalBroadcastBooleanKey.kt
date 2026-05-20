package app.aaps.plugins.sync.external.keys

import app.aaps.core.keys.interfaces.BooleanPreferenceKey

enum class ExternalBroadcastBooleanKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val calculatedDefaultValue: Boolean = false,
    override val defaultedBySM: Boolean = false,
    override val showInApsMode: Boolean = true,
    override val showInNsClientMode: Boolean = true,
    override val showInPumpControlMode: Boolean = true,
    override val dependency: BooleanPreferenceKey? = null,
    override val negativeDependency: BooleanPreferenceKey? = null,
    override val hideParentScreenIfHidden: Boolean = false,
    override val engineeringModeOnly: Boolean = false,
    override val exportable: Boolean = true
) : BooleanPreferenceKey {

    Enabled("external_broadcast_enabled", false),
    Glucose("external_broadcast_glucose", false, dependency = Enabled),
    DeviceStatus("external_broadcast_device_status", false, dependency = Enabled),
    Treatments("external_broadcast_treatments", false, dependency = Enabled),
}
