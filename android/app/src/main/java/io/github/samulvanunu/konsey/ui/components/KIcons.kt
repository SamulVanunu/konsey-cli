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
}
