# Retype: an offline PDF editor for Android

Change text and images in a PDF without disturbing its layout. Everything runs on the device; the app has no internet permission.

## What it does
- **Retype text in place.** Tap a line and edit it. The engine removes only that line's glyphs from the page's content stream (the rest of the page keeps its exact positions) and writes the new text with the **original embedded font**, size, colour, spacing and text matrix. If the subset font is missing a letter, it falls back to the closest system font and tells you the match percentage.
- **Replace, remove or save images.** The new picture lands in the exact frame, including flips and rotations, using either *Fill* or *Fit*.
- **Add text** with a live preview. Choose Sans, Serif or Mono, bold, size and colour.
- **Page tools:** reorder, rotate and delete pages.
- **Unlimited undo and redo.** Every edit is an immutable snapshot (`v0.pdf` is always the untouched original).
- **Compare:** a before/after wipe slider with changed areas highlighted.
- **Save a copy, share, or replace the original file.**

## Architecture
| Layer | Files |
|---|---|
| PDF engine | `pdf/PageAnalyzer.kt` (glyph → operator mapping), `pdf/PdfSession.kt` (edits, snapshots), `pdf/Fonts.kt` (font encoding and fallback), `pdf/PageRenderer.kt` (PDFium via `PdfRenderer`) |
| Data | `data/Library.kt` (recent files, workspaces, settings) |
| UI | Jetpack Compose and Material 3: `ui/screens/*`, with motion tokens in `ui/theme/Motion.kt` |

Libraries: PdfBox-Android (Apache 2.0) and the platform `PdfRenderer`. No AGPL dependencies.

## Build
```
./gradlew assembleDebug
```
The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Known limits (v1)
- Edits work line by line; paragraph reflow isn't supported yet.
- Text inside form XObjects, Type 3 fonts and vertical writing is shown as locked.
- No complex-script shaping (for example Devanagari or Arabic) when falling back to a system font.
- Edits are saved as full snapshots, not incremental updates, so digital signatures are invalidated by an edit.
