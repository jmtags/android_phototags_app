# Receiptbooth photo placement — 0.2.83 (94)

Step 2 (Sign or Decorate) supports dragging a captured photo directly in the
layout preview and pinching to zoom from 50–400%. There is no Adjust photos
button, modal, or Apply action. Each frame retains its own placement immediately.

The default Cute Icons tab allows photo gestures wherever a sticker is not hit.
Stickers and their delete controls take priority when touched. Signature mode
keeps one-finger drawing across the canvas; switch back to Cute Icons to drag
photos. The template, borders, Admin foreground artwork, signatures and stickers
remain fixed when a captured photo moves. Photos are clipped to their frames.
Zoom below 100% can expose white space to reveal more of the original picture.

Built-in designs and locked Admin layouts use the same geometry for the preview
and final receipt. The immutable print request captures the placements for
thermal output, local JPEG and downloaded JPEG. GIF retains its existing single
combined-frame format, so its crop differs from the multi-shot JPEG.

Switching tools, style or designs retains placements. Retaking pictures or
starting another session clears them. The decoration step must be enabled.
Photo filters are cached for the editor and released when it is detached.
Preview recomposition uses a 320-pixel receipt and is throttled to 70 ms while
dragging; placement state updates on every gesture. Superseded preview buffers
are left to Android's garbage collector to avoid recycling renderer references.

Geometry unit tests cover centered fill, moving a portrait within a two-shot
frame, zooming out, resolution independence and invalid/extreme inputs.
Device checks: drag/pinch separate frames in both orientations, verify foreground
artwork stays fixed, add/move stickers and sign, toggle styles/tools, compare
output with the preview, and verify reset on retake/new session.
