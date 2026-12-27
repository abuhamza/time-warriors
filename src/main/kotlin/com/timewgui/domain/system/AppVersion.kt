package com.timewgui.domain.system

private object Resources

/** The version of this copy of TimewGUI, such as "1.6.0". The build writes it into the file from `gradle.properties`. */
val appVersion: String by lazy { Resources.javaClass.getResource("/version.txt")!!.readText().trim() }
