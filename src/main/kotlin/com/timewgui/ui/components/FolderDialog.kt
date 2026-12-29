package com.timewgui.ui.components

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import kotlinx.coroutines.CancellationException
import java.awt.KeyboardFocusManager
import java.io.File

/**
 * Lets the user choose a folder in the system's own dialog, or in Java's where a Linux desktop has none. It starts in
 * [current], or in what exists of its path. Null if the user cancels.
 */
internal suspend fun chooseFolder(title: String, current: File): Result<File?> {
    val start = nearestFolder(current)?.let(::PlatformFile)
    val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
    suspend fun open(parent: FileKitDialogParent?) =
        FileKit.openDirectoryPicker(directory = start, dialogSettings = FileKitDialogSettings(title = title, parent = parent))?.file
    return try {
        val chosen = try {
            open(window?.let(FileKitDialogParent::awt))
        } catch (e: IllegalArgumentException) {
            // A chosen folder that isn't on this computer fails the same way, but only after the dialog
            if (e.message?.startsWith("The AWT dialog parent") != true) throw e
            // The desktop doesn't know our window. The dialog then opens on its own.
            open(parent = null)
        }
        Result.success(chosen)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    } catch (e: LinkageError) {
        // A part of the system that the dialog needs is missing
        Result.failure(e)
    }
}

/** [folder] or the closest folder above it that exists. */
internal fun nearestFolder(folder: File): File? = generateSequence(folder.absoluteFile) { it.parentFile }.firstOrNull(File::isDirectory)
