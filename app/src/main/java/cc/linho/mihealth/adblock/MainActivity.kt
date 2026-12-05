package cc.linho.mihealth.adblock

import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable

import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.*
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private val settings get() = application as SettingsApp
    private val project = "https://github.com/Linho1219/mihealth-adblock"
    private var generation by mutableIntStateOf(0)
    private var restarting by mutableStateOf(false)
    override fun onResume() { super.onResume(); generation++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiuixTheme(controller = remember { ThemeController(ColorSchemeMode.System) }) {
                val service by settings.service.collectAsState()
                val active = remember(service, generation) { runCatching { TARGET in service!!.scope }.getOrDefault(false) }
                val version = remember(generation) { runCatching { packageManager.getPackageInfo(TARGET, 0).versionName }.getOrNull() }
                val colors = MiuixTheme.colorScheme
                val page = colorResource(R.color.settings_background)
                val stateText = colorResource(if (active) R.color.active_text else R.color.inactive_text)
                val view = LocalView.current
                var confirm by rememberSaveable { mutableStateOf(false) }
                Scaffold(containerColor = page) { padding ->
                    Column(
                        Modifier.fillMaxSize().background(page).padding(padding)
                            .consumeWindowInsets(padding).safeDrawingPadding().padding(horizontal = 14.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(76.dp).padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("MiHealth AdBlock", Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Medium)
                            val restartInteraction = remember { MutableInteractionSource() }
                            val restartPressed by restartInteraction.collectIsPressedAsState()
                            Box(
                                Modifier.size(48.dp).clickable(
                                    enabled = !restarting,
                                    role = Role.Button,
                                    interactionSource = restartInteraction,
                                    indication = null
                                ) { confirm = true }
                                    .semantics { contentDescription = "重启小米运动健康" },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_restart),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    alpha = if (restartPressed) 0.5f else 1f,
                                    colorFilter = ColorFilter.tint(colors.onSurface)
                                )
                            }
                        }
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            SettingsCard(colorResource(if (active) R.color.active_background else R.color.inactive_background)) {
                                Column(Modifier.padding(18.dp)) {
                                    Text(
                                        if (active) "已激活" else if (service == null) "未激活" else "未启用小米运动健康作用域",
                                        color = stateText, fontSize = 21.sp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text("模块 v" + packageManager.getPackageInfo(packageName, 0).versionName, color = stateText)
                                    Text(version?.let { "小米运动健康 v$it" } ?: "未安装小米运动健康", color = stateText)
                                }
                            }
                            sections.forEach { (section, filters) ->
                                Heading(section)
                                SettingsCard {
                                    if (section == "设备页净化") DialSelector()
                                    filters.forEach { FilterSwitch(it) }
                                }
                            }
                            Heading("关于")
                            SettingsCard {
                                Column(Modifier.fillMaxWidth().clickable {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(project)).addCategory(Intent.CATEGORY_BROWSABLE))
                                }.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                    Text("项目地址", fontSize = 17.sp)
                                    Text(project, color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                        }
                    }
                    OverlayBottomSheet(
                        show = confirm, title = "重启小米运动健康？",
                        onDismissRequest = { confirm = false },
                        backgroundColor = colors.surfaceContainer,
                        insideMargin = DpSize(24.dp, 16.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(text = "取消", modifier = Modifier.weight(1f), onClick = {
                                ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.REJECT)
                                confirm = false
                            })
                            TextButton(
                                text = "重启", modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.CONFIRM)
                                    confirm = false
                                    restartTarget()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable private fun SettingsCard(color: Color = colorResource(R.color.settings_card), content: @Composable () -> Unit) {
        Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, colors = CardDefaults.defaultColors(color = color)) {
            content()
        }
    }

    @Composable private fun Heading(title: String) {
        Text(
            title, Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp),
            fontSize = 14.sp, color = colorResource(R.color.settings_heading), fontWeight = FontWeight.Medium
        )
    }

    @Composable private fun FilterSwitch(item: Filter) {
        val view = LocalView.current
        var checked by remember(item.key) { mutableStateOf(settings.local.getBoolean(item.key, item.initial)) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(checked, role = Role.Switch) { enabled ->
                val feedback = if (enabled) HapticFeedbackConstantsCompat.TOGGLE_ON else HapticFeedbackConstantsCompat.TOGGLE_OFF
                ViewCompat.performHapticFeedback(view, feedback)
                settings.local.edit().putBoolean(item.key, enabled).apply()
                settings.sync()
                checked = enabled
            }.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item.label, Modifier.weight(1f), fontSize = 17.sp)
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null)
        }
    }

    @Composable private fun DialSelector() {
        val choices = DialMode.entries
        var selected by remember { mutableStateOf(settings.local.dialMode()) }
        OverlayDropdownPreference(
            title = "表盘市场", items = choices.map { it.label }, selectedIndex = choices.indexOf(selected),
            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            onSelectedIndexChange = { index ->
                selected = choices[index]
                settings.local.edit().putInt(DIAL, selected.storedValue).apply()
                settings.sync()
            }
        )
    }
    private fun restartTarget() {
        val component = packageManager.getLaunchIntentForPackage(TARGET)?.component
        if (component == null) {
            Toast.makeText(this, "找不到小米运动健康入口", Toast.LENGTH_SHORT).show()
            return
        }
        restarting = true
        Thread {
            val ok = runCatching {
                val process = ProcessBuilder("su", "-c", "am force-stop com.mi.health && am start -n " + component.flattenToString()).start()
                if (!process.waitFor(30, TimeUnit.SECONDS)) process.destroyForcibly()
                process.exitValue() == 0
            }.getOrDefault(false)
            runOnUiThread {
                restarting = false
                if (!ok) Toast.makeText(this, "重启失败，请检查 Root 授权", Toast.LENGTH_LONG).show()
            }
        }.start()
    }
}
