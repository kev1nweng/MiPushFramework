package com.nihility.notification.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The payloads follow the examples in Xiaomi's template library unless noted otherwise. */
class FocusTemplateTest {
    private fun parse(param: String) = FocusTemplate.parse("""{"param_v2":{$param}}""")!!

    @Test
    fun `ignores what is not a template`() {
        assertNull(FocusTemplate.parse(null))
        assertNull(FocusTemplate.parse("not json"))
    }

    @Test
    fun `reads protocol 1 as Amap posts it while walking`() {
        val update = FocusTemplate.parse(
            """{"protocol":1,"scene":"templateRevertProgressScene","aodTitle":"30米 左转",
               "ticker":"30米","reopen":"close","title":"30米","content":"左转进入中山路",
               "colorTitle":"#FFFFFF","enableFloat":false,"updatable":true}"""
        )!!
        assertEquals("30米", update.title)
        assertEquals("左转进入中山路", update.text)
        assertEquals("30米", update.chip)
        assertTrue(update.ongoing)
        assertFalse(update.alertOnUpdate)
        assertNull(update.progress)
        assertTrue(Picture("miui.focus.pic_large", "miui.focus.pic_large_dark") in update.pictures)
    }

    @Test
    fun `finds a chip text that the status bar can show while riding with Amap`() {
        fun chip(ticker: String, content: String) = FocusTemplate.parse(
            """{"protocol":1,"scene":"templateRevertProgressScene","ticker":"$ticker",
               "title":"$ticker","content":"$content","updatable":true}"""
        )!!.chip
        assertEquals("9米后右转", chip("9米后右转", "进入天宝路辅路｜高德导航中"))
        assertEquals("120米右转", chip("120米后右转", "进入天宝路辅路｜高德导航中"))
        assertEquals("120米", chip("120米后靠右行驶", "进入天宝路辅路｜高德导航中"))
        assertEquals("直行827米", chip("沿天宝路辅路", "直行827米｜高德导航中"))
        assertEquals("1.2公里", chip("沿天宝路辅路", "继续直行1.2公里｜高德导航中"))
        assertNull(chip("沿天宝路辅路", "高德导航中"))
    }

    @Test
    fun `reads a taxi with a journey bar`() {
        val update = parse(
            """"updatable":true,
               "baseInfo":{"type":2,"title":"距上车点","subTitle":"2.2公里","extraTitle":"6分钟",
                 "showDivider":true,"content":"京ABZ422","subContent":"白色","specialTitle":"顺风车"},
               "picInfo":{"type":1,"pic":"miui.focus.pic_app"},
               "progressInfo":{"progress":40,"colorProgress":"#FF8514","picForward":"miui.focus.pic_car",
                 "picMiddle":"miui.focus.pic_mid","picEnd":"miui.focus.pic_end",
                 "picEndUnselected":"miui.focus.pic_end_off"}"""
        )
        assertEquals("距上车点 | 2.2公里 | 6分钟", update.title)
        assertEquals("京ABZ422 白色", update.text)
        assertEquals("顺风车", update.tag)
        assertEquals("2.2公里", update.chip)
        assertEquals(
            Progress(
                percent = 40, color = 0xFFFF8514.toInt(), points = listOf(0.5f),
                tracker = Picture("miui.focus.pic_car", null),
                end = Picture("miui.focus.pic_end_off", null),
            ),
            update.progress,
        )
        assertFalse(update.pictures.any { it.key == "miui.focus.pic_app" })
    }

    @Test
    fun `divides the bar at the nodes`() {
        val update = parse(
            """"iconTextInfo":{"title":"洗涤剩余30分钟","content":"米家洗衣机","subContent":"阳台",
                 "showContentDivider":true,"animIconInfo":{"type":0,"src":"miui.focus.pic_washer"}},
               "multiProgressInfo":{"title":"正在排水","progress":35,"color":"3482FF","points":2}"""
        )
        assertEquals("洗涤剩余30分钟", update.title)
        assertEquals("米家洗衣机 | 阳台 · 正在排水", update.text)
        assertEquals("30分钟", update.chip)
        assertEquals("miui.focus.pic_washer", update.pictures.first().key)
        val progress = update.progress!!
        assertEquals(listOf(0.5f, 1f), progress.points)
        assertEquals(0xFF3482FF.toInt(), progress.color)
        assertTrue(update.ongoing)
    }

    @Test
    fun `is over once the bar is full`() {
        val update = parse(
            """"updatable":true,"baseInfo":{"title":"已送达","content":"请取餐"},
               "progressInfo":{"progress":100,"picEnd":"on","picEndUnselected":"off"}"""
        )
        assertFalse(update.ongoing)
        assertNull(update.timeoutMillis)
        assertEquals("on", update.progress!!.end!!.key)
    }

    @Test
    fun `takes the chip from the right side of the island`() {
        fun chip(area: String) = parse(
            """"ticker":"车牌京ABZ422","updatable":true,"baseInfo":{"title":"a","content":"b"},
               "param_island":{"bigIslandArea":{"imageTextInfoLeft":{"type":1,
                 "textInfo":{"title":"接驾中"}},$area}}"""
        ).chip
        assertEquals("5分钟", chip(""""textInfo":{"title":"5","content":"分钟"}"""))
        assertEquals("24%", chip(""""textInfo":{"frontTitle":"充电中","title":"24%","content":"剩5分钟"}"""))
        assertEquals("99.9", chip(""""fixedWidthDigitInfo":{"digit":"99.9","content":"1.02km"}"""))
        assertEquals("34", chip(""""imageTextInfoRight":{"type":6,"textInfo":{"title":"34"}}"""))
        assertEquals("7%", chip(""""progressTextInfo":{"progressInfo":{"progress":7}}"""))
        assertEquals("接驾中", chip(""""picInfo":{"type":1,"pic":"miui.focus.pic_x"}"""))
    }

    @Test
    fun `lets the system count while a timer runs`() {
        val update = parse(
            """"highlightInfo":{"subContent":"录音中","picFunction":"miui.focus.pic_mic",
                 "timerInfo":{"timerType":1,"timerWhen":1717470687604}},
               "param_island":{"bigIslandArea":{"sameWidthDigitInfo":{
                 "timerInfo":{"timerType":1,"timerWhen":1717470687604}}}}"""
        )
        assertEquals("录音中", update.title)
        assertEquals(Timer(1717470687604, countDown = false), update.timer)
        assertNull(update.chip)
        assertTrue(update.ongoing)
    }

    @Test
    fun `spells out a paused timer`() {
        val update = parse(
            """"updatable":true,"highlightInfo":{"content":"番茄钟",
                 "timerInfo":{"timerType":-2,"timerWhen":1000000,"timerSystemCurrent":235000}}"""
        )
        assertNull(update.timer)
        assertEquals("12:45", update.title)
    }

    @Test
    fun `labels the values above the button`() {
        val update = parse(
            """"baseInfo":{"title":"流浪地球","content":"新龙百货MAX 07区"},
               "hintInfo":{"type":2,"title":"9:20开场","subTitle":"4排6座","content":"时间","subContent":"座位",
                 "actionInfo":{"actionTitle":"取票码","actionIntentType":1,"actionIntent":"intent:#Intent;end"}}"""
        )
        assertEquals("新龙百货MAX 07区", update.text)
        assertEquals("时间 9:20开场 · 座位 4排6座", update.details)
        assertEquals(
            listOf(FocusAction(null, "取票码", null, 1, "intent:#Intent;end")), update.actions,
        )
        assertFalse(update.ongoing)
    }

    @Test
    fun `shows the score of a match`() {
        val update = parse(
            """"updatable":true,"competitionIconTextInfo":{"compIcon":"a","title":"102","content":"曼彻斯特城",
                 "subCompIcon":"b","subTitle":"114","subContent":"阿森特","field":"开赛","note":"加时0-0"}"""
        )
        assertEquals("曼彻斯特城 102 : 114 阿森特", update.title)
        assertEquals("开赛 · 加时0-0", update.text)
        assertNull(update.details)
    }

    @Test
    fun `reads how long to keep the notification`() {
        fun timeout(fields: String) = parse(""""updatable":true$fields""").timeoutMillis
        assertEquals(720 * 60_000L, timeout(""))
        assertEquals(720 * 60_000L, timeout(""","timeout":0"""))
        assertEquals(5_000L, timeout(""","timeout":-1"""))
        assertEquals(3 * 60_000L, timeout(""","timeout":3"""))
        assertTrue(parse(""""cancel":true""").cancel)
        assertEquals(12L, parse(""""sequence":12""").sequence)
    }

    @Test
    fun `marks the stages of a food delivery`() {
        val update = FocusTemplate.parse(
            """{"scene":"foodDelivery","title":"骑手已取餐","content":"预计12:30送达","progress":75}"""
        )!!
        assertEquals(listOf(0.1f, 0.75f), update.progress!!.points)
        assertNull(update.chip)
    }

    @Test
    fun `accepts colors with and without a hash`() {
        assertEquals(0xFF00FF00.toInt(), FocusTemplate.color("00FF00"))
        assertEquals(0xCC234567.toInt(), FocusTemplate.color("#cc234567"))
        assertNull(FocusTemplate.color("blue"))
        assertNull(FocusTemplate.color(null))
    }
}
