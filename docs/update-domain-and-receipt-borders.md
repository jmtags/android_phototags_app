PhotoTags 0.2.93 (104)

The app already used www.phototags.app for update checks, but website version.json
supplied an apkUrl on the previous Vercel host. Metadata and the release skill's
default now use https://www.phototags.app/PhotoTags.apk. AppUpdateDownloadUrl also
maps stale PhotoTags-host links to the new HTTPS www host at parsing and opening,
preserving encoded paths/query values. Invalid/missing values use the current APK.

Receipt admin-template captured photos no longer receive the dashed inner border
from drawReceiptFrame. Empty-slot guides remain for template setup. Existing solid
frames, photo positioning, signature/sticker gestures and printer code are unchanged.

Validation: all 98 application tests and both builds passed. Website public/dist
APK hashes and version.json values match version 0.2.93 (104), with the new domain.
Website files are prepared locally; no online deployment was performed.
