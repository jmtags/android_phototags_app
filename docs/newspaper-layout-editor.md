# Newspaper Layout editor

Available in PhotoTags Android **0.2.119 (130)** under **Admin > Newspaper Layout**.

## Create a newspaper layout

1. Choose **New newspaper layout**, then choose a starting design: Daily Moment, Front Page, Wanted, or Everyday Icon.
2. Choose **1–4 photo frames**. Changing the count resets photo positions and keeps wording that still applies.
3. Drag a photo window to move it. Drag its lower-right corner to resize it. **Reset photo positions** restores the starting arrangement.
4. Expand **Newspaper wording** to edit the main titles, photo captions, the one-photo story columns, and the keepsake headline. A blank entry removes that wording. **Update preview** refreshes the editor; text changes are already included when saving a template or Admin settings.
5. Use **Preview finished A4 layout** to review the finished page. If Newspaper Booth is the configured session mode, **Print this A4 layout** prints an Admin sample through the existing A4 print pipeline.
6. Choose **Save as new template**, enter a name and optional event, and save Admin settings. Each saved layout has its own customer visibility checkbox.

Use **Edit**, then **Update [name]** to revise a saved layout. **Save as new template** makes a separate copy. Deletion and visibility changes follow the same Save/Cancel behavior as the other Admin template libraries. Saving Admin settings also preserves the current working layout for later editing, even if it has not been added to the customer collection.

## Customer flow

Visible saved newspaper layouts appear in **Event templates** on Newspaper Booth's first step. Their saved frame count determines the number of shots. Choosing one does not change the Admin working layout. The original four built-in designs remain selectable with their normal 1–4 frame choices.

The birth-date/Skip dialog still appears only after Start Camera. The selected layout and optional reading are combined in the newspaper preview, then used for the A4 print and downloadable page. Signature, cute icons, photo crop/pan/zoom, and color/black-and-white continue through the existing decoration flow.

## Layout rules

This editor creates variations of the four built-in newspaper styles. It edits wording and rectangular photo positions; it does not import arbitrary page backgrounds or move the editorial, zodiac, date, and signature sections. Photo frames, including their caption strips, stay inside the photo band and cannot overlap. The single-photo layout also protects its story column. This keeps titles, dates, the optional zodiac reading, and signature areas clear.

The paper remains A4 portrait, 2480 × 3508 at 300 dpi. Titles and captions shrink to fit their assigned widths. Custom story paragraphs wrap and shrink within their column; long unbroken words are wrapped without splitting Unicode characters. Theme branding continues to apply to PhotoTags wording, including editable mastheads.

All layout data is local to the device. The saved layout contains its base style, shot count, frames, and text edits. It contains no birth date, payment, camera, or printer settings. Customer selections are temporary; print requests capture the selected layout before background preparation. Other booth modes retain their current layouts and device paths.

Validation covers all four styles, 1–4 shots, all twelve zodiac readings plus Skip, branded and unbranded titles, storage round trips, collision/boundary checks, protected text, Unicode wrapping, and the original default designs. Host HTML renderings of the same page elements are generated for visual review; these are not Android UI screenshots. Native touch interaction and physical print acceptance testing require a connected device and printer.
