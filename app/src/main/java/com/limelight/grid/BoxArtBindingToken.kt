package com.limelight.grid

/** Identifies the host currently shown by a row, independently of a background load's lifetime. */
internal class BoxArtBindingToken(val computerUuid: String?) {
    fun matches(current: BoxArtBindingToken?): Boolean =
        computerUuid != null && computerUuid == current?.computerUuid
}
