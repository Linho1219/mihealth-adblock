package cc.linho.mihealth.adblock

import android.app.Application
import android.content.SharedPreferences
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow

const val TARGET = "com.mi.health"
const val PREFS = "filters"
const val DIAL = "dial"

enum class DialMode(val storedValue: Int, val label: String) {
    ORIGINAL(3, "不改动"),
    HIDE_DOT(0, "仅去除红点"),
    SIMPLIFY(1, "简化"),
    REMOVE(2, "移除")
}

fun SharedPreferences.dialMode(): DialMode {
    val value = getInt(DIAL, DialMode.SIMPLIFY.storedValue)
    return DialMode.entries.firstOrNull { it.storedValue == value } ?: DialMode.SIMPLIFY
}

data class Filter(val key: String, val label: String, val initial: Boolean = false)

val sections = linkedMapOf(
    "首页净化" to listOf(Filter("summary", "移除 今日健康摘要"), Filter("plan", "移除 健康计划"), Filter("homeAd", "移除 推广卡片", true)),
    "健康功能页面净化" to listOf(Filter("consult", "移除 健康问诊"), Filter("afu", "移除 心率 / 蚂蚁阿福解读", true),
        Filter("sleepResearch", "移除 睡眠 / 健康研究"), Filter("sleepPlan", "移除 睡眠 / 睡眠改善计划"),
        Filter("weightCalories", "移除 体重 / 热量管理"), Filter("weight", "移除 体重 / 个性化减重方案", true),
        Filter("research", "移除 血压 / 血压健康研究")),
    "运动页净化" to listOf(Filter("group", "移除 运动团"), Filter("route", "移除 跑步路线"), Filter("events", "移除 活动推荐"), Filter("sportAd", "移除 推广卡片", true),
        Filter("weightMembership", "移除 减重页会员推广", true), Filter("sportPlanAd", "移除 计划页推广卡片", true),
        Filter("courseAd", "移除 课程页推广卡片", true)),
    "设备页净化" to listOf(Filter("deviceAd", "移除 推广卡片", true)),
    "我的页净化" to listOf(Filter("member", "移除 会员卡片"), Filter("mineConsult", "移除 健康问诊"),
        Filter("habit", "移除 小习惯")),
    "通用" to listOf(Filter("splash", "移除 开屏推广", true), Filter("popup", "移除 弹窗推广", true))
)

class SettingsApp : Application(), XposedServiceHelper.OnServiceListener {
    val service = MutableStateFlow<XposedService?>(null)
    val local: SharedPreferences by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    @Synchronized fun sync(target: XposedService? = service.value) {
        val editor = target?.getRemotePreferences(PREFS)?.edit() ?: return
        sections.values.flatten().forEach { editor.putBoolean(it.key, local.getBoolean(it.key, it.initial)) }
        editor.putInt(DIAL, local.dialMode().storedValue).apply()
    }

    @Synchronized override fun onServiceBind(service: XposedService) {
        sync(service)
        this.service.value = service
    }

    @Synchronized override fun onServiceDied(service: XposedService) {
        if (this.service.value === service) this.service.value = null
    }
}
