---
version: 1
slug: "om-timewgui-ui-screens-dashboardscreen-kt-bddb5997"
primary_target: "src/main/kotlin/com/timewgui/ui/screens/DashboardScreen.kt"
related_targets: []
---

# Dashboard (TimewGUI home screen)

Mode: operate. Audience: employee with set hours who already uses Timewarrior. Job: see today and the overtime balance, spot missing time, continue or correct work.
Constraints: Compose Desktop; standard navigation and controls; TimeTrackAI sidebar name stays; Savanna stays selectable in Settings; light and dark; works at 800x600.

## Direction contract

**THESIS:** The balance is a tide: it stands above or below zero and has a history. Refuses the row of equal stat cards and the decorative banner.

**OWN-WORLD:** Harbour tide table and nautical chart tints. Deep sea rail, pale water ground, white sheets, mid-blue for time above zero, pink for time below it, one chart magenta for what needs attention or acts. Flat tints, no gradients or shadows. Atkinson Hyperlegible Next with slashed zeros and tabular figures.

**STORY:** The user sees where they stand, how they got there, what today looks like and which time is missing, then continues or fixes an entry.

**FIRST VIEWPORT:** Rail left; bar on top with running time, tags and the timer button at the right. Large signed balance with its label, today against target at the right; tide curve over the zero line; today's timeline strip; table of today's intervals with start, end, tag, note and duration, and untracked gaps as rows. Clicking a day on the curve opens it in the timeline.

**FORM:** Tide table, number 4 of the grounded list. seed:18548b6a1de3a307

**FINISH:** "unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance"
