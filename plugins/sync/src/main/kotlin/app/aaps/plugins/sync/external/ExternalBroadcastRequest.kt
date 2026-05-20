package app.aaps.plugins.sync.external

data class ExternalBroadcastRequest(
    val glucose: Boolean = false,
    val treatments: Boolean = false,
    val deviceStatus: Boolean = false
) {

    val isEmpty: Boolean
        get() = !glucose && !treatments && !deviceStatus

    fun merge(other: ExternalBroadcastRequest): ExternalBroadcastRequest =
        ExternalBroadcastRequest(
            glucose = glucose || other.glucose,
            treatments = treatments || other.treatments,
            deviceStatus = deviceStatus || other.deviceStatus
        )

    companion object {

        val Empty = ExternalBroadcastRequest()
    }
}
