package io.github.nanunic9379.rideplan.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The glyphs of the social networks RidePlan is on (#518), drawn as vectors close to the official
 * ones and in their own colours: shown with Image, never tinted.
 */
object BrandIcons {
    /** The Facebook "f" in white on its blue circle. */
    val Facebook: ImageVector = ImageVector.Builder(name = "Facebook", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        // White under the circle: it shows through where the "f" is cut out of it.
        .addPath(pathData = addPathNodes("M12,0.3a11.7,11.7 0 1 1 0,23.4a11.7,11.7 0 1 1 0,-23.4z"), fill = SolidColor(Color.White))
        .addPath(
            pathData = addPathNodes(
                "M9.101,23.691v-7.98H6.627v-3.667h2.474v-1.58c0,-4.085 1.848,-5.978 5.858,-5.978 0.401,0 0.955,0.042 1.468,0.103" +
                    "a8.68,8.68 0 0 1 1.141,0.195v3.325a8.623,8.623 0 0 0 -0.653,-0.036 26.805,26.805 0 0 0 -0.733,-0.009" +
                    "c-0.707,0 -1.259,0.096 -1.675,0.309a1.686,1.686 0 0 0 -0.679,0.622c-0.258,0.42 -0.374,0.995 -0.374,1.752v1.297" +
                    "h3.919l-0.386,2.103 -0.287,1.564h-3.246v8.245C19.396,23.238 24,18.179 24,12.044c0,-6.627 -5.373,-12 -12,-12" +
                    "s-12,5.373 -12,12c0,5.628 3.874,10.35 9.101,11.647z",
            ),
            fill = SolidColor(Color(0xFF0866FF)),
        )
        .build()

    private val instagramBrush = Brush.linearGradient(
        listOf(Color(0xFFFFD600), Color(0xFFFF0100), Color(0xFFD800B9), Color(0xFF7638FA)),
        start = Offset(3f, 21f),
        end = Offset(21f, 3f),
    )

    /** The Instagram camera: a rounded square, the lens and the dot, in the brand gradient. */
    val Instagram: ImageVector = ImageVector.Builder(name = "Instagram", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes("M7.6,2.5h8.8a5.1,5.1 0 0 1 5.1,5.1v8.8a5.1,5.1 0 0 1 -5.1,5.1H7.6a5.1,5.1 0 0 1 -5.1,-5.1V7.6a5.1,5.1 0 0 1 5.1,-5.1z"),
            stroke = instagramBrush,
            strokeLineWidth = 2f,
        )
        .addPath(
            pathData = addPathNodes("M12,7.6a4.4,4.4 0 1 1 0,8.8a4.4,4.4 0 1 1 0,-8.8z"),
            stroke = instagramBrush,
            strokeLineWidth = 2f,
        )
        .addPath(pathData = addPathNodes("M17.2,5.6a1.2,1.2 0 1 1 0,2.4a1.2,1.2 0 1 1 0,-2.4z"), fill = instagramBrush)
        .build()
}
