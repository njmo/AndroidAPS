package app.aaps.plugins.sync.external.keys

import app.aaps.core.keys.interfaces.LongNonPreferenceKey

enum class ExternalBroadcastLongKey(
    override val key: String,
    override val defaultValue: Long,
    override val exportable: Boolean = true
) : LongNonPreferenceKey {

    GlucoseValueLastBroadcastId("external_broadcast_glucose_value_last_id", -1L),
    DeviceStatusLastBroadcastId("external_broadcast_device_status_last_id", -1L),
    BolusLastBroadcastId("external_broadcast_bolus_last_id", -1L),
    CarbsLastBroadcastId("external_broadcast_carbs_last_id", -1L),
    BolusCalculatorLastBroadcastId("external_broadcast_bolus_calculator_last_id", -1L),
    TemporaryTargetLastBroadcastId("external_broadcast_temporary_target_last_id", -1L),
    TherapyEventLastBroadcastId("external_broadcast_therapy_event_last_id", -1L),
    TemporaryBasalLastBroadcastId("external_broadcast_temporary_basal_last_id", -1L),
    ExtendedBolusLastBroadcastId("external_broadcast_extended_bolus_last_id", -1L),
    ProfileSwitchLastBroadcastId("external_broadcast_profile_switch_last_id", -1L),
    EffectiveProfileSwitchLastBroadcastId("external_broadcast_effective_profile_switch_last_id", -1L),
    RunningModeLastBroadcastId("external_broadcast_running_mode_last_id", -1L),
}
