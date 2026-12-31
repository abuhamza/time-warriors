---
name: TimewGUI
description: Desktop GUI for Timewarrior that shows tracked time and an overtime balance people can check.
colors:
  bgPrimary: "#E3F1F5"
  bgSecondary: "#F4FAFC"
  bgTertiary: "#C9E0E7"
  border: "#9DC1CC"
  textPrimary: "#0B2E3A"
  textSecondary: "#2E5564"
  textTertiary: "#41636F"
  accent: "#A3155F"
  onAccent: "#FFFFFF"
  selected: "#0B3A4A"
  onSelected: "#FFFFFF"
  accentText: "#A3155F"
  success: "#1E6B52"
  destructive: "#B3261E"
  onDestructive: "#FFFFFF"
  warning: "#A3155F"
  cardSurface: "#FFFFFF"
  textOnCardPrimary: "#0B2E3A"
  textOnCardSecondary: "#2E5564"
  textOnCardTertiary: "#41636F"
  borderOnCard: "#B9D5DD"
  accentOnCard: "#A3155F"
  successOnCard: "#1E6B52"
  destructiveOnCard: "#B3261E"
  warningOnCard: "#A3155F"
  rail: "#0B3A4A"
  railText: "#CFE6EC"
  railTitle: "#FFFFFF"
  railSelected: "#E3F1F5"
  onRailSelected: "#0B3A4A"
  balanceAbove: "#6FC1D6"
  balanceBelow: "#E9A8CB"
  balanceLine: "#0B3A4A"
  tag1: "#1F7A8C"
  tag2: "#66751F"
  tag3: "#9A6200"
  tag4: "#6C4AB0"
  tag5: "#AD4A2C"
  tag6: "#2E7D4F"
  tag7: "#3A62A8"
  tag8: "#75505F"
  onTag: "#FFFFFF"
typography:
  figure:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "48sp"
    fontWeight: 700
    lineHeight: "52sp"
    letterSpacing: "-0.02em"
  displaySmall:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "24sp"
    fontWeight: 700
    lineHeight: "30sp"
  headlineMedium:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "20sp"
    fontWeight: 700
    lineHeight: "26sp"
  titleLarge:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "17sp"
    fontWeight: 700
    lineHeight: "22sp"
  titleMedium:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "15sp"
    fontWeight: 700
    lineHeight: "20sp"
  bodyLarge:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "15sp"
    fontWeight: 400
    lineHeight: "21sp"
  bodyMedium:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
  labelLarge:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "14sp"
    fontWeight: 600
    lineHeight: "18sp"
  labelMedium:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "13sp"
    fontWeight: 500
    lineHeight: "16sp"
  labelSmall:
    fontFamily: "Atkinson Hyperlegible Next"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
  monospace:
    fontFamily: "Atkinson Hyperlegible Mono"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
rounded:
  borderRadiusControl: "6dp"
  borderRadiusInput: "6dp"
  borderRadiusCard: "8dp"
spacing:
  sectionGap: "16dp"
  pageMargin: "20dp"
  cardPadding: "16dp"
components:
  button-primary:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.onAccent}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "6dp 14dp"
    height: "36dp"
  button-secondary:
    backgroundColor: "{colors.bgTertiary}"
    textColor: "{colors.textPrimary}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "6dp 14dp"
    height: "36dp"
  button-destructive:
    backgroundColor: "{colors.destructive}"
    textColor: "{colors.onDestructive}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "6dp 14dp"
    height: "36dp"
  segment:
    backgroundColor: "{colors.bgTertiary}"
    textColor: "{colors.textPrimary}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "0dp 14dp"
    height: "36dp"
  segment-selected:
    backgroundColor: "{colors.selected}"
    textColor: "{colors.onSelected}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "0dp 14dp"
    height: "36dp"
  icon-button:
    textColor: "{colors.textSecondary}"
    size: "32dp"
  card:
    backgroundColor: "{colors.cardSurface}"
    textColor: "{colors.textOnCardPrimary}"
    rounded: "{rounded.borderRadiusCard}"
    padding: "{spacing.cardPadding}"
  tag-chip:
    backgroundColor: "{colors.bgTertiary}"
    textColor: "{colors.textPrimary}"
    typography: "{typography.labelMedium}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "2dp 2dp 2dp 10dp"
  tooltip:
    backgroundColor: "{colors.bgSecondary}"
    textColor: "{colors.textPrimary}"
    typography: "{typography.labelMedium}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "6dp 10dp"
  dialog:
    backgroundColor: "{colors.bgPrimary}"
    textColor: "{colors.textPrimary}"
    rounded: "{rounded.borderRadiusCard}"
  sidebar-row:
    backgroundColor: "{colors.rail}"
    textColor: "{colors.railText}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "0dp 10dp"
    height: "40dp"
  sidebar-row-selected:
    backgroundColor: "{colors.railSelected}"
    textColor: "{colors.onRailSelected}"
    typography: "{typography.labelLarge}"
    rounded: "{rounded.borderRadiusControl}"
    padding: "0dp 10dp"
    height: "40dp"
  top-bar:
    backgroundColor: "{colors.cardSurface}"
    textColor: "{colors.textOnCardPrimary}"
    padding: "0dp 20dp"
    height: "60dp"
---

# Design System: TimewGUI

## Overview

**Creative North Star: "The Honest Timesheet"**

TimewGUI shows hours that people have to trust and hand in. The figure comes first, next to it what it is made of, and below it the entries it is the sum of. Anything doubtful, such as a workday without tracked time, is named on the same screen instead of being hidden in the total.

The app is dense and quiet: flat areas, small text, tables, few colors with fixed jobs. Three themes change the colors and nothing else, except that African Savanna adds a drawn landscape to the home screen. Tide, the default, takes its colors from tide tables and nautical charts. African Savanna is acacia green with burnt orange. Granite is neutral gray with one blue, for everyone who wants no tint. Each has a light and a dark palette.

This is a native desktop app (Kotlin, Compose Multiplatform). All sizes here are `dp`, and `sp` for text; there is no CSS. The values live in `src/main/kotlin/com/timewgui/ui/theme/` (`Color.kt`, `Typography.kt`, `Theme.kt`). Token names in this file are the Kotlin names. The frontmatter holds Tide light.

**Key Characteristics:**
- One large figure per period or balance, with its explanation beside it
- Flat sheets on a tinted ground, without shadows
- Separate colors for "do this" and "this is chosen"
- Tables with times and durations in a mono face
- Everything the drawn timeline shows is also in a table that works by keyboard

## Colors

Tide is pale water, deep sea blue and one chart magenta. African Savanna is acacia green on a pale, dry ground; burnt orange is only for what acts or needs attention, and brown is left out. Granite is neutral gray, with blue for actions and amber for warnings; in light mode its sidebar is light too. Screens read colors from `LocalTimewColors.current`, never as fixed values, so that they work in every palette.

### Primary
- **accent** (Tide: chart magenta, Savanna: burnt orange, Granite: blue): fill of the primary action, and the dot on the balance curve. Text on it is `onAccent`. As text or icon use `accentText`, on cards `accentOnCard`; in Savanna and Granite these differ from the fill, so that they stand out enough on every ground.

### Secondary
- **selected** (Tide light: deep sea, Savanna light: acacia green, Granite light: graphite, dark palettes: the light text color): fill of what is chosen or switched on: segments, workdays, switches, the picked day, the highlighted suggestion. Text on it is `onSelected`.

### Tertiary
- **balanceAbove / balanceBelow / balanceLine**: the overtime curve above zero, below zero, and its line. Dark sand would turn into a large brown area, so in the dark palettes time below zero is plum in Savanna and olive gold in Granite. Report bars also use `balanceAbove`, the target bar `balanceLine`. In the light palettes the two fills are pale on the ground, so the line has to carry the shape.
- **tagColors**: eight fills for tags, with `onTag` for text on them. A tag keeps its slot number; the theme decides the color of the slot.

### State
- **warning**: missing time and overdue tasks. In Tide and Savanna it has the hue of `accent`; the warning icon, hatching or wording tells them apart. In Granite it is amber.
- **destructive**: fill of deleting actions (text: `onDestructive`), and the color of error text.
- **success / successOnCard**: timer running, task done, export saved.

### Neutral
- **bgPrimary**: window ground, dialogs and the edit panel.
- **bgSecondary**: tooltips, menus, the calendar and tag suggestions.
- **bgTertiary**: secondary buttons, segments that aren't chosen, tag chips, untracked time on the timeline, the selected table row.
- **cardSurface**: cards, tables and the top bar.
- **textPrimary / textSecondary / textTertiary**: text on the grounds. Tertiary is for hints and axis dates.
- **textOnCardPrimary / Secondary / Tertiary**, and the other **...OnCard** colors: the same roles on `cardSurface`.
- **border / borderOnCard**: frames of popups and grid lines; dividers in cards.
- **rail, railText, railTitle, railSelected, onRailSelected**: the sidebar.

### All palettes

| Token | Tide light | Tide dark | Savanna light | Savanna dark | Granite light | Granite dark |
|---|---|---|---|---|---|---|
| bgPrimary | #E3F1F5 | #08222B | #F5F4EF | #181A16 | #F3F4F5 | #161719 |
| bgSecondary | #F4FAFC | #174150 | #FCFBF9 | #343831 | #FBFCFC | #333437 |
| bgTertiary | #C9E0E7 | #1B4654 | #E2E0D7 | #3B3F37 | #DEE0E2 | #38393C |
| border | #9DC1CC | #3B6D7D | #C1BEB2 | #60655B | #B9BBBE | #616367 |
| textPrimary | #0B2E3A | #E3F1F5 | #232720 | #EAE8E1 | #17181B | #EFF0F1 |
| textSecondary | #2E5564 | #A8CBD6 | #4A4F46 | #C1BEB5 | #3D4044 | #CFD1D4 |
| textTertiary | #41636F | #8DB5C2 | #595E55 | #ABA89E | #4A4D52 | #B5B7BB |
| accent | #A3155F | #F58AC0 | #AC4D15 | #EDA063 | #015AB6 | #7CB9F8 |
| onAccent | #FFFFFF | #2B0418 | #FFFFFF | #1C0A00 | #FFFFFF | #021020 |
| selected | #0B3A4A | #E3F1F5 | #203C2C | #EAE8E1 | #282B30 | #EFF0F1 |
| onSelected | #FFFFFF | #08222B | #FFFFFF | #181A16 | #FFFFFF | #161719 |
| accentText | #A3155F | #F58AC0 | #9D4613 | #F3AD6D | #0152A7 | #8CC3FC |
| success | #1E6B52 | #6FD3A8 | #2E6941 | #8CD19E | #206137 | #89DA9F |
| destructive | #B3261E | #FF9C92 | #AC1635 | #F9929A | #A50E15 | #FEA09D |
| onDestructive | #FFFFFF | #3A0500 | #FFFFFF | #1E0708 | #FFFFFF | #1E0708 |
| warning | #A3155F | #F58AC0 | #9D4613 | #F3AD6D | #814802 | #F0BE6D |
| cardSurface | #FFFFFF | #103440 | #FFFFFF | #242721 | #FFFFFF | #222425 |
| textOnCardPrimary | #0B2E3A | #E3F1F5 | #232720 | #EAE8E1 | #17181B | #EFF0F1 |
| textOnCardSecondary | #2E5564 | #A8CBD6 | #4A4F46 | #C1BEB5 | #3D4044 | #CFD1D4 |
| textOnCardTertiary | #41636F | #8DB5C2 | #595E55 | #ABA89E | #4A4D52 | #B5B7BB |
| borderOnCard | #B9D5DD | #2F6070 | #D8D6CF | #4A4F47 | #D3D4D7 | #484A4E |
| accentOnCard | #A3155F | #F58AC0 | #9D4613 | #F3AD6D | #0152A7 | #8CC3FC |
| successOnCard | #1E6B52 | #6FD3A8 | #2E6941 | #8CD19E | #206137 | #89DA9F |
| destructiveOnCard | #B3261E | #FF9C92 | #AC1635 | #F9929A | #A50E15 | #FEA09D |
| warningOnCard | #A3155F | #F58AC0 | #9D4613 | #F3AD6D | #814802 | #F0BE6D |
| rail | #0B3A4A | #051820 | #203C2C | #0F110D | #E5E6E8 | #0E0E10 |
| railText | #CFE6EC | #A8CBD6 | #E2DED1 | #C1BEB5 | #36383C | #CFD1D4 |
| railTitle | #FFFFFF | #E3F1F5 | #FFFFFF | #EAE8E1 | #17181B | #EFF0F1 |
| railSelected | #E3F1F5 | #38717F | #F5F4EF | #506E5C | #282B30 | #5E6268 |
| onRailSelected | #0B3A4A | #E3F1F5 | #203C2C | #F7F5EF | #FFFFFF | #FCFCFC |
| balanceAbove | #6FC1D6 | #2F8FA8 | #A1CB9C | #557D56 | #8FC1EB | #4176A6 |
| balanceBelow | #E9A8CB | #9C3F74 | #E8C494 | #734F75 | #EFC283 | #706827 |
| balanceLine | #0B3A4A | #E3F1F5 | #203C2C | #EAE8E1 | #282B30 | #EFF0F1 |
| tag1 | #1F7A8C | #5FB8CB | #9C4249 | #EA8885 | #4A5498 | #8A97E8 |
| tag2 | #66751F | #B3C45A | #2B7444 | #69C090 | #2C6D3E | #86D29B |
| tag3 | #9A6200 | #E0A94A | #8B640F | #DEBE64 | #926518 | #EAC26B |
| tag4 | #6C4AB0 | #B49AEC | #72438D | #D0ADF0 | #643B9A | #CBA4EE |
| tag5 | #AD4A2C | #EB937A | #147175 | #76C7CC | #AF3E30 | #EF8C78 |
| tag6 | #2E7D4F | #74C695 | #7E3261 | #E29AC3 | #1F7074 | #81CDD1 |
| tag7 | #3A62A8 | #8FB0EC | #3C5C98 | #8FAEE8 | #8A3362 | #E38AB5 |
| tag8 | #75505F | #D0A3B5 | #6A7226 | #ACC279 | #4F5359 | #ADB1B8 |
| onTag | #FFFFFF | #051820 | #FFFFFF | #0E100C | #FFFFFF | #0D1014 |

`tag1` to `tag8` are the entries of `tagColors` in order.

### Named Rules

**The Action or State Rule.** `accent` means "this does something", `selected` means "this is chosen or on". Never use one for the other.

**The Matching Surface Rule.** On `cardSurface` use the `...OnCard` colors, everywhere else the plain ones. Some are equal today, but a theme may set them apart.

**The Tested Pair Rule.** `ThemeContrastTest` checks the listed pairs in every palette: 4.5:1 for text, 3:1 for graphics. Whoever puts a color on a new ground adds that pair to the test. It also checks that tags, warnings and errors don't look like each other or like plain text, and tags not like an action.

**The Resting Hue Rule.** The large areas of a theme, which are sidebar, ground and fills, stay away from the hue of its accent or have no hue at all. When Savanna had all of them in brown and orange, nothing stood out and it was tiring to look at. `ThemeContrastTest` checks it.

**The Granite Promise.** Granite is also the theme for people who need more contrast or have red-green color blindness. Its secondary and tertiary text reaches 7:1, and actions, warnings, errors and the balance above and below zero stay apart in simulated color blindness. `ThemeContrastTest` checks both.

## Typography

**Display and Body Font:** Atkinson Hyperlegible Next (bundled)
**Label/Mono Font:** Atkinson Hyperlegible Mono (bundled)

Both are drawn so that similar characters such as 0 and O can't be confused. They ship with the app, so all three platforms show the same text.

### Hierarchy
- **figure** (700, 48sp/52sp, -0.02em): the leading figure of Home, Timeline and Reports.
- **displaySmall** (700, 24sp/30sp): the running time in the top bar.
- **headlineMedium** (700, 20sp/26sp): screen and dialog titles.
- **titleLarge** (700, 17sp/22sp): the line beside the leading figure, the title of the edit panel.
- **titleMedium** (700, 15sp/20sp): card titles, group headings, days in the week view.
- **bodyLarge** (400, 15sp/21sp): names of settings, tags in the top bar.
- **bodyMedium** (400, 14sp/20sp): default text.
- **labelLarge** (600, 14sp/18sp): buttons, segments, sidebar.
- **labelMedium** (500, 13sp/16sp): column headers, tag chips, tooltips.
- **labelSmall** (500, 12sp/16sp): axis dates, tags on timeline blocks, the second line of a row.
- **monospace** (500, 14sp/20sp): clock times and durations. Bold for the duration of a row, 12sp on axes.

### Named Rules

**The Mono Time Rule.** Clock times and durations in tables, time fields, axes and tooltips use `TimewTypography.monospace`, so that columns line up. The leading figure, the running time in the top bar and figures inside a sentence stay in the sans face.

## Layout

A sidebar on the left, a 60dp top bar with the running timer, and one scrolling column. The page margin is 20dp, cards have 16dp padding, and 16dp (`sectionGap`) separates sections. Settings stop at 1000dp width; the other screens use the whole window. Table rows are at least 42dp high, report rows 30dp.

The smallest window is 720 x 520dp. Below these widths the layout drops something instead of squeezing it:

| Limit | What changes |
|---|---|
| Window 900dp wide | Sidebar shows icons only, and can't be expanded |
| Timeline page 860dp wide | Edit panel lies over the page instead of beside it |
| Task row 860dp wide | Tags move under the title, the note is left out, a date with a year takes two lines |
| Interval table 640dp wide | The note goes under the tags |
| Home page 620dp high | Landscape is 56dp high instead of 96dp |

Rows of controls wrap (`FlowRow`), long tags and notes end in an ellipsis.

The texts of other languages are up to 1.5 times as long as the English ones, German and French most of all. Give labels and buttons room to wrap or to grow. A column that must fit a button or a date takes its width from `buttonWidth` or `dayWidth` (`Controls.kt`), not from the English word.

## Elevation & Depth

Flat. Layers differ by color: ground, card, popup. Dialogs, tooltips, the calendar and tag suggestions add a 1dp `border`. The app sets no shadows of its own; only Material's menu and error message keep their default one.

## Shapes

- **8dp** (`borderRadiusCard`): cards, tables, dialogs, the calendar.
- **6dp** (`borderRadiusControl`, `borderRadiusInput`): buttons, segments, sidebar rows, tooltips, the search and tag fields.
- **3dp**: the 12dp tag swatch and the target bar.
- **0dp**: timeline blocks and report bars. Their edges are points in time or amounts, so they must not be rounded.

A table that is made of separate list rows rounds only the first and the last one (`TableSheet`).

## Components

Reuse these before writing a new one. They are in `ui/components/`.

### Buttons
Compact and flat (`TimewButton`, 36dp high, 6dp radius, 14dp side padding, optional 18dp icon).
- **Primary:** `accent`. At most one per area. The top bar has the timer button, a screen may add its own main action.
- **Secondary:** `bgTertiary` with `textPrimary`. Every other action.
- **Destructive:** `destructive`. Only for the confirming button of a dialog that deletes something; the button that opens the dialog is secondary.
- **Focus:** 2dp frame in the text color. **Disabled:** `bgTertiary` at half opacity with `textTertiary`. Hover and press use Material's tint.
- **Icon button** (`TimewIconButton`): 32dp with an 18dp icon. Its `label` is the tooltip and the name for screen readers, so it is required.

### Segments and toggles
- **SegmentedChoice:** a few options that are all visible, 4dp apart, such as Day and Week. The chosen one has the `selected` fill.
- **SettingSwitch:** name, explanation and switch; the whole row toggles.
- **Language card** (`LanguageCard.kt`): the system's language first, with its name, then the five languages, each written in its own language. A globe marks the card, for people who can't read the one that is set. Below is a button to report a wrong translation.
- **Workdays:** seven toggles; the ones that are on also have a check mark.

### Cards and tables
- **TimewCard:** `cardSurface`, 8dp radius, 16dp padding, optional title, no border.
- **TableSheet:** a table row as part of one card, with 1dp `borderOnCard` dividers.
- **IntervalRow:** start, end, tag swatch with all tags, note, duration, one action. It shows only the part inside the day and says when the interval really started or ended ("Since Sat 22:52"). The running one has the `RunningBadge` and, on Home, a stop button, as in the task list (`TimerToggle`).
- **GapRow:** untracked time as a row in `warningOnCard` with the word "Untracked" and a Fill button.
- **TaskRow:** handle, checkbox, title, tags, note, date, tracked time, timer button, menu. It is the same on Home and on the Tasks screen (`TaskListHost`). Only open tasks have a handle.
- **Dragging a row** (`Reorder.kt`): the row follows the pointer in a 2dp frame, the others make room where it would land, and the list scrolls at its edges. Escape cancels. The menu has "Move up" and "Move down" for the keyboard.
- **Tasks for today:** on Home, between the day timeline and the entries, so that the balance stays first. What is left from earlier is its first row, the field for a new task its last. The date column only says what the title doesn't: due and overdue.
- **EmptyState:** says why an area is empty and offers the next step where there is one.

### Inputs
- **Text fields** are outlined. The outline is the tertiary text color, on focus 2dp in the accent text color, on error `destructive` with the reason in words. `timewFieldColors(onCard)` has the colors for Material fields.
- **TagSelector:** chips above a field with suggestions. Arrow keys and Enter pick, Escape closes, unknown text can be added as a new tag.
- **DatePickerButton:** opens a month calendar. Arrow keys move by day, Page Up and Page Down by month. Today is bold and in the accent text color, the chosen day has the `selected` fill.

### Dialogs
`TimewDialog` is the only dialog frame: a title, the content, a dismiss button (usually Cancel) and one confirming action. Escape cancels. The idle prompt is a small window of its own. The confirming button names the action.

### Messages and lost focus
- **Failed action:** a message at the bottom that takes the focus, so that screen readers read it, and stays until it is dismissed. Where a form shows the reason itself, there is no message.
- **Failed refresh:** `StaleNotice` on the screen, with "Try again". The message for it goes away by itself.
- **Control that disappears or is disabled by its use:** give the focus to a neighbour with `requestSoon()`.
- **Focus lost anyway:** the page takes it, with a frame and its name, but no button: another Enter must not do anything. `Main.kt` does this for all screens.
- **Cut text:** `SingleLine` shows all of it in a tooltip.
- **Not loaded yet:** "Loading…" after 400ms (`rememberIsSlow`), never "No timer running" or a zero.

### Navigation
- **Sidebar:** 200dp, or 56dp with icons and tooltips. Rows are 40dp high. The current screen has the `railSelected` fill. The row with the version, at the foot, opens `AboutDialog`.
- **TopBar:** on every screen. A dot, the running time and its tags, or "No timer running", and the one button that starts or stops.

### Timeline
Drawn on a Canvas, 80dp high. Blocks have the color of the first tag, untracked time is `bgTertiary` with a dashed edge, a line with a dot marks the present. Neighbouring blocks are separated by a 1dp seam in the ground's color. Blocks of 48dp or more show their tags, and every block has a tooltip. On the day view, blocks and their edges can be dragged; the week view has seven rows of 56dp on one hour scale.

### Balance curve
The overtime balance of up to 60 days as a filled curve over a zero line, 148dp high. The highest and lowest balance are written at their days. Workdays without tracked time are hatched. Pointing at a day, or the arrow keys, shows its figures; a click or Enter opens it in the timeline.

### Report bars and target bar
- **Report bars:** 14dp high in `balanceAbove` with a 1dp frame in `textOnCardTertiary`, with a 2dp line at the target. A missing day is a dashed outline up to the target, time from before the balance starts is only outlined.
- **TargetBar:** 6dp high; today against the target while overtime tracking is off.

### Landscape
`SavannaBanner` is only on the home screen of African Savanna. It is a drawing whose sky follows the time of day; when that is turned off in Settings it always shows the sunset. Its ground is the page itself, rising into the picture without an edge, with two trees in front and three faint ones far away. Light and dark have skies of their own, so that it never stands out from the page like a picture: no night sky on a light page, no bright noon on a dark one. It carries no information.

## Do's and Don'ts

### Do:
- **Do** lead with the figure and put what it is made of beside or below it.
- **Do** make shown figures add up: count in whole minutes and split intervals at midnight (`IntervalTotals.kt`).
- **Do** count today's missing hours only once the day is over, and say so while it is open ("left, not counted as missing yet").
- **Do** set times and durations in columns, fields and axes in `TimewTypography.monospace`.
- **Do** say in words, a sign, an icon or a pattern what a color says: "Untracked", "+1h 20m", hatching.
- **Do** keep timeline blocks and report bars square (0dp).
- **Do** give everything that can be clicked a keyboard way and a visible 2dp focus frame.
- **Do** write plain words and short dates: "Sat 26 Dec", with the year only when it isn't the current one, and "7h 16m" for durations. `Formatting.kt` has the functions.
- **Do** say what went wrong and what still applies: "Couldn't refresh the report. These figures may be out of date."

### Don't:
- **Don't** use fixed colors in screens or read `MaterialTheme.colorScheme`. Use `LocalTimewColors.current`.
- **Don't** use `accent` for something that is chosen, or `selected` for an action.
- **Don't** use gradients. The savanna landscape is the one exception.
- **Don't** mark cards or rows with a colored stripe at the side.
- **Don't** put a card inside a card. Use a divider, a heading or space.
- **Don't** animate without end. The two animations are 150ms: the sidebar changing its width, and a report fading while the next period loads.
- **Don't** change layout, type or spacing per theme. A theme brings colors, tag colors and optionally the landscape.
- **Don't** change the `id` of a theme or the number of tag slots; both are part of stored settings.
