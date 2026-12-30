package com.sonivo.service.playback

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession

/** The playback service has to be exported for Android Auto and Bluetooth, so it checks who is asking. */
@OptIn(UnstableApi::class)
object Callers {
    private val known = setOf("com.google.android.projection.gearhead", "com.google.android.googlequicksearchbox", "com.google.android.wearable.app")

    /** A negative user id: before Android 9 the system passes media buttons on without naming a caller. Browsers always carry a real one. */
    fun mayConnect(context: Context, c: MediaSession.ControllerInfo): Boolean = c.uid == Process.myUid() || c.isTrusted || c.uid < 0 || allowed(context.packageManager, c.packageName, c.uid)

    /** The car, the watch, the assistant and the system may read the library. An app that only has notification access may not. */
    fun mayBrowse(context: Context, c: MediaSession.ControllerInfo): Boolean = c.uid == Process.myUid() || allowed(context.packageManager, c.packageName, c.uid)

    internal fun allowed(pm: PackageManager, name: String, uid: Int): Boolean {
        val app = try { pm.getApplicationInfo(name, 0) } catch (_: PackageManager.NameNotFoundException) { return false }
        // A caller can claim any package name; it only counts together with the matching user id.
        if (app.uid != uid) return false
        return name in known || app.flags and ApplicationInfo.FLAG_SYSTEM != 0
    }
}
