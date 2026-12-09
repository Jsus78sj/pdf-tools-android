# أدوات PDF (PDF Tools) for Android

Arabic-first, offline Android app (Kotlin, minSdk 24). No accounts, no internet needed for any tool.

## Features
- Viewer: zoom, text search, jump to page, remembers last page, bookmarks, copy page text, night reading mode, recent files and favorites, opens from Share and "Open with".
- Editor: pen, highlighter, text, images, finger signature (saved and reusable), eraser, undo. Annotations are saved as real PDF content (vector ink, real text for Latin; Arabic text and rotated pages use an image overlay).
- Merge, split/extract, organize pages (rotate, reorder, delete).
- Compress PDF (re-encodes images, shows before/after size).
- Images to PDF, PDF to images, document scanner (Google ML Kit, needs Google Play services), extract embedded images.
- Password protect and unlock (128-bit).
- OCR for Arabic and English with Tesseract (offline), produces a searchable PDF.
- Fill interactive PDF forms.
- Watermark, page numbers, crop margins.

## Build
Pushes to `main` build a debug APK on GitHub Actions and publish it as a release (`build-N` and `v1.0` for the latest).
Local: `gradle :app:assembleDebug` (JDK 17, Android SDK 34).

## Release signing
By default the APK is signed with the debug key. To sign with your own key, add these repository secrets:
`KEYSTORE_BASE64` (base64 of your .jks), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Then the workflow builds `assembleRelease` signed with it. Keep the keystore safe: a lost key means no updates for installed users.

## Third-party
PdfBox-Android, Tesseract4Android (+ tessdata_fast ara/eng, Apache-2.0), ML Kit Document Scanner, Material Components.
