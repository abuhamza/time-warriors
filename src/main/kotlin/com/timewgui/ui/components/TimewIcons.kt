package com.timewgui.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The outlined Material icons that the app uses. They are here because the library that has them all,
 * material-icons-extended, takes up 36 MiB. To add one, copy its path from `materialiconsoutlined/24px.svg`
 * in https://github.com/google/material-design-icons.
 *
 * Copyright The Android Open Source Project, licensed under the Apache License, Version 2.0:
 * https://www.apache.org/licenses/LICENSE-2.0
 */
object TimewIcons {
    val Add = icon("Add", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2Z")
    val ArrowForward = icon("ArrowForward", "M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8l-8-8Z", mirrored = true)
    val Assessment = icon(
        "Assessment",
        "M19 3L5 3c-1.1 0-2 0.9-2 2v14c0 1.1 0.9 2 2 2h14c1.1 0 2-0.9 2-2L21 5c0-1.1-0.9-2-2-2ZM19 19L5 19L5 5h14v14ZM7 10h2v7L7 17ZM11 7h2v10h-2ZM15 13h2v4h-2Z"
    )
    val CalendarMonth = icon(
        "CalendarMonth",
        "M19 4h-1V2h-2v2H8V2H6v2H5C3.89 4 3.01 4.9 3.01 6L3 20c0 1.1 0.89 2 2 2h14c1.1 0 2-0.9 2-2V6C21 4.9 20.1 4 19 4ZM19 20H5V10h14V20ZM19 8H5V6h14V8ZM9 14H7v-2h2V14ZM13 14h-2v-2h2V14ZM17 14h-2v-2h2V14ZM9 18H7v-2h2V18ZM13 18h-2v-2h2V18ZM17 18h-2v-2h2V18Z"
    )
    val Check = icon("Check", "M9 16.17L4.83 12l-1.42 1.41L9 19L21 7l-1.41-1.41L9 16.17Z")
    val CheckBox = icon(
        "CheckBox",
        "M19 3L5 3c-1.1 0-2 0.9-2 2v14c0 1.1 0.9 2 2 2h14c1.1 0 2-0.9 2-2L21 5c0-1.1-0.9-2-2-2ZM19 19L5 19L5 5h14v14ZM17.99 9l-1.41-1.42l-6.59 6.59l-2.58-2.57l-1.42 1.41l4 3.99Z"
    )
    val CheckCircle = icon(
        "CheckCircle",
        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10s10-4.48 10-10S17.52 2 12 2ZM12 20c-4.41 0-8-3.59-8-8s3.59-8 8-8s8 3.59 8 8s-3.59 8-8 8ZM16.59 7.58L10 14.17l-2.59-2.58L6 13l4 4l8-8Z"
    )
    val ChevronLeft = icon("ChevronLeft", "M15.41 7.41L14 6l-6 6l6 6l1.41-1.41L10.83 12l4.58-4.59Z")
    val ChevronRight = icon("ChevronRight", "M10 6L8.59 7.41L13.17 12l-4.58 4.59L10 18l6-6l-6-6Z")
    val Close = icon(
        "Close",
        "M19 6.41L17.59 5L12 10.59L6.41 5L5 6.41L10.59 12L5 17.59L6.41 19L12 13.41L17.59 19L19 17.59L13.41 12L19 6.41Z"
    )
    val DragIndicator = icon(
        "DragIndicator",
        "M11 18c0 1.1-0.9 2-2 2s-2-0.9-2-2s0.9-2 2-2s2 0.9 2 2ZM9 10c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2ZM9 4c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2ZM15 8c1.1 0 2-0.9 2-2s-0.9-2-2-2s-2 0.9-2 2s0.9 2 2 2ZM15 10c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2ZM15 16c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2Z"
    )
    val Edit = icon(
        "Edit",
        "M14.06 9.02l0.92 0.92L5.92 19L5 19v-0.92l9.06-9.06M17.66 3c-0.25 0-0.51 0.1-0.7 0.29l-1.83 1.83l3.75 3.75l1.83-1.83c0.39-0.39 0.39-1.02 0-1.41l-2.34-2.34c-0.2-0.2-0.45-0.29-0.71-0.29ZM14.06 6.19L3 17.25L3 21h3.75L17.81 9.94l-3.75-3.75Z"
    )
    val ExpandMore = icon("ExpandMore", "M16.59 8.59L12 13.17L7.41 8.59L6 10l6 6l6-6l-1.41-1.41Z")
    val Globe = icon(
        "Globe",
        "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20ZM18.9 8h-2.95a15.65 15.65 0 0 0-1.38-3.56A8.03 8.03 0 0 1 18.9 8ZM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 1.91-3.96ZM4.26 14a8.2 8.2 0 0 1 0-4h3.38a16.5 16.5 0 0 0 0 4H4.26ZM5.08 16h2.95c.32 1.25.78 2.45 1.38 3.56A8 8 0 0 1 5.08 16ZM8.03 8H5.08a8 8 0 0 1 4.33-3.56A15.65 15.65 0 0 0 8.03 8ZM12 19.96A14.1 14.1 0 0 1 10.09 16h3.82A14.1 14.1 0 0 1 12 19.96ZM14.34 14H9.66a14.7 14.7 0 0 1 0-4h4.68a14.7 14.7 0 0 1 0 4ZM14.59 19.56c.6-1.11 1.06-2.31 1.38-3.56h2.95a8.03 8.03 0 0 1-4.33 3.56ZM16.36 14a16.5 16.5 0 0 0 0-4h3.38a8.2 8.2 0 0 1 0 4h-3.38Z"
    )
    val Home = icon("Home", "M12 5.69l5 4.5V18h-2v-6H9v6H7v-7.81l5-4.5M12 3L2 12h3v8h6v-6h2v6h6v-8h3L12 3Z")
    val Info = icon(
        "Info",
        "M11 7h2v2h-2ZM11 11h2v6h-2ZM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10s10-4.48 10-10S17.52 2 12 2ZM12 20c-4.41 0-8-3.59-8-8s3.59-8 8-8s8 3.59 8 8s-3.59 8-8 8Z"
    )
    val KeyboardArrowLeft = icon("KeyboardArrowLeft", "M15.41 16.59L10.83 12l4.58-4.59L14 6l-6 6l6 6l1.41-1.41Z", mirrored = true)
    val KeyboardArrowRight = icon("KeyboardArrowRight", "M8.59 16.59L13.17 12L8.59 7.41L10 6l6 6l-6 6l-1.41-1.41Z", mirrored = true)
    val Label = icon(
        "Label",
        "M17.63 5.84C17.27 5.33 16.67 5 16 5L5 5.01C3.9 5.01 3 5.9 3 7v10c0 1.1 0.9 1.99 2 1.99L16 19c0.67 0 1.27-0.33 1.63-0.84L22 12l-4.37-6.16ZM16 17H5V7h11l3.55 5L16 17Z",
        mirrored = true
    )
    val MoreVert = icon(
        "MoreVert",
        "M12 8c1.1 0 2-0.9 2-2s-0.9-2-2-2s-2 0.9-2 2s0.9 2 2 2ZM12 10c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2ZM12 16c-1.1 0-2 0.9-2 2s0.9 2 2 2s2-0.9 2-2s-0.9-2-2-2Z"
    )
    val PlayArrow = icon("PlayArrow", "M10 8.64L15.27 12L10 15.36V8.64M8 5v14l11-7L8 5Z")
    val Refresh = icon(
        "Refresh",
        "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-0.82 2.33-3.04 4-5.65 4c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14 0.69 4.22 1.78L13 11h7V4l-2.35 2.35Z"
    )
    val Repeat = icon("Repeat", "M7 7h10v3l4-4l-4-4v3L5 5v6h2L7 7ZM17 17L7 17v-3l-4 4l4 4v-3h12v-6h-2v4Z")
    val Search = icon(
        "Search",
        "M15.5 14h-0.79l-0.28-0.27C15.41 12.59 16 11.11 16 9.5C16 5.91 13.09 3 9.5 3S3 5.91 3 9.5S5.91 16 9.5 16c1.61 0 3.09-0.59 4.23-1.57l0.27 0.28v0.79l5 4.99L20.49 19l-4.99-5ZM9.5 14C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5S14 7.01 14 9.5S11.99 14 9.5 14Z"
    )
    val Settings = icon(
        "Settings",
        "M19.43 12.98c0.04-0.32 0.07-0.64 0.07-0.98c0-0.34-0.03-0.66-0.07-0.98l2.11-1.65c0.19-0.15 0.24-0.42 0.12-0.64l-2-3.46c-0.09-0.16-0.26-0.25-0.44-0.25c-0.06 0-0.12 0.01-0.17 0.03l-2.49 1c-0.52-0.4-1.08-0.73-1.69-0.98l-0.38-2.65C14.46 2.18 14.25 2 14 2h-4c-0.25 0-0.46 0.18-0.49 0.42l-0.38 2.65c-0.61 0.25-1.17 0.59-1.69 0.98l-2.49-1c-0.06-0.02-0.12-0.03-0.18-0.03c-0.17 0-0.34 0.09-0.43 0.25l-2 3.46c-0.13 0.22-0.07 0.49 0.12 0.64l2.11 1.65c-0.04 0.32-0.07 0.65-0.07 0.98c0 0.33 0.03 0.66 0.07 0.98l-2.11 1.65c-0.19 0.15-0.24 0.42-0.12 0.64l2 3.46c0.09 0.16 0.26 0.25 0.44 0.25c0.06 0 0.12-0.01 0.17-0.03l2.49-1c0.52 0.4 1.08 0.73 1.69 0.98l0.38 2.65c0.03 0.24 0.24 0.42 0.49 0.42h4c0.25 0 0.46-0.18 0.49-0.42l0.38-2.65c0.61-0.25 1.17-0.59 1.69-0.98l2.49 1c0.06 0.02 0.12 0.03 0.18 0.03c0.17 0 0.34-0.09 0.43-0.25l2-3.46c0.12-0.22 0.07-0.49-0.12-0.64l-2.11-1.65ZM17.45 11.27c0.04 0.31 0.05 0.52 0.05 0.73c0 0.21-0.02 0.43-0.05 0.73l-0.14 1.13l0.89 0.7l1.08 0.84l-0.7 1.21l-1.27-0.51l-1.04-0.42l-0.9 0.68c-0.43 0.32-0.84 0.56-1.25 0.73l-1.06 0.43l-0.16 1.13l-0.2 1.35h-1.4l-0.19-1.35l-0.16-1.13l-1.06-0.43c-0.43-0.18-0.83-0.41-1.23-0.71l-0.91-0.7l-1.06 0.43l-1.27 0.51l-0.7-1.21l1.08-0.84l0.89-0.7l-0.14-1.13c-0.03-0.31-0.05-0.54-0.05-0.74s0.02-0.43 0.05-0.73l0.14-1.13l-0.89-0.7l-1.08-0.84l0.7-1.21l1.27 0.51l1.04 0.42l0.9-0.68c0.43-0.32 0.84-0.56 1.25-0.73l1.06-0.43l0.16-1.13l0.2-1.35h1.39l0.19 1.35l0.16 1.13l1.06 0.43c0.43 0.18 0.83 0.41 1.23 0.71l0.91 0.7l1.06-0.43l1.27-0.51l0.7 1.21l-1.07 0.85l-0.89 0.7l0.14 1.13ZM12 8c-2.21 0-4 1.79-4 4s1.79 4 4 4s4-1.79 4-4s-1.79-4-4-4ZM12 14c-1.1 0-2-0.9-2-2s0.9-2 2-2s2 0.9 2 2s-0.9 2-2 2Z"
    )
    val Stop = icon("Stop", "M16 8v8H8V8h8m2-2H6v12h12V6Z")
    val Timeline = icon(
        "Timeline",
        "M23 8c0 1.1-0.9 2-2 2c-0.18 0-0.35-0.02-0.51-0.07l-3.56 3.55C16.98 13.64 17 13.82 17 14c0 1.1-0.9 2-2 2s-2-0.9-2-2c0-0.18 0.02-0.36 0.07-0.52l-2.55-2.55C10.36 10.98 10.18 11 10 11c-0.18 0-0.36-0.02-0.52-0.07l-4.55 4.56C4.98 15.65 5 15.82 5 16c0 1.1-0.9 2-2 2s-2-0.9-2-2s0.9-2 2-2c0.18 0 0.35 0.02 0.51 0.07l4.56-4.55C8.02 9.36 8 9.18 8 9c0-1.1 0.9-2 2-2s2 0.9 2 2c0 0.18-0.02 0.36-0.07 0.52l2.55 2.55C14.64 12.02 14.82 12 15 12c0.18 0 0.36 0.02 0.52 0.07l3.55-3.56C19.02 8.35 19 8.18 19 8c0-1.1 0.9-2 2-2S23 6.9 23 8Z"
    )
    val Timer = icon(
        "Timer",
        "M15 1H9v2h6V1ZM11 14h2V8h-2V14ZM19.03 7.39l1.42-1.42c-0.43-0.51-0.9-0.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9s9-4.03 9-9C21 10.88 20.26 8.93 19.03 7.39ZM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7s7 3.13 7 7S15.87 20 12 20Z"
    )
    val Warning = icon("Warning", "M1 21h22L12 2L1 21ZM13 18h-2v-2h2v2ZM13 14h-2v-4h2v4Z")

    /** An icon of 24 by 24 from SVG path data. [mirrored] turns it around in right-to-left layouts. */
    private fun icon(name: String, path: String, mirrored: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored)
            .addPath(addPathNodes(path), fill = SolidColor(Color.Black), strokeLineWidth = 1f, strokeLineJoin = StrokeJoin.Bevel, strokeLineMiter = 1f)
            .build()
}
