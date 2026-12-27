package com.timewgui.domain.system

import java.io.File
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class AppVersionTest {

    @Test
    fun `the app shows the version it is built and packaged as`() {
        val properties = Properties().apply { File("gradle.properties").inputStream().use(::load) }
        assertEquals(properties.getProperty("appVersion"), appVersion)
    }
}
