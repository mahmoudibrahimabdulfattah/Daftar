package com.mk.daftar.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The line icons from the approved design (24×24 viewBox, 1.7 stroke, round caps and joins).
 * They are drawn in black and tinted by [com.mk.daftar.core.designsystem.component.DaftarIcon].
 * Directional icons (arrows, chevrons) mirror in RTL; gold and fingerprint do not.
 */
object DaftarIcons {
    val Book: ImageVector by lazy {
        lineIcon(
            "Book",
            "M7 3H17A2 2 0 0 1 19 5V19A2 2 0 0 1 17 21H7A2 2 0 0 1 5 19V5A2 2 0 0 1 7 3Z M9 " +
                "3v18m3-12h4m-4 4h4",
        )
    }

    val Home: ImageVector by lazy {
        lineIcon(
            "Home",
            "m3 10 9-7 9 7v10H3Z M9 20v-7h6v7",
        )
    }

    val Gold: ImageVector by lazy {
        lineIcon(
            "Gold",
            "m6 7-3 11h18L18 7Z M6 7h12M8 11h8",
        )
    }

    /** A solid ingot for gold category tiles: one even-odd path whose lower seam is cut out to the tile. */
    val GoldBar: ImageVector by lazy {
        ImageVector.Builder("GoldBar", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                pathData = addPathNodes("M6 5H18L22 16V19H2V16Z M4.5 15L3.8 17H20.2L19.5 15Z"),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
            .build()
    }

    val Bank: ImageVector by lazy {
        lineIcon(
            "Bank",
            "m3 8 9-5 9 5H3Zm2 3v7m7-7v7m7-7v7M3 21h18",
        )
    }

    val Wallet: ImageVector by lazy {
        lineIcon(
            "Wallet",
            "M5 5H19A2 2 0 0 1 21 7V18A2 2 0 0 1 19 20H5A2 2 0 0 1 3 18V7A2 2 0 0 1 5 5Z M3 8h18m-5 " +
                "5h5v4h-5z",
        )
    }

    val Note: ImageVector by lazy {
        lineIcon(
            "Note",
            "M5 3h14v18H5Zm4 5h6m-6 4h6m-6 4h4",
        )
    }

    val Heart: ImageVector by lazy {
        lineIcon(
            "Heart",
            "M20 5c-3-3-7 0-8 2-1-2-5-5-8-2-5 5 3 11 8 15 5-4 13-10 8-15Z",
        )
    }

    val Settings: ImageVector by lazy {
        lineIcon(
            "Settings",
            "M4 7h16M4 17h16 M6 7A3 3 0 1 0 12 7A3 3 0 1 0 6 7Z M13 17A3 3 0 1 0 19 17A3 3 0 1 0 13 " +
                "17Z",
        )
    }

    val Eye: ImageVector by lazy {
        lineIcon(
            "Eye",
            "M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12Z",
        )
    }

    val EyeOff: ImageVector by lazy {
        lineIcon(
            "EyeOff",
            "m3 3 18 18M9 5c7-2 13 7 13 7s-2 4-6 6M6 6c-3 2-4 6-4 6s4 7 10 7m-3-9 5 5",
        )
    }

    val Back: ImageVector by lazy {
        lineIcon(
            "Back",
            "m14 5-7 7 7 7",
        )
    }

    val Plus: ImageVector by lazy {
        lineIcon(
            "Plus",
            "M12 4v16M4 12h16",
        )
    }

    val Lock: ImageVector by lazy {
        lineIcon(
            "Lock",
            "M7 10H17A2 2 0 0 1 19 12V19A2 2 0 0 1 17 21H7A2 2 0 0 1 5 19V12A2 2 0 0 1 7 10Z M8 " +
                "10V7a4 4 0 0 1 8 0v3m-4 5v2",
        )
    }

    val Fingerprint: ImageVector by lazy {
        lineIcon(
            "Fingerprint",
            "M4 12a8 8 0 0 1 16 0m-12 6v-6a4 4 0 0 1 8 0v7m-4-7v10M4 16v3m16-3v3",
        )
    }

    val Refresh: ImageVector by lazy {
        lineIcon(
            "Refresh",
            "M20 9a8 8 0 1 0 0 6M20 3v6h-6",
        )
    }

    val Check: ImageVector by lazy {
        lineIcon(
            "Check",
            "m5 12 5 5L20 7",
        )
    }

    val Trash: ImageVector by lazy {
        lineIcon(
            "Trash",
            "M4 6h16M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M6 6v13a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V6M10 10v7m4-7v7",
        )
    }

    val Phone: ImageVector by lazy {
        lineIcon(
            "Phone",
            "M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM11 18h2",
        )
    }

    val Numerals: ImageVector by lazy {
        lineIcon(
            "Numerals",
            "m10 4-3 16M17 4l-3 16M5 9h15M4 15h15",
        )
    }

    val Alert: ImageVector by lazy {
        lineIcon(
            "Alert",
            "m12 3 10 18H2Z M12 9v5m0 3v1",
        )
    }

    val Chevron: ImageVector by lazy {
        lineIcon(
            "Chevron",
            "m9 5 7 7-7 7",
        )
    }

    val Close: ImageVector by lazy {
        lineIcon(
            "Close",
            "m6 6 12 12M6 18 18 6",
        )
    }

    val Backspace: ImageVector by lazy {
        lineIcon(
            "Backspace",
            "m8 5-6 7 6 7h13V5Zm4 4 6 6m-6 0 6-6",
        )
    }

    val Clock: ImageVector by lazy {
        lineIcon(
            "Clock",
            "M3 12A9 9 0 1 0 21 12A9 9 0 1 0 3 12Z M12 7v5l3 2",
        )
    }

    val Export: ImageVector by lazy {
        lineIcon(
            "Export",
            "M4 14v6h16v-6M12 3v12m-5-7 5-5 5 5",
        )
    }

    val Import: ImageVector by lazy {
        lineIcon(
            "Import",
            "M4 14v6h16v-6M12 3v12m-5-5 5 5 5-5",
        )
    }

    val Offline: ImageVector by lazy {
        lineIcon(
            "Offline",
            "m3 3 18 18M3 9c3-3 5-4 9-4s7 1 9 4M6 13c2-2 4-3 7-2m-4 5 3-1 3 1M12 20h.01",
        )
    }

    val Edit: ImageVector by lazy {
        lineIcon(
            "Edit",
            "m4 16 12-12 4 4L8 20H4Zm9-9 4 4",
        )
    }

    /** Investments: a small column chart outline, the category glyph for broker accounts. */
    val Investments: ImageVector by lazy {
        lineIcon(
            "Investments",
            "M4 20V10h4v10M10 20V4h4v16M16 20V7h4v13M3 20h18",
        )
    }

    /** A circled "i" for an explanation that opens on tap. */
    val Info: ImageVector by lazy {
        lineIcon(
            "Info",
            "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z M12 11v5.5 M12 7.6v.01",
        )
    }

    val Calendar: ImageVector by lazy {
        lineIcon(
            "Calendar",
            "M5 6H19A2 2 0 0 1 21 8V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V8A2 2 0 0 1 5 6Z M8 3V7M16 " +
                "3V7M3 11H21",
        )
    }

    val CloudRestore: ImageVector by lazy {
        lineIcon(
            "CloudRestore",
            "M8 7.5A6 6 0 0 0 6 11a4 4 0 0 0 0 8h12a4 4 0 0 0 .8-7.9A6 6 0 0 0 16 7.5M12 3v11m-3-3 3 3 3-3",
        )
    }

    val NewNotebook: ImageVector by lazy {
        lineIcon(
            "NewNotebook",
            "M12 7C9 5 6 5 3 5v14c3 0 6 0 9 2 3-2 6-2 9-2V5c-3 0-6 0-9 2Zm0 0v14m5-11v5m-2.5-2.5h5",
        )
    }

    val FileRestore: ImageVector by lazy {
        lineIcon(
            "FileRestore",
            "M5 3h9l5 5v13H5ZM14 3v5h5M15 13a3.5 3.5 0 1 0 0 3m0-6v3h-3",
        )
    }

    val Globe: ImageVector by lazy {
        lineIcon(
            "Globe",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z M8 12a4 9 0 1 0 8 0a4 9 0 1 0 -8 0Z M3 12h18",
        )
    }

    val Sun: ImageVector by lazy {
        lineIcon(
            "Sun",
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5",
        )
    }

    val Moon: ImageVector by lazy {
        lineIcon(
            "Moon",
            "M20.5 13.5A9 9 0 0 1 10.5 3a9 9 0 1 0 10 10.5Z",
        )
    }

    val ThemeAuto: ImageVector by lazy {
        lineIcon(
            "ThemeAuto",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z M12 3v18m3-15v12m3-9v6",
        )
    }

    val Key: ImageVector by lazy {
        lineIcon(
            "Key",
            "M11 17a4 4 0 1 1-8 0 4 4 0 1 1 8 0M9.83 14.17 20 4M17.5 6.5 20 9M14.5 9.5 17 12",
        )
    }

    val Shield: ImageVector by lazy {
        lineIcon(
            "Shield",
            "m12 3 8 3v6c0 4-3 7-8 9-5-2-8-5-8-9V6Z",
        )
    }

    val CloudUp: ImageVector by lazy {
        lineIcon(
            "CloudUp",
            "M7 18H6a4 4 0 0 1-.5-8A6.5 6.5 0 0 1 18 8a5 5 0 0 1 0 10h-1M12 21V11m-3 3 3-3 3 3",
        )
    }

    val Hourglass: ImageVector by lazy {
        lineIcon(
            "Hourglass",
            "M5 3h14M5 21h14M7 3v3c0 3 3 4 5 6-2 2-5 3-5 6v3M17 3v3c0 3-3 4-5 6 2 2 5 3 5 6v3M9 6h6m-6 12h6",
        )
    }

    val DoorLock: ImageVector by lazy {
        lineIcon(
            "DoorLock",
            "M9 21H4V3h11v6M7 12h1 M13.5 15h6a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-6a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5Z M14 15v-2a2.5 2.5 0 0 1 5 0v2",
        )
    }

    val TrendUp: ImageVector by lazy {
        lineIcon(
            "TrendUp",
            "m4 17 6-6 4 3 6-7m-6 0h6v6",
        )
    }

    val TrendDown: ImageVector by lazy {
        lineIcon(
            "TrendDown",
            "m4 7 6 6 4-3 6 7m-6 0h6v-6",
        )
    }

    val Chart: ImageVector by lazy {
        lineIcon(
            "Chart",
            "M4 4v16h17M7 15l4-5 4 3 5-7",
        )
    }

    val Pin: ImageVector by lazy {
        lineIcon(
            "Pin",
            "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2Z M5.35 12a0.65 0.65 0 1 0 1.3 0a0.65 0.65 0 1 0 -1.3 0Z M9.35 12a0.65 0.65 0 1 0 1.3 0a0.65 0.65 0 1 0 -1.3 0Z M13.35 12a0.65 0.65 0 1 0 1.3 0a0.65 0.65 0 1 0 -1.3 0Z M17.35 12a0.65 0.65 0 1 0 1.3 0a0.65 0.65 0 1 0 -1.3 0Z",
        )
    }

    val Grid4: ImageVector by lazy {
        lineIcon(
            "Grid4",
            "M4.5 3h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5Z M15.5 3h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5Z M4.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5Z M15.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5Z",
        )
    }

    val ArrowForward: ImageVector by lazy {
        lineIcon(
            "ArrowForward",
            "M4 12h16m-7-7 7 7-7 7",
        )
    }

    val Zakat: ImageVector by lazy {
        lineIcon(
            "Zakat",
            "M11.5 6a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0Z M3 12h3v8H3M6 13l3-3h3a2 2 0 0 1 0 4h-2m2 0h4l3-2a1.4 1.4 0 0 1 2 2l-5 5H6",
        )
    }

    val Calculator: ImageVector by lazy {
        lineIcon(
            "Calculator",
            "M7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2Z M8 7h8M8 12h1m6 0h1M8 16h1m6 0h1",
        )
    }

    val Compare: ImageVector by lazy {
        lineIcon(
            "Compare",
            "M4 7h16m-4-4 4 4-4 4M20 17H4m4-4-4 4 4 4",
        )
    }
}

private fun lineIcon(name: String, pathData: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(
        pathData = addPathNodes(pathData),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.7f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
    .build()
