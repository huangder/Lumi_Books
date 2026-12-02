package com.huangder.lumibooks.ui.reader

import androidx.annotation.MainThread
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderTapZones
import com.huangder.lumibooks.domain.model.resolveReaderTapCell

/**
 * Customized tap zones of the open reader.
 *
 * The reader screen installs the zones while the user has customized them and removes them when it
 * leaves. Each engine asks [dispatch] at the point where it would otherwise split a plain tap into
 * previous page / menu / next page; links, notes and selections keep their priority. Only one
 * reader is open at a time, so a single slot is enough.
 */
internal object ReaderTapZoneHook {
    private class Installed(val zones: ReaderTapZones, val handler: (ReaderControl) -> Unit)

    @Volatile
    private var installed: Installed? = null

    val active: Boolean get() = installed != null

    /** Installs [zones]; [handler] runs the control of a tapped cell. Returns a token for [uninstall]. */
    @MainThread
    fun install(zones: ReaderTapZones, handler: (ReaderControl) -> Unit): Any =
        Installed(zones, handler).also { installed = it }

    @MainThread
    fun uninstall(token: Any) {
        if (installed === token) installed = null
    }

    /** Control of the cell under ([x], [y]) inside a [width] x [height] view, or null when not customized. */
    fun controlAt(x: Float, y: Float, width: Int, height: Int): ReaderControl? {
        val current = installed ?: return null
        if (width <= 0 || height <= 0) return null
        return current.zones[resolveReaderTapCell(x / width, y / height)]
    }

    /** Runs the zone under ([x], [y]) inside a [width] x [height] view; false when not customized. */
    fun dispatch(x: Float, y: Float, width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        return dispatchRatio(x / width, y / height)
    }

    /** Runs the zone at fractions of the reader size; false when not customized. */
    fun dispatchRatio(xRatio: Float, yRatio: Float): Boolean {
        val current = installed ?: return false
        current.handler(current.zones[resolveReaderTapCell(xRatio, yRatio)])
        return true
    }
}
