package com.timewgui.domain.text

import java.io.IOException

/** An error that says in the user's language what went wrong. Its own message is the English text. */
interface Explained {
    val phrase: Phrase
}

class ExplainedException(override val phrase: Phrase, cause: Throwable? = null) : IOException(phrase.english, cause), Explained

/** What went wrong, for the user. An error of another program or of the system keeps its own words. */
fun Throwable.asPhrase(ifSilent: (Texts) -> String = { it.errors.unknown }): Phrase {
    if (this is Explained) return phrase
    val words = message?.takeIf { it.isNotBlank() } ?: return Phrase(ifSilent)
    return Phrase { words }
}

/** A [sentence] that ends with what went wrong. */
fun Throwable.reasonIn(sentence: ErrorTexts.(reason: String) -> String): Phrase {
    val reason = asPhrase()
    return Phrase { it.errors.sentence(reason.say(it)) }
}
