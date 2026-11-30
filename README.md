# PhotoTags for Android

PhotoTags provides Photobooth, Receipt Booth, Photo ID, and A4 Newspaper Booth experiences, with Admin configuration, camera capture, supported printer integrations, and photo downloads.

The current Android version is **0.2.120 (131)**. It preserves the reverted Photobooth and Receipt Booth layouts and the compact Newspaper Booth editor. Newspaper Booth uses a custom birth-date dialog with Year, Month, and Day dropdowns. Receipt Booth and Newspaper Booth can independently use the Branding business name on their built-in templates. Photobooth, Receipt Booth and Newspaper Booth support named, device-local event templates in customer theme selection. Admin now includes a Newspaper Layout editor for A4 photo positions and wording. Version 0.2.120 adds private business-gallery uploads of finished layouts from securely paired devices, including when QR downloads are disabled. Layouts stay online for seven days; QR links still expire after 30 minutes. Internet is required and failed uploads are not automatically retried. The website gallery migration must be applied before business uploads work. Version codes continue increasing so the preserved layouts can be distributed as updates.

## Project layout

- `app/src/main`: Android application code and bundled templates, stickers, and other resources.
- `app/src/test`: JVM unit tests.
- `docs`: feature notes, setup guidance, and user manuals.
- `scripts`: development and verification utilities.

The website and cross-platform Receipt Booth application are maintained separately.

## Build and test

Install Gradle 8.9, a compatible JDK (the current build uses JDK 21), and Android SDK platform/build tools 35. Configure `JAVA_HOME` and the local Android SDK path. See [build instructions](BUILD_APK.md).

```text
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --console=plain
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Local SDK settings, signing material, APKs, build output, and diagnostic logs are excluded from Git.

## Documentation

- [Quick setup](docs/quick-setup.md)
- [Newspaper Layout editor](docs/newspaper-layout-editor.md)
- [Saved event templates](docs/saved-event-templates.md)
- [Customer mode menu](docs/customer-mode-menu.md)
- [Receipt Booth template branding](docs/receipt-template-branding.md)
- [Newspaper Booth template branding](docs/newspaper-template-branding.md)
- [Newspaper Booth](docs/newspaper-booth.md)
- [Offline newspaper zodiac feature](docs/newspaper-zodiac/README.md)
- [Expanded user manual](docs/user-manual/PhotoTags_User_Manual_0.2.109_Expanded.pdf)
- [Settings quick reference](docs/user-manual/PhotoTags_Settings_Quick_Reference_0.2.109.pdf)

The manuals describe version 0.2.109; later Newspaper Booth changes are documented in the feature notes. Camera and printer behavior still requires validation on the relevant physical devices.
