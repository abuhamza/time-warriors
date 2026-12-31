package com.timewgui.ui.components

import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.system.appVersion
import com.timewgui.domain.text.English
import com.timewgui.domain.text.Phrase
import kotlin.test.Test
import kotlin.test.assertEquals

class VersionsTextTest {

    @Test
    fun `names both programs with their versions`() {
        assertEquals("TimewGUI $appVersion\nTimewarrior 1.7.1", versionsText(Result.success("1.7.1"), English))
    }

    @Test
    fun `says so when timew doesn't tell its version`() {
        val failure = Result.failure<String>(TimewException(Phrase { "timew --version timed out" }))
        assertEquals("TimewGUI $appVersion\nTimewarrior (version unknown)", versionsText(failure, English))
    }

    @Test
    fun `shows the app's own version before timew has answered`() {
        assertEquals("TimewGUI $appVersion\nTimewarrior \u2026", versionsText(null, English))
    }
}
