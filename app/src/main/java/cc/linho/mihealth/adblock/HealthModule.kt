package cc.linho.mihealth.adblock

import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedInterface.Chain
import java.io.File
import java.lang.reflect.Method

class HealthModule : XposedModule() {
    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != TARGET) return
        val loader = param.classLoader
        val prefs = getRemotePreferences(PREFS)
        val filter by lazy { BundleFilter(File(param.applicationInfo.dataDir, "cache/mihealth-adblock"), prefs) }
        fun install(type: String, name: String, vararg args: Class<*>, action: (Chain) -> Any?) {
            try {
                val method = loader.loadClass(type).getDeclaredMethod(name, *args)
                hook(method).intercept { chain -> action(chain) }
            } catch (e: Exception) {
                log(Log.WARN, "MiHealthAdBlock", "未能挂接 $type.$name", e)
            }
        }
        val bool = Boolean::class.javaPrimitiveType!!
        val str = String::class.java
        for (bridge in listOf("com.facebook.yrn.cxx.bridge.YRNCatalystInstanceImpl", "com.facebook.react.bridge.CatalystInstanceImpl")) {
            install(bridge, "loadScriptFromFile", str, str, bool) { chain ->
                val updated = runCatching { filter.filter(chain.getArg(0) as String) }.onFailure {
                    log(Log.WARN, "MiHealthAdBlock", "无法净化页面组件", it)
                }.getOrNull()
                if (updated == null) chain.proceed()
                else chain.proceed(arrayOf(updated.absolutePath, chain.getArg(1), chain.getArg(2)))
            }
        }
        if (prefs.getBoolean("splash", true)) {
            install("com.xiaomi.fitness.login.ad.SplashAdPreference", "checkShowSplashAdEnable") { false }
        }
        if (prefs.getBoolean("popup", true)) {
            install("com.xiaomi.fitness.medal.PopUpDialogHelper", "getLatestPopUp",
                loader.loadClass("androidx.fragment.app.FragmentActivity"),
                loader.loadClass("com.xiaomi.fitness.medal.bean.BackgroundPopUp"), Int::class.javaPrimitiveType!!) { null }
        }
        val tab = "com.xiaomi.fitness.device.manager.ui.tab."
        val viewModel = tab + "DeviceTabV4ViewModel"
        if (prefs.getBoolean("deviceAd", true)) {
            install(viewModel, "addBannerItemWhenHasDevice") { null }
            install(viewModel, "addBannerItemWhenNoDevice") { null }
        }
        val dialMode = prefs.dialMode()
        if (dialMode == DialMode.ORIGINAL) return
        val face = tab + "DeviceFaceEntranceViewV4"
        val facePrefs = "com.xiaomi.fitness.watch.face.helper.FacePreference"
        for (method in listOf("getFaceEntranceRedPoint", "getFaceEntranceOperationRedPoint")) {
            install(facePrefs, method, str) { false }
        }
        install(face, "showRedPoint", bool) { it.proceed(arrayOf(false)) }
        when (dialMode) {
            DialMode.SIMPLIFY -> install(face, "onAttachedToWindow") { chain ->
                val result = chain.proceed()
                runCatching { simplifyMarket(chain.thisObject as ViewGroup) }.onFailure {
                    log(Log.WARN, "MiHealthAdBlock", "无法简化表盘市场", it)
                }
                result
            }
            DialMode.REMOVE -> install(viewModel, "addFaceEntranceItem",
                loader.loadClass("com.xiaomi.fitness.device.manager.export.WearableDeviceModel")) { null }
            DialMode.ORIGINAL, DialMode.HIDE_DOT -> Unit
        }
    }

    private fun simplifyMarket(card: ViewGroup) {
        if (card.findViewWithTag<View>("mihealth-adblock:market") != null) return
        val context = card.context
        fun id(name: String, type: String) = context.resources.getIdentifier(name, type, TARGET)
        val row = LayoutInflater.from(context).inflate(id("device_tab_normal_item", "layout"), card, false)
        row.javaClass.getMethod("setTitle", String::class.java).invoke(row, "表盘市场")
        row.javaClass.getMethod("setIcon", Int::class.javaPrimitiveType).invoke(row, id("device_icon_dial_market", "drawable"))
        val open: Method = card.javaClass.getDeclaredMethod("gotoMarket").apply { isAccessible = true }
        row.setOnClickListener { open.invoke(card) }
        row.tag = "mihealth-adblock:market"
        val previous = (0 until card.childCount).map(card::getChildAt)
        // DeviceSettingsItemViewHolder.bindView applies both to its clickable itemView.
        row.setBackgroundResource(id("common_card_bg_white", "drawable"))
        context.classLoader.loadClass("g2i").getDeclaredMethod("f", View::class.java).invoke(null, row)
        card.setBackgroundResource(id("device_shape_setting_list_bg", "drawable"))
        card.addView(row)
        previous.forEach { it.visibility = View.GONE }
    }
}


