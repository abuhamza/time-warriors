package com.timewgui.domain.text

/**
 * Something to say later, in the language that is in use then. What happens outside the screens is passed on like this,
 * so that a message already on the screen follows a change of the language.
 */
class Phrase(private val choose: (Texts) -> String) {
    fun say(texts: Texts): String = choose(texts)

    /** For logs and for AI apps. */
    val english: String get() = say(English)

    override fun equals(other: Any?) = other is Phrase && other.english == english
    override fun hashCode() = english.hashCode()
    override fun toString() = english
}
