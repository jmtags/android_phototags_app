# Business photo gallery

Version 0.2.120 (131) adds finished-layout uploads for securely paired business
devices. In the website business portal, select Photo gallery, a device tab, then
a date folder. Files can be sorted by upload time and opened in the side preview.

Layouts remain online for seven days from upload. QR links still expire after
30 minutes. Individual camera captures and animated GIFs are not listed. Gallery
uploads also run when download QR is disabled, independently of printing and
local saving. Internet is required; failed uploads are not automatically retried.
Local copies remain available for recovery. Older QR uploads cannot be backfilled.

The website must first apply its additive migration
`supabase/migrations/202611300001_business_photo_gallery.sql`. No new app credential
is needed: uploads reuse the existing secure paired-device token. Older pairings
without a token need a fresh portal pairing code. PayMongo configuration or a
payment is not required. Business identity is derived by the server, and re-pairing
does not transfer the previous business's layouts.

If business association fails during a QR-enabled session, the app preserves the
existing anonymous QR flow. Gallery-only failures are logged without interrupting
local saving or printing. The existing storage cleanup job must remain enabled.
