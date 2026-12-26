package com.nihility.notification.live

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import java.net.URISyntaxException

/**
 * Turns a notification that carries Xiaomi's focus template into an Android Live Update: a chip in
 * the status bar and a progress notification in the shade and on the lock screen.
 */
internal object LiveUpdates {
    const val PARAM = "miui.focus.param"
    const val PICTURES = "miui.focus.pics"
    private const val ACTIONS = "miui.focus.actions"
    private const val CALL_STYLE = "android.app.Notification\$CallStyle"
    private const val PROGRESS_STYLE = "android.app.Notification\$ProgressStyle"

    // The project compiles against API 34, so what API 36 added is spelled out here.
    private const val API_36 = 36
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val EXTRA_LIVE = "mipush.live"
    private const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
    private const val FLAG_PROMOTED_ONGOING = 0x00040000
    private const val PROGRESS_MAX = 1200
    private const val MAX_ACTIONS = 3

    @JvmStatic
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= API_36

    /** @param packageName the application the notification belongs to */
    @JvmStatic
    fun convert(
        context: Context, source: Notification, update: LiveUpdate, packageName: String,
    ): Notification {
        val extras = source.extras
        // Media controls are not a live update, and their actions have a layout of their own.
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return source
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val pictures = Pictures(extras.getBundle(PICTURES), night)

        // The system does not promote notifications that have views of their own.
        val builder = Notification.Builder.recoverBuilder(context, source)
            .setCustomContentView(null)
            .setCustomBigContentView(null)
            .setCustomHeadsUpContentView(null)
            .setColorized(false)
        update.title?.let(builder::setContentTitle)
        val lines = listOfNotNull(
            update.text ?: extras.getCharSequence(Notification.EXTRA_TEXT), update.details,
        )
        // Next to a bar there is no room for a second line.
        val onlyLine = if (update.progress == null) lines.firstOrNull() else lines.joinToString(" · ")
        builder.setContentText(onlyLine)
        update.tag?.let(builder::setSubText)
        update.pictures.firstNotNullOfOrNull(pictures::get)?.let(builder::setLargeIcon)
        actions(context, extras, pictures, update.actions, packageName)
            .takeIf { it.isNotEmpty() }?.let { builder.setActions(*it.toTypedArray()) }
        if (extras.getString(Notification.EXTRA_TEMPLATE) != CALL_STYLE) {
            builder.setStyle(
                update.progress?.let { progressStyle(it, pictures) }
                    ?: Notification.BigTextStyle().bigText(lines.joinToString("\n"))
            )
        }
        if (update.timer != null) {
            builder.setWhen(update.timer.at).setShowWhen(true)
                .setUsesChronometer(true).setChronometerCountDown(update.timer.countDown)
        }
        update.timeoutMillis?.let(builder::setTimeoutAfter)

        val live = Bundle()
        live.putBoolean(EXTRA_LIVE, update.ongoing)
        live.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, update.ongoing)
        if (update.ongoing) {
            builder.setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(!update.alertOnUpdate)
            update.chip?.let { live.putCharSequence(EXTRA_SHORT_CRITICAL_TEXT, it) }
        }
        return builder.addExtras(live).build()
    }

    /**
     * Shows the notification in the status bar. Applications declare a permission for this, which
     * those that only know Xiaomi's protocol lack, so only SystemUI itself can decide it for them.
     */
    fun promote(notification: Notification) {
        if (!isLive(notification)) return
        notification.extras.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        val promotable = Notification::class.java.getMethod("hasPromotableCharacteristics")
        if (promotable.invoke(notification) == true) {
            notification.flags = notification.flags or FLAG_PROMOTED_ONGOING
        }
    }

    @JvmStatic
    fun isLive(notification: Notification): Boolean = notification.extras.getBoolean(EXTRA_LIVE)

    /**
     * The system refuses a notification that asks for promotion if it is posted on behalf of
     * another application: checking that application's permission takes a privilege XMSF lacks.
     */
    fun withdrawRequest(notification: Notification) {
        notification.extras.remove(EXTRA_REQUEST_PROMOTED_ONGOING)
    }

    private fun progressStyle(progress: Progress, pictures: Pictures): Notification.Style {
        val styleClass = Class.forName(PROGRESS_STYLE)
        val style = styleClass.getConstructor().newInstance() as Notification.Style
        val int = Int::class.javaPrimitiveType!!

        fun element(type: String, value: Int): Any {
            val element = Class.forName("$PROGRESS_STYLE\$$type").getConstructor(int).newInstance(value)
            progress.color?.let { element.javaClass.getMethod("setColor", int).invoke(element, it) }
            return element
        }

        fun set(name: String, type: Class<*>, value: Any?) {
            styleClass.getMethod(name, type).invoke(style, value)
        }

        set(
            "setProgressSegments", List::class.java,
            listOf(element("Segment", PROGRESS_MAX)),
        )
        set(
            "setProgressPoints", List::class.java,
            // The system leaves out a point at the very end.
            progress.points.map {
                element("Point", (it * PROGRESS_MAX).toInt().coerceAtMost(PROGRESS_MAX - 1))
            },
        )
        set("setProgress", int, progress.percent * PROGRESS_MAX / 100)
        set("setProgressTrackerIcon", Icon::class.java, progress.tracker?.let(pictures::get))
        set("setProgressEndIcon", Icon::class.java, progress.end?.let(pictures::get))
        return style
    }

    private fun actions(
        context: Context, extras: Bundle, pictures: Pictures,
        actions: List<FocusAction>, packageName: String,
    ): List<Notification.Action> {
        val provided = extras.getBundle(ACTIONS)
        return actions.mapNotNull { action ->
            @Suppress("DEPRECATION")
            val original = action.key?.let { provided?.getParcelable<Notification.Action>(it) }
            // Xiaomi's round buttons may have only an icon, which Android does not show.
            val title = original?.title?.takeIf { it.isNotBlank() } ?: action.title
            val intent = pendingIntent(context, action, packageName) ?: original?.actionIntent
            if (title == null || intent == null) return@mapNotNull null
            val icon = original?.getIcon() ?: action.icon?.let { pictures[Picture(it, null)] }
            Notification.Action.Builder(icon, title, intent).build()
        }.take(MAX_ACTIONS)
    }

    /**
     * The address comes from the application or its server but would be opened with the rights of
     * this process, so it may only lead back to that application.
     */
    private fun pendingIntent(
        context: Context, action: FocusAction, packageName: String,
    ): PendingIntent? {
        val intent = try {
            Intent.parseUri(action.intentUri ?: return null, Intent.URI_INTENT_SCHEME)
        } catch (_: URISyntaxException) {
            return null
        }
        if ((intent.component?.packageName ?: packageName) != packageName) return null
        intent.selector = null
        intent.setPackage(packageName)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        val request = action.intentUri.hashCode()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return when (action.intentType) {
            2 -> PendingIntent.getBroadcast(context, request, intent.apply { this.flags = 0 }, flags)
            3 -> PendingIntent.getService(context, request, intent.apply { this.flags = 0 }, flags)
            else -> PendingIntent.getActivity(context, request, intent, flags)
        }
    }

    private class Pictures(private val icons: Bundle?, private val night: Boolean) {
        operator fun get(picture: Picture): Icon? =
            picture.darkKey?.takeIf { night }?.let(::icon) ?: icon(picture.key)

        @Suppress("DEPRECATION")
        private fun icon(key: String): Icon? = icons?.getParcelable(key)
    }
}
