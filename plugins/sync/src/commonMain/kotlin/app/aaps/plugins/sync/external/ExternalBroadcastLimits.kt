package app.aaps.plugins.sync.external

/** The sender also checks the complete Android parcel, including both compatibility extras. */
object ExternalBroadcastLimits {

    const val MAX_PAYLOAD_CHARS = 12_000
    const val MAX_RECORDS = 40
}
