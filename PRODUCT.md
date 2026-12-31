# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

TimewGUI is a desktop app, not a website. `web` is the closest value the schema allows. The UI is Kotlin and Compose Multiplatform for Desktop: there is no HTML, CSS or browser, and the iOS and Android guidance does not apply.

## Users

**Primary:** an employee, typically a developer, who already uses Timewarrior and has set working hours. They track work against a daily or weekly target, need an overtime balance they can trust, and need reports they can hand in.

**Secondary:** Timewarrior CLI users who want to see and correct their data visually, whether or not they track overtime.

## Product Purpose

Timewarrior (`timew`) is a capable command-line time tracker with no GUI of its own. TimewGUI lets people track, review, correct and report their time without memorizing command syntax, while their data stays fully usable from the terminal.

It succeeds when the user can start tracking within seconds, sees at a glance how today and the overall balance stand, and can fix a wrong or missing entry without opening a terminal.

## Positioning

A local desktop app that combines three things:

1. **Your `timew` data, visible.** Every interval change is a `timew` command, so the GUI and the terminal stay interchangeable. No account, no cloud service.
2. **An honest overtime balance.** It accounts for target hours, chosen workdays, excluded dates and approved absences, and points out workdays with no tracked time instead of silently counting them.
3. **Tasks and time together.** A local task board is tied to the timer, so planned work and tracked time live in one place.

## Operating Context

- Runs next to the user's work all day. The timer is visible in the top bar and in the system tray.
- Used alongside the terminal: intervals may change outside the app at any time.
- Typical moments: plan the day, start or switch work, fill a gap or correct an entry, check the balance, export a report for a week or month.
- With AI access on, the user's own AI app works on the same entries and tasks, whether TimewGUI is open or closed. So tasks, too, may change outside the app. What the AI reads goes to its provider.
- absence.io is the one external service TimewGUI connects to, and it is optional. Approved absences sync from it and are excluded from the overtime calculation.

## Capabilities and Constraints

**Screens:** Dashboard, Timeline (day and week), Reports, Tags, Tasks, Settings.

**Confirmed functionality** (as of `origin/main`, 2026-12-30):

- Start, stop, continue and cancel the timer, with tags and an optional start time.
- Edit, move, split, join, retag, annotate and delete intervals, also by dragging on the day timeline; fill an untracked gap from the home screen or the timeline.
- Reports for current and previous periods, with time by tag and PDF export to a folder of the user's choice, by default `TimewGUI/Exports` in their home folder.
- Daily and cumulative overtime balance, decimal target hours, excluded date ranges.
- Local task board with recurring tasks, linked to intervals through generated tags. One-off tasks can have a due date, and dragging puts tasks in order.
- Today's tasks on the home screen: those planned for today, due, repeating today or running, with a field to add one. Tasks left from an earlier day are offered again. A task joins today when its timer starts, wherever that happens.
- Five languages. The app follows the system's language, and English is used where it isn't one of the five. Settings → Language changes it at once. After the update that added the languages, Home says once why the app is no longer in English. PDF reports are in the app's language.
- Three themes, Tide (default), African Savanna and Granite, each light, dark or following the system.
- Idle detection on macOS, Windows, and Linux with X11 or GNOME. Launch at login for the installed app on all three systems.
- AI access, off by default: the user's own AI app can look at, add, change and delete time entries and tasks, and plan tasks for a day, through an MCP server in the installed app. Settings has the switch and the setup text for the main AI apps, and JSON for others.

**Constraints:**

- All Timewarrior access goes through the `timew` CLI. The app never reads or writes Timewarrior's data files.
- `timew` must be installed. Its absence is a real first-run state that the UI has to handle.
- CLI calls can fail or take time, so every action needs a visible failure state.
- App settings and tasks are stored locally, separate from Timewarrior's own configuration.

**Known gaps:**

- Undo in the UI is described in the PRD but not built.
- Idle detection can't work on Linux desktops with Wayland other than GNOME. Settings says so.

**Terminology:** use Timewarrior's words: interval, tag, annotation. App-specific terms: overtime balance, target hours, workday, excluded dates, unreviewed days, task. A task is *planned* for the day on whose list it is, and *due* on the day by which it must be done.

**Languages:** English, French, German, Spanish and Brazilian Portuguese. The words below are binding, one word for one thing on all screens. The app addresses people as "vous", "du", "tú" and "você". Names stay as they are: TimewGUI, TimeTrackAI, Tide, African Savanna, Granite, Timewarrior, `timew`, absence.io. The AI access server (`mcp/`), `timew`'s output and the README are English only.

| English | French | German | Spanish | Portuguese (Brazil) |
|---|---|---|---|---|
| interval | intervalle | Intervall | intervalo | intervalo |
| tag | étiquette | Schlagwort | etiqueta | tag |
| annotation | annotation | Anmerkung | anotación | anotação |
| note (what the app calls an annotation) | note | Notiz | nota | nota |
| entry (in reports and AI access) | entrée | Eintrag | entrada | registro |
| timer | chronomètre | Timer | cronómetro | cronômetro |
| to track, tracked | enregistrer, enregistré | erfassen, erfasst | registrar, registrado | registrar, registrado |
| untracked | non enregistré | nicht erfasst | sin registrar | não registrado |
| running (timer) | en cours | läuft | en marcha | em execução |
| idle, away from the computer | inactif | inaktiv | inactivo | inativo |
| overtime balance | solde d'heures | Stundensaldo | saldo de horas | saldo de horas |
| overtime | heures supplémentaires | Überstunden | horas extra | horas extras |
| target hours, target | heures à effectuer | Sollstunden, Soll | horas requeridas | carga horária |
| daily target, weekly target | heures à effectuer par jour, par semaine | Tagessoll, Wochensoll | horas requeridas al día, a la semana | carga horária diária, semanal |
| missing (hours) | manquant | fehlend | que faltan | que faltam |
| difference | écart | Differenz | diferencia | diferença |
| workday | jour ouvré | Arbeitstag | día laborable | dia de trabalho |
| day off | jour de congé | freier Tag | día libre | dia de folga |
| days off (the list) | congés et absences | Freie Tage und Abwesenheiten | días libres y ausencias | folgas e ausências |
| absence | absence | Abwesenheit | ausencia | ausência |
| vacation | vacances | Urlaub | vacaciones | férias |
| task | tâche | Aufgabe | tarea | tarefa |
| planned | prévu | geplant | planificado | planejado |
| due | échéance | fällig | vence, fecha límite | prazo |
| overdue | en retard | überfällig | atrasada | atrasada |
| repeating | récurrent | wiederkehrend | recurrente | recorrente |
| to do, in progress, done, archived | à faire, en cours, terminé, archivé | offen, in Arbeit, erledigt, archiviert | pendiente, en curso, hecha, archivada | a fazer, em andamento, concluída, arquivada |
| to archive, to unarchive | archiver, désarchiver | archivieren, wiederherstellen | archivar, desarchivar | arquivar, desarquivar |
| to split | diviser | teilen | dividir | dividir |
| to fill (a gap) | combler | füllen | rellenar | preencher |
| to dismiss | ignorer | ausblenden | descartar | dispensar |
| to review | vérifier | prüfen | revisar | revisar |
| to sync | synchroniser | synchronisieren | sincronizar | sincronizar |
| Home | Accueil | Startseite | Inicio | Início |
| Timeline | Chronologie | Zeitachse | Cronología | Linha do tempo |
| Reports | Rapports | Berichte | Informes | Relatórios |
| Settings | Paramètres | Einstellungen | Ajustes | Configurações |

- The overtime balance can be negative, so its name doesn't say "overtime". It is not the difference to the weekly target, which only counts in reports: keep the two apart.
- Target hours are not "Kernstunden", the time in which everyone has to be present.
- Days off include public holidays and sick days, so the name of the list covers both.

**Undecided:** AI inside the app. It was removed in December 2026 because it relied on a private backend, and is planned to return, using the user's own AI or a publicly available one. No design or date is set.

## Brand Commitments

- Product name: **TimewGUI**.
- Sidebar name: **TimeTrackAI**. The difference is intentional and must be kept.
- **Tide** is the default look; **African Savanna** and **Granite** are choices in Settings. Granite is the neutral one, with stronger text contrast and colors that work with red-green color blindness. Themes bring only colors, tag colors and an optional banner on the home screen; layout, type and spacing are shared. `DESIGN.md` documents them.
- The savanna landscape follows the time of day. People can turn that off in Settings.

## Evidence on Hand

- Public repository and releases: https://github.com/abuhamza/time-warriors, with `.dmg`, `.deb` and `.msi` packages.
- App icon: `src/main/resources/icon.png`, `icon.icns`, `icon.ico`.
- Feature history: `CHANGELOG.md`. Original requirements: `PRD.md`, partly out of date.
- There are no testimonials, case studies, user research, usage numbers or press. Do not invent any.

## Product Principles

1. **The CLI stays the source of truth.** Never show or do something that would make the GUI and `timew` disagree.
2. **The balance must be trustworthy.** Show what it is based on, and surface missing or doubtful days.
3. **Fixing time is as important as tracking it.** Forgotten starts and gaps are normal; correcting them should be quick.
4. **Three platforms, one standard.** macOS, Linux and Windows matter equally. A feature limited to one platform must say so, not fail silently.
5. **Local by default.** No account. Any external service is optional and clearly the user's choice.
