# Website Codex Prompt: Animated GIF QR Downloads

Update the PhotoTags website project at `C:\codes\Android_PHOTOTAGS_WEBSITE` so one QR download code can provide both the existing finished JPEG and an optional animated GIF uploaded by the Android app.

The Android app now calls `POST /api/upload` with JSON like:

```json
{
  "contentType": "image/jpeg",
  "includeGif": true
}
```

When `includeGif` is true, keep all current response fields and also return:

```json
{
  "gifFilePath": "captures/2026/10/13/CODE.gif",
  "gifContentType": "image/gif",
  "signedGifUploadUrl": "https://..."
}
```

When `includeGif` is false, omit those GIF fields or return empty values. Preserve backward compatibility for installed app versions that only send `contentType` and only upload a JPEG.

Requirements:

1. Add `image/gif` to the private `photobooth-downloads` bucket MIME types while preserving the 15 MB per-file limit.
2. Add a nullable `gif_file_path` column to `public.photo_downloads`. Create a new numbered Supabase migration and update `supabase/one_time_supabase_setup.sql` to match.
3. Update `api/upload.js` so a single request creates the JPEG slot and, when requested, a GIF slot under the same code and expiry. Store both paths in the same database row. Keep the existing rate limit as one request per session.
4. Update `api/download.js` to return the existing JPEG fields unchanged plus `gifAvailable`, `gifSignedUrl`, and `gifDownloadUrl` when the GIF exists. The GIF download filename should be `phototags-{code}.gif`. Treat a missing optional GIF object as JPEG-only instead of failing the entire page.
5. Update the `/download/{code}` page to show the animated GIF preview when available and provide two clear actions: `Download Photo` and `Download GIF`. Keep the JPEG preview/download behavior for older and single-photo sessions. Make the layout responsive on phones.
6. Update expiry cleanup so both `file_path` and `gif_file_path` objects are removed. Do not leave expired GIF files in Storage.
7. Update `docs/photo-download-flow.md` with the new request/response fields and fallback behavior.
8. Keep the bucket private, use server-created short-lived signed URLs, and never expose the Supabase service role key to browser or Android code.
9. Add or update focused API tests for JPEG-only, JPEG+GIF, expired, missing-GIF, and invalid-code cases. Run the website build and relevant tests.

The Android implementation is intentionally backward compatible: if `signedGifUploadUrl` is absent, it uploads the JPEG and still shows the normal QR code. Do not rename or remove the existing `signedUploadUrl`, `signedUrl`, or `downloadUrl` fields.
