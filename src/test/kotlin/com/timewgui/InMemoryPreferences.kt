package com.timewgui

import java.util.prefs.AbstractPreferences
import java.util.prefs.Preferences
import java.util.prefs.PreferencesFactory

/**
 * Preferences that are gone with the process. On Windows and macOS, tests use them instead of the user's settings,
 * because there the preferences can't be moved to another directory. Set up in build.gradle.kts.
 */
class InMemoryPreferencesFactory : PreferencesFactory {
    private val user = InMemoryPreferences(null, "")
    private val system = InMemoryPreferences(null, "")

    override fun userRoot(): Preferences = user

    override fun systemRoot(): Preferences = system
}

class InMemoryPreferences(private val parentNode: InMemoryPreferences?, name: String) :
    AbstractPreferences(parentNode, name) {

    private val values = mutableMapOf<String, String>()
    private val children = mutableMapOf<String, InMemoryPreferences>()

    override fun getSpi(key: String): String? = values[key]

    override fun putSpi(key: String, value: String) {
        values[key] = value
    }

    override fun removeSpi(key: String) {
        values.remove(key)
    }

    override fun keysSpi(): Array<String> = values.keys.toTypedArray()

    override fun childrenNamesSpi(): Array<String> = children.keys.toTypedArray()

    override fun childSpi(name: String): AbstractPreferences = children.getOrPut(name) { InMemoryPreferences(this, name) }

    override fun removeNodeSpi() {
        parentNode?.children?.remove(name())
    }

    override fun syncSpi() {}

    override fun flushSpi() {}
}
