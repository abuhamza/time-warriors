package com.timewgui.domain.text

import kotlinx.datetime.LocalDate

/**
 * Every text of the app in one language, grouped by where it appears. A new text goes here first, and then the compiler
 * asks for it in each language.
 *
 * A text is a whole sentence or label, so that a language can put its words in its own order. Durations, days and tags
 * come as they are shown. Only [dates] takes a date.
 */
interface Texts {
    val common: CommonTexts
    val dates: DateTexts
    val numbers: NumberTexts
    val errors: ErrorTexts
    val days: DayTexts
    val timer: TimerTexts
    val home: HomeTexts
    val today: TodayTexts
    val timeline: TimelineTexts
    val interval: IntervalTexts
    val reports: ReportTexts
    val pdf: PdfTexts
    val tags: TagTexts
    val tasks: TaskTexts
    val settings: SettingsTexts
    val language: LanguageTexts
    val input: InputTexts
    val aiSetup: AiSetupTexts
    val about: AboutTexts
}

/** Words and labels that several screens use. */
interface CommonTexts {
    /** Name of a screen in the sidebar, like the five after it. */
    val home: String

    val timeline: String
    val reports: String

    /** Also the label of a field and the title of a list. */
    val tags: String

    val tasks: String
    val settings: String
    fun version(version: String): String

    /** Makes the sidebar narrow. */
    val collapse: String

    val expand: String
    val cancel: String
    val close: String
    val save: String
    val delete: String
    val edit: String
    val dismiss: String
    val tryAgain: String
    val loading: String

    /** The current day, as a button, a title and in place of a date. */
    val today: String

    val thisWeek: String

    /** Choice between day and week or other periods, and title of a column of days. */
    val day: String

    val week: String

    /** In place of the end time of a running interval, in a narrow column. Seven letters at most. */
    val now: String

    /** Badge on the row whose timer is running. */
    val running: String

    /** In place of the tags of an interval that has none. */
    val noTags: String

    val note: String
    val startTimer: String
    val stopTimer: String
    val outdated: String
    val openInTimeline: String

    /** Such as "Sat 22:52". */
    fun weekdayAndTime(weekday: String, time: String): String

    /** Such as "Sat 26 Dec, 22:52". */
    fun dayAndTime(day: String, time: String): String

    val previousMonth: String
    val nextMonth: String

    /** What a click on a day in the calendar does. */
    val pickThisDay: String

    /** For screen readers, in the calendar. */
    fun dayIsToday(day: String): String
}

/** Dates in words. The lists start with January and with Monday. */
interface DateTexts {
    val months: List<String>

    /** As short as they can be told apart, in the way the language shortens them. */
    val monthsShort: List<String>
    val weekdays: List<String>
    val weekdaysShort: List<String>

    /** Such as "Sat 26 Dec" or "Sat 26 Dec 2026". */
    fun day(date: LocalDate, withYear: Boolean): String

    /** Such as "26 Dec". */
    fun dayMonth(date: LocalDate): String

    /** Such as "December 2026". */
    fun monthYear(date: LocalDate): String

    /** Such as "21 – 27 Dec". */
    fun week(monday: LocalDate, sunday: LocalDate, withYear: Boolean): String
}

/** How the language writes numbers. */
interface NumberTexts {
    val decimalSeparator: Char
    fun percent(value: Int): String

    /** For a share that rounds to 0 % but isn't nothing. */
    val underOnePercent: String
}

/** Why something didn't work. A [reason] is another of these texts or what `timew` said. */
interface ErrorTexts {
    val unknown: String
    fun timewFailed(command: String, output: String): String
    fun timewFailedWithCode(command: String, code: Int): String
    fun timewTimedOut(command: String, timeout: String): String
    fun timewNotRun(reason: String): String
    val intervalGone: String
    val backslash: String
    fun misreadWord(word: String): String
    val otherTimer: String
    val intervalExcluded: String
    val intervalUnconfirmed: String
    val undoFailed: String
    val wouldHideTimer: String
    val answerUnreadable: String
    val refused: String

    /** The same, followed by what `timew` said. */
    fun refusedWith(output: String): String

    val dataInUse: String
    fun lockUnusable(file: String): String
    fun tasksUnreadable(file: String): String
    fun tasksUnchangeable(file: String): String
    fun tasksUnsaved(folder: String): String
    val taskGone: String
    fun taskDoesNotRepeat(title: String): String
    fun repeatingHasNoState(title: String): String
    fun repeatingHasNoDue(title: String): String
    fun repeatingNotPlanned(title: String): String
    fun onlyOpenPlanned(title: String): String

    /** Reason, after a colon. So are the three after it. */
    val notInstalled: String

    fun folderNotCreated(folder: String): String
    fun fileNotDeleted(file: String): String

    /** `reg` is a command of Windows. */
    fun registryFailed(code: Int): String

    val absenceKeyRefused: String
    fun absenceError(status: Int): String
    val absenceTimeout: String
    val absenceUnreachable: String
    val absenceUnreadable: String
    val absenceNotSent: String
    fun absencesNotSynced(reason: String): String
    fun pdfFolderNotCreated(folder: String): String

    /** After the user was away. */
    fun timerNotRestarted(reason: String): String

    fun timerNotAdjusted(reason: String): String
    fun awayTimerNotStopped(reason: String): String
    val awayTimerEnded: String
    fun loginNotChanged(reason: String): String
    fun loginNotRead(reason: String): String
    val balanceNotLoaded: String
    val tagsNotLoaded: String
    fun tasksKeptAs(file: String): String
    val tasksNotRead: String
    val tasksNotSaved: String
    val taskTimesNotLoaded: String
    val intervalsNotLoaded: String
    fun intervalNotDeleted(reason: String): String
    fun intervalNotSaved(reason: String): String
    fun intervalNotMoved(reason: String): String
    fun intervalNotSplit(reason: String): String
    fun timerNotStarted(reason: String): String
    fun timerNotStopped(reason: String): String
    val timerNotRead: String
    val noReason: String
    val taskNotSaved: String
    val timeAlreadyTracked: String
    fun folderNotWritable(folder: String): String
    fun folderNotChanged(reason: String): String
    val notCopied: String
}

/** What is special about a day. */
interface DayTexts {
    /** A day off for which the user gave no reason. */
    val dayOff: String

    /** A day off from absence.io without a reason. */
    val absence: String

    /** Suggested as the reason for days off. */
    val vacation: String

    val notAWorkday: String
    val nothingYet: String
    val nothing: String
    val toCome: String
    val countedAsMissing: String

    /** Name of the warning icon on such a day. */
    val countsAsMissing: String

    /** Title of the dialog in which such days can be marked as days off. */
    val reviewTitle: String

    val review: String

    /** With 0 while no day is selected. */
    fun add(count: Int): String

    /** Selects them all. Only for two or more. */
    fun all(count: Int): String

    fun openToAddTime(day: String): String
}

/** The timer: top bar, the dialog that starts it, the window after the user was away, and the tray menu. */
interface TimerTexts {
    val noneRunning: String
    val notLoaded: String
    fun maybeOutdated(tags: String): String
    val stopping: String

    /** Button that starts the timer. */
    val start: String

    val startTime: String

    /** The same for screen readers. */
    val startTimeName: String

    /** In the empty field for the start time. */
    val startNow: String

    val startTimeHint: String
    val startTimeWrong: String

    /** Title of the window that appears after the user was away. */
    val awayTitle: String

    fun awayFor(duration: String): String

    /** Names the three buttons, so word for word as they are. */
    val awayExplanation: String

    val keepTracking: String
    val pauseAndResume: String
    fun trayTracking(duration: String): String
    val trayIdle: String
    val trayStart: String
    val trayStop: String

    /** Menu with the tags used last. */
    val trayQuickStart: String

    val trayShowWindow: String
    val trayQuit: String
}

/** The home screen, apart from the tasks on it. */
interface HomeTexts {
    val balance: String
    fun since(day: String): String
    fun today(tracked: String): String
    fun todayOf(tracked: String, target: String): String
    val allCounts: String
    fun leftToday(left: String): String
    fun reachedWith(difference: String): String

    /** "Hatched" is how the day is drawn in the curve. */
    fun missingDay(day: String): String

    /** Only for two or more. */
    fun missingDays(count: Int): String

    val reviewDays: String
    val noTargetToday: String
    val noDailyTarget: String
    fun target(target: String): String
    fun leftOf(left: String, target: String): String
    fun targetReached(target: String): String
    val setUpBalance: String
    val nothingLoaded: String
    val todayNotLoaded: String
    val nothingToday: String
    val nothingThisWeek: String
    fun stopTimerOf(tags: String): String
    fun continueTimerOf(tags: String): String

    /** For screen readers: two days, then the balance on each. */
    fun curve(first: String, last: String, from: String, to: String): String

    /** One line below the curve. [tracked] is one of the three texts after it. */
    fun curveDay(day: String, tracked: String, balance: String): String

    val curveDayOff: String
    val curveNothing: String
    fun curveTracked(tracked: String, target: String): String
}

/** The list of today's tasks on the home screen. */
interface TodayTexts {
    val title: String
    val addTask: String
    val nothingPlanned: String
    fun left(count: Int): String

    /** For a single task left from earlier. */
    val addOne: String

    val addAll: String
    val choose: String
    val chooseTitle: String
    val chooseHint: String
    val addNone: String
    fun addChosen(count: Int): String
}

/** The timeline screen. */
interface TimelineTexts {
    val previousDay: String
    val previousWeek: String
    val nextDay: String
    val nextWeek: String

    /** For screen readers: the shown day or week, on the button that opens the calendar. */
    fun pickDay(shown: String): String

    /** Title beside the total. */
    val trackedOnDay: String

    val trackedInWeek: String
    val notLoaded: String
    val noIntervals: String
    fun intervals(count: Int): String
    val addInterval: String
    val dayNotLoaded: String
    val weekNotLoaded: String

    /** For screen readers. */
    fun description(day: String): String

    val openDay: String
}

/** One interval: its row, its panel, and the fields for times and tags. */
interface IntervalTexts {
    /** When an interval was. [end] may also be the word for "now". */
    fun span(day: String, start: String, end: String, duration: String): String
    val edit: String
    val closeUnsaved: String
    val split: String
    val deleteTitle: String
    val timerWillStop: String
    val start: String
    val end: String
    val duration: String

    /** Button that adds an interval. */
    val add: String

    /** Start on an earlier day, such as "Since Sat 22:52". */
    fun since(time: String): String

    fun until(time: String): String
    val stillRunning: String
    val untracked: String

    /** Adds an interval in an untracked time. Short, it is a small button. */
    val fill: String

    fun fillTime(start: String, end: String): String
    val notATime: String
    val inTheFuture: String
    val endBeforeStart: String
    fun overlaps(tags: String, start: String, end: String): String
    fun overlapsUntagged(start: String, end: String): String

    /** Name of the field for tags. */
    val addTag: String

    /** In the empty field. */
    val addTagHint: String

    /** For screen readers: the picked suggestion. */
    fun suggestion(tag: String, number: Int, count: Int): String

    fun suggestions(count: Int): String
    fun newTag(tag: String): String
    fun removeTag(tag: String): String
}

/** The reports screen. */
interface ReportTexts {
    val exportPdf: String
    val month: String
    val year: String
    val thisMonth: String
    val thisYear: String
    val yesterday: String
    val lastWeek: String
    val lastMonth: String
    val lastYear: String
    val previousMonth: String
    val previousYear: String
    val nextMonth: String
    val nextYear: String
    val entries: String
    fun tracked(duration: String): String
    fun missingDays(count: Int): String

    /** Explains the line in the bars, like the one after it. */
    val target: String

    fun targetOf(target: String): String
    fun notCounted(day: String): String

    /** Title of a narrow column of durations, like the one after it. */
    val trackedColumn: String

    val difference: String
    val openMonth: String
    val openDay: String
    fun emptyWorkdays(count: Int): String

    /** Of today's target, in a narrow column. */
    fun left(left: String): String

    val nothing: String

    /** In place of a tag, for time without any. */
    val untagged: String

    val saved: String
    fun notSaved(file: String): String
    val outdated: String
    val notLoaded: String

    /** The headline beside the total, like the six after it. */
    fun leftToday(left: String): String

    val nothingToCompare: String
    val noDailyTargets: String
    val noTarget: String
    val onTarget: String

    /** The weekly target gives another difference, so these two must not sound alike. */
    fun againstDailyTargets(difference: String): String

    fun againstTarget(difference: String): String
    fun targetFor(target: String, workdays: Int): String
    fun targetForTracked(target: String, workdays: Int): String
    fun targetSince(target: String, workdays: Int, day: String): String

    /** [uncounted] is the time tracked before that day. */
    fun targetSinceWithout(target: String, workdays: Int, day: String, uncounted: String): String

    fun progress(tracked: String, target: String): String
    fun progressLeft(tracked: String, target: String, left: String): String

    /** A weekly target with days off taken out. Stands for [target] in the five texts after it. */
    fun reducedTarget(target: String, full: String, daysOff: Int): String

    fun weekTargetFor(target: String, workdays: Int): String
    fun weekTargetReached(target: String): String
    fun weekTargetReachedWith(target: String, difference: String): String
    fun weekTargetLeft(target: String, left: String): String
    fun weekTargetMissed(target: String, missing: String): String
    fun tagNote(sum: String, tracked: String): String
}

/** The exported report. The titles of the columns date, start, end and duration have to fit 60, 45, 45 and 55 points in size 9. */
interface PdfTexts {
    fun title(from: String, to: String): String
    fun total(duration: String): String
    val timeByTag: String
    val overtime: String
    val date: String
    val start: String
    val end: String
    val tags: String
    val duration: String
    fun note(note: String): String
    fun daysCounted(from: String, to: String): String
    fun targetTime(duration: String): String
    fun workedTime(duration: String): String
    fun balance(balance: String): String
    fun notCountedYet(day: String, worked: String, target: String): String
}

/** The tags screen. */
interface TagTexts {
    val search: String
    val clearSearch: String

    /** Order of the list, like the two after it. */
    val mostTime: String

    /** Also the title of a column. */
    val lastUsed: String

    val name: String
    val notLoaded: String
    val none: String
    fun noMatch(query: String): String
    val allArchived: String

    /** Button in a row, 90 dp wide, like the one after it. */
    val archive: String

    val unarchive: String
    fun archiveTag(tag: String): String
    fun unarchiveTag(tag: String): String
    fun showAll(count: Int): String
    val showIntervals: String
    val hideIntervals: String

    /** Title of a column, like the one after it. */
    val tag: String

    val total: String

    /** In place of the day on which a tag was last used. */
    val runningNow: String

    fun archived(count: Int): String
    val archivedHint: String
    val showArchived: String
    val hideArchived: String
}

/** The tasks screen, the rows of tasks and their dialogs. */
interface TaskTexts {
    val new: String
    val edit: String
    val editRepeating: String
    val create: String
    val title: String
    val titleMissing: String
    val timerTags: String
    fun timerTagsBesides(tag: String): String
    val state: String
    val due: String
    val dueOptional: String
    val pickDue: String
    val repeating: String

    /** Label above the choice of days, and name of the icon of such a task. */
    val repeats: String

    /** Also describes such a task, alone or as the [rule] in [ruleUntil] and [ruleTimes]. */
    val everyDay: String

    /** Monday to Friday, as a choice. */
    val weekdays: String

    val certainDays: String
    val pickOneDay: String

    /** Label above the three choices after it. */
    val ends: String

    val never: String
    val onDate: String
    val afterTimes: String
    val lastDay: String
    val pickLastDay: String
    val lastDayHint: String
    val numberOfTimes: String
    val oneOrMore: String
    val everyWeekday: String
    val onNoDay: String

    /** Such as "Every Mon, Wed". */
    fun everyOf(days: String): String

    fun ruleUntil(rule: String, day: String): String
    fun ruleTimes(rule: String, count: Int): String

    /** Choice of the tasks to show, and title above them, like the five after it. */
    val all: String

    val inProgress: String
    val toDo: String
    val done: String
    val repeatingOnes: String
    val archived: String

    /** State of one task, like the three after it. */
    val stateToDo: String

    val stateInProgress: String
    val stateDone: String
    val stateArchived: String

    /** In the menu of a task, like the nine after it. */
    val moveToToDo: String

    val moveToInProgress: String
    val moveToDone: String
    val archive: String
    val editMenu: String
    val deleteMenu: String
    val moveUp: String
    val moveDown: String
    val addToToday: String
    val removeFromToday: String
    val clearPlanned: String
    val none: String
    val noOthers: String
    val noneInProgress: String
    val noneToDo: String
    val noneDone: String
    val noneRepeating: String
    val noneArchived: String
    val timesOutdated: String
    fun unreadable(file: String): String

    /** In the column of dates, like the four after it. */
    val plannedToday: String

    fun planned(day: String): String
    fun overdue(day: String): String
    val dueToday: String
    fun dueOn(day: String): String
    fun stopTimerFor(title: String): String
    fun startTimerFor(title: String): String

    /** Name of the box that marks a task as done. */
    fun markDone(title: String): String

    fun menu(title: String): String

    /** With the quotation marks of the language. */
    fun quoted(title: String): String

    val deleteTitle: String
    val deleteRepeatingTitle: String
    val deleted: String
    val deletedWithNote: String
    val deletedRepeating: String
    fun timeStays(tracked: String): String
}

/** The settings screen, apart from AI access. */
interface SettingsTexts {
    val appearance: String
    fun currentTheme(theme: String): String

    /** Light or dark as the system is. */
    val system: String

    val dark: String
    val light: String
    val systemUnknown: String
    val landscape: String
    val landscapeHint: String
    val workingTime: String
    val dailyTarget: String
    val dailyTargetName: String

    /** Follows the field with the number. */
    val dailyTargetUnit: String

    val weeklyTarget: String
    val weeklyTargetName: String
    val weeklyTargetUnit: String
    val overtime: String
    val overtimeTracking: String
    val overtimeHint: String
    val startDate: String
    val startDateName: String
    val pickStartDate: String

    /** Name of an icon. */
    val warning: String

    val startDateMissing: String
    val startToday: String
    val workdays: String
    val noWorkdays: String
    val daysOff: String
    val daysOffHint: String
    fun daysOffAdded(days: String): String
    val noDaysOff: String
    val removeTitle: String
    val remove: String
    fun removeDays(days: String): String
    val removeHint: String
    val removeSynced: String
    val fromAbsenceIo: String
    val firstDay: String
    val firstDayName: String
    val pickFirstDay: String
    val firstDayExample: String
    val lastDay: String
    val lastDayName: String
    val pickLastDay: String

    /** In the empty field for the last day. */
    val sameDay: String

    val reason: String
    val reasonName: String
    val reasonExample: String
    val addDaysOff: String
    val importAbsences: String
    val importHint: String
    val importHintUnused: String
    val sync: String
    val syncNow: String
    val testConnection: String
    val keyId: String
    val keyIdName: String
    val keySecret: String
    val keySecretName: String
    val showSecret: String
    val hideSecret: String
    fun syncFailed(reason: String): String
    val syncing: String
    val keysMissing: String
    val notSynced: String

    /** Such as "Last synced Sat 26 Dec, 14:05." */
    fun lastSynced(time: String, absences: Int): String

    val testing: String
    val connectionWorks: String
    fun testFailed(reason: String): String
    val behavior: String
    val detectAway: String
    val detectAwayHint: String
    val detectAwayUnavailable: String
    val awayAfter: String
    val awayAfterName: String
    val awayAfterUnit: String
    val startAutomatically: String
    val startAutomaticallyHint: String
    val startAutomaticallyUnavailable: String
    val defaultTags: String
    val defaultTagsHint: String
    val pdfReports: String
    val folder: String

    /** Title of the system's dialog. */
    val folderDialog: String

    val savedHere: String
    val savedHereLater: String
    val chooseFolder: String
    val defaultFolder: String
}

/** The choice of the language. */
interface LanguageTexts {
    /** Title of the card, beside a globe. */
    val title: String

    /** Follows the system. [language] is the name the system's language has for itself. */
    fun system(language: String): String

    /** Button that opens a prepared report on GitHub. */
    val report: String

    /** Above the address that the button would have opened. */
    val noBrowser: String

    /** Once on the home screen, after an update that brought the user's language. */
    val note: String

    /** Button beside the note. */
    val openSettings: String
}

/** What is wrong with a typed text. The first ones can be followed by [stays] or [defaultStays]. */
interface InputTexts {
    val notANumber: String
    fun hoursTo(max: Int): String
    fun minutes(first: Int, last: Int): String
    val day: String
    val noSuchDay: String
    val yearRange: String
    val startInFuture: String
    val lastBeforeFirst: String
    val alreadyOff: String

    /** [reason] is a whole sentence, [value] what is used until the text is right. */
    fun stays(reason: String, value: String): String

    fun defaultStays(reason: String): String
}

/** AI access in the settings: the switch and how to connect an AI app. */
interface AiSetupTexts {
    val title: String
    val allow: String
    val allowHint: String
    val notInstalled: String
    val connect: String
    val startsItself: String

    /** An AI app that isn't listed. */
    val other: String

    val copy: String
    val copied: String
    val copyCommand: String
    val copyJson: String
    val runInTerminal: String
    val runInCommandPrompt: String
    val codexToo: String
    val claudeDesktop: String
    fun addTo(file: String): String
    fun addToCopilot(file: String): String
    val otherApps: String
    val merge: String
}

/** The dialog with the versions, and the one for a missing Timewarrior. */
interface AboutTexts {
    val title: String
    val openReleases: String
    val versionUnknown: String
    val noUpdates: String
    val missingTitle: String
    val missing: String
    val openGuide: String
    val quit: String
}
