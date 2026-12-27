package com.timewgui.domain.system

import kotlin.test.Test
import kotlin.test.assertEquals

class SystemThemeTest {

    @Test
    fun `reads the answer of the desktop portal`() {
        assertEquals(true, parsePortalIsDark("(<<uint32 1>>,)\n"))
        assertEquals(false, parsePortalIsDark("(<<uint32 2>>,)\n"))
        assertEquals(false, parsePortalIsDark("(<<uint32 0>>,)\n"))
        assertEquals(null, parsePortalIsDark(""))
    }

    @Test
    fun `reads the setting of GNOME`() {
        assertEquals(true, parseGnomeIsDark("'prefer-dark'\n"))
        assertEquals(false, parseGnomeIsDark("'default'\n"))
        assertEquals(null, parseGnomeIsDark("No such key"))
    }
}
