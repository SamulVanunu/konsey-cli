package io.github.samulvanunu.konsey.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Tasarımdaki çizgisel SVG ikonları (24x24, stroke). Ek ikon kütüphanesi gerekmez. */
object KIcons {

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},${cy} a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx},$y h${w - 2 * rx} a$rx,$rx 0 0 1 $rx,$rx v${h - 2 * rx} a$rx,$rx 0 0 1 ${-rx},$rx " +
            "h${-(w - 2 * rx)} a$rx,$rx 0 0 1 ${-rx},${-rx} v${-(h - 2 * rx)} a$rx,$rx 0 0 1 $rx,${-rx} z"

    private fun icon(name: String, stroke: Float = 1.8f, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun filled(name: String, d: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black))
        }.build()

    val Settings = icon(
        "settings", 1.8f, circle(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"
    )
    val Clipboard = icon(
        "clipboard", 2f, rect(8f, 2f, 8f, 4f, 1f),
        "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"
    )
    val Link = icon(
        "link", 1.8f,
        "M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7",
        "M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7"
    )
    val Video = icon("video", 1.8f, rect(2f, 5f, 15f, 14f, 2f), "M17 10l5-3v10l-5-3")
    val Music = icon("music", 1.8f, "M9 18V5l12-2v13", circle(6f, 18f, 3f), circle(18f, 16f, 3f))
    val Scissors = icon(
        "scissors", 1.8f, circle(6f, 6f, 3f), circle(6f, 18f, 3f),
        "M20 4L8.1 15.9M14.5 14.5L20 20M8.1 8.1L12 12"
    )
    val Image = icon("image", 1.8f, rect(3f, 3f, 18f, 18f, 2f), circle(9f, 9f, 2f), "M21 15l-5-5L5 21")
    val Home = icon("home", 1.8f, "M3 10l9-7 9 7v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Download = icon("download", 1.8f, "M12 3v12M7 10l5 5 5-5M5 21h14")
    val Clock = icon("clock", 1.8f, circle(12f, 12f, 9f), "M12 7v5l3 2")
    val Sliders = icon("sliders", 1.8f, "M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6")
    val Back = icon("back", 1.8f, "M15 18l-6-6 6-6")
    val Next = icon("next", 2f, "M9 18l6-6-6-6")
    val Pause = icon("pause", 2f, "M9 5v14M15 5v14")
    val Close = icon("close", 2f, "M18 6L6 18M6 6l12 12")
    val Share = icon(
        "share", 1.8f, circle(18f, 5f, 3f), circle(6f, 12f, 3f), circle(18f, 19f, 3f),
        "M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"
    )
    val Retry = icon(
        "retry", 1.8f,
        "M3 12a9 9 0 0 1 15.5-6.2L21 8M21 3v5h-5M21 12a9 9 0 0 1-15.5 6.2L3 16M3 21v-5h5"
    )
    val Search = icon("search", 2f, circle(11f, 11f, 7f), "M20 20l-4-4")
    val Check = icon("check", 3f, "M5 12l5 5 9-10")
    val Playlist = icon("playlist", 1.8f, "M3 6h13M3 12h13M3 18h9M17 15v6l5-3z")
    val Play = filled("play", "M8 5v14l11-7z")
    val PauseFilled = filled("pause_f", "M6 5h4v14H6zM14 5h4v14h-4z")
    val SkipNext = filled("skip_next", "M6 6l8.5 6L6 18zM16 6h2v12h-2z")
    val SkipPrev = filled("skip_prev", "M18 6l-8.5 6L18 18zM6 6h2v12H6z")
    val Library = icon("library", 1.8f, rect(3f, 3f, 7f, 7f, 1.5f), rect(14f, 3f, 7f, 7f, 1.5f), rect(3f, 14f, 7f, 7f, 1.5f), rect(14f, 14f, 7f, 7f, 1.5f))
    val Fullscreen = icon("fullscreen", 2f, "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5")
    val FullscreenExit = icon("fullscreen_exit", 2f, "M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5")
    val Pip = icon("pip", 1.8f, rect(2f, 4f, 20f, 16f, 2f), rect(12f, 12f, 7f, 5f, 1f))
    val Shuffle = icon("shuffle", 1.8f, "M16 3h5v5M4 20L21 3M21 16v5h-5M15 15l6 6M4 4l5 5")
    val Repeat = icon("repeat", 1.8f, "M17 1l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 23l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3")
    val RepeatOne = icon("repeat_one", 1.8f, "M17 1l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 23l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3M11 10h1v5")
    val Subtitles = icon("subtitles", 1.8f, rect(2f, 5f, 20f, 14f, 2f), "M6 12h4M14 12h4M6 15h8M16 15h2")
    val Replay = icon("replay", 1.8f, "M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5")
    val Forward = icon("forward", 1.8f, "M21 12a9 9 0 1 1-3-6.7L21 8M21 3v5h-5")
    val ChevronDown = icon("chevron_down", 2f, "M6 9l6 6 6-6")
    val Moon = icon("moon", 1.8f, "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z")
    val Folder = icon("folder", 1.8f, "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Terminal = icon("terminal", 1.8f, "M4 17l6-6-6-6M12 19h8")
    val ChevronUp = icon("chevron_up", 2f, "M6 15l6-6 6 6")
    val ChevronRight = icon("chevron_right", 2f, "M9 6l6 6-6 6")
    val Queue = icon("queue", 1.8f, "M3 6h18M3 12h12M3 18h12M19 14v6M16 17h6")
    val More = filled("more", "M12 5.5a1.6 1.6 0 1 0 0 .01zM12 12a1.6 1.6 0 1 0 0 .01zM12 18.5a1.6 1.6 0 1 0 0 .01z")
    val Trash = icon("trash", 1.8f, "M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14M10 11v6M14 11v6")
    val Plus = icon("plus", 2f, "M12 5v14M5 12h14")
    val Brightness = icon("brightness", 1.8f, circle(12f, 12f, 4f), "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val Volume = icon("volume", 1.8f, "M11 5L6 9H2v6h4l5 4zM15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14")
}
