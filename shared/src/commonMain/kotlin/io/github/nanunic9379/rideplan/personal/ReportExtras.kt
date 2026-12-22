package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.PrivateZone

/**
 * The files "Always" saves next to the PDF of a ride (#761). All of them sit in the one folder the
 * rider chose, named like the PDF with another extension, so that the "report already exists"
 * check, and any app syncing the folder, keep working on plain file names.
 *
 * [gpx] is the text of the track with the private zones cut out; [zipName] is a ZIP holding the
 * PDF and the GPX, and is only there when there is a GPX to put in it.
 */
class ReportExtras(val gpxName: String? = null, val gpx: String? = null, val zipName: String? = null) {
    /** File names written next to the PDF, in the order they are saved. */
    val names: List<String> get() = listOfNotNull(gpxName.takeIf { gpx != null }, zipName)

    val isEmpty: Boolean get() = names.isEmpty()

    companion object {
        val NONE = ReportExtras()

        /** The PDF's name without ".pdf": the base of every file saved with it. */
        fun baseName(pdfName: String): String = pdfName.removeSuffix(".pdf")

        /**
         * The extra files of the report [pdfName] for [points]. The GPX always has the private
         * [zones] applied, with no way to turn that off, and keeps the first and last km: the full
         * track outside the zones. A ZIP needs the GPX too, so it follows when the GPX is empty
         * (a ride entirely inside a zone) by not being made.
         */
        fun build(pdfName: String, rideName: String, points: List<TrackPoint>, zones: List<PrivateZone>, gpx: Boolean, zip: Boolean): ReportExtras {
            if (!gpx && !zip) return NONE
            val base = baseName(pdfName)
            val ride = OutingFacts.exportRide(rideName, points, zones, trimEnds = false) ?: return NONE
            val text = GpxExport.write(ride, rideName)
            return ReportExtras(
                gpxName = if (gpx) "$base.gpx" else null,
                gpx = text,
                zipName = if (zip) "$base.zip" else null,
            )
        }
    }
}

/**
 * Folders Android 11+ will not let an app keep (#761): the top of a storage volume, Download
 * itself and the app-specific areas under Android/. A sub-folder of Download is fine.
 */
object ReportFolderRules {
    /** [documentId] of the picked tree on the external-storage provider, such as "primary:Download". */
    fun refused(documentId: String): Boolean {
        val path = documentId.substringAfter(':', "").trim('/')
        if (path.isEmpty()) return true
        if (path.equals("Download", ignoreCase = true)) return true
        val parts = path.split('/')
        return parts[0].equals("Android", ignoreCase = true) &&
            parts.getOrNull(1)?.let { it.equals("data", ignoreCase = true) || it.equals("obb", ignoreCase = true) } == true
    }
}

/**
 * Whether a finished write counts as good (#761). A provider that uploads later (Nextcloud and other
 * cloud folders) reports no size or 0 until it is done, so those count as written, unverified; only a
 * size above 0 that differs from what was written is a failure. A write that throws is checked by the caller.
 */
object ReportWriteCheck {
    fun accepted(reportedSize: Long?, written: Long): Boolean = reportedSize == null || reportedSize <= 0L || reportedSize == written
}
