# External Broadcast Sync

The External Broadcast sync plugin sends selected local AAPS data to explicitly configured Android broadcast receivers. It is intended for apps installed on the same device that need structured glucose, treatment, or device status data without using Nightscout or network sync.

## AAPS 4.0 compatibility

This plugin is ported from the custom AAPS 3.4.2.2 branch to the official AAPS 4.0.0 release. It uses the shared AAPS preference components, coroutine database API, and plugin registration. Android broadcast delivery remains Android-only.

Action names, extras, user settings, and payload formats remain compatible with the earlier plugin. Glucose uses the xDrip format, while treatments and device status reuse the existing Nightscout-style serializers. The plugin only exports data; it does not accept commands from receiver apps.

## User configuration

Enable the plugin from **Config Builder > Synchronization > External apps**.

The plugin is disabled by default. After enabling it, configure:

- **Receivers**: package names or explicit receiver components for the apps that should receive data.
- **Glucose**: sends xDrip-style glucose entry arrays.
- **Device status**: sends Nightscout-style device status objects.
- **Treatments**: sends Nightscout-style treatment arrays.

This is a live feed: a new database event sends its data to the configured receivers. Adding a receiver, enabling a collection or restarting AAPS sends nothing by itself. A receiver added later waits for the next data event. There is no history query, saved progress, replay or retry queue.

## Receiver configuration

Configure receivers in AAPS as package names or explicit component names. Entries can be separated with commas, spaces, tabs, or new lines.

Examples:

```text
com.example.receiver
com.example.receiver/.AapsBroadcastReceiver
com.example.receiver/com.example.receiver.AapsBroadcastReceiver
```

Package targets receive an intent scoped with `Intent.setPackage(packageName)`. Component targets receive an intent scoped with `Intent.setClassName(packageName, className)`.

Package-only targets must look like Android package names and contain at least one dot. Invalid receiver entries are ignored.

## Privacy model

The receiver list is an allowlist. AAPS sends broadcasts only to configured packages or components, not as implicit system-wide broadcasts.

The receiver setting stores only package/component names. Medical data is not stored in settings, but the broadcast payloads contain medical data and should only be enabled for trusted local apps.

Treatment data can include notes, complete profiles and pump identifiers. Device status can include pump state, suggested and enacted treatment, insulin on board and battery state. The existing serializers define the full field set; selecting a collection grants access to all of those fields.

The allowlist identifies packages, not signing certificates. Review it after restoring settings or uninstalling and replacing a receiver app. Sharing switches and receivers are included in settings exports.

Explicit destinations protect against unrelated apps receiving these broadcasts, but do not authenticate AAPS to the receiver. Another app can create the same public action and JSON extras. A receiver must authenticate the sender using an agreed mechanism, then validate the action and data before trusting it. A signature permission cannot be added on only one side when the apps have different signing keys. This plugin preserves the existing protocol and does not add sender authentication.

## Actions

| Collection | Action |
| --- | --- |
| Glucose | `app.aaps.intent.action.NEW_GLUCOSE` |
| Device status | `app.aaps.intent.action.NEW_DEVICE_STATUS` |
| Treatments | `app.aaps.intent.action.NEW_TREATMENTS` |

Each intent includes `Intent.FLAG_INCLUDE_STOPPED_PACKAGES`.

## Extras

All broadcasts include:

| Extra | Value |
| --- | --- |
| `collection` | `entries`, `devicestatus`, or `treatments` |
| `payload` | JSON payload as a string |

For compatibility with Nightscout-style receivers, each collection also gets a collection-specific extra with the same JSON string:

| Collection | Extra |
| --- | --- |
| Glucose | `entries` |
| Device status | `devicestatus` |
| Treatments | `treatments` |

## Payloads

Glucose payloads are JSON arrays of xDrip entry objects. Each entry has `device`, `mills` (Unix time in milliseconds), `isValid`, `mgdl`, and `direction`. The `entries` extra keeps its existing name for receiver compatibility.

Treatment payloads are JSON arrays of Nightscout treatment objects. The plugin includes bolus, carbs, bolus calculator results, temporary targets, therapy events, temporary basals, extended boluses, profile switches, effective profile switches, and running modes.

The earlier export rules are preserved: boluses and temporary basals need a pump ID, and priming boluses are excluded. Invalidations of eligible records are included.

Device status payloads are single Nightscout device status JSON objects. Device statuses are sent one object per broadcast.

## Trigger behavior

AAPS 4.0 provides the actual changed records through `PersistenceLayer.observeChanges(type)`:

- glucose records produce glucose broadcasts;
- bolus, carbs, calculator, target, therapy event, basal, extended bolus, profile and running mode records produce treatment broadcasts;
- device status records produce device status broadcasts, regardless of their Nightscout upload state.

The existing event flow has no replay. The plugin sends current record versions, including invalidations, and ignores historical copies with a reference ID. Updating an older record is a new event and can therefore produce a broadcast for that record. Each event captures its recipients before serialization; changes to sharing settings are checked again before each send.

## Delivery limits

Glucose and treatment batches contain at most 40 records and 12,000 UTF-16 code units of JSON, including the array wrapper. Device status uses one object with the same JSON size limit. Android intents are also measured, including both copies of the JSON extras and the destination, and rejected above 64 KiB. These limits reduce the risk of exhausting Android's shared Binder buffer; they cannot eliminate every system transport failure. See the [Android transaction size guidance](https://developer.android.com/reference/android/os/TransactionTooLargeException).

Each event is handled once. A failed send, oversized record or record that cannot be serialized is not replayed later. Other valid records and future events can still be sent. Failure logs identify the collection without payloads or exception messages.

Broadcasts do not provide an acknowledgement from the receiver. A successful Android call does not prove that a receiver exists or accepted, stored or displayed the data. Data emitted while the plugin or receiver is unavailable is not recovered. The existing database event flow also drops old buffered events if a consumer cannot keep up. Receivers should handle repeated updates to the same record. See the [Android broadcast guidance](https://developer.android.com/develop/background-work/background-tasks/broadcasts).

## Security review scope

The review compared this change with the official AAPS 4.0.0 tag. Pump drivers, dosing algorithms, objectives, safety constraints and database code are unchanged. The plugin uses existing read-only change observations and accepts no incoming commands.

The review checked explicit destinations, payload bounds, receiver changes during serialization, cancellation and failure isolation. Tests also cover the live-only contract: adding a receiver or restarting the plugin does not send old data. No cursor or configuration history is kept.

Remaining protocol risks are sender impersonation at an unauthenticated receiver, package replacement without certificate pinning, and best-effort delivery without acknowledgement. These are not resolved by passing tests or by explicit destination addressing. No adversarial APK was installed and no on-device penetration test was performed as part of this review.

## Receiver example

The following example only illustrates payload routing. Sender authentication and input validation must be implemented before calling these handlers.

```kotlin
class AapsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val collection = intent.getStringExtra("collection") ?: return
        val payload = intent.getStringExtra("payload") ?: return

        when (collection) {
            "entries" -> handleEntries(payload)
            "devicestatus" -> handleDeviceStatus(payload)
            "treatments" -> handleTreatments(payload)
        }
    }
}
```
