package com.timewgui.domain.text

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

object German : Texts {
    override val common: CommonTexts = object : CommonTexts {
        override val home = "Startseite"
        override val timeline = "Zeitachse"
        override val reports = "Berichte"
        override val tags = "Schlagwörter"
        override val tasks = "Aufgaben"
        override val settings = "Einstellungen"
        override fun version(version: String) = "Version $version"
        override val collapse = "Einklappen"
        override val expand = "Ausklappen"
        override val cancel = "Abbrechen"
        override val close = "Schließen"
        override val save = "Speichern"
        override val delete = "Löschen"
        override val edit = "Bearbeiten"
        override val dismiss = "Ausblenden"
        override val tryAgain = "Erneut versuchen"
        override val loading = "Wird geladen…"
        override val today = "Heute"
        override val thisWeek = "Diese Woche"
        override val day = "Tag"
        override val week = "Woche"
        override val now = "jetzt"
        override val running = "Läuft"
        override val noTags = "Ohne Schlagwort"
        override val note = "Notiz"
        override val startTimer = "Timer starten"
        override val stopTimer = "Timer stoppen"
        override val outdated = "Aktualisieren fehlgeschlagen. Diese Zahlen sind vielleicht veraltet."
        override val openInTimeline = "In der Zeitachse öffnen"
        override fun weekdayAndTime(weekday: String, time: String) = "$weekday $time"
        override fun dayAndTime(day: String, time: String) = "$day, $time"
        override val previousMonth = "Vorheriger Monat"
        override val nextMonth = "Nächster Monat"
        override val pickThisDay = "Diesen Tag wählen"
        override fun dayIsToday(day: String) = "$day, heute"
    }

    override val dates: DateTexts = object : DateTexts {
        override val months = listOf(
            "Januar", "Februar", "März", "April", "Mai", "Juni",
            "Juli", "August", "September", "Oktober", "November", "Dezember"
        )
        override val monthsShort = listOf("Jan.", "Feb.", "März", "Apr.", "Mai", "Juni", "Juli", "Aug.", "Sept.", "Okt.", "Nov.", "Dez.")
        override val weekdays = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
        override val weekdaysShort = listOf("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So.")

        override fun day(date: LocalDate, withYear: Boolean): String {
            val day = "${weekdaysShort[date.dayOfWeek.isoDayNumber - 1]} ${dayMonth(date)}"
            return if (withYear) "$day ${date.year}" else day
        }
        override fun dayMonth(date: LocalDate) = "${date.day}. ${monthsShort[date.month.number - 1]}"
        override fun monthYear(date: LocalDate) = "${months[date.month.number - 1]} ${date.year}"
        override fun week(monday: LocalDate, sunday: LocalDate, withYear: Boolean): String {
            val from = if (monday.month == sunday.month) "${monday.day}." else dayMonth(monday)
            return "$from – ${dayMonth(sunday)}" + if (withYear) " ${sunday.year}" else ""
        }
    }

    override val numbers: NumberTexts = object : NumberTexts {
        override val decimalSeparator = ','
        override fun percent(value: Int) = "$value\u00A0%"
        override val underOnePercent = "<1\u00A0%"
    }

    override val errors: ErrorTexts = object : ErrorTexts {
        override val unknown = "Unbekannter Fehler"
        override fun timewFailed(command: String, output: String) = "timew $command ist fehlgeschlagen: $output"
        override fun timewFailedWithCode(command: String, code: Int) = "timew $command ist fehlgeschlagen: Exitcode $code"
        override fun timewTimedOut(command: String, timeout: String) = "timew $command hat nach $timeout noch nicht geantwortet"
        override fun timewNotRun(reason: String) = "timew ließ sich nicht ausführen: $reason"
        override val intervalGone = "Dieses Intervall wurde inzwischen geändert oder entfernt. Wähle es neu aus und versuche es noch einmal."
        override val backslash = "Timewarrior kann in einer Notiz keinen Backslash (\\) speichern. Nimm stattdessen /."
        override fun misreadWord(word: String) =
            "Timewarrior liest „$word“ als Datum, Uhrzeit oder Option. Versuche es stattdessen mit „#$word“."
        override val otherTimer = "Inzwischen wurde ein anderer Timer gestartet."
        override val intervalExcluded =
            "Das Intervall wurde nicht hinzugefügt. Vielleicht ist diese Zeit in Timewarrior ausgeschlossen."
        override val intervalUnconfirmed =
            "Das Intervall wurde vielleicht hinzugefügt, aber Timewarrior konnte es nicht bestätigen. " +
                "Prüfe die Intervalle, bevor du es noch einmal versuchst."
        override val undoFailed =
            "Timewarrior konnte die Änderung nicht rückgängig machen. Vielleicht wurde das Intervall hinzugefügt und verdeckt " +
                "den laufenden Timer. Prüfe die Intervalle, bevor du es noch einmal versuchst."
        override val wouldHideTimer =
            "Das Intervall wurde nicht hinzugefügt, weil es den laufenden Timer verdecken würde. " +
                "Versuche es noch einmal, wenn die ausgeschlossene Zeit vorbei ist."
        override val answerUnreadable =
            "Die Antwort von Timewarrior ist nicht lesbar. Funktioniert „timew export“ in einem Terminal?"
        override val refused = "Timewarrior hat diese Änderung abgelehnt."
        override fun refusedWith(output: String) = "Timewarrior hat diese Änderung abgelehnt: $output"
        override val dataInUse = "Ein anderes Programm verwendet gerade die Daten von TimewGUI. Versuche es noch einmal."
        override fun lockUnusable(file: String) = "TimewGUI kann $file nicht verwenden. Prüfe die Zugriffsrechte des Ordners."
        override fun tasksUnreadable(file: String) =
            "Deine Aufgaben konnten nicht gelesen werden. Prüfe $file und versuche es dann noch einmal."
        override fun tasksUnchangeable(file: String) =
            "Deine Aufgaben lassen sich nicht ändern, weil $file nicht gelesen werden konnte. " +
                "Prüfe die Datei und versuche es dann noch einmal."
        override fun tasksUnsaved(folder: String) =
            "Deine Aufgaben lassen sich nicht speichern. Prüfe den freien Speicherplatz und die Zugriffsrechte von $folder."
        override val taskGone = "Diese Aufgabe wurde inzwischen gelöscht."
        override fun taskDoesNotRepeat(title: String) =
            "„$title“ wiederholt sich nicht. Nur eine neue Aufgabe kann zu einer wiederkehrenden werden."
        override fun repeatingHasNoState(title: String) =
            "„$title“ ist eine wiederkehrende Aufgabe. Nur ihre Aufgaben für einzelne Tage haben einen Status."
        override fun repeatingHasNoDue(title: String) =
            "„$title“ ist eine wiederkehrende Aufgabe. Ihre Aufgaben sind jeweils an ihrem eigenen Tag fällig."
        override fun repeatingNotPlanned(title: String) =
            "„$title“ ist eine wiederkehrende Aufgabe. Nur ihre Aufgaben für einzelne Tage lassen sich planen."
        override fun onlyOpenPlanned(title: String) = "„$title“ ist schon erledigt oder archiviert und lässt sich nicht mehr planen."
        override val notInstalled = "diese Kopie von TimewGUI ist nicht installiert"
        override fun folderNotCreated(folder: String) = "der Ordner $folder konnte nicht angelegt werden"
        override fun fileNotDeleted(file: String) = "$file konnte nicht gelöscht werden"
        override fun registryFailed(code: Int) = "reg ist fehlgeschlagen ($code)"
        override val absenceKeyRefused = "absence.io akzeptiert diese Schlüssel-ID mit diesem geheimen Schlüssel nicht."
        override fun absenceError(status: Int) = "absence.io hat mit Fehler $status geantwortet. Versuche es später noch einmal."
        override val absenceTimeout = "absence.io hat nicht rechtzeitig geantwortet. Versuche es später noch einmal."
        override val absenceUnreachable = "absence.io ist nicht erreichbar. Prüfe die Internetverbindung."
        override val absenceUnreadable = "absence.io hat eine Antwort geschickt, die diese Version nicht lesen kann."
        override val absenceNotSent = "Die Anfrage konnte nicht gesendet werden. Prüfe die Schlüssel-ID und den geheimen Schlüssel."
        override fun absencesNotSynced(reason: String) = "Die Abwesenheiten wurden nicht synchronisiert. $reason"
        override fun pdfFolderNotCreated(folder: String) = "Der Ordner $folder lässt sich nicht anlegen"
        override fun timerNotRestarted(reason: String) = "Der Timer wurde nicht wieder gestartet: $reason"
        override fun timerNotAdjusted(reason: String) = "Das Intervall wurde nicht angepasst: $reason"
        override fun awayTimerNotStopped(reason: String) = "Der Timer wurde nicht gestoppt: $reason"
        override val awayTimerEnded = "Der Timer, der lief, als du inaktiv wurdest, ist schon beendet."
        override fun loginNotChanged(reason: String) = "Der automatische Start wurde nicht geändert: $reason"
        override fun loginNotRead(reason: String) = "Der automatische Start ließ sich nicht abfragen: $reason"
        override val balanceNotLoaded = "Der Stundensaldo konnte nicht berechnet werden"
        override val tagsNotLoaded = "Die Schlagwörter konnten nicht geladen werden"
        override fun tasksKeptAs(file: String) =
            "Deine Aufgaben konnten nicht gelesen werden. Die Datei wurde aufbewahrt als $file"
        override val tasksNotRead = "Deine Aufgaben konnten nicht gelesen werden."
        override val tasksNotSaved = "Deine Aufgaben lassen sich nicht speichern."
        override val taskTimesNotLoaded = "Die Zeiten deiner Aufgaben konnten nicht geladen werden"
        override val intervalsNotLoaded = "Die Intervalle konnten nicht geladen werden"
        override fun intervalNotDeleted(reason: String) = "Das Intervall wurde nicht gelöscht: $reason"
        override fun intervalNotSaved(reason: String) = "Das Intervall wurde nicht gespeichert: $reason"
        override fun intervalNotMoved(reason: String) = "Die Zeiten des Intervalls wurden nicht geändert: $reason"
        override fun intervalNotSplit(reason: String) = "Das Intervall wurde nicht geteilt: $reason"
        override fun timerNotStarted(reason: String) = "Der Timer wurde nicht gestartet: $reason"
        override fun timerNotStopped(reason: String) = "Der Timer wurde nicht gestoppt: $reason"
        override val timerNotRead = "Der Stand des Timers konnte nicht gelesen werden"
        override val noReason = "timew hat keinen Grund genannt"
        override val taskNotSaved = "Die Aufgabe konnte nicht gespeichert werden."
        override val timeAlreadyTracked = "Nach dieser Startzeit ist schon Zeit erfasst. Gib eine spätere Startzeit ein."
        override fun folderNotWritable(folder: String) =
            "TimewGUI kann in $folder keine Dateien speichern. Wähle einen anderen Ordner."
        override fun folderNotChanged(reason: String) = "Der Ordner wurde nicht geändert: $reason"
        override val notCopied =
            "Kopieren fehlgeschlagen, weil die Zwischenablage gerade nicht verfügbar ist. Versuche es noch einmal."
    }

    override val days: DayTexts = object : DayTexts {
        override val dayOff = "Freier Tag"
        override val absence = "Abwesenheit"
        override val vacation = "Urlaub"
        override val notAWorkday = "Kein Arbeitstag"
        override val nothingYet = "Noch nichts erfasst"
        override val nothing = "Nichts erfasst"
        override val toCome = "Dieser Tag kommt erst noch."
        override val countedAsMissing = "Nichts erfasst. Im Stundensaldo zählt dieser Arbeitstag als fehlend."
        override val countsAsMissing = "Zählt als fehlend"
        override val reviewTitle = "Arbeitstage ohne erfasste Zeit"
        override val review =
            "Jeder dieser Tage zählt mit seinem ganzen Soll als fehlend. Wähle die Tage aus, an denen du frei hattest, damit sie im Stundensaldo nicht zählen. Oder öffne einen Tag, um seine Zeit nachzutragen."
        override fun add(count: Int) = when (count) {
            0 -> "Freie Tage hinzufügen"
            1 -> "1 freien Tag hinzufügen"
            else -> "$count freie Tage hinzufügen"
        }
        override fun all(count: Int) = "Alle $count Tage"
        override fun openToAddTime(day: String) = "$day öffnen, um Zeit nachzutragen"
    }

    override val timer: TimerTexts = object : TimerTexts {
        override val noneRunning = "Kein Timer läuft"
        override val notLoaded = "Der Timer konnte nicht geladen werden"
        override fun maybeOutdated(tags: String) = "$tags (vielleicht veraltet)"
        override val stopping = "Wird gestoppt…"
        override val start = "Starten"
        override val startTime = "Startzeit (optional)"
        override val startTimeName = "Startzeit, optional"
        override val startNow = "Jetzt"
        override val startTimeHint = "Zum Beispiel 9:05, wenn du das Starten vergessen hast"
        override val startTimeWrong = "Gib eine vergangene Uhrzeit von heute ein, zum Beispiel 9:05"
        override val awayTitle = "Inaktivität erkannt"
        override fun awayFor(duration: String) = "Du warst $duration inaktiv"
        override val awayExplanation
            get() = "Der Timer lief weiter. „$keepTracking“ zählt die inaktive Zeit mit. „$pauseAndResume“ und „${common.stopTimer}“ ziehen sie ab."
        override val keepTracking = "Weiter erfassen"
        override val pauseAndResume = "Pausieren & fortsetzen"
        override fun trayTracking(duration: String) = "Timer läuft: $duration"
        override val trayIdle = "Kein Timer läuft"
        override val trayStart = "Timer starten…"
        override val trayStop = "Timer stoppen"
        override val trayQuickStart = "Schnellstart"
        override val trayShowWindow = "Fenster anzeigen"
        override val trayQuit = "TimewGUI beenden"
    }

    override val home: HomeTexts = object : HomeTexts {
        override val balance = "Stundensaldo"
        override fun since(day: String) = "Seit $day"
        override fun today(tracked: String) = "Heute $tracked"
        override fun todayOf(tracked: String, target: String) = "Heute $tracked von $target"
        override val allCounts = "Heute kein Soll, alles zählt"
        override fun leftToday(left: String) = "Noch $left bis zum Soll, bisher nicht als fehlend gezählt"
        override fun reachedWith(difference: String) = "Soll erreicht, $difference angerechnet"
        override fun missingDay(day: String) = "Am $day ist nichts erfasst, der Tag zählt als fehlend (schraffiert)."
        override fun missingDays(count: Int) = "An $count Arbeitstagen ist nichts erfasst, sie zählen als fehlend (schraffiert)."
        override val reviewDays = "Prüfen"
        override val noTargetToday = "Heute kein Soll"
        override val noDailyTarget = "Kein Tagessoll festgelegt"
        override fun target(target: String) = "Soll $target"
        override fun leftOf(left: String, target: String) = "Noch $left bis zum Soll von $target"
        override fun targetReached(target: String) = "Soll von $target erreicht"
        override val setUpBalance = "Stundensaldo einrichten"
        override val nothingLoaded = "Deine Zeiten konnten nicht geladen werden."
        override val todayNotLoaded = "Der heutige Tag konnte nicht geladen werden."
        override val nothingToday = "Heute ist noch nichts erfasst."
        override val nothingThisWeek = "Diese Woche ist noch nichts erfasst."
        override fun stopTimerOf(tags: String) = "$tags stoppen"
        override fun continueTimerOf(tags: String) = "$tags fortsetzen"
        override fun curve(first: String, last: String, from: String, to: String) =
            "Stundensaldo vom $first bis zum $last: von $from auf $to. Pfeiltasten wählen einen Tag, die Eingabetaste öffnet ihn."
        override fun curveDay(day: String, tracked: String, balance: String) = "$day  $tracked  Saldo $balance"
        override val curveDayOff = "freier Tag"
        override val curveNothing = "nichts erfasst"
        override fun curveTracked(tracked: String, target: String) = "$tracked von $target"
    }

    override val today: TodayTexts = object : TodayTexts {
        override val title = "Aufgaben für heute"
        override val addTask = "Aufgabe für heute hinzufügen"
        override val nothingPlanned = "Noch nichts geplant. Was möchtest du heute schaffen?"
        override fun left(count: Int) = if (count == 1) "1 Aufgabe von früher übrig" else "$count Aufgaben von früher übrig"
        override val addOne = "Für heute planen"
        override val addAll = "Alle planen"
        override val choose = "Auswählen…"
        override val chooseTitle = "Von früher übrig"
        override val chooseHint =
            "Kreuze an, was du heute erledigen möchtest. Die anderen bleiben unter „${common.tasks}“, und du wirst nicht noch einmal nach ihnen gefragt."
        override val addNone = "Keine planen"
        override fun addChosen(count: Int) = "$count für heute planen"
    }

    override val timeline: TimelineTexts = object : TimelineTexts {
        override val previousDay = "Vorheriger Tag"
        override val previousWeek = "Vorherige Woche"
        override val nextDay = "Nächster Tag"
        override val nextWeek = "Nächste Woche"
        override fun pickDay(shown: String) = "$shown, anderen Tag wählen"
        override val trackedOnDay = "An diesem Tag erfasst"
        override val trackedInWeek = "In dieser Woche erfasst"
        override val notLoaded = "Nicht geladen"
        override val noIntervals = "Keine Intervalle"
        override fun intervals(count: Int) = if (count == 1) "1 Intervall" else "$count Intervalle"
        override val addInterval = "Intervall hinzufügen"
        override val dayNotLoaded = "Dieser Tag konnte nicht geladen werden."
        override val weekNotLoaded = "Diese Woche konnte nicht geladen werden."
        override fun description(day: String) = "Zeitachse für $day. Die Tabelle darunter enthält dieselben Intervalle."
        override val openDay = "Tag öffnen"
    }

    override val interval: IntervalTexts = object : IntervalTexts {
        override fun span(day: String, start: String, end: String, duration: String) = "$day, $start – $end ($duration)"
        override val edit = "Intervall bearbeiten"
        override val closeUnsaved = "Schließen ohne Speichern"
        override val split = "In Hälften teilen"
        override val deleteTitle = "Dieses Intervall löschen?"
        override val timerWillStop = "Der Timer läuft noch und wird gestoppt."
        override val start = "Beginn"
        override val end = "Ende"
        override val duration = "Dauer"
        override val add = "Hinzufügen"
        override fun since(time: String) = "Seit $time"
        override fun until(time: String) = "Bis $time"
        override val stillRunning = "Läuft noch"
        override val untracked = "Nicht erfasst"
        override val fill = "Füllen"
        override fun fillTime(start: String, end: String) = "$start bis $end füllen"
        override val notATime = "Gib eine Uhrzeit wie 9:05 ein."
        override val inTheFuture = "Diese Uhrzeit kommt erst noch."
        override val endBeforeStart = "Muss nach dem Beginn liegen."
        override fun overlaps(tags: String, start: String, end: String) = "Überschneidet sich mit $tags, $start – $end."
        override fun overlapsUntagged(start: String, end: String) =
            "Überschneidet sich mit einem Intervall ohne Schlagwort, $start – $end."
        override val addTag = "Schlagwort hinzufügen"
        override val addTagHint = "Schlagwort hinzufügen…"
        override fun suggestion(tag: String, number: Int, count: Int) = "Schlagwort hinzufügen. $tag, $number von $count"
        override fun suggestions(count: Int) =
            "Schlagwort hinzufügen. ${if (count == 1) "1 Vorschlag" else "$count Vorschläge"}, Auswahl mit den Pfeiltasten"
        override fun newTag(tag: String) = "„$tag“ hinzufügen"
        override fun removeTag(tag: String) = "Schlagwort $tag entfernen"
    }

    override val reports: ReportTexts = object : ReportTexts {
        override val exportPdf = "PDF exportieren"
        override val month = "Monat"
        override val year = "Jahr"
        override val thisMonth = "Dieser Monat"
        override val thisYear = "Dieses Jahr"
        override val yesterday = "Gestern"
        override val lastWeek = "Letzte Woche"
        override val lastMonth = "Letzter Monat"
        override val lastYear = "Letztes Jahr"
        override val previousMonth = "Vorheriger Monat"
        override val previousYear = "Vorheriges Jahr"
        override val nextMonth = "Nächster Monat"
        override val nextYear = "Nächstes Jahr"
        override val entries = "Einträge"
        override fun tracked(duration: String) = "$duration erfasst"
        override fun missingDays(count: Int) =
            if (count == 1) "An 1 Arbeitstag ist nichts erfasst, er zählt als fehlend."
            else "An $count Arbeitstagen ist nichts erfasst, sie zählen als fehlend."
        override val target = "Soll"
        override fun targetOf(target: String) = "Soll $target"
        override fun notCounted(day: String) = "Vor dem $day, nicht gezählt"
        override val trackedColumn = "Erfasst"
        override val difference = "Differenz"
        override val openMonth = "Monat öffnen"
        override val openDay = "Tag in der Zeitachse öffnen"
        override fun emptyWorkdays(count: Int) =
            if (count == 1) "1 Arbeitstag ohne erfasste Zeit"
            else "$count Arbeitstage ohne erfasste Zeit"
        override fun left(left: String) = "noch $left"
        override val nothing = "In diesem Zeitraum ist nichts erfasst."
        override val untagged = "Ohne Schlagwort"
        override val saved = "Bericht gespeichert"
        override fun notSaved(file: String) = "$file konnte nicht gespeichert werden"
        override val outdated = "Der Bericht konnte nicht aktualisiert werden. Diese Zahlen sind vielleicht veraltet."
        override val notLoaded = "Dieser Zeitraum konnte nicht geladen werden."
        override fun leftToday(left: String) = "Heute noch $left"
        override val nothingToCompare = "Noch nichts zu vergleichen"
        override val noDailyTargets = "Kein Tagessoll in dieser Woche"
        override val noTarget = "Kein Soll in diesem Zeitraum"
        override val onTarget = "Soll genau erreicht"
        override fun againstDailyTargets(difference: String) = "$difference gegenüber den Tagessolls"
        override fun againstTarget(difference: String) = "$difference gegenüber dem Soll"
        override fun targetFor(target: String, workdays: Int) =
            if (workdays == 1) "Soll $target für 1 Arbeitstag"
            else "Soll $target für $workdays Arbeitstage"
        override fun targetForTracked(target: String, workdays: Int) =
            if (workdays == 1) "Soll $target für 1 Arbeitstag mit erfasster Zeit"
            else "Soll $target für $workdays Arbeitstage mit erfasster Zeit"
        override fun targetSince(target: String, workdays: Int, day: String) =
            if (workdays == 1) "Soll $target für 1 Arbeitstag seit $day"
            else "Soll $target für $workdays Arbeitstage seit $day"
        override fun targetSinceWithout(target: String, workdays: Int, day: String, uncounted: String) =
            if (workdays == 1) "Soll $target für 1 Arbeitstag seit $day, $uncounted aus der Zeit davor zählen nicht"
            else "Soll $target für $workdays Arbeitstage seit $day, $uncounted aus der Zeit davor zählen nicht"
        override fun progress(tracked: String, target: String) = "Heute $tracked von $target"
        override fun progressLeft(tracked: String, target: String, left: String) =
            "Heute $tracked von $target, die fehlenden $left zählen noch nicht"
        override fun reducedTarget(target: String, full: String, daysOff: Int) =
            if (daysOff == 1) "$target ($full, 1 freier Tag abgezogen)"
            else "$target ($full, $daysOff freie Tage abgezogen)"
        override fun weekTargetFor(target: String, workdays: Int) =
            if (workdays == 1) "Wochensoll $target für 1 Arbeitstag"
            else "Wochensoll $target für $workdays Arbeitstage"
        override fun weekTargetReached(target: String) = "Wochensoll $target, erreicht"
        override fun weekTargetReachedWith(target: String, difference: String) = "Wochensoll $target, erreicht, $difference"
        override fun weekTargetLeft(target: String, left: String) = "Wochensoll $target, noch $left"
        override fun weekTargetMissed(target: String, missing: String) = "Wochensoll $target, um $missing verfehlt"
        override fun tagNote(sum: String, tracked: String) =
            "Einträge mit mehreren Schlagwörtern zählen bei jedem davon. Zusammen ergeben die Schlagwörter deshalb $sum, mehr als die erfassten $tracked."
    }

    override val pdf: PdfTexts = object : PdfTexts {
        override fun title(from: String, to: String) = "Bericht $from – $to"
        override fun total(duration: String) = "Gesamt: $duration"
        override val timeByTag = "Zeit nach Schlagwort"
        override val overtime = "Überstunden"
        override val date = "Datum"
        override val start = "Beginn"
        override val end = "Ende"
        override val tags = "Schlagwörter"
        override val duration = "Dauer"
        override fun note(note: String) = "Notiz: $note"
        override fun daysCounted(from: String, to: String) = "Gezählte Tage: $from – $to"
        override fun targetTime(duration: String) = "Sollstunden: $duration"
        override fun workedTime(duration: String) = "Geleistete Stunden: $duration"
        override fun balance(balance: String) = "Stundensaldo: $balance"
        override fun notCountedYet(day: String, worked: String, target: String) = "Noch nicht gezählt: $day mit $worked von $target"
    }

    override val tags: TagTexts = object : TagTexts {
        override val search = "Schlagwörter suchen"
        override val clearSearch = "Suche leeren"
        override val mostTime = "Meiste Zeit"
        override val lastUsed = "Zuletzt genutzt"
        override val name = "Name"
        override val notLoaded = "Die Schlagwörter konnten nicht geladen werden."
        override val none = "Noch keine Schlagwörter. Gib einem Timer ein Schlagwort, dann erscheint es hier mit seiner Zeit."
        override fun noMatch(query: String) = "Kein verwendetes Schlagwort enthält „$query“."
        override val allArchived = "Alle Schlagwörter sind archiviert."
        override val archive = "Archivieren"
        override val unarchive = "Wiederherstellen"
        override fun archiveTag(tag: String) = "$tag archivieren"
        override fun unarchiveTag(tag: String) = "$tag wiederherstellen"
        override fun showAll(count: Int) = "Alle $count Intervalle anzeigen"
        override val showIntervals = "Intervalle anzeigen"
        override val hideIntervals = "Intervalle ausblenden"
        override val tag = "Schlagwort"
        override val total = "Gesamt"
        override val runningNow = "Läuft gerade"
        override fun archived(count: Int) = "Archiviert ($count)"
        override val archivedHint = "Werden nicht mehr vorgeschlagen. Ihre Zeit bleibt erhalten."
        override val showArchived = "Archivierte Schlagwörter anzeigen"
        override val hideArchived = "Archivierte Schlagwörter ausblenden"
    }

    override val tasks: TaskTexts = object : TaskTexts {
        override val new = "Neue Aufgabe"
        override val edit = "Aufgabe bearbeiten"
        override val editRepeating = "Wiederkehrende Aufgabe bearbeiten"
        override val create = "Erstellen"
        override val title = "Titel"
        override val titleMissing = "Eine Aufgabe braucht einen Titel"
        override val timerTags = "Schlagwörter für den Timer"
        override fun timerTagsBesides(tag: String) = "Schlagwörter für den Timer, zusätzlich zu $tag"
        override val state = "Status"
        override val due = "Fällig"
        override val dueOptional = "Fällig (optional)"
        override val pickDue = "Fälligkeitsdatum wählen"
        override val repeating = "Wiederkehrende Aufgabe"
        override val repeats = "Wiederholung"
        override val everyDay = "Jeden Tag"
        override val weekdays = "Mo. – Fr."
        override val certainDays = "Bestimmte Tage"
        override val pickOneDay = "Wähle mindestens einen Tag"
        override val ends = "Endet"
        override val never = "Nie"
        override val onDate = "An einem Datum"
        override val afterTimes = "Nach einer festen Anzahl"
        override val lastDay = "Letzter Tag"
        override val pickLastDay = "Letzten Tag wählen"
        override val lastDayHint = "Die Aufgabe wiederholt sich an diesem Tag oder davor zum letzten Mal."
        override val numberOfTimes = "Anzahl"
        override val oneOrMore = "Gib 1 oder mehr ein"
        override val everyWeekday = "Mo. – Fr."
        override val onNoDay = "An keinem Tag"
        override fun everyOf(days: String) = "Jeden $days"
        override fun ruleUntil(rule: String, day: String) = "$rule, bis $day"
        override fun ruleTimes(rule: String, count: Int) = if (count == 1) "$rule, einmal" else "$rule, $count-mal"
        override val all = "Alle"
        override val inProgress = "In Arbeit"
        override val toDo = "Offen"
        override val done = "Erledigt"
        override val repeatingOnes = "Wiederkehrend"
        override val archived = "Archiviert"
        override val stateToDo = "Offen"
        override val stateInProgress = "In Arbeit"
        override val stateDone = "Erledigt"
        override val stateArchived = "Archiviert"
        override val moveToToDo = "Als offen markieren"
        override val moveToInProgress = "Als in Arbeit markieren"
        override val moveToDone = "Als erledigt markieren"
        override val archive = "Archivieren"
        override val editMenu = "Bearbeiten…"
        override val deleteMenu = "Löschen…"
        override val moveUp = "Nach oben"
        override val moveDown = "Nach unten"
        override val addToToday = "Für heute planen"
        override val removeFromToday = "Nicht für heute planen"
        override val clearPlanned = "Geplanten Tag entfernen"
        override val none = "Noch keine Aufgaben. Erstelle eine, um ihre Zeit mit einem Klick zu erfassen."
        override val noOthers = "Noch keine anderen Aufgaben."
        override val noneInProgress = "Nichts in Arbeit. Sobald du den Timer einer Aufgabe startest, erscheint sie hier."
        override val noneToDo = "Keine offenen Aufgaben."
        override val noneDone = "Noch nichts erledigt."
        override val noneRepeating = "Keine wiederkehrenden Aufgaben. Kreuze beim Erstellen „$repeating“ an."
        override val noneArchived = "Keine archivierten Aufgaben. Archiviere eine Aufgabe, um sie auszublenden, ohne sie zu löschen."
        override val timesOutdated = "Aktualisieren fehlgeschlagen. Die Zeiten sind vielleicht veraltet."
        override fun unreadable(file: String) =
            "Deine Aufgaben konnten beim Start der App nicht gelesen werden. Die Datei wurde als $file aufbewahrt."
        override val plannedToday = "Für heute geplant"
        override fun planned(day: String) = "Geplant $day"
        override fun overdue(day: String) = "Überfällig, $day"
        override val dueToday = "Heute fällig"
        override fun dueOn(day: String) = "Fällig $day"
        override fun stopTimerFor(title: String) = "Timer für $title stoppen"
        override fun startTimerFor(title: String) = "Timer für $title starten"
        override fun markDone(title: String) = "Erledigt: $title"
        override fun menu(title: String) = "$title bearbeiten, verschieben oder löschen"
        override fun quoted(title: String) = "„$title“"
        override val deleteTitle = "Aufgabe löschen?"
        override val deleteRepeatingTitle = "Wiederkehrende Aufgabe löschen?"
        override val deleted = "Die Aufgabe wird gelöscht."
        override val deletedWithNote = "Die Aufgabe und ihre Notiz werden gelöscht."
        override val deletedRepeating =
            "Sie wiederholt sich nicht mehr, und ihre Aufgabe für heute wird auch gelöscht. Die Aufgaben früherer Tage bleiben."
        override fun timeStays(tracked: String) = "Die dafür erfassten $tracked bleiben in deiner Zeitachse."
    }

    override val settings: SettingsTexts = object : SettingsTexts {
        override val appearance = "Darstellung"
        override fun currentTheme(theme: String) = "$theme (aktuell)"
        override val system = "System"
        override val dark = "Dunkel"
        override val light = "Hell"
        override val systemUnknown = "Dieser Desktop teilt nicht mit, ob er hell oder dunkel ist. Deshalb bleibt die App hell."
        override val landscape = "Landschaft folgt der Tageszeit"
        override val landscapeHint =
            "Sonnenaufgang, Tageslicht, Sonnenuntergang und Nachthimmel auf der Startseite. Ausgeschaltet zeigt sie immer den Sonnenuntergang."
        override val workingTime = "Arbeitszeit"
        override val dailyTarget = "Tagessoll"
        override val dailyTargetName = "Tagessoll in Stunden"
        override val dailyTargetUnit = "Stunden an jedem Arbeitstag"
        override val weeklyTarget = "Wochensoll"
        override val weeklyTargetName = "Wochensoll in Stunden"
        override val weeklyTargetUnit = "Stunden pro Woche, für Berichte"
        override val overtime = "Überstunden"
        override val overtimeTracking = "Überstunden berechnen"
        override val overtimeHint =
            "Zählt an Arbeitstagen die Stunden über dem Tagessoll und an anderen Tagen alle Stunden. Fehlende Stunden werden abgezogen, sobald der Tag vorbei ist."
        override val startDate = "Startdatum"
        override val startDateName = "Startdatum des Stundensaldos"
        override val pickStartDate = "Startdatum wählen"
        override val warning = "Warnung"
        override val startDateMissing =
            "Es ist kein Startdatum festgelegt, deshalb beginnt der Stundensaldo jeden Tag neu. Gib den Tag ein, ab dem er zählen soll."
        override val startToday = "Ab heute zählen"
        override val workdays = "Arbeitstage"
        override val noWorkdays = "Ohne Arbeitstage zählen alle erfassten Stunden als Überstunden."
        override val daysOff = "Freie Tage und Abwesenheiten"
        override val daysOffHint = "Urlaub, Feiertage und Krankheitstage. Sie haben kein Soll, deshalb fehlen an ihnen keine Stunden."
        override fun daysOffAdded(days: String) = "$days hinzugefügt."
        override val noDaysOff = "Noch keine freien Tage."
        override val removeTitle = "Freien Tag entfernen?"
        override val remove = "Entfernen"
        override fun removeDays(days: String) = "$days entfernen"
        override val removeHint =
            "Arbeitstage in diesem Zeitraum haben dann wieder ein Soll, und ihre fehlenden Stunden werden wieder abgezogen."
        override val removeSynced = "Er kommt aus absence.io, die nächste Synchronisierung fügt ihn also wieder hinzu."
        override val fromAbsenceIo = "aus absence.io"
        override val firstDay = "Erster Tag"
        override val firstDayName = "Erster freier Tag"
        override val pickFirstDay = "Ersten freien Tag wählen"
        override val firstDayExample = "z.\u00A0B. 24. Nov. 2026"
        override val lastDay = "Letzter Tag"
        override val lastDayName = "Letzter freier Tag"
        override val pickLastDay = "Letzten freien Tag wählen"
        override val sameDay = "Derselbe Tag"
        override val reason = "Grund"
        override val reasonName = "Grund für die freien Tage"
        override val reasonExample = "z.\u00A0B. Urlaub"
        override val addDaysOff = "Freie Tage hinzufügen"
        override val importAbsences = "Abwesenheiten importieren"
        override val importHint =
            "Fügt deine genehmigten Abwesenheiten aus absence.io zu den freien Tagen hinzu, jetzt und bei jedem Start der App."
        override val importHintUnused = "$importHint Sie wirken sich nur aus, solange „$overtimeTracking“ eingeschaltet ist."
        override val sync = "Synchronisieren"
        override val syncNow = "Jetzt synchronisieren"
        override val testConnection = "Verbindung testen"
        override val keyId = "Schlüssel-ID"
        override val keyIdName = "Schlüssel-ID von absence.io"
        override val keySecret = "Geheimer Schlüssel"
        override val keySecretName = "Geheimer Schlüssel von absence.io"
        override val showSecret = "Schlüssel anzeigen"
        override val hideSecret = "Schlüssel verbergen"
        override fun syncFailed(reason: String) = "Die letzte Synchronisierung ist fehlgeschlagen. $reason"
        override val syncing = "Wird synchronisiert…"
        override val keysMissing = "Gib zum Synchronisieren die Schlüssel-ID und den geheimen Schlüssel ein."
        override val notSynced = "Noch nicht synchronisiert."
        override fun lastSynced(time: String, absences: Int) =
            if (absences == 1) "Zuletzt synchronisiert: $time. 1 Abwesenheit in den freien Tagen."
            else "Zuletzt synchronisiert: $time. $absences Abwesenheiten in den freien Tagen."
        override val testing = "Verbindung wird getestet…"
        override val connectionWorks = "Die Verbindung funktioniert."
        override fun testFailed(reason: String) = "Der Verbindungstest ist fehlgeschlagen. $reason"
        override val behavior = "Verhalten der App"
        override val detectAway = "Inaktivität erkennen"
        override val detectAwayHint = "Zeigt einen Dialog, wenn bei laufendem Timer keine Eingaben erkannt werden"
        override val detectAwayUnavailable =
            "Auf diesem Desktop lässt sich Inaktivität nicht erkennen. Unter Linux ist dafür X11 mit der Bibliothek libXss oder GNOME nötig."
        override val awayAfter = "Inaktiv nach"
        override val awayAfterName = "Inaktiv nach, in Minuten"
        override val awayAfterUnit = "Minuten ohne Eingabe"
        override val startAutomatically = "Automatisch starten"
        override val startAutomaticallyHint = "TimewGUI beim Anmelden öffnen"
        override val startAutomaticallyUnavailable =
            "Nur ein installiertes TimewGUI kann beim Anmelden starten. Diese Kopie läuft über Gradle oder eine JAR-Datei."
        override val defaultTags = "Standard-Schlagwörter"
        override val defaultTagsHint = "Schlagwörter, die neue Aufgaben automatisch bekommen, zum Beispiel „Arbeit“"
        override val pdfReports = "PDF-Berichte"
        override val folder = "Ordner"
        override val folderDialog = "Ordner für PDF-Berichte"
        override val savedHere = "Exportierte Berichte werden hier gespeichert."
        override val savedHereLater = "Exportierte Berichte werden hier gespeichert. Der erste legt den Ordner an."
        override val chooseFolder = "Ordner wählen…"
        override val defaultFolder = "Standardordner verwenden"
    }

    override val language: LanguageTexts = object : LanguageTexts {
        override val title = "Sprache"
        override fun system(language: String) = "System ($language)"
        override val report = "Übersetzungsfehler melden"
        override val noBrowser = "Der Browser konnte nicht geöffnet werden. Kopiere diese Adresse:"
        override val note =
            "TimewGUI spricht jetzt die Sprache deines Systems. In den Einstellungen kannst du eine andere wählen."
        override val openSettings = "Einstellungen öffnen"
    }

    override val input: InputTexts = object : InputTexts {
        override val notANumber = "Gib eine Zahl wie 7,5 ein."
        override fun hoursTo(max: Int) = "Gib 0 bis $max Stunden ein."
        override fun minutes(first: Int, last: Int) = "Gib eine ganze Zahl von $first bis $last ein."
        override val day = "Schreibe den Tag wie 24. Nov. 2026 oder 24.11.2026."
        override val noSuchDay = "Diesen Tag gibt es nicht."
        override val yearRange = "Gib einen Tag zwischen 2000 und 2099 ein."
        override val startInFuture = "Das Startdatum darf nicht in der Zukunft liegen."
        override val lastBeforeFirst = "Der letzte Tag liegt vor dem ersten."
        override val alreadyOff = "Steht schon in der Liste der freien Tage."
        override fun stays(reason: String, value: String) = "$reason Bis dahin gilt weiter $value."
        override fun defaultStays(reason: String) = "$reason Bis dahin gilt weiter der Standard."
    }

    override val aiSetup: AiSetupTexts = object : AiSetupTexts {
        override val title = "KI-Zugriff"
        override val allow = "KI-Apps dürfen TimewGUI nutzen"
        override val allowHint =
            "Deine KI-App kann deine Zeiteinträge und Aufgaben lesen, ändern und löschen. Was sie liest, geht an den Anbieter dieser KI."
        override val notInstalled =
            "Um eine KI-App einzurichten, muss TimewGUI installiert sein. Diese Kopie läuft über Gradle oder eine JAR-Datei."
        override val connect = "KI-App verbinden"
        override val startsItself =
            "Deine KI-App startet TimewGUI selbst. Das Ausschalten wirkt sofort, auch für schon verbundene Apps."
        override val other = "Andere"
        override val copy = "Kopieren"
        override val copied = "Kopiert"
        override val copyCommand = "Befehl kopieren"
        override val copyJson = "JSON kopieren"
        override val runInTerminal = "Führe diesen Befehl in einem Terminal aus."
        override val runInCommandPrompt = "Führe diesen Befehl in der Eingabeaufforderung aus, nicht in PowerShell."
        override val codexToo = "Die Codex-App und ihre Editor-Erweiterung sind dann auch verbunden."
        override val claudeDesktop =
            "Öffne in Claude „Settings“, „Developer“, „Edit Config“. Füge dies in die Datei ein, beende Claude und öffne es wieder."
        override fun addTo(file: String) = "Füge dies in $file ein und starte die KI-App dann neu."
        override fun addToCopilot(file: String) = "Füge dies in $file ein. VS Code und Copilot CLI lesen beide diese Datei."
        override val otherApps =
            "Die meisten KI-Apps nehmen dies in ihren MCP-Einstellungen an. Bei manchen heißt „mcpServers“ anders."
        override val merge = "Wenn dort schon „mcpServers“ steht, füge nur den Teil „timewgui“ hinzu."
    }

    override val about: AboutTexts = object : AboutTexts {
        override val title = "Über TimewGUI"
        override val openReleases = "Downloadseite öffnen"
        override val versionUnknown = "(Version unbekannt)"
        override val noUpdates =
            "TimewGUI sucht nicht selbst nach Updates. Die neueste Version und ihre Änderungen findest du hier:"
        override val missingTitle = "Timewarrior nicht gefunden"
        override val missing =
            "TimewGUI arbeitet mit timew, dem Befehlszeilenprogramm von Timewarrior. Installiere es und starte TimewGUI dann neu."
        override val openGuide = "Installationsanleitung öffnen"
        override val quit = "Beenden"
    }
}
