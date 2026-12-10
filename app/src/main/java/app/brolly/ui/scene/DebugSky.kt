package app.brolly.ui.scene

import app.brolly.data.Sky

/**
 * Debug builds only (MainActivity ignores the extras otherwise).
 * Review any scene: adb shell am start -n app.brolly/.MainActivity --es sky Thunder --es rain 5 --ez night true
 */
object DebugSky {
    var sky: Sky? = null
    var night: Boolean? = null
    var rain: Double? = null
    /** Force a skyline by id (see Skylines.ids), e.g. --es skyline tokyo. */
    var skyline: String? = null
}
