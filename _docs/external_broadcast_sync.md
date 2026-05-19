# External Broadcast Sync

The External Broadcast sync plugin sends selected local AAPS data to explicitly configured Android broadcast receivers. It is intended for apps installed on the same device that need structured glucose, treatment, or device status data without using Nightscout or network sync.

## User configuration

Enable the plugin from **Config Builder > Synchronization > External apps**.

The plugin is disabled by default. After enabling it, configure:

- **Receivers**: package names or explicit receiver components for the apps that should receive data.
- **Glucose**: sends Nightscout-style glucose entry arrays.
- **Device status**: sends Nightscout-style device status objects.
- **Treatments**: sends Nightscout-style treatment arrays.

No historical backlog is sent when the plugin or a data collection is enabled. AAPS initializes the cursor for the selected collection to the current local database state and only broadcasts new changes after that point.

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

Glucose payloads are JSON arrays of Nightscout entry objects.

Treatment payloads are JSON arrays of Nightscout treatment objects. The plugin includes bolus, carbs, bolus calculator results, temporary targets, therapy events, temporary basals, extended boluses, profile switches, effective profile switches, and running modes.

Device status payloads are single Nightscout device status JSON objects. Device statuses are sent one object per broadcast.

## Trigger behavior

AAPS checks for new data after local events:

- glucose changes after `EventNewBG` and `EventNewHistoryData`;
- treatment changes after `EventNewHistoryData` and direct treatment events such as temporary target, therapy event, profile switch, and running mode changes;
- device status changes after `EventDeviceStatusChange`.

If multiple events arrive while a broadcast pass is already running, the plugin merges the requested collections and runs one more pass after the current one finishes.

## Receiver example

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
