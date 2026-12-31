package com.timewgui.domain.text

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

object French : Texts {
    override val common: CommonTexts = object : CommonTexts {
        override val home = "Accueil"
        override val timeline = "Chronologie"
        override val reports = "Rapports"
        override val tags = "Étiquettes"
        override val tasks = "Tâches"
        override val settings = "Paramètres"
        override fun version(version: String) = "Version $version"
        override val collapse = "Réduire"
        override val expand = "Développer"
        override val cancel = "Annuler"
        override val close = "Fermer"
        override val save = "Enregistrer"
        override val delete = "Supprimer"
        override val edit = "Modifier"
        override val dismiss = "Ignorer"
        override val tryAgain = "Réessayer"
        override val loading = "Chargement…"
        override val today = "Aujourd’hui"
        override val thisWeek = "Cette semaine"
        override val day = "Jour"
        override val week = "Semaine"
        override val now = "présent"
        override val running = "En cours"
        override val noTags = "Aucune étiquette"
        override val note = "Note"
        override val startTimer = "Démarrer le chronomètre"
        override val stopTimer = "Arrêter le chronomètre"
        override val outdated = "Actualisation impossible. Ces chiffres ne sont peut-être plus à jour."
        override val openInTimeline = "Ouvrir dans la chronologie"
        override fun weekdayAndTime(weekday: String, time: String) = "$weekday $time"
        override fun dayAndTime(day: String, time: String) = "$day à $time"
        override val previousMonth = "Mois précédent"
        override val nextMonth = "Mois suivant"
        override val pickThisDay = "Choisir ce jour"
        override fun dayIsToday(day: String) = "$day, aujourd’hui"
    }

    override val dates: DateTexts = object : DateTexts {
        override val months = listOf(
            "janvier", "février", "mars", "avril", "mai", "juin",
            "juillet", "août", "septembre", "octobre", "novembre", "décembre"
        )
        override val monthsShort =
            listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
        override val weekdays = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
        override val weekdaysShort = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")

        override fun day(date: LocalDate, withYear: Boolean): String {
            val day = "${weekdaysShort[date.dayOfWeek.isoDayNumber - 1]} ${dayMonth(date)}"
            return if (withYear) "$day ${date.year}" else day
        }
        override fun dayMonth(date: LocalDate) = "${dayNumber(date)} ${monthsShort[date.month.number - 1]}"
        override fun monthYear(date: LocalDate) = "${months[date.month.number - 1]} ${date.year}"
        override fun week(monday: LocalDate, sunday: LocalDate, withYear: Boolean): String {
            val from = if (monday.month == sunday.month) dayNumber(monday) else dayMonth(monday)
            return "$from – ${dayMonth(sunday)}" + if (withYear) " ${sunday.year}" else ""
        }

        /** Only the first of a month is an ordinal number. */
        private fun dayNumber(date: LocalDate) = if (date.day == 1) "1er" else "${date.day}"
    }

    override val numbers: NumberTexts = object : NumberTexts {
        override val decimalSeparator = ','
        override fun percent(value: Int) = "$value\u00A0%"
        override val underOnePercent = "<1\u00A0%"
    }

    override val errors: ErrorTexts = object : ErrorTexts {
        override val unknown = "Erreur inconnue"
        override fun timewFailed(command: String, output: String) = "timew $command a échoué\u00A0: $output"
        override fun timewFailedWithCode(command: String, code: Int) = "timew $command a échoué\u00A0: code de sortie $code"
        override fun timewTimedOut(command: String, timeout: String) = "timew $command n’a pas répondu en $timeout"
        override fun timewNotRun(reason: String) = "Impossible d’exécuter timew\u00A0: $reason"
        override val intervalGone =
            "Cet intervalle a été modifié ou supprimé entre-temps. Sélectionnez-le de nouveau et réessayez."
        override val backslash =
            "Timewarrior ne peut pas enregistrer de barre oblique inverse (\\) dans une note. Essayez plutôt /."
        override fun misreadWord(word: String) =
            "Timewarrior prend «\u00A0$word\u00A0» pour une date, une heure ou une option. Essayez plutôt «\u00A0#$word\u00A0»."
        override val otherTimer = "Un autre chronomètre a été démarré entre-temps."
        override val intervalExcluded =
            "L’intervalle n’a pas été ajouté. Cette période est peut-être exclue dans Timewarrior."
        override val intervalUnconfirmed =
            "L’intervalle a peut-être été ajouté, mais Timewarrior n’a pas pu le confirmer. Vérifiez les intervalles avant de réessayer."
        override val undoFailed =
            "Timewarrior n’a pas pu annuler la modification. Il se peut que l’intervalle ait été ajouté et masque le chronomètre en cours. " +
                "Vérifiez les intervalles avant de réessayer."
        override val wouldHideTimer =
            "L’intervalle n’a pas été ajouté, car il masquerait le chronomètre en cours. Réessayez une fois la période exclue terminée."
        override val answerUnreadable =
            "La réponse de Timewarrior est illisible. «\u00A0timew export\u00A0» fonctionne-t-il dans un terminal\u00A0?"
        override val refused = "Timewarrior a refusé cette modification."
        override fun refusedWith(output: String) = "Timewarrior a refusé cette modification\u00A0: $output"
        override val dataInUse = "Les données de TimewGUI sont utilisées par un autre programme. Réessayez."
        override fun lockUnusable(file: String) =
            "TimewGUI ne peut pas utiliser $file. Vérifiez les droits d’accès de son dossier."
        override fun tasksUnreadable(file: String) = "Impossible de lire vos tâches. Vérifiez $file, puis réessayez."
        override fun tasksUnchangeable(file: String) =
            "Impossible de modifier vos tâches, car $file n’a pas pu être lu. Vérifiez ce fichier, puis réessayez."
        override fun tasksUnsaved(folder: String) =
            "Impossible d’enregistrer vos tâches. Vérifiez l’espace libre et les droits d’accès de $folder."
        override val taskGone = "Cette tâche a été supprimée entre-temps."
        override fun taskDoesNotRepeat(title: String) =
            "«\u00A0$title\u00A0» n’est pas récurrente. Seule une nouvelle tâche peut le devenir."
        override fun repeatingHasNoState(title: String) =
            "«\u00A0$title\u00A0» est une tâche récurrente. Seules ses tâches pour un jour donné ont un état."
        override fun repeatingHasNoDue(title: String) =
            "«\u00A0$title\u00A0» est une tâche récurrente. L’échéance de chacune de ses tâches est le jour même."
        override fun repeatingNotPlanned(title: String) =
            "«\u00A0$title\u00A0» est une tâche récurrente. Seules ses tâches pour un jour donné peuvent être prévues."
        override fun onlyOpenPlanned(title: String) =
            "«\u00A0$title\u00A0» est terminée ou archivée. Seule une tâche à faire ou en cours peut être prévue."
        override val notInstalled = "cette copie de TimewGUI n’est pas installée"
        override fun folderNotCreated(folder: String) = "impossible de créer le dossier $folder"
        override fun fileNotDeleted(file: String) = "impossible de supprimer $file"
        override fun registryFailed(code: Int) = "reg a échoué ($code)"
        override val absenceKeyRefused = "absence.io n’accepte pas cet ID de clé et ce secret."
        override fun absenceError(status: Int) = "absence.io a répondu par l’erreur $status. Réessayez plus tard."
        override val absenceTimeout = "absence.io n’a pas répondu à temps. Réessayez plus tard."
        override val absenceUnreachable = "absence.io est injoignable. Vérifiez la connexion Internet."
        override val absenceUnreadable = "absence.io a envoyé une réponse que cette version ne sait pas lire."
        override val absenceNotSent = "La requête n’a pas pu être envoyée. Vérifiez l’ID de clé et le secret."
        override fun absencesNotSynced(reason: String) = "Les absences n’ont pas été synchronisées. $reason"
        override fun pdfFolderNotCreated(folder: String) = "Impossible de créer le dossier $folder"
        override fun timerNotRestarted(reason: String) = "Impossible de redémarrer le chronomètre\u00A0: $reason"
        override fun timerNotAdjusted(reason: String) = "Impossible d’ajuster l’intervalle\u00A0: $reason"
        override fun awayTimerNotStopped(reason: String) = "Impossible d’arrêter le chronomètre\u00A0: $reason"
        override val awayTimerEnded = "Le chronomètre qui tournait à votre départ est déjà arrêté."
        override fun loginNotChanged(reason: String) =
            "Impossible de modifier le lancement à l’ouverture de session\u00A0: $reason"
        override fun loginNotRead(reason: String) = "Impossible de lire le lancement à l’ouverture de session\u00A0: $reason"
        override val balanceNotLoaded = "Impossible de calculer les heures supplémentaires"
        override val tagsNotLoaded = "Impossible de charger les étiquettes"
        override fun tasksKeptAs(file: String) = "Impossible de lire vos tâches. Le fichier a été conservé ici\u00A0: $file"
        override val tasksNotRead = "Impossible de lire vos tâches."
        override val tasksNotSaved = "Impossible d’enregistrer vos tâches."
        override val taskTimesNotLoaded = "Impossible de charger le temps de vos tâches"
        override val intervalsNotLoaded = "Impossible de charger les intervalles"
        override fun intervalNotDeleted(reason: String) = "L’intervalle n’a pas été supprimé\u00A0: $reason"
        override fun intervalNotSaved(reason: String) = "L’intervalle n’a pas été enregistré\u00A0: $reason"
        override fun intervalNotMoved(reason: String) = "Les heures de l’intervalle n’ont pas été modifiées\u00A0: $reason"
        override fun intervalNotSplit(reason: String) = "L’intervalle n’a pas été divisé\u00A0: $reason"
        override fun timerNotStarted(reason: String) = "Le chronomètre n’a pas démarré\u00A0: $reason"
        override fun timerNotStopped(reason: String) = "Le chronomètre n’a pas été arrêté\u00A0: $reason"
        override val timerNotRead = "Impossible de savoir si un chronomètre est en cours"
        override val noReason = "timew n’a donné aucune raison"
        override val taskNotSaved = "La tâche n’a pas pu être enregistrée."
        override val timeAlreadyTracked = "Du temps est déjà enregistré après cette heure. Saisissez une heure de début plus tardive."
        override fun folderNotWritable(folder: String) =
            "TimewGUI ne peut pas enregistrer de fichiers dans $folder. Choisissez un autre dossier."
        override fun folderNotChanged(reason: String) = "Le dossier n’a pas été modifié\u00A0: $reason"
        override val notCopied = "Copie impossible, car le presse-papiers est indisponible pour le moment. Réessayez."
    }

    override val days: DayTexts = object : DayTexts {
        override val dayOff = "Jour de congé"
        override val absence = "Absence"
        override val vacation = "Vacances"
        override val notAWorkday = "Jour non ouvré"
        override val nothingYet = "Encore rien d’enregistré"
        override val nothing = "Rien d’enregistré"
        override val toCome = "Ce jour est encore à venir."
        override val countedAsMissing = "Rien d’enregistré. Le solde compte ce jour ouvré comme manquant."
        override val countsAsMissing = "Compte comme manquant"
        override val reviewTitle = "Jours ouvrés sans temps enregistré"
        override val review =
            "Chacun de ces jours compte comme une journée entière d’heures manquantes. Sélectionnez vos jours de congé pour les exclure du solde, ou ouvrez un jour pour y ajouter des heures."
        override fun add(count: Int) = when (count) {
            0 -> "Ajouter des congés"
            1 -> "Ajouter 1 jour de congé"
            else -> "Ajouter $count jours de congé"
        }
        override fun all(count: Int) = "Les $count jours"
        override fun openToAddTime(day: String) = "Ouvrir le $day pour y ajouter des heures"
    }

    override val timer: TimerTexts = object : TimerTexts {
        override val noneRunning = "Aucun chronomètre en cours"
        override val notLoaded = "Impossible de charger le chronomètre"
        override fun maybeOutdated(tags: String) = "$tags (peut-être plus à jour)"
        override val stopping = "Arrêt…"
        override val start = "Démarrer"
        override val startTime = "Heure de début (facultative)"
        override val startTimeName = "Heure de début, facultative"
        override val startNow = "Maintenant"
        override val startTimeHint = "Par exemple 9:05, si vous avez oublié de démarrer"
        override val startTimeWrong = "Saisissez une heure passée d’aujourd’hui, par exemple 9:05"
        override val awayTitle = "Inactivité détectée"
        override fun awayFor(duration: String) = "Inactivité de $duration"
        override val awayExplanation
            get() = "Le chronomètre a continué de tourner. «\u00A0$keepTracking\u00A0» compte ce temps d’inactivité. " +
                "«\u00A0$pauseAndResume\u00A0» et «\u00A0${common.stopTimer}\u00A0» le déduisent."
        override val keepTracking = "Continuer"
        override val pauseAndResume = "Suspendre et reprendre"
        override fun trayTracking(duration: String) = "En cours\u00A0: $duration"
        override val trayIdle = "À l’arrêt"
        override val trayStart = "Démarrer le chronomètre…"
        override val trayStop = "Arrêter le chronomètre"
        override val trayQuickStart = "Démarrage rapide"
        override val trayShowWindow = "Afficher la fenêtre"
        override val trayQuit = "Quitter TimewGUI"
    }

    override val home: HomeTexts = object : HomeTexts {
        override val balance = "Solde d’heures"
        override fun since(day: String) = "Depuis le $day"
        override fun today(tracked: String) = "Aujourd’hui $tracked"
        override fun todayOf(tracked: String, target: String) = "Aujourd’hui $tracked sur $target"
        override val allCounts = "Aucune heure à effectuer aujourd’hui, toutes comptent dans le solde"
        override fun leftToday(left: String) = "Il reste $left, pas encore compté comme manquant"
        override fun reachedWith(difference: String) = "Heures du jour effectuées, $difference au solde"
        override fun missingDay(day: String) =
            "Rien d’enregistré le $day\u00A0: ce jour compte comme manquant (hachuré)."
        override fun missingDays(count: Int) =
            if (count <= 1) "$count jour ouvré sans temps enregistré compte comme manquant (hachuré)."
            else "$count jours ouvrés sans temps enregistré comptent comme manquants (hachurés)."
        override val reviewDays = "Vérifier"
        override val noTargetToday = "Aucune heure à effectuer aujourd’hui"
        override val noDailyTarget = "Heures à effectuer par jour non définies"
        override fun target(target: String) = "À effectuer\u00A0: $target"
        override fun leftOf(left: String, target: String) = "Il reste $left sur $target"
        override fun targetReached(target: String) = "Heures du jour effectuées ($target)"
        override val setUpBalance = "Configurer le solde d’heures"
        override val nothingLoaded = "Impossible de charger votre temps."
        override val todayNotLoaded = "Impossible de charger la journée d’aujourd’hui."
        override val nothingToday = "Encore rien d’enregistré aujourd’hui."
        override val nothingThisWeek = "Encore rien d’enregistré cette semaine."
        override fun stopTimerOf(tags: String) = "Arrêter $tags"
        override fun continueTimerOf(tags: String) = "Reprendre $tags"
        override fun curve(first: String, last: String, from: String, to: String) =
            "Solde d’heures du $first au $last\u00A0: de $from à $to. Choisissez un jour avec les flèches, ouvrez-le avec Entrée."
        override fun curveDay(day: String, tracked: String, balance: String) = "$day  $tracked  solde $balance"
        override val curveDayOff = "jour de congé"
        override val curveNothing = "rien d’enregistré"
        override fun curveTracked(tracked: String, target: String) = "$tracked sur $target"
    }

    override val today: TodayTexts = object : TodayTexts {
        override val title = "Tâches du jour"
        override val addTask = "Ajouter une tâche pour aujourd’hui"
        override val nothingPlanned = "Rien de prévu pour l’instant. Que voulez-vous accomplir aujourd’hui\u00A0?"
        override fun left(count: Int) =
            if (count <= 1) "Il reste $count tâche des jours précédents" else "Il reste $count tâches des jours précédents"
        override val addOne = "Ajouter à aujourd’hui"
        override val addAll = "Tout ajouter"
        override val choose = "Choisir…"
        override val chooseTitle = "Tâches des jours précédents"
        override val chooseHint
            get() = "Cochez ce que vous voulez faire aujourd’hui. Les autres tâches restent dans l’écran «\u00A0${common.tasks}\u00A0» " +
                "et ne vous seront plus proposées."
        override val addNone = "Ne rien ajouter"
        override fun addChosen(count: Int) = if (count <= 1) "Ajouter $count tâche" else "Ajouter $count tâches"
    }

    override val timeline: TimelineTexts = object : TimelineTexts {
        override val previousDay = "Jour précédent"
        override val previousWeek = "Semaine précédente"
        override val nextDay = "Jour suivant"
        override val nextWeek = "Semaine suivante"
        override fun pickDay(shown: String) = "$shown, choisir un autre jour"
        override val trackedOnDay = "Enregistré dans la journée"
        override val trackedInWeek = "Enregistré dans la semaine"
        override val notLoaded = "Non chargé"
        override val noIntervals = "Aucun intervalle"
        override fun intervals(count: Int) = if (count <= 1) "$count intervalle" else "$count intervalles"
        override val addInterval = "Ajouter un intervalle"
        override val dayNotLoaded = "Impossible de charger ce jour."
        override val weekNotLoaded = "Impossible de charger cette semaine."
        override fun description(day: String) =
            "Chronologie, $day\u00A0: le tableau ci-dessous contient les mêmes intervalles."
        override val openDay = "Ouvrir le jour"
    }

    override val interval: IntervalTexts = object : IntervalTexts {
        override fun span(day: String, start: String, end: String, duration: String) = "$day, de $start à $end ($duration)"
        override val edit = "Modifier l’intervalle"
        override val closeUnsaved = "Fermer sans enregistrer"
        override val split = "Diviser en deux"
        override val deleteTitle = "Supprimer cet intervalle\u00A0?"
        override val timerWillStop = "Le chronomètre est encore en cours et s’arrêtera."
        override val start = "Début"
        override val end = "Fin"
        override val duration = "Durée"
        override val add = "Ajouter"
        override fun since(time: String) = "Depuis $time"
        override fun until(time: String) = "Jusqu’à $time"
        override val stillRunning = "Encore en cours"
        override val untracked = "Non enregistré"
        override val fill = "Combler"
        override fun fillTime(start: String, end: String) = "Combler de $start à $end"
        override val notATime = "Saisissez une heure, par exemple 9:05."
        override val inTheFuture = "Cette heure est encore à venir."
        override val endBeforeStart = "Doit être après le début."
        override fun overlaps(tags: String, start: String, end: String) = "Chevauche $tags, $start – $end."
        override fun overlapsUntagged(start: String, end: String) =
            "Chevauche un intervalle sans étiquette, $start – $end."
        override val addTag = "Ajouter une étiquette"
        override val addTagHint = "Ajouter une étiquette…"
        override fun suggestion(tag: String, number: Int, count: Int) = "Ajouter une étiquette. $tag, $number sur $count"
        override fun suggestions(count: Int) =
            if (count <= 1) "Ajouter une étiquette. $count suggestion, à choisir avec les flèches"
            else "Ajouter une étiquette. $count suggestions, à choisir avec les flèches"
        override fun newTag(tag: String) = "Ajouter «\u00A0$tag\u00A0»"
        override fun removeTag(tag: String) = "Retirer l’étiquette $tag"
    }

    override val reports: ReportTexts = object : ReportTexts {
        override val exportPdf = "Exporter en PDF"
        override val month = "Mois"
        override val year = "Année"
        override val thisMonth = "Ce mois-ci"
        override val thisYear = "Cette année"
        override val yesterday = "Hier"
        override val lastWeek = "Semaine dernière"
        override val lastMonth = "Mois dernier"
        override val lastYear = "Année dernière"
        override val previousMonth = "Mois précédent"
        override val previousYear = "Année précédente"
        override val nextMonth = "Mois suivant"
        override val nextYear = "Année suivante"
        override val entries = "Entrées"
        override fun tracked(duration: String) = "Temps enregistré\u00A0: $duration"
        override fun missingDays(count: Int) =
            if (count <= 1) "$count jour ouvré sans temps enregistré compte comme manquant."
            else "$count jours ouvrés sans temps enregistré comptent comme manquants."
        override val target = "À effectuer"
        override fun targetOf(target: String) = "À effectuer\u00A0: $target"
        override fun notCounted(day: String) = "Avant le $day, non compté"
        override val trackedColumn = "Enregistré"
        override val difference = "Écart"
        override val openMonth = "Ouvrir le mois"
        override val openDay = "Ouvrir le jour dans la chronologie"
        override fun emptyWorkdays(count: Int) =
            if (count <= 1) "$count jour ouvré sans temps enregistré"
            else "$count jours ouvrés sans temps enregistré"
        override fun left(left: String) = "reste $left"
        override val nothing = "Rien d’enregistré sur cette période."
        override val untagged = "Sans étiquette"
        override val saved = "Rapport enregistré"
        override fun notSaved(file: String) = "Impossible d’enregistrer $file"
        override val outdated = "Impossible d’actualiser le rapport. Ces chiffres ne sont peut-être plus à jour."
        override val notLoaded = "Impossible de charger cette période."
        override fun leftToday(left: String) = "Il reste $left aujourd’hui"
        override val nothingToCompare = "Rien à comparer pour l’instant"
        override val noDailyTargets = "Semaine sans heures à effectuer par jour"
        override val noTarget = "Période sans heures à effectuer"
        override val onTarget = "Exactement les heures à effectuer"
        override fun againstDailyTargets(difference: String) =
            "$difference par rapport aux heures à effectuer par jour"
        override fun againstTarget(difference: String) = "$difference par rapport aux heures à effectuer"
        override fun targetFor(target: String, workdays: Int) =
            if (workdays <= 1) "À effectuer\u00A0: $target pour $workdays jour ouvré"
            else "À effectuer\u00A0: $target pour $workdays jours ouvrés"
        override fun targetForTracked(target: String, workdays: Int) =
            if (workdays <= 1) "À effectuer\u00A0: $target pour $workdays jour ouvré avec du temps enregistré"
            else "À effectuer\u00A0: $target pour $workdays jours ouvrés avec du temps enregistré"
        override fun targetSince(target: String, workdays: Int, day: String) =
            if (workdays <= 1) "À effectuer\u00A0: $target pour $workdays jour ouvré depuis le $day"
            else "À effectuer\u00A0: $target pour $workdays jours ouvrés depuis le $day"
        override fun targetSinceWithout(target: String, workdays: Int, day: String, uncounted: String) =
            if (workdays <= 1) "À effectuer\u00A0: $target pour $workdays jour ouvré depuis le $day, sans compter les $uncounted d’avant"
            else "À effectuer\u00A0: $target pour $workdays jours ouvrés depuis le $day, sans compter les $uncounted d’avant"
        override fun progress(tracked: String, target: String) = "Aujourd’hui $tracked sur $target"
        override fun progressLeft(tracked: String, target: String, left: String) =
            "Aujourd’hui $tracked sur $target, les $left qui manquent ne comptent pas encore"
        override fun reducedTarget(target: String, full: String, daysOff: Int) =
            if (daysOff <= 1) "$target ($full moins $daysOff jour de congé)"
            else "$target ($full moins $daysOff jours de congé)"
        override fun weekTargetFor(target: String, workdays: Int) =
            if (workdays <= 1) "À effectuer par semaine\u00A0: $target pour $workdays jour ouvré"
            else "À effectuer par semaine\u00A0: $target pour $workdays jours ouvrés"
        override fun weekTargetReached(target: String) = "À effectuer par semaine\u00A0: $target, total atteint"
        override fun weekTargetReachedWith(target: String, difference: String) =
            "À effectuer par semaine\u00A0: $target, total atteint avec $difference"
        override fun weekTargetLeft(target: String, left: String) = "À effectuer par semaine\u00A0: $target, il reste $left"
        override fun weekTargetMissed(target: String, missing: String) =
            "À effectuer par semaine\u00A0: $target, il a manqué $missing"
        override fun tagNote(sum: String, tracked: String) =
            "Une entrée à plusieurs étiquettes compte pour chacune d’elles\u00A0: le total des étiquettes ($sum) dépasse donc le temps enregistré ($tracked)."
    }

    override val pdf: PdfTexts = object : PdfTexts {
        override fun title(from: String, to: String) = "Rapport $from — $to"
        override fun total(duration: String) = "Total\u00A0: $duration"
        override val timeByTag = "Temps par étiquette"
        override val overtime = "Heures supplémentaires"
        override val date = "Date"
        override val start = "Début"
        override val end = "Fin"
        override val tags = "Étiquettes"
        override val duration = "Durée"
        override fun note(note: String) = "Note\u00A0: $note"
        override fun daysCounted(from: String, to: String) = "Jours comptés\u00A0: $from — $to"
        override fun targetTime(duration: String) = "Heures à effectuer\u00A0: $duration"
        override fun workedTime(duration: String) = "Heures effectuées\u00A0: $duration"
        override fun balance(balance: String) = "Solde d’heures\u00A0: $balance"
        override fun notCountedYet(day: String, worked: String, target: String) =
            "Pas encore compté\u00A0: $day avec $worked sur $target"
    }

    override val tags: TagTexts = object : TagTexts {
        override val search = "Rechercher une étiquette"
        override val clearSearch = "Effacer la recherche"
        override val mostTime = "Temps total"
        override val lastUsed = "Dernier usage"
        override val name = "Nom"
        override val notLoaded = "Impossible de charger les étiquettes."
        override val none =
            "Aucune étiquette pour l’instant. Ajoutez-en une à un chronomètre\u00A0: elle apparaîtra ici avec son temps."
        override fun noMatch(query: String) = "Aucune étiquette utilisée ne contient «\u00A0$query\u00A0»."
        override val allArchived = "Toutes les étiquettes sont archivées."
        override val archive = "Archiver"
        override val unarchive = "Désarchiver"
        override fun archiveTag(tag: String) = "Archiver $tag"
        override fun unarchiveTag(tag: String) = "Désarchiver $tag"
        override fun showAll(count: Int) = if (count <= 1) "Afficher $count intervalle" else "Afficher les $count intervalles"
        override val showIntervals = "Afficher les intervalles"
        override val hideIntervals = "Masquer les intervalles"
        override val tag = "Étiquette"
        override val total = "Total"
        override val runningNow = "En cours"
        override fun archived(count: Int) = "Archivées ($count)"
        override val archivedHint = "Ne sont plus suggérées à l’ajout d’étiquettes. Leur temps est conservé."
        override val showArchived = "Afficher les étiquettes archivées"
        override val hideArchived = "Masquer les étiquettes archivées"
    }

    override val tasks: TaskTexts = object : TaskTexts {
        override val new = "Nouvelle tâche"
        override val edit = "Modifier la tâche"
        override val editRepeating = "Modifier la tâche récurrente"
        override val create = "Créer"
        override val title = "Titre"
        override val titleMissing = "Une tâche doit avoir un titre"
        override val timerTags = "Étiquettes ajoutées à son chronomètre"
        override fun timerTagsBesides(tag: String) = "Étiquettes ajoutées à son chronomètre, en plus de $tag"
        override val state = "État"
        override val due = "Échéance"
        override val dueOptional = "Échéance (facultative)"
        override val pickDue = "Choisir l’échéance"
        override val repeating = "Tâche récurrente"
        override val repeats = "Récurrence"
        override val everyDay = "Tous les jours"
        override val weekdays = "Lundi à vendredi"
        override val certainDays = "Certains jours"
        override val pickOneDay = "Choisissez au moins un jour"
        override val ends = "Fin"
        override val never = "Jamais"
        override val onDate = "À une date"
        override val afterTimes = "Après un nombre de fois"
        override val lastDay = "Dernier jour"
        override val pickLastDay = "Choisir le dernier jour"
        override val lastDayHint = "La tâche revient pour la dernière fois ce jour-là ou avant."
        override val numberOfTimes = "Nombre de fois"
        override val oneOrMore = "Saisissez 1 ou plus"
        override val everyWeekday = "Du lundi au vendredi"
        override val onNoDay = "Aucun jour"
        override fun everyOf(days: String) = "Tous les $days"
        override fun ruleUntil(rule: String, day: String) = "$rule jusqu’au $day"
        override fun ruleTimes(rule: String, count: Int) = "$rule, $count fois"
        override val all = "Toutes"
        override val inProgress = "En cours"
        override val toDo = "À faire"
        override val done = "Terminées"
        override val repeatingOnes = "Récurrentes"
        override val archived = "Archivées"
        override val stateToDo = "À faire"
        override val stateInProgress = "En cours"
        override val stateDone = "Terminée"
        override val stateArchived = "Archivée"
        override val moveToToDo = "Remettre à faire"
        override val moveToInProgress = "Mettre en cours"
        override val moveToDone = "Terminer"
        override val archive = "Archiver"
        override val editMenu = "Modifier…"
        override val deleteMenu = "Supprimer…"
        override val moveUp = "Monter"
        override val moveDown = "Descendre"
        override val addToToday = "Ajouter à aujourd’hui"
        override val removeFromToday = "Retirer d’aujourd’hui"
        override val clearPlanned = "Effacer le jour prévu"
        override val none = "Aucune tâche pour l’instant. Créez-en une pour enregistrer son temps en un clic."
        override val noOthers = "Aucune autre tâche pour l’instant."
        override val noneInProgress = "Rien en cours. Démarrer le chronomètre d’une tâche la place ici."
        override val noneToDo = "Rien à faire."
        override val noneDone = "Rien de terminé pour l’instant."
        override val noneRepeating = "Aucune tâche récurrente. Cochez «\u00A0$repeating\u00A0» lorsque vous en créez une."
        override val noneArchived = "Aucune tâche archivée. Archivez une tâche pour la masquer sans la supprimer."
        override val timesOutdated = "Actualisation impossible. Les temps ne sont peut-être plus à jour."
        override fun unreadable(file: String) =
            "Vos tâches n’ont pas pu être lues au démarrage de l’application. Le fichier a été conservé ici\u00A0: $file."
        override val plannedToday = "Prévue aujourd’hui"
        override fun planned(day: String) = "Prévue le $day"
        override fun overdue(day: String) = "En retard, $day"
        override val dueToday = "Échéance aujourd’hui"
        override fun dueOn(day: String) = "Échéance $day"
        override fun stopTimerFor(title: String) = "Arrêter le chronomètre de $title"
        override fun startTimerFor(title: String) = "Démarrer le chronomètre de $title"
        override fun markDone(title: String) = "Terminée\u00A0: $title"
        override fun menu(title: String) = "Modifier, déplacer ou supprimer $title"
        override fun quoted(title: String) = "«\u00A0$title\u00A0»"
        override val deleteTitle = "Supprimer la tâche\u00A0?"
        override val deleteRepeatingTitle = "Supprimer la tâche récurrente\u00A0?"
        override val deleted = "La tâche sera supprimée."
        override val deletedWithNote = "La tâche et sa note seront supprimées."
        override val deletedRepeating =
            "Elle ne reviendra plus, et sa tâche d’aujourd’hui sera aussi supprimée. Celles des jours précédents restent."
        override fun timeStays(tracked: String) = "Le temps enregistré pour elle ($tracked) reste dans votre chronologie."
    }

    override val settings: SettingsTexts = object : SettingsTexts {
        override val appearance = "Apparence"
        override fun currentTheme(theme: String) = "$theme (actuel)"
        override val system = "Système"
        override val dark = "Sombre"
        override val light = "Clair"
        override val systemUnknown = "Cet environnement de bureau n’indique pas s’il est clair ou sombre\u00A0: l’application reste donc claire."
        override val landscape = "Le paysage suit l’heure de la journée"
        override val landscapeHint =
            "Lever du soleil, plein jour, coucher du soleil et ciel nocturne sur l’écran d’accueil. Si l’option est désactivée, le coucher du soleil reste toujours affiché."
        override val workingTime = "Temps de travail"
        override val dailyTarget = "À effectuer par jour"
        override val dailyTargetName = "Heures à effectuer par jour"
        override val dailyTargetUnit = "heures par jour ouvré"
        override val weeklyTarget = "À effectuer par semaine"
        override val weeklyTargetName = "Heures à effectuer par semaine"
        override val weeklyTargetUnit = "heures par semaine, pour les rapports"
        override val overtime = "Heures supplémentaires"
        override val overtimeTracking = "Suivi des heures supplémentaires"
        override val overtimeHint =
            "Les jours ouvrés, ajoute les heures effectuées en plus des heures à effectuer par jour\u00A0; les autres jours, toutes les heures. Les heures manquantes sont déduites une fois la journée terminée."
        override val startDate = "Date de début"
        override val startDateName = "Date de début du solde d’heures"
        override val pickStartDate = "Choisir la date de début"
        override val warning = "Avertissement"
        override val startDateMissing =
            "Aucune date de début n’est définie\u00A0: le solde repart donc de zéro chaque jour. Saisissez le jour à partir duquel il doit compter."
        override val startToday = "Commencer aujourd’hui"
        override val workdays = "Jours ouvrés"
        override val noWorkdays =
            "Sans jours ouvrés, toutes les heures enregistrées comptent comme heures supplémentaires."
        override val daysOff = "Congés et absences"
        override val daysOffHint =
            "Vacances, jours fériés et jours de maladie. Il n’y a pas d’heures à effectuer ces jours-là, donc rien n’y manque."
        // Without a full stop, because the day can end with that of a short month
        override fun daysOffAdded(days: String) = "Ajouté\u00A0: $days"
        override val noDaysOff = "Aucun congé pour l’instant."
        override val removeTitle = "Retirer ce congé\u00A0?"
        override val remove = "Retirer"
        override fun removeDays(days: String) = "Retirer $days"
        override val removeHint =
            "Ses jours ouvrés ont de nouveau des heures à effectuer, et celles qui y manquent sont de nouveau déduites."
        override val removeSynced = "Il vient d’absence.io\u00A0: la prochaine synchronisation l’ajoutera de nouveau."
        override val fromAbsenceIo = "d’absence.io"
        override val firstDay = "Premier jour"
        override val firstDayName = "Premier jour de congé"
        override val pickFirstDay = "Choisir le premier jour de congé"
        override val firstDayExample = "p. ex. 24 nov. 2026"
        override val lastDay = "Dernier jour"
        override val lastDayName = "Dernier jour de congé"
        override val pickLastDay = "Choisir le dernier jour de congé"
        override val sameDay = "Même jour"
        override val reason = "Motif"
        override val reasonName = "Motif des congés"
        override val reasonExample = "p. ex. vacances"
        override val addDaysOff = "Ajouter des congés"
        override val importAbsences = "Importer les absences"
        override val importHint =
            "Ajoute vos absences approuvées d’absence.io à la liste «\u00A0$daysOff\u00A0», maintenant et à chaque démarrage de l’application."
        override val importHintUnused =
            "Ajoute vos absences approuvées d’absence.io à la liste «\u00A0$daysOff\u00A0», maintenant et à chaque démarrage de l’application. Elles ne comptent que si le suivi des heures supplémentaires est activé."
        override val sync = "Synchronisation"
        override val syncNow = "Synchroniser"
        override val testConnection = "Tester la connexion"
        override val keyId = "ID de clé"
        override val keyIdName = "ID de clé absence.io"
        override val keySecret = "Secret de clé"
        override val keySecretName = "Secret de clé absence.io"
        override val showSecret = "Afficher le secret"
        override val hideSecret = "Masquer le secret"
        override fun syncFailed(reason: String) = "La dernière synchronisation a échoué. $reason"
        override val syncing = "Synchronisation…"
        override val keysMissing = "Saisissez l’ID de clé et le secret pour synchroniser."
        override val notSynced = "Pas encore synchronisé."
        override fun lastSynced(time: String, absences: Int) =
            if (absences <= 1) "Dernière synchronisation\u00A0: $time. $absences absence dans la liste."
            else "Dernière synchronisation\u00A0: $time. $absences absences dans la liste."
        override val testing = "Test de la connexion…"
        override val connectionWorks = "La connexion fonctionne."
        override fun testFailed(reason: String) = "Le test de connexion a échoué. $reason"
        override val behavior = "Comportement"
        override val detectAway = "Détecter votre inactivité"
        override val detectAwayHint =
            "Affiche une fenêtre si le clavier et la souris restent inactifs pendant que le chronomètre est en cours"
        override val detectAwayUnavailable =
            "La détection d’inactivité n’est pas disponible dans cet environnement de bureau. Sous Linux, elle nécessite X11 avec la bibliothèque libXss, ou GNOME."
        override val awayAfter = "Inactif après"
        override val awayAfterName = "Inactif après, en minutes"
        override val awayAfterUnit = "minutes sans clavier ni souris"
        override val startAutomatically = "Démarrer automatiquement"
        override val startAutomaticallyHint = "Ouvrir TimewGUI à l’ouverture de votre session"
        override val startAutomaticallyUnavailable =
            "Seul un TimewGUI installé peut démarrer à l’ouverture de session. Cette copie est lancée depuis Gradle ou un fichier JAR."
        override val defaultTags = "Étiquettes par défaut"
        override val defaultTagsHint = "Étiquettes ajoutées automatiquement aux nouvelles tâches, comme «\u00A0travail\u00A0»"
        override val pdfReports = "Rapports PDF"
        override val folder = "Dossier"
        override val folderDialog = "Dossier des rapports PDF"
        override val savedHere = "Les rapports exportés sont enregistrés ici."
        override val savedHereLater = "Les rapports exportés sont enregistrés ici. Le premier crée le dossier."
        override val chooseFolder = "Choisir un dossier…"
        override val defaultFolder = "Utiliser le dossier par défaut"
    }

    override val language: LanguageTexts = object : LanguageTexts {
        override val title = "Langue"
        override fun system(language: String) = "Système ($language)"
        override val report = "Signaler une erreur de traduction"
        override val noBrowser = "Le navigateur n’a pas pu être ouvert. Copiez cette adresse\u00A0:"
        override val note =
            "TimewGUI parle désormais la langue de votre système. Vous pouvez en choisir une autre dans les paramètres."
        override val openSettings = "Ouvrir les paramètres"
    }

    override val input: InputTexts = object : InputTexts {
        override val notANumber = "Saisissez un nombre, par exemple 7,5."
        override fun hoursTo(max: Int) = "Saisissez un nombre d’heures de 0 à $max."
        override fun minutes(first: Int, last: Int) = "Saisissez un nombre entier de $first à $last."
        override val day = "Écrivez le jour ainsi\u00A0: 24 nov. 2026 ou 24/11/2026."
        override val noSuchDay = "Ce jour n’existe pas."
        override val yearRange = "Saisissez un jour entre 2000 et 2099."
        override val startInFuture = "La date de début ne peut pas être dans le futur."
        override val lastBeforeFirst = "Le dernier jour est avant le premier."
        override val alreadyOff = "Figure déjà dans les congés et absences."
        override fun stays(reason: String, value: String) = "$reason En attendant, $value reste en vigueur."
        override fun defaultStays(reason: String) = "$reason En attendant, la valeur par défaut reste en vigueur."
    }

    override val aiSetup: AiSetupTexts = object : AiSetupTexts {
        override val title = "Accès IA"
        override val allow = "Autoriser les applications IA à utiliser TimewGUI"
        override val allowHint =
            "Votre application IA peut lire, modifier et supprimer vos entrées de temps et vos tâches. Ce qu’elle lit est transmis au fournisseur de cette IA."
        override val notInstalled =
            "Pour configurer une application IA, TimewGUI doit être installé. Cette copie est lancée depuis Gradle ou un fichier JAR."
        override val connect = "Connecter votre application IA"
        override val startsItself =
            "Votre application IA démarre TimewGUI elle-même. Désactiver l’option prend effet aussitôt, même pour les applications déjà connectées."
        override val other = "Autre"
        override val copy = "Copier"
        override val copied = "Copié"
        override val copyCommand = "Copier la commande"
        override val copyJson = "Copier le JSON"
        override val runInTerminal = "Exécutez cette commande dans un terminal."
        override val runInCommandPrompt = "Exécutez cette commande dans l’Invite de commandes, pas dans PowerShell."
        override val codexToo = "L’application Codex et son extension pour éditeur y ont alors accès aussi."
        override val claudeDesktop =
            "Dans Claude, ouvrez Settings, Developer, Edit Config. Ajoutez ceci au fichier, puis quittez Claude et rouvrez-le."
        override fun addTo(file: String) = "Ajoutez ceci à $file, puis redémarrez l’application."
        override fun addToCopilot(file: String) = "Ajoutez ceci à $file. VS Code et Copilot CLI lisent tous deux ce fichier."
        override val otherApps =
            "La plupart des applications IA acceptent ceci dans leurs paramètres MCP. Certaines donnent un autre nom à «\u00A0mcpServers\u00A0»."
        override val merge = "Si «\u00A0mcpServers\u00A0» s’y trouve déjà, ajoutez seulement la partie «\u00A0timewgui\u00A0»."
    }

    override val about: AboutTexts = object : AboutTexts {
        override val title = "À propos de TimewGUI"
        override val openReleases = "Ouvrir la page des versions"
        override val versionUnknown = "(version inconnue)"
        override val noUpdates =
            "TimewGUI ne recherche pas les mises à jour de lui-même. La dernière version et ses nouveautés se trouvent ici\u00A0:"
        override val missingTitle = "Timewarrior introuvable"
        override val missing =
            "TimewGUI fonctionne avec timew, l’outil en ligne de commande de Timewarrior. Installez-le, puis redémarrez TimewGUI."
        override val openGuide = "Ouvrir le guide d’installation"
        override val quit = "Quitter"
    }
}
