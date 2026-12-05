# PrintStudio

PrintStudio is an Android app for USB OTG printing, physical flatbed scanning, PDF page editing and basic image editing.

## Core design

The app is built from the public [Free Print](https://github.com/Crescentric-Labs/freeprint) Android project. Its native USB/IP-over-USB printing path and eSCL scanner implementation are retained. The editor is an additional offline-first module using Android's built-in PDF and bitmap APIs.

### Included

- USB OTG print and flatbed scan inherited from Free Print.
- PDF/image import, combine into PDF, page reorder, rotate, remove and export.
- Image rotate, centre crop, grayscale, brightness and JPEG export.
- Exported PDFs appear in **Downloads/PrintStudio**; edited images appear in **Pictures/PrintStudio** on Android 10+.
- No cloud account or network permission is added by the editor.

### Build

A GitHub Actions workflow builds the debug APK from the pinned upstream Free Print source and this repository's overlay. On each successful run, open the workflow run's Artifacts section and download **PrintStudio-debug-apk**.

The debug APK is signed with the standard Android debug key and is intended for installation/testing. It is not a Play Store release build.

## Upstream source and license

- Upstream project: https://github.com/Crescentric-Labs/freeprint
- Upstream license: GPL-3.0-only.
- Vendored libusb: LGPL-2.1-or-later.
- PrintStudio is a derivative work and is distributed under GPL-3.0. The upstream source's license files and copyright notices are preserved in the build tree.
- The upstream project name, original authorship, copyright notices and licensing are not claimed by PrintStudio.
