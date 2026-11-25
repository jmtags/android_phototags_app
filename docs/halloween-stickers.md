# Halloween Stickers

PhotoTags 0.2.76 adds the 20 supplied Halloween illustrations as the
**Halloween Stickers** group in Receiptbooth and Photobooth, including the
Admin layout editors, portrait carousel, and landscape sticker palettes.
Admin and Quick Setup list the group in their existing visibility controls.

The group is enabled once on upgrade without changing other group selections.
Afterward, hiding it is remembered normally across app restarts.

Assets are stored in `app/src/main/res/drawable-nodpi/sticker_halloween_*.webp`.
The user-owned originals are unchanged. Project copies were optimized using
the asset-optimizer helper with maximum side 768, WebP quality 90, and alpha
preserved. The 20 source PNGs totaled 17,910,534 bytes; bundled WebPs total
1,742,980 bytes. All assets were checked for dimensions and transparency and
visually reviewed in `halloween-stickers-preview.jpg`.

Manual device checks:

1. Upgrade an existing installation and check Halloween Stickers appears while
   previously hidden groups remain hidden.
2. In both modes and both orientations, add Halloween stickers, resize, rotate,
   and move them; verify the finished preview and printed/digital output.
3. Add the stickers to saved Admin templates and reopen the app to verify them.
4. Hide the new group in Quick Setup, restart, and verify it stays hidden; show
   it again and verify the group returns.
