# Saved event templates

PhotoTags Android 0.2.118 adds a device-local template library to Photobooth and Receipt Booth. Each mode has its own collection. The existing Admin working layout and built-in templates remain available.

Version 0.2.119 extends the library to Newspaper Booth through **Admin > Newspaper Layout**. See the [Newspaper Layout editor guide](newspaper-layout-editor.md) for its A4 frame and wording controls. Newspaper layouts do not require a Lock to Admin template toggle; visible saved entries appear alongside the built-in newspaper designs.

## Create and publish a template

1. Open Admin and the mode's Layout editor. Under **Saved event templates**, choose **New blank template**, or continue using the current layout. To preserve the existing Admin design in the library, save it before starting a blank one.
2. Use the existing background, frame, sticker and text tools below. Photobooth keeps its four-shot flow; Receipt Booth uses the saved layout's frame count.
3. Choose **Save as new template**, enter a template name and optionally an event name. This creates a separate entry without replacing earlier saved templates.
4. Enable the entry's visibility checkbox and turn off **Lock to Admin template** to offer the theme to customers. Some Receipt editor tools enable the lock automatically, so check it after designing.
5. Save Admin settings. Leaving Admin without saving discards library changes with the other settings.

To revise a saved design, choose **Edit**, make changes using the editor below, then choose **Update [name]**. The save dialog also edits the name and event. **Save as new template** duplicates the current design. **Delete** removes an entry after confirmation; save Admin settings to keep the deletion. Visibility can be changed without deleting a template. Event names label designs in the collection; select which designs are available using their visibility checkboxes.

## Customer selection

Photobooth event templates appear alongside the existing theme controls on the review/decorate screen, in portrait and landscape. Receipt event templates appear before capture on the receipt selection screen; their saved frame count determines how many photos are taken. Customers then use the existing preview, decoration, print and download flow. Returning to a built-in theme restores the original Admin layout. Choosing a receipt theme clears previous captures so photos cannot be reused with the wrong frame count.

When **Lock to Admin template** is enabled, the existing single locked-layout flow continues to apply. Customer selections are temporary and do not overwrite the Admin layout or library. The composed preview/print/download use the selected design through the existing print request snapshot. Camera, printer, price, payment, licensing and other mode settings are not part of saved themes.

## Local storage and limits

The library is bundled into the app's private preferences as versioned local data. Uploaded backgrounds are copied into private app storage when saved, so removing the original upload does not remove a saved theme. No network or account is required to create, select, or render themes. Uninstalling or clearing app data removes the library. There is no cross-device synchronization or export in this update.

Templates use the mode's currently configured paper size and orientation; use designs suited to that paper. The library supports up to 1,000 entries across both modes, with 80-character names and event labels. Removing a library entry does not erase its copied artwork immediately, because the current editor or an unsaved Admin snapshot may still reference it. Unreadable or future-version library data is preserved, and editing that library is disabled rather than silently overwriting it.

Validation includes library round trips, Unicode and long text, mode/visibility filtering, independent updates, snapshot preservation, and corrupt-data rejection. Native device interaction and physical printing require a connected Android device for acceptance testing.
