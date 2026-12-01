package io.github.nanunic9379.rideplan.personal

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.whats_new_201_map_markers
import io.github.nanunic9379.rideplan.resources.whats_new_202_first_launch
import io.github.nanunic9379.rideplan.resources.whats_new_410_compare
import io.github.nanunic9379.rideplan.resources.whats_new_410_csv
import io.github.nanunic9379.rideplan.resources.whats_new_410_replay
import io.github.nanunic9379.rideplan.resources.whats_new_410_report
import io.github.nanunic9379.rideplan.resources.whats_new_410_stats
import io.github.nanunic9379.rideplan.resources.whats_new_410_surface
import io.github.nanunic9379.rideplan.resources.whats_new_410_tour
import io.github.nanunic9379.rideplan.ui.AppIcons
import org.jetbrains.compose.resources.StringResource

/** One line of a release's highlights. */
class Highlight(val icon: ImageVector, val text: StringResource)

/** The highlights of one release; [offersTour] adds "Take the tour" to the dialog. */
class WhatsNewRelease(val code: Int, val items: List<Highlight>, val offersTour: Boolean = false)

/**
 * Every release with highlights, keyed by its official version code (v0.1.<code>), oldest first.
 * The one table to touch when a release brings something riders should know about: add a release
 * here and its strings in every language. `WhatsNewCoverageTest` fails when the newest entry falls
 * too far behind the version being built (see docs/handbook/maintainers.md, Releases).
 */
object WhatsNewHighlights {
    val releases: List<WhatsNewRelease> = listOf(
        WhatsNewRelease(
            240,
            listOf(
                Highlight(AppIcons.Pin, Res.string.whats_new_201_map_markers),
                Highlight(AppIcons.Info, Res.string.whats_new_202_first_launch),
            ),
        ),
        // Riding telemetry (#296) and the new guided tour (#295).
        WhatsNewRelease(
            410,
            listOf(
                Highlight(AppIcons.Document, Res.string.whats_new_410_report),
                Highlight(AppIcons.Play, Res.string.whats_new_410_replay),
                Highlight(AppIcons.Route, Res.string.whats_new_410_compare),
                Highlight(AppIcons.Chart, Res.string.whats_new_410_stats),
                Highlight(AppIcons.Moto, Res.string.whats_new_410_surface),
                Highlight(AppIcons.Upload, Res.string.whats_new_410_csv),
                Highlight(AppIcons.Explore, Res.string.whats_new_410_tour),
            ),
            offersTour = true,
        ),
    )

    val codes: Set<Int> get() = releases.mapTo(mutableSetOf()) { it.code }

    fun release(code: Int): WhatsNewRelease? = releases.firstOrNull { it.code == code }
}
