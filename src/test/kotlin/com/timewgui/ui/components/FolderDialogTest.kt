package com.timewgui.ui.components

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class FolderDialogTest {

    @Test
    fun `the dialog starts in what exists of the folder`(@TempDir home: File) {
        val file = File(home, "report.pdf").apply { writeText("") }

        assertEquals(home, nearestFolder(home))
        assertEquals(home, nearestFolder(File(home, "TimewGUI/Exports")))
        assertEquals(home, nearestFolder(File(file, "below a file")))
    }
}
