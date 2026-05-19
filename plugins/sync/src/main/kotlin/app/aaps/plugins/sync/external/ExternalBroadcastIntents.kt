package app.aaps.plugins.sync.external

object ExternalBroadcastIntents {

    const val ACTION_NEW_GLUCOSE = "app.aaps.intent.action.NEW_GLUCOSE"
    const val ACTION_NEW_DEVICE_STATUS = "app.aaps.intent.action.NEW_DEVICE_STATUS"
    const val ACTION_NEW_TREATMENTS = "app.aaps.intent.action.NEW_TREATMENTS"

    const val EXTRA_COLLECTION = "collection"
    const val EXTRA_PAYLOAD = "payload"
    const val EXTRA_ENTRIES = "entries"
    const val EXTRA_DEVICE_STATUS = "devicestatus"
    const val EXTRA_TREATMENTS = "treatments"
}
