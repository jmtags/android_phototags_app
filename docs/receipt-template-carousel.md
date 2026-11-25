Receipt template carousel — PhotoTags 0.2.87 (98)

Template selection updates the existing cards, footer and landscape preview instead
of rebuilding Step 1. Changing templates still clears photos and decorations as
before. The Admin-locked template flow continues directly to capture.

ReceiptTemplateCarousel keeps native drag handling but replaces native fling and
delayed scroll polling with one cancellable ease-out animator. A new touch cancels
settling immediately; there are no delayed selection callbacks. Release/tap commits
the target before animation so Start Camera always uses the selected template.
Symmetric measured gutters center both end cards, including narrow landscape panels.
Scaling/opacity use a small smooth range without vertical translation or animated
shadows. Previous/next buttons have 48dp targets and disable at the ends.

ReceiptCarouselMotionTest covers slow release, directional fast swipes, reversal,
edge clamping and responsive first/last centering. Device acceptance checks:

- Swipe all four templates slowly and quickly in portrait and landscape.
- Interrupt settling with a reverse swipe; confirm no later snap pulls backward.
- Tap neighboring cards and previous/next; confirm the landscape preview updates.
- Scroll vertically from a card and start capture immediately after selection.
- Return from capture; verify the selected template is centered without an entrance jump.
- Verify an Admin-locked template still skips this screen.

Physical touch smoothness requires testing on the kiosk; JVM tests do not measure FPS.
