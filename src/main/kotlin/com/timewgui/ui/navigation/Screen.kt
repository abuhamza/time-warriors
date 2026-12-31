package com.timewgui.ui.navigation

import com.timewgui.domain.text.Texts

/** Navigation screens for the app. */
enum class Screen {
    DASHBOARD, TIMELINE, REPORTS, TAGS, TASKS, SETTINGS;

    /** The name it has in the sidebar. */
    fun title(texts: Texts): String = when (this) {
        DASHBOARD -> texts.common.home
        TIMELINE -> texts.common.timeline
        REPORTS -> texts.common.reports
        TAGS -> texts.common.tags
        TASKS -> texts.common.tasks
        SETTINGS -> texts.common.settings
    }
}
