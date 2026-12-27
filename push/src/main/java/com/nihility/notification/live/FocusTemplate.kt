package com.nihility.notification.live

import com.xiaomi.xmsf.push.notification.FocusNotificationSafety
import org.json.JSONException
import org.json.JSONObject

/** An image of the template, by its key in the notification's `miui.focus.pics` extra. */
internal data class Picture(val key: String, val darkKey: String?)

/** A running clock. [at] is when it started, or when it ends if it counts down. */
internal data class Timer(val at: Long, val countDown: Boolean)

/** @property points positions on the bar, from 0 to 1 */
internal data class Progress(
    val percent: Int,
    val color: Int? = null,
    val points: List<Float> = emptyList(),
    val tracker: Picture? = null,
    val end: Picture? = null,
)

/** Either [key] names an action in the `miui.focus.actions` extra, or [intentUri] describes it. */
internal data class FocusAction(
    val key: String?,
    val title: String?,
    val icon: String?,
    val intentType: Int,
    val intentUri: String?,
)

/** What a Xiaomi focus notification says, independent of which of its templates says it. */
internal data class LiveUpdate(
    val title: String?,
    val text: String?,
    /** A second line, for details that only the expanded notification has room for. */
    val details: String?,
    val tag: String?,
    /** The few characters shown in the status bar. */
    val chip: String?,
    val timer: Timer?,
    val progress: Progress?,
    val pictures: List<Picture>,
    val actions: List<FocusAction>,
    /** Whether this follows something that is still happening. */
    val ongoing: Boolean,
    val alertOnUpdate: Boolean,
    val cancel: Boolean,
    val timeoutMillis: Long?,
    val sequence: Long?,
)

/**
 * Reads the JSON of `miui.focus.param`.
 *
 * The fields come from Xiaomi's template library, linked from
 * https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2131. A template is a combination of
 * components, each stored under its own name, so reading every component covers all templates.
 */
internal object FocusTemplate {
    private const val DEFAULT_TIMEOUT_MINUTES = 720L

    /** A protocol 1 template that marks when the shop accepts the order and the courier leaves. */
    private const val FOOD_DELIVERY = "foodDelivery"
    private val FOOD_DELIVERY_STAGES = listOf(
        FocusNotificationSafety.PORTABLE_MERCHANT_STAGE_PROGRESS / 100f,
        FocusNotificationSafety.PORTABLE_COURIER_STAGE_PROGRESS / 100f,
    )

    /**
     * The status bar hides a text completely if it is wider than 74dp, about 5.2 times its size of
     * 14sp. This is in tenths of that size, see [width].
     */
    private const val CHIP_WIDTH = 52

    private val MEASURE = Regex(
        """\d+(\.\d+)?\s*(米|公里|千米|小时|分钟|分|秒|单|号|桌|件|元|%|km|m|min|h)(?![a-zA-Z])"""
    )

    fun parse(json: String?): LiveUpdate? {
        val root = try {
            JSONObject(json ?: return null)
        } catch (_: JSONException) {
            return null
        }
        // Protocol 1 has no wrapper and only one text component, stored at the root.
        val param = root.obj("param_v2") ?: root
        val base = param.obj("baseInfo") ?: param
        val chat = param.obj("chatInfo")
        val highlight = param.obj("highlightInfo")
        val price = param.obj("highlightInfoV3")
        val cover = param.obj("coverInfo")
        val iconText = param.obj("iconTextInfo")
        val match = param.obj("competitionIconTextInfo")
        val hint = param.obj("hintInfo")
        val multi = param.obj("multiProgressInfo")
        val island = param.obj("param_island")
        val summary = island?.obj("bigIslandArea")
        val texts = listOfNotNull(base, chat, cover, iconText, highlight)

        val clocks = listOfNotNull(
            summary?.obj("sameWidthDigitInfo")?.obj("timerInfo"),
            highlight?.obj("timerInfo"), chat?.obj("timerInfo"), hint?.obj("timerInfo"),
            match?.obj("timerInfo"), match?.obj("subTimerInfo"),
        )
        val timer = clocks.firstNotNullOfOrNull(::runningTimer)
        val progress = progress(param, multi)

        val title = match?.let(::score)
            ?: texts.firstNotNullOfOrNull(::headline)
            ?: price?.let { join(" ", it.text("primaryText"), it.text("secondaryText")) }
            ?: highlight?.let { clocks.firstNotNullOfOrNull(::pausedTimer) ?: it.text("subContent") }
            ?: hint?.text("title")
            ?: param.text("ticker") ?: param.text("aodTitle")
        val text = join(
            " · ",
            texts.firstNotNullOfOrNull { join(separator(it, "showContentDivider"), it.text("content"), it.text("subContent")) }
                ?: param.text("description"),
            multi?.text("title"),
        ).takeUnless { it == title }
        val details = join(" · ", hint?.let { hintLine(it, title) }, match?.let(::matchLine))

        val finished = progress != null && progress.percent >= 100
        val ongoing = !finished &&
            (param.optBoolean("updatable") || timer != null || progress != null)
        return LiveUpdate(
            title = title,
            text = text ?: details,
            details = details.takeIf { text != null },
            tag = base.text("specialTitle") ?: price?.text("highLightText"),
            chip = chip(summary, param, texts, timer, progress, multi),
            timer = timer,
            progress = progress,
            pictures = pictures(param, summary),
            actions = actions(param, hint, price),
            ongoing = ongoing,
            alertOnUpdate = param.optBoolean("enableFloat"),
            cancel = param.optBoolean("cancel"),
            timeoutMillis = timeout(param, ongoing),
            sequence = param.text("sequence")?.toLongOrNull(),
        )
    }

    private fun headline(info: JSONObject): String? = join(
        separator(info, "showDivider"),
        info.text("frontTitle"), info.text("title"), info.text("subTitle"), info.text("extraTitle"),
    )

    private fun separator(info: JSONObject, flag: String) = if (info.optBoolean(flag)) " | " else " "

    private fun score(match: JSONObject) = join(
        " ",
        match.text("content"),
        "${match.text("title") ?: "-"} : ${match.text("subTitle") ?: "-"}",
        match.text("subContent"),
    )

    private fun matchLine(match: JSONObject) = join(
        " · ", match.text("field"), match.text("subField"), match.text("note"), match.text("subNote"),
    )

    /** Type 2 labels its values ("时间 9:20开场"); type 1 has a value and a tag. */
    private fun hintLine(hint: JSONObject, title: String?): String? {
        val value = hint.text("title").takeUnless { it == title }
            ?: hint.obj("timerInfo")?.let(::pausedTimer)
        return if (hint.optInt("type") == 1) {
            join(" · ", value, hint.text("content"))
        } else {
            join(
                " · ",
                value?.let { join(" ", hint.text("content"), it) },
                hint.text("subTitle")?.let { join(" ", hint.text("subContent"), it) },
            )
        }
    }

    private fun progress(param: JSONObject, multi: JSONObject?): Progress? {
        if (multi != null && multi.has("progress")) {
            // The nodes divide the bar into equal parts, each ending in a node.
            val nodes = multi.optInt("points").coerceIn(0, 4)
            return Progress(
                percent = multi.optInt("progress").coerceIn(0, 100),
                color = color(multi.text("color")),
                points = (1..nodes).map { it.toFloat() / nodes },
            )
        }
        val info = param.obj("progressInfo") ?: param
        val percent = info.optInt("progress", -1).takeIf { it >= 0 } ?: return null
        val end = info.text(if (percent >= 100) "picEnd" else "picEndUnselected") ?: info.text("picEnd")
        return Progress(
            percent = percent.coerceAtMost(100),
            color = color(info.text("colorProgress")) ?: color(info.text("colorProgressEnd")),
            points = when {
                info.text("picMiddle") != null -> listOf(0.5f)
                param.text("scene") == FOOD_DELIVERY -> FOOD_DELIVERY_STAGES
                else -> emptyList()
            },
            tracker = info.picture("picForward"),
            end = end?.let { Picture(it, null) },
        )
    }

    /** The island shows the most important value on its right, next to the camera. */
    private fun chip(
        summary: JSONObject?, param: JSONObject, texts: List<JSONObject>,
        timer: Timer?, progress: Progress?, multi: JSONObject?,
    ): String? {
        if (summary != null) {
            val digits = summary.obj("sameWidthDigitInfo") ?: summary.obj("fixedWidthDigitInfo")
            if (digits != null) {
                if (digits.obj("timerInfo")?.let(::runningTimer) != null) return null
                val value = digits.obj("timerInfo")?.let(::pausedTimer) ?: digits.text("digit")
                fit(null, value, digits.text("content"))?.let { return it }
            }
            val ring = summary.obj("progressTextInfo")
            val percent = ring?.obj("progressInfo")?.optInt("progress", -1)?.takeIf { it >= 0 }
            val value = fit(ring) ?: fit(summary) ?: fit(summary.obj("imageTextInfoRight"))
                ?: percent?.let { "$it%" } ?: fit(summary.obj("imageTextInfoLeft"))
            if (value != null) return value
        }
        if (timer != null) return null
        param.text("ticker")?.let { fit(null, it, null) }?.let { return it }
        val phrases = listOf(param.text("ticker")) +
            texts.flatMap { listOf(it.text("title"), it.text("subTitle"), it.text("extraTitle")) }
        phrases.firstNotNullOfOrNull(::brief)?.let { return it }
        multi?.text("title")?.let { fit(null, it, null) }?.let { return it }
        texts.firstNotNullOfOrNull { brief(it.text("content")) }?.let { return it }
        // A bar with pictures shows a journey, whose percentage means nothing to the reader.
        return progress?.takeIf { it.tracker == null && it.points.isEmpty() }?.let { "${it.percent}%" }
    }

    private fun fit(component: JSONObject?): String? = component?.obj("textInfo")?.let {
        fit(it.text("frontTitle"), it.text("title"), it.text("content"))
    }

    /** The main text with as much of its surroundings as there is room for. */
    private fun fit(front: String?, main: String?, back: String?): String? {
        if (main == null || width(main) > CHIP_WIDTH) return null
        // A bare number is followed by its unit.
        val space = if (main.last().isDigit() && back?.first()?.isDigit() == false) "" else " "
        val withBack = "$main$space$back".takeIf { back != null && width(it) <= CHIP_WIDTH } ?: main
        return "$front $withBack".takeIf { front != null && width(it) <= CHIP_WIDTH } ?: withBack
    }

    /** The part of a longer text that says how far or how long it still is. */
    private fun brief(text: String?): String? {
        val measure = MEASURE.find(text ?: return null)?.value ?: return null
        val part = text.split('｜', '|', '，', '·', ' ').firstOrNull { measure in it }
        // "100米后右转" is as clear without the third character.
        return fit(null, part?.replace("${measure}后", measure), null) ?: fit(null, measure, null)
    }

    private fun width(text: String): Int = text.sumOf {
        val tenths = when {
            it.code >= 0x2E80 -> 10
            it in " .,:|" -> 3
            it in "%mw" -> 9
            else -> 6
        }
        tenths
    }

    private fun pictures(param: JSONObject, summary: JSONObject?): List<Picture> {
        // Type 1 is the application's own icon, which the system shows anyway.
        val picture = param.obj("picInfo")?.takeIf { it.optInt("type") != 1 }
        return listOfNotNull(
            param.obj("iconTextInfo")?.obj("animIconInfo")
                ?.let { icon -> icon.text("src")?.let { Picture(it, icon.text("srcDark")) } },
            param.obj("chatInfo")?.picture("picProfile"),
            param.obj("coverInfo")?.picture("picCover"),
            param.obj("competitionIconTextInfo")?.picture("compIcon"),
            picture?.picture("pic"),
            Picture("miui.focus.pic_large", "miui.focus.pic_large_dark"),
            param.obj("highlightInfo")?.picture("picFunction"),
            param.obj("baseInfo")?.picture("picFunction"),
            summary?.obj("imageTextInfoLeft")?.obj("picInfo")?.picture("pic"),
        )
    }

    private fun actions(param: JSONObject, hint: JSONObject?, price: JSONObject?): List<FocusAction> {
        val buttons = listOf("actions", "textButton").flatMap { name ->
            val array = param.optJSONArray(name)
            (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }
        }
        return (buttons + listOfNotNull(hint?.obj("actionInfo"), price?.obj("actionInfo"))).map {
            FocusAction(
                key = it.text("action"),
                title = it.text("actionTitle"),
                icon = it.text("actionIcon"),
                intentType = it.optInt("actionIntentType"),
                intentUri = it.text("actionIntent"),
            )
        }
    }

    /** Odd types count: -1 and -3 down, 1 and 3 up. The even types next to them are paused. */
    private fun runningTimer(info: JSONObject): Timer? {
        val at = info.optLong("timerWhen")
        return when (info.optInt("timerType")) {
            -1, -3 -> Timer(at, countDown = true)
            1, 3 -> Timer(at, countDown = false)
            else -> null
        }?.takeIf { at > 0 }
    }

    private fun pausedTimer(info: JSONObject): String? {
        val passed = info.optLong("timerSystemCurrent") - info.optLong("timerWhen")
        val seconds = when (info.optInt("timerType")) {
            -2, -4 -> -passed
            2, 4 -> passed
            else -> return null
        } / 1000
        if (seconds < 0 || info.optLong("timerWhen") <= 0) return null
        val minutesAndSeconds = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
        return if (seconds >= 3600) "${seconds / 3600}:$minutesAndSeconds" else minutesAndSeconds
    }

    private fun timeout(param: JSONObject, ongoing: Boolean): Long? {
        val minutes = param.optLong("timeout")
        return when {
            minutes < 0 -> 5_000L
            minutes > 0 -> minutes * 60_000L
            ongoing -> DEFAULT_TIMEOUT_MINUTES * 60_000L
            else -> null
        }
    }

    /** `#RRGGBB` or `#AARRGGBB`; Xiaomi's own examples sometimes leave out the `#`. */
    internal fun color(value: String?): Int? {
        val digits = value?.removePrefix("#") ?: return null
        val number = digits.toLongOrNull(16) ?: return null
        return when (digits.length) {
            6 -> (number or 0xFF000000).toInt()
            8 -> number.toInt()
            else -> null
        }
    }

    private fun join(separator: String, vararg parts: String?): String? =
        parts.filterNotNull().joinToString(separator).ifEmpty { null }

    private fun JSONObject.obj(name: String): JSONObject? = optJSONObject(name)

    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).trim().ifEmpty { null }

    private fun JSONObject.picture(name: String): Picture? =
        text(name)?.let { Picture(it, text(name + "Dark")) }
}
