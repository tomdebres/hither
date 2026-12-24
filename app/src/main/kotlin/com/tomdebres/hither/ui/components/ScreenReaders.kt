package com.tomdebres.hither.ui.components

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import java.lang.reflect.Field

/**
 * Compose describes the screen for accessibility only while something on the TV reads it (TOM-28, DECISIONS 428).
 *
 * Compose does that work on every scroll and every move of focus as soon as *any* accessibility service is on, and on a TV
 * the one that is on is seldom a screen reader: it is what gives a launcher the Home button, or remaps a remote's keys.
 * On the Shield, with Shield Launcher's two, it was 31% of the main thread's time while moving round Discover, for
 * nobody. Compose has no setting for it. It asks the system for the services once, keeps the answer and does nothing
 * where the answer is an empty list, so while every service is one that reads nothing ([readsTheScreen]) it is given that
 * empty list. With TalkBack, or anything that might read, Compose is left as it is.
 */
@Composable
fun DescribeOnlyForReaders() {
    val view = LocalView.current
    DisposableEffect(view) {
        val watch = ComposeServices.of(view)?.let { ReaderWatch(view, it) }
        watch?.start()
        onDispose { watch?.stop() }
    }
}

/**
 * Whether a service with these could be reading what is on the screen: it may ask for a window's content, it speaks or
 * otherwise tells a person what it hears (any feedback but the generic), or it listens for more than which window is
 * open. One that only filters keys, or only follows which app is in front, is none of these.
 */
internal fun readsTheScreen(capabilities: Int, feedbackType: Int, eventTypes: Int): Boolean =
    capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0 ||
        feedbackType and AccessibilityServiceInfo.FEEDBACK_GENERIC.inv() != 0 ||
        eventTypes and (AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED).inv() != 0

private fun AccessibilityServiceInfo.readsTheScreen() = readsTheScreen(capabilities, feedbackType, eventTypes)

/** Compose's own kept list of the services that are on, in the view it draws in. */
internal class ComposeServices private constructor(private val holder: Any, private val list: Field) {
    /** The list Compose keeps: null until it asks the system for it. */
    val kept: List<*>? get() = list.get(holder) as List<*>?

    /** No service is on, as far as Compose knows. */
    fun none() = list.set(holder, emptyList<AccessibilityServiceInfo>())

    /** Compose asks the system again the next time it wants to know. */
    fun askAgain() = list.set(holder, null)

    companion object {
        /**
         * Compose's for [view], or null where it is not kept as this Compose keeps it: then nothing is changed, and the
         * work is done as before. The names are kept from R8 in proguard-rules.pro; `ScreenReadersTest` fails when a new
         * Compose moves them.
         */
        fun of(view: View): ComposeServices? = try {
            val holder = view.javaClass.getDeclaredField("composeAccessibilityDelegate").apply { isAccessible = true }.get(view)!!
            ComposeServices(holder, holder.javaClass.getDeclaredField("_enabledServices").apply { isAccessible = true })
        } catch (_: ReflectiveOperationException) {
            null
        }
    }
}

/** Keeps [services] right for [view] as services come and go. */
private class ReaderWatch(private val view: View, private val services: ComposeServices) {
    private val manager = view.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { look() }
    private var silent = false

    // After Compose's own listener on the same change, which forgets the list: posted, whichever is told first.
    private val onState = AccessibilityManager.AccessibilityStateChangeListener { lookSoon() }
    private val onTouch = AccessibilityManager.TouchExplorationStateChangeListener { lookSoon() }

    // A reader turned on while a launcher's service is already on changes neither of those: the setting says so.
    private val onSetting = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = lookSoon()
    }
    private val onWindow = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = lookSoon()
        override fun onViewDetachedFromWindow(v: View) = Unit
    }

    fun start() {
        manager.addAccessibilityStateChangeListener(onState)
        manager.addTouchExplorationStateChangeListener(onTouch)
        view.addOnAttachStateChangeListener(onWindow)
        view.context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, onSetting)
        look()
    }

    fun stop() {
        manager.removeAccessibilityStateChangeListener(onState)
        manager.removeTouchExplorationStateChangeListener(onTouch)
        view.removeOnAttachStateChangeListener(onWindow)
        view.context.contentResolver.unregisterContentObserver(onSetting)
        handler.removeCallbacks(look)
        if (silent) services.askAgain()
    }

    private fun lookSoon() {
        handler.removeCallbacks(look)
        handler.post(look)
    }

    private fun look() {
        val quiet = !anyReader()
        if (quiet) services.none() else if (silent) services.askAgain()
        silent = quiet
    }

    /** A service that is running, or that the settings have on and the system is still starting, might read the screen. */
    private fun anyReader(): Boolean {
        if (manager.isTouchExplorationEnabled) return true
        if (manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.readsTheScreen() }) return true
        val on = Settings.Secure.getString(view.context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').filter { it.isNotBlank() }.map { ComponentName.unflattenFromString(it) }
        if (on.isEmpty()) return false
        val installed = manager.installedAccessibilityServiceList.associateBy { info ->
            info.resolveInfo?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
        }
        // One the system does not know is taken for a reader.
        return on.any { name -> name == null || installed[name]?.readsTheScreen() != false }
    }
}
