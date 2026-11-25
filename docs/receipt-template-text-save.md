Receipt Layout text save - PhotoTags 0.2.94 (105)

The built-in receipt text inputs previously wrote to the Admin draft only when
Apply Text was pressed. The main Save button persisted the older override map
and refreshed the screen, losing unapplied text from the input views.

Each input now updates the existing receiptboothTemplateTextOverrides draft
through ReceiptTemplateTextEdits as the user types. Main Save, Save-and-exit,
tab changes and screen refreshes therefore use the current wording without
requiring Apply Text first. Apply Text remains a preview refresh. Actual disk
persistence still happens through the existing Admin save flow, preserving Cancel
and the saved Admin snapshot behavior.

The first real text change records the pre-edit receipt layout for Undo, once per
panel edit batch rather than per keystroke. Empty strings remain explicit overrides
so a deliberately removed line does not revert to the built-in wording. Keys stay
namespaced by design, and the existing JSON preference format is unchanged.
Listeners are installed after initial field setup; callbacks from detached views
are ignored so a replaced form cannot overwrite Reset or Undo results.

ReceiptTemplateTextEditsTest covers immediate Save without Apply, explicit blanks,
per-design isolation, pre-edit Undo state, unchanged defaults, immutable saved
snapshots and multiline punctuation. Existing printer/camera/layout rendering
implementations are unchanged.

Manual acceptance on the kiosk:
- Select a built-in design, edit multiple text fields, then press Save directly.
- Confirm both the refreshed inputs and receipt preview retain the edits.
- Leave Admin, reopen Receipt Layout, and restart the app to check reload.
- Switch designs and back; confirm each design retains its own wording.
- Clear a field and Save; confirm that line stays absent.
- Verify Apply Text, Reset Text, Undo/Redo and cancelling unsaved Admin edits.

Validation: Android build succeeded, all 105 JVM tests passed, version metadata
and APK ZIP integrity verified. On-device UI acceptance has not been performed.
