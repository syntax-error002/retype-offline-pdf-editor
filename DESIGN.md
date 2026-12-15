---
name: Retype
description: Edit a PDF in its own font, on the phone, offline. Built as an exam answer booklet.
colors:
  pen-ink: "#1C2F7A"
  pen-ink-deep: "#111E57"
  pen-ink-wash: "#E2E7F6"
  examiner-green: "#1B7A4B"
  margin-red: "#C8262E"
  pencil-amber: "#8F5400"
  booklet-rule: "#C9D6EA"
  booklet-white: "#F7F8F6"
  sheet-white: "#FFFFFF"
  desk-grey: "#DCE0E4"
  print-black: "#15181D"
  print-grey: "#545B66"
  field-outline: "#B4BCC8"
  fill-tint: "#F1F3F3"
  control-tint: "#E6E9EB"
  hint-slate: "#1C2027"
typography:
  display:
    fontFamily: "sans-serif-condensed (Roboto Condensed), sans-serif"
    fontSize: "32sp"
    fontWeight: 700
    lineHeight: "38sp"
    letterSpacing: "-0.3sp"
  headline:
    fontFamily: "sans-serif-condensed (Roboto Condensed), sans-serif"
    fontSize: "22sp"
    fontWeight: 700
    lineHeight: "28sp"
  headline-medium:
    fontFamily: "sans-serif-condensed (Roboto Condensed), sans-serif"
    fontSize: "26sp"
    fontWeight: 700
    lineHeight: "32sp"
    letterSpacing: "-0.1sp"
  title:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "22sp"
    letterSpacing: "0.1sp"
  title-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0.1sp"
  body-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0.15sp"
  body:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
    letterSpacing: "0.2sp"
  body-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
    letterSpacing: "0.3sp"
    fontFeature: "tnum"
  label:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0.1sp"
  label-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.4sp"
    fontFeature: "tnum"
  label-small:
    fontFamily: "sans-serif-condensed (Roboto Condensed), sans-serif"
    fontSize: "11sp"
    fontWeight: 700
    lineHeight: "14sp"
    letterSpacing: "0.8sp"
rounded:
  sheet: "2dp"
  field: "4dp"
  control: "6dp"
  panel-top: "10dp"
  none: "0dp"
spacing:
  xxs: "4dp"
  xs: "8dp"
  sm: "12dp"
  md: "16dp"
  lg: "20dp"
  xl: "24dp"
  margin-gutter: "76dp"
  row-min: "72dp"
components:
  button-primary:
    backgroundColor: "{colors.pen-ink}"
    textColor: "{colors.sheet-white}"
    typography: "{typography.label}"
    rounded: "{rounded.control}"
    height: "52dp"
    width: "132dp"
  button-primary-disabled:
    backgroundColor: "{colors.control-tint}"
    textColor: "{colors.print-grey}"
    rounded: "{rounded.control}"
    height: "52dp"
  button-dock-save:
    backgroundColor: "{colors.pen-ink}"
    textColor: "{colors.sheet-white}"
    typography: "{typography.label}"
    rounded: "{rounded.control}"
    padding: "0 16dp"
    height: "44dp"
  button-apply-anyway:
    backgroundColor: "{colors.sheet-white}"
    textColor: "{colors.margin-red}"
    typography: "{typography.label}"
    rounded: "{rounded.control}"
    height: "52dp"
  fab-open-pdf:
    backgroundColor: "{colors.pen-ink}"
    textColor: "{colors.sheet-white}"
    typography: "{typography.label}"
    rounded: "{rounded.control}"
  field-box:
    backgroundColor: "{colors.booklet-white}"
    textColor: "{colors.print-black}"
    typography: "{typography.label}"
    rounded: "{rounded.field}"
    padding: "12dp"
  fill-in-line:
    backgroundColor: "{colors.fill-tint}"
    textColor: "{colors.print-black}"
    typography: "{typography.body-large}"
    rounded: "{rounded.control}"
  search-line:
    backgroundColor: "{colors.booklet-white}"
    textColor: "{colors.print-black}"
    typography: "{typography.body-large}"
    rounded: "{rounded.none}"
  contents-row:
    backgroundColor: "{colors.booklet-white}"
    textColor: "{colors.print-black}"
    typography: "{typography.title}"
    padding: "12dp 16dp 12dp 0"
    height: "72dp"
  edit-panel:
    backgroundColor: "{colors.sheet-white}"
    textColor: "{colors.print-black}"
    rounded: "{rounded.panel-top}"
    padding: "16dp 20dp"
    width: "640dp"
  action-tile:
    backgroundColor: "{colors.control-tint}"
    textColor: "{colors.print-black}"
    typography: "{typography.label}"
    rounded: "{rounded.control}"
    padding: "14dp 0"
  action-tile-primary:
    backgroundColor: "{colors.pen-ink}"
    textColor: "{colors.sheet-white}"
    rounded: "{rounded.control}"
  mode-hint:
    backgroundColor: "{colors.hint-slate}"
    textColor: "{colors.booklet-white}"
    typography: "{typography.body-small}"
    rounded: "{rounded.field}"
    padding: "8dp 12dp"
---

# Design System: Retype

## Overview

**Creative North Star: "The Answer Booklet"**

Retype is the exam answer booklet a student already trusts: cool ruled paper, a red margin rule down the left, printed field boxes, and an examiner's mark that says whether the work matches. Every screen is a page of that booklet. The Library is its contents page, the editor is a sheet laid on a grey desk, and the edit panel is the examiner's slip that slides up over the sheet's lower edge.

The system is flat, hairline and functional. Rules are 1dp lines that separate rows or mark a gutter; they are never fills, textures or backgrounds. Colour is pen colour: blue-black ink is the only action colour, margin red marks the margin, errors and anything changed, and the examiner's green appears only on a verdict that the edit matches the original. Type is Roboto for everything read and operated, with a condensed printed cut for the booklet's printed headings. Numbers are tabular so page counts and sizes line up down the ruled rows.

Motion is physical and quiet. Spatial changes are critically damped springs, fades are short emphasized tweens, and press feedback is the ripple alone: paper does not squash.

**Key Characteristics:**
- Cool booklet white (#F7F8F6), not cream; sheets are pure white on a grey desk.
- Blue-black pen ink is the single action colour.
- A 1dp red margin rule at 76dp runs the full height of the Library's contents.
- 1dp pale-blue rules close every row.
- Corners nearly square: 2dp sheets, 4dp printed boxes, 6dp controls, 10dp only on the panel's top edge.
- Verdicts are drawn marks (a stroked tick, a margin note), never emoji or badges.

## Colors

The palette is pen on booklet paper: one ink for actions, one red for the margin and for changes, one green for the examiner's approval, and cool greys for print and paper.

### Primary
- **Blue-Black Pen Ink** (pen-ink): every action. Filled buttons, the Open PDF FAB, Save, the focused fill-in underline, the selected dock mode and its 2dp underline, field-box icons, the masthead wordmark. In dark theme it lifts to #AFC0FF.
- **Ink Deep** (pen-ink-deep): the pressed/deep end of the ink.
- **Ink Wash** (pen-ink-wash): primary container tint; selection fill is ink at 8% alpha.

### Secondary
- **Margin Red** (margin-red): the margin rule, the change count ("4 edits", "4 corrections"), blocking margin notes, destructive actions (Remove, Apply anyway) and the error role. Dark theme: #E0585E for the margin, #FF8A8A for error.

### Tertiary
- **Examiner's Green** (examiner-green): the verdict tick and "Matches the original", the saved check, and the on-device lock in Settings. Dark theme: #7FD3A2.
- **Pencil Amber** (pencil-amber): the soft query: the rule and glyphs of a non-blocking margin note.

### Neutral
- **Booklet White** (booklet-white): background and surface of every screen.
- **Sheet White** (sheet-white): the PDF page, page thumbnails, the edit panel, the edit dock.
- **Desk Grey** (desk-grey): the canvas the editor's pages sit on.
- **Booklet Rule** (booklet-rule): 1dp row rules and the outline-variant hairline under the top bar and above the dock.
- **Field Outline** (field-outline): the 1dp border of printed field boxes, the masthead's closing line, an unfocused fill-in underline.
- **Print Black** (print-black): body and title text.
- **Print Grey** (print-grey): supporting text, metadata, unselected dock modes.
- **Fill Tint** (fill-tint) and **Control Tint** (control-tint): the fill-in line's background and the neutral control surface (scale stepper, action tiles, locked-line notice).
- **Hint Slate** (hint-slate): the inverse surface behind mode hints and transient toasts.

### Named Rules
**The One Ink Rule.** Pen ink is the only colour that means "you can act here". Nothing else is filled with a chromatic colour.

**The Margin Red Rule.** Red is reserved for the margin rule, for errors and for changed state. A changed document carries its red change count until it is reopened.

**The Examiner's Tick Rule.** Green appears only when the verdict is "matches". It is never decoration and never a generic success colour for chrome.

## Typography

**Display Font:** the system condensed cut, `sans-serif-condensed` (Roboto Condensed on stock Android), bold
**Body Font:** Roboto (system default)
**Label/Mono Font:** Roboto Medium with tabular figures; condensed bold at 11sp for small printed tags

**Character:** Roboto does the work; the condensed bold cut plays the booklet's printed headings, so the masthead and section heads read as type set by the printer rather than written by the student.

### Hierarchy
- **Display** (700, 32sp, 38sp): the "Retype" masthead in pen ink. One per screen at most.
- **Headline** (700, 22sp, 28sp): the contents head ("Contents", "Matches", "No documents yet"). Headline-medium (700, 26sp) heads sheets ("Settings") and full-screen states.
- **Title** (500, 16sp, 22sp): document names in contents rows (two lines max) and the editor's top-bar title. Title-small (500, 14sp) heads verdicts and panel headers.
- **Body** (400, 14sp, 20sp): explanatory copy. Body-large (400, 16sp, 24sp) is the retype field, so the student's text reads at a writing size. Body-small (400, 12sp, tabular) carries row metadata ("6 pages · 812 KB · 25 min ago") and supporting lines.
- **Label** (500, 14sp): button and field-box labels. Label-medium (500, 12sp, tabular) carries counts: the contents tally, the red change count, dock mode labels. Label-small (condensed 700, 11sp, +0.8sp) marks page tags ("p.3") and compact chip labels.

### Named Rules
**The Tabular Facts Rule.** Every figure that sits in a column (pages, sizes, counts, page tags) uses tabular numerals so the ruled rows line up.

## Layout

The phone is held one-handed; layout is a single column of ruled rows. The Library scrolls as one list: masthead (20dp side inset, display wordmark, one line of body copy), a row of three equal field boxes at 16dp inset with 8dp gaps, a full-width 1dp closing line, then the contents. Contents rows reserve a 76dp left gutter; the page thumbnail (42dp wide, A-series 0.7071 aspect) sits centred in that gutter where a booklet puts the question number, the red margin rule runs on the gutter's right edge, and text starts 16dp past it. Rows are at least 72dp tall with 12dp vertical padding, closed by a 1dp rule. The list ends with 120dp of bottom padding to clear the FAB.

The editor is a 56dp flat top bar closed by a hairline, the page on the desk, and a 64dp docked footer: four equal mode tabs and Save at the right. Edit panels dock to the bottom, full width up to 640dp, with 20dp side and 16dp vertical padding. Rhythm runs on 4dp steps, most often 8, 10, 12, 16, 20 and 24dp.

## Elevation & Depth

Depth is paper on a desk, with one ply above it. Screens are flat booklet paper; separation comes from 1dp rules and outlines, not shadows. Shadows appear only where a sheet of paper physically sits on something, tinted with the paper-shadow colour (#1B2433 light, black dark).

### Shadow Vocabulary
- **Sheet on paper** (1dp elevation, paper-shadow tint, 2dp corners): Library page thumbnails.
- **Examiner's slip** (3dp elevation plus a 1dp booklet-rule border): the docked edit panel, the one ply that rises over the page.
- **Page on desk** (14dp elevation, paper-shadow tint, 3dp corners): the PDF page in the editor, which sits on the desk grey rather than on the booklet.

### Named Rules
**The One Ply Rule.** Elevation has one rank above the paper. A sheet sits on the paper; nothing floats on top of something that already floats.

## Shapes

Booklet corners are nearly square: a sheet is a sheet. Paper (thumbnails, pages) takes 2-3dp; printed boxes, page tags and hints take 4dp; operable controls (buttons, FAB, fill-in lines, tiles, menu rows) take 6dp; the bottom-docked panel softens only its top corners to 10dp. The search line is square (0dp), a fill-in line rather than a pill. Circles are kept for things that are physically round: pen-colour swatches (28dp) and the font-colour dot (12dp).

## Components

### Buttons
- **Shape:** gently squared (6dp).
- **Primary:** pen-ink fill, white label, 52dp tall in panels (Apply grows from 52dp to 132dp wide and collapses to a 52dp spinner while busy, on the spatial spring). The dock's Save is 44dp tall with 16dp side padding and reads "Share" until there is an edit.
- **Disabled:** on-surface at 12% fill with muted label.
- **Apply anyway:** outlined, margin-red label; appears only when Strict blocks an edit that breaks the format.
- **Text button (Remove):** margin red, with its delete icon.
- **FAB:** extended "Open PDF", pen ink, 6dp corners; collapses to the icon once the list scrolls.

### Chips
- **Style:** Material filter chip at 4dp corners ("Strict"); selected shows a check and control tint.

### Cards / Containers
- **Field box:** a printed box on the paper, 1dp field-outline border, 4dp corners, 12dp padding, a 22dp ink icon above a label. Three across, equal width.
- **Action tile:** control-tint block, 6dp corners, 14dp vertical padding, icon over label; the primary tile is pen ink, the danger tile uses a red label.
- **Edit panel:** sheet white, 10dp top corners, 3dp shadow, 1dp rule border, 640dp max width.

### Inputs / Fields
- **Fill-in line:** a booklet answer line: fill-tint background, 6dp top corners, field-outline underline that turns pen ink on focus. Body-large type.
- **Search line:** transparent and square, an underline only, leading search icon. Shown once the library holds more than four documents.

### Navigation
- **Editor top bar:** flat booklet-white header, back arrow, title over a label-medium line ("4 corrections" in margin red, "No corrections yet" in print grey), undo, redo, tools; a 1dp outline-variant hairline closes it.
- **Edit dock:** sheet white with a hairline above; four icon-over-label tabs in print grey; the selected tab turns pen ink and gains a 24 by 2dp ink underline (150ms tween).

### Contents Row (signature)
The Library's ruled row: thumbnail in the 76dp gutter, red margin rule, title (two lines max) over tabular metadata, and on the right the red change count when the document has edits. Long-press opens a bottom sheet of Open and Remove.

### Examiner's Verdict (signature)
Shown in the edit panel before anything is written. **Matches:** a stroked 20dp tick (2.4dp round-capped line) in examiner's green beside "Matches the original" (title-small, green) and a print-grey reason. **Breaks:** a margin note, a 1dp vertical rule in margin red (blocking) or pencil amber (query) with the heading and per-issue lines set 12dp beside it, each with a 14dp close or query glyph.

## Do's and Don'ts

### Do:
- **Do** keep pen ink (#1C2F7A) as the only filled action colour.
- **Do** draw rules at 1dp, as row separators and the 76dp margin gutter only.
- **Do** mark changed state in margin red with a tabular count ("4 edits") and keep it until the document is reopened.
- **Do** draw verdict marks as strokes on a canvas: a tick for a match, a margin rule for a note.
- **Do** use critically damped springs (damping 1.0, stiffness 420-900) for anything spatial and 150-180ms emphasized tweens for fades.
- **Do** keep corners at 2/4/6dp, softening to 10dp only on a panel's top edge.

### Don't:
- **Don't** fill areas with rules, ruled-paper textures or margin red; rules stay hairline and functional. (The pen-colour swatches are document data, not chrome.)
- **Don't** use green for anything but the "matches" verdict and the saved or on-device confirmation.
- **Don't** stack elevation: nothing floats on a surface that already floats.
- **Don't** squash or scale on press; the ripple is the press feedback.
- **Don't** set an icon on its own coloured bubble or badge; icons sit directly on the paper or inside the control they operate.
- **Don't** turn the search field into a pill; it is a fill-in line.
