package io.github.nanunic9379.rideplan.profile

/**
 * What to tell the rider when they switch a photo layer on and the map has nothing to draw for it (#844).
 * Only the moment of the switch counts: opening the app with the layer already on says nothing.
 */
enum class PhotoLayerHint {
    /** No spot of the layer's kind is saved. */
    EMPTY_PHOTO,
    EMPTY_PHOTOGRAPHER,

    /** Spots of the kind exist, but every one has its own switch off. */
    ALL_OFF_PHOTO,
    ALL_OFF_PHOTOGRAPHER,
    ;

    companion object {
        /**
         * The hint for the change from [before] to [after], or null. [enabled] is the "hints" switch; a layer
         * that was already on, or one that has a spot to show, never gives one. When both layers are turned on
         * together the photo layer is told first.
         */
        fun forChange(before: AppSettings, after: AppSettings, spots: List<PhotoSpot>, enabled: Boolean = after.photoLayerHint): PhotoLayerHint? {
            if (!enabled) return null
            val photoOn = after.photoSpots && !before.photoSpots
            val photographerOn = after.photographerSpots && !before.photographerSpots
            return when {
                photoOn -> hintFor(PhotoSpotKind.PHOTO, spots)
                photographerOn -> hintFor(PhotoSpotKind.PHOTOGRAPHER, spots)
                else -> null
            }
        }

        private fun hintFor(kind: PhotoSpotKind, spots: List<PhotoSpot>): PhotoLayerHint? {
            val ofKind = spots.filter { it.effectiveKind == kind }
            val photo = kind == PhotoSpotKind.PHOTO
            return when {
                ofKind.isEmpty() -> if (photo) EMPTY_PHOTO else EMPTY_PHOTOGRAPHER
                ofKind.none { it.enabled } -> if (photo) ALL_OFF_PHOTO else ALL_OFF_PHOTOGRAPHER
                else -> null
            }
        }
    }
}
