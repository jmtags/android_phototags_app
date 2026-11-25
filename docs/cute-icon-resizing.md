# Cute icon resizing

Version 0.2.75 increases the maximum cute icon size in Receiptbooth and
Photobooth from 36% to 100% of the layout's shorter side. Pinch outward on an
icon to enlarge it. Initial icon sizes and the minimum size stay the same.

The Admin layout editor and saved-template loading use the same maximum so
larger icons retain their size after saving and reopening a template.

Manual device checks:

1. In each booth mode, add a cute icon, pinch beyond its previous maximum, and
   verify it can grow to the layout's shorter side. Shrink, move, and rotate it.
2. Verify the finished preview and printed/digital output keep the chosen size.
3. In each Admin template editor, enlarge an icon beyond the old maximum, save,
   restart the app, and verify its size is retained.
4. Check portrait and landscape orientations, with both image and text icons.
