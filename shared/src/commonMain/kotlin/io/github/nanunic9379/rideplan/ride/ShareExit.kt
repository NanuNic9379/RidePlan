package io.github.nanunic9379.rideplan.ride

/**
 * Every way a ride, a track, a report or a name leaves the phone (#6). Each one must apply the
 * rider's private zones ([ShareScrub], [SharePreview] or [PrivateZone.contains]).
 *
 * `PrivateZoneExportMatrixTest` has to cover every entry here (or name the test that does), so a
 * new exporter or share path starts by adding itself to this list and then fails that test until
 * it goes through the zone check.
 */
enum class ShareExit {
    /** One ride as a GPX file (share dialog). */
    GPX_FILE,

    /** One GPX file per day of a multi-day trip. */
    GPX_DAYS,

    /** "Export all rides": one GPX per saved ride, in a ZIP. */
    GPX_ALL_RIDES_ZIP,

    /** The ride link and its QR code, also the group link and its renewal. */
    RIDE_LINK_QR,

    /** The ride published to Nostr (payload and tags). */
    NOSTR_RIDE,

    /** The read-only follow link of a live share. */
    FOLLOW_LINK,

    /** The printable ride sheet as text. */
    RIDE_SHEET_TEXT,

    /** A recorded outing as a GPX file. */
    OUTING_GPX,

    /** The GPX and ZIP that go with the ride report. */
    REPORT_EXTRAS,

    /** The ride report PDF (covered by its own test, see the matrix). */
    REPORT_PDF,

    /** The road reports file. */
    ROAD_REPORTS_FILE,

    /** The position sent to the group while riding. */
    LIVE_POSITION,

    /** The weather request: where and when it asks. */
    WEATHER_FETCH,

    /** The ride name on the Home Screen widget. */
    WIDGET_RIDE_NAME,
}
