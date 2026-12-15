# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
Primary (inferred from the owner's own testing, not confirmed in an interview): college students on an Android phone who must change a word, a number, a name or a paragraph in a PDF — assignments, forms, certificates, invoices — without the result looking edited. They work one-handed, often in a hurry before a deadline, and a reviewer may inspect the output closely.

## Product Purpose
Retype edits the text already inside a PDF in its original embedded font, keeping position, size, spacing and justification, so an edit is indistinguishable from the original. Around that core it offers a full on-device PDF toolkit (markup, forms, signing, redaction, page tools, merge/split, scan & OCR). Success: the user changes what they needed and nobody can tell.

## Positioning
Retypes in the document's own font, re-uses the file's own glyph subsets, and checks every edit against the page's formatting (Strict format) before writing it — fully offline. Generic PDF editors overlay a new text box in a substitute font.

## Operating Context
- One PDF at a time, opened from the phone's files, share sheet or the in-app library.
- Typical session: open → tap a line → retype → check the format verdict → apply → export/share.
- Phone: vivo V2437, Android 16, 1080×2408; light and dark themes.

## Capabilities and Constraints
- Kotlin + Jetpack Compose, Material 3, minSdk 26.
- No internet permission, ever. Bundled ML Kit OCR with network permissions stripped.
- Engine: PdfBox-Android for editing, PdfRenderer for display; undo/redo version history per document.
- Features: text retype (line and paragraph reflow), Strict format checks, image replace, add text/images/signature, markup, redact, page organise, merge/split/compress/watermark, scan to PDF with OCR, compare with original.

## Brand Commitments
- Name: Retype.
- "100% on-device" is a true and binding claim.

## Evidence on Hand
No testimonials, user counts or reviews exist. Do not invent any.

## Product Principles
1. The document is the hero; chrome gets out of the way.
2. Tell the truth about fidelity: every edit shows whether it matches the original before it is written.
3. Nothing leaves the phone.
4. Fast one-handed use under deadline pressure.

## Accessibility & Inclusion
Touch targets ≥ 48 dp; text and states readable in both themes; never rely on colour alone for the format verdict. (Standard practice; no product-specific requirement was stated.)
