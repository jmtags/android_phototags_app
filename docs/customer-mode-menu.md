# Customer mode menu

The original menu below describes version 0.2.103. Version 0.2.104 adds a fourth
choice, [Newspaper Booth](newspaper-booth.md), while preserving saved visibility
for existing installations.

Start opens a choice of Photobooth, Receiptbooth and ID Photo when multiple modes
are enabled. A single enabled mode opens directly. All three are enabled by
default; Live Camera retains its existing Admin-selected workflow and is not a
customer menu option.

## Admin setup

1. Open Admin > Session > Customer Mode Menu and enable the customer choices.
   The last enabled mode cannot be disabled.
2. Under Configure Mode, select a mode and use its existing setup wizard or
   Print tab to configure that mode's printer.
3. Save Settings. Repeat for other modes. The existing setup wizard still saves
   automatically, including when switching its configuration mode.

Each mode saves printer model, USB/Bluetooth choice, Bluetooth device and quality,
color mode, paper, media, print speed, Epson placement/borderless options, color
adjustments and print orientation independently. Decoration-page and retake
settings also follow the selected mode. Existing mode-specific templates, prices,
ID options and receipt brightness/copies settings retain their existing storage.
Camera source, camera timer, kiosk orientation and branding remain shared.

Existing installations seed each mode's profile from the existing settings. The
upgrade does not automatically choose another printer or camera. Configure the
printer for each enabled mode before opening the kiosk to customers. Customer
choices load profiles in memory and do not rewrite the Admin's saved start mode.
Visibility and profile maps have a separate Admin settings snapshot. The
existing print-settings snapshot and payment-job identity format are unchanged.

## Flow and navigation

The chooser runs before the existing session entry function. The original entry
branches remain intact: Photobooth and ID Photo use their existing licensing and
payment gates; Receiptbooth keeps template selection, copy selection, locked
templates and its existing camera/payment order. No payment starts on the menu.
Each mode retains its capture, review, decoration, printing and download steps.
New Session returns to the branded landing page. Back from the chooser returns to
that landing page. Configuration changes restore the chooser without beginning a
session; repeated/hidden-mode selections are rejected outside the entry screen.

Printer drivers, USB/Bluetooth transport, camera implementations and payment
handlers are unchanged. Saved-photo reprints use the currently configured mode's
printer profile, as shown in Admin.

## Validation

Run `:app:testDebugUnitTest :app:assembleDebug`. Focused tests cover visibility
restoration, stable ordering, hidden/unknown modes, recovery from empty settings,
the final-mode guard, independent output profile storage and corrupt-profile
fallbacks. Compare the original session-entry body and device sources to the
saved pre-change baseline.

An Android device is needed to check customer UI and physical devices. Test:

- All three modes enabled, each pair enabled, and each mode enabled alone.
- Back, screen rotation, repeated taps and a new session after completion.
- Save settings, restart the app, and confirm hidden modes stay hidden.
- Photobooth with and without payment, template lock, decoration and signing.
- Receiptbooth with and without payment, multiple copies and template lock.
- ID Photo capture/gallery, layout, face adjustment and printing.
- Shared camera selection with different saved USB/Bluetooth printers per mode.

Test APK version: 0.2.103 (114). Website distribution is a separate step.

Validated locally: debug build and all 164 unit tests passed, including 12 new
menu/profile tests. APK signature and manifest version were verified. The
packaged DEX contains the final menu, printer profiles and separate Admin
snapshot. Of 42 existing application source files, only MainActivity.kt changed;
the other 41 match the baseline. The original session entry body, camera entry
methods, payment handlers, print snapshot and job identity were compared with
that baseline. No Android device was connected, so the UI and physical-device
checks above remain outstanding.

APK: `PhotoTags-0.2.103-customer-mode-menu-debug.apk`.
SHA-256: `624B82C7D4C72863EEA5812D461D916EC73B00321D6E27D691AC9EB86FC1FB6A`.
