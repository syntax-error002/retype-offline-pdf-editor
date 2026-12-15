<div align="center">

<img src=".github/assets/banner.png" alt="Retype: edit any PDF in its own font. Fully offline, completely free, right on your phone." width="100%">

<br>

# Retype

**Edit any PDF in its own font.**<br>
Fully offline. Completely free. Right on your phone.

<br>

<a href="https://qgxhbwqxkwtwonbossxm.supabase.co/storage/v1/object/public/downloads/Retype.apk"><img src="https://img.shields.io/badge/Download-APK-24308f?style=for-the-badge&logo=android&logoColor=white" alt="Download the Retype APK"></a>
<a href="https://syntax-error002.github.io/retype-opensource--offlinePDFeditor/"><img src="https://img.shields.io/badge/Website-visit-111216?style=for-the-badge" alt="Retype website"></a>
<a href="https://github.com/syntax-error002/retype-offline-pdf-editor/stargazers"><img src="https://img.shields.io/github/stars/syntax-error002/retype-offline-pdf-editor?style=for-the-badge&logo=github&color=f5f5f1&labelColor=111216" alt="GitHub stars"></a>

<br>

![Version 1.7.0](https://img.shields.io/badge/version-1.7.0-24308f)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7f52ff?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?logo=jetpackcompose&logoColor=white)
![Works offline](https://img.shields.io/badge/works-100%25%20offline-111216)
![No internet permission](https://img.shields.io/badge/internet%20permission-none-5c5e66)

</div>

---

Most phone PDF editors drop a new text box on top of the page in a substitute font, and the edit is easy to spot. **Retype changes the text that is already in the PDF**, using the file's own embedded font, size, spacing and position, so the corrected page looks like it was always that way.

It runs entirely on your phone. The app has no internet permission, so your documents never leave the device.

> If Retype saves you a trip to the laptop, please consider giving this repo a ⭐. It helps other people find it.

## See it in action

<table>
  <tr>
    <td align="center" width="25%"><img src=".github/assets/retype.gif" alt="Retyping a heading in the original font" width="200"><br><sub><b>Retype a line</b></sub></td>
    <td align="center" width="25%"><img src=".github/assets/sign-stamp.gif" alt="Placing a signature and a dated Paid stamp" width="200"><br><sub><b>Sign and stamp</b></sub></td>
    <td align="center" width="25%"><img src=".github/assets/markup.gif" alt="Highlighting and underlining text" width="200"><br><sub><b>Mark up</b></sub></td>
    <td align="center" width="25%"><img src=".github/assets/find-replace.gif" alt="Find and replace across the document" width="200"><br><sub><b>Find and replace</b></sub></td>
  </tr>
</table>

## Why Retype

| | |
|---|---|
| **Keeps the original font** | Retype reads the font embedded in the PDF and writes your new words with it, at the same size, colour, spacing and position. |
| **Fully offline** | No internet permission, no account, no upload. Documents, fonts and edits stay on your device. |
| **Completely free** | Retyping, signing, stamps, markup, OCR and every page tool are free to use. |
| **Honest about fidelity** | Strict format checks every edit against the page's formatting and tells you before it changes the font, width or alignment. |

## Features

- **Retype any line or paragraph.** Tap a line and type. Longer edits can reflow across the lines of a paragraph, and *Replace an area* lets you box or lasso several lines and type once.
- **Strict format.** Warns you before an edit changes the font, width or alignment, for papers where the formatting must match exactly.
- **Images.** Replace, remove or save pictures. A new picture lands in the exact frame, including flips and rotations.
- **Sign and stamp.** Draw your signature once and place it anywhere. Stamps include Approved, Paid, Draft and more.
- **Mark up.** Highlight, underline, strike through, or draw with the pen and marker.
- **Find and replace.** Change a word everywhere in the document. Replacements keep each line's original font.
- **Real redaction.** Redacting removes the actual text and images from the file, not just covers them.
- **Smart fields.** Lists the dates, amounts, emails and links in a document so you can jump to one and edit it.
- **Scan to PDF with OCR.** Scan pages with the camera and make them searchable with on-device text recognition.
- **Compare with original.** Swipe between before and after. Every document keeps an untouched original and unlimited undo and redo.
- **Opens from anywhere.** Open PDFs from Files, Gmail, WhatsApp or any app's share menu.

## All 33 tools

| Group | Tools |
|---|---|
| **Edit** | Edit text · Edit images · Replace an area · Add text · Find & replace · Recognize text (OCR) · Smart fields |
| **Comment & mark up** | Highlight · Underline · Strikethrough · Pen · Marker |
| **Fill & sign** | Fill form · Sign · Stamp |
| **Organize pages** | Organize pages · Insert blank page · Duplicate page · Combine files · Extract pages · Page numbers · Watermark |
| **Protect & optimize** | Redact · Protect with password (AES-256) · Compress |
| **View & share** | Compare with original · Contents & go to page · Properties · Print · Pages as images · Read aloud · Export as text · Save or share |

## Download

<a href="https://qgxhbwqxkwtwonbossxm.supabase.co/storage/v1/object/public/downloads/Retype.apk"><img src="https://img.shields.io/badge/Download-Retype.apk-24308f?style=for-the-badge&logo=android&logoColor=white" alt="Download Retype.apk"></a>

1. Download **Retype.apk** on your Android phone (Android 8.0 or newer).
2. Open the file. If Android asks, allow your browser or file manager to install apps from this source.
3. Open Retype and pick a PDF, or try the built-in sample invoice.

Releases are also listed on the [Releases page](https://github.com/syntax-error002/retype-offline-pdf-editor/releases).

## Privacy

The manifest removes the `INTERNET` and `ACCESS_NETWORK_STATE` permissions, including the ones ML Kit would add, so the app cannot send your files anywhere. Text recognition uses ML Kit's bundled on-device model. Retype always edits a copy in its own workspace, so the file you opened stays as it was until you choose to replace it.

## How it works

1. **Analyse.** `PageAnalyzer` maps every glyph on the page to the content-stream operator that drew it and groups glyphs into lines and paragraphs.
2. **Retype.** `PdfSession` removes only the glyphs of the line you changed, so the rest of the page keeps its exact positions, then writes the new text with the original embedded font, size, colour, spacing and text matrix.
3. **Fall back gracefully.** If the font subset in the file is missing a letter you typed, `Fonts` picks the closest installed system font and tells you.
4. **Snapshot.** Every edit is saved as a new version (`v0.pdf` is always the untouched original), which powers undo, redo and Compare with original.
5. **Render.** Pages are drawn with Android's `PdfRenderer`.

## Tech stack

| Area | Built with |
|---|---|
| Language | Kotlin 2.3, Java 17 toolchain |
| UI | Jetpack Compose, Material 3, Material Icons Extended, SplashScreen |
| PDF editing | [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27 (Apache 2.0) |
| PDF rendering | Android `PdfRenderer` |
| OCR | ML Kit Text Recognition 16.0.0 (bundled Latin model) |
| Async | Kotlin Coroutines |
| Tests | JUnit 4, Robolectric, Compose UI test, AndroidX Test |
| Build | Gradle 8.13, Android Gradle Plugin 8.13, version catalog in `gradle/libs.versions.toml` |

**SDK levels:** min 26 (Android 8.0), target and compile 36. **ABIs:** `arm64-v8a` and `armeabi-v7a`.

## Build from source

**You need:** JDK 17 and the Android SDK with platform 36 (Android Studio installs both).

```bash
git clone https://github.com/syntax-error002/retype-offline-pdf-editor.git
cd retype-offline-pdf-editor

# Debug build
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# Install on a connected phone
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a smaller, minified build run `./gradlew assembleRelease`. It is written to `app/build/outputs/apk/release/`. The release build is currently signed with the debug key (see `app/build.gradle.kts`), so use your own signing config before publishing it anywhere.

### Tests

```bash
./gradlew test                  # JVM unit tests with Robolectric, no device needed
./gradlew connectedAndroidTest  # on-device tests: OCR, Strict format, text placement, tools
```

`DesignShots` and `DesignFrames` render app screens on your computer with Robolectric and save them to `app/build/design-shots/`.

## Project structure

```
app/src/main/java/studio/retype/
├── MainActivity.kt          entry point, handles PDFs opened from other apps
├── RetypeApplication.kt
├── data/Library.kt          recent files, workspaces, settings
├── pdf/                     the PDF engine
│   ├── PageAnalyzer.kt      glyph → content-stream operator mapping, lines and paragraphs
│   ├── PdfSession.kt        edits, tools and version snapshots
│   ├── Fonts.kt             font encoding and system-font fallback
│   ├── PageRenderer.kt      page drawing with PdfRenderer
│   ├── Ocr.kt               on-device text recognition
│   ├── Models.kt            text runs, images and page models
│   └── SampleDocument.kt    the built-in practice invoice
└── ui/
    ├── RetypeRoot.kt        navigation
    ├── AppViewModel.kt, EditorViewModel.kt
    ├── screens/             library, editor, tools, scan, compare, onboarding
    ├── components/          shared composables
    └── theme/               colours, type and motion tokens

app/src/test/          JVM tests and design screenshots
app/src/androidTest/   device tests
DESIGN.md              design system
PRODUCT.md             product brief
```

<p align="center"><img src="recordings/retype-library-motion.gif" alt="The Retype library screen" width="260"></p>

## Known limits

- Text inside reusable form objects and vertical writing are shown as locked and can't be retyped yet.
- Text recognised over a scanned page makes it searchable, but it can't be retyped in a font.
- Edits are saved as full snapshots rather than incremental updates, so an edit invalidates any digital signature already in the file.

## Contributing

Bug reports and ideas are welcome. [Open an issue](https://github.com/syntax-error002/retype-offline-pdf-editor/issues) with the steps to reproduce and, if you can, a sample PDF that shows the problem (remove anything private first).

Pull requests are welcome too. Please keep the one rule that matters most: **Retype never touches the network.** Changes that add network access or tracking won't be merged.

<div align="center">
<br>

**Like Retype? [Give it a star](https://github.com/syntax-error002/retype-offline-pdf-editor/stargazers) so more people can find it.**

[Website](https://syntax-error002.github.io/retype-opensource--offlinePDFeditor/) · [Download APK](https://qgxhbwqxkwtwonbossxm.supabase.co/storage/v1/object/public/downloads/Retype.apk) · [Report a bug](https://github.com/syntax-error002/retype-offline-pdf-editor/issues)

</div>
