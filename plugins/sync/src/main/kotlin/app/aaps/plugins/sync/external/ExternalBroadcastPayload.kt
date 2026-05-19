package app.aaps.plugins.sync.external

data class ExternalBroadcastPayload(
    val action: String,
    val collection: String,
    val extraName: String,
    val payload: String
)
