package com.panirsomoy.app

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.channels(this)
        Alarms.update(this)
        setContent { AppTheme { App() } }
    }
}

@Composable
fun App() {
    val c = LocalContext.current
    var cfg by remember { mutableStateOf(Store.load(c)) }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val save: (Config) -> Unit = { cfg = it; Store.save(c, it); Alarms.update(c) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            when {
                !cfg.ready -> Setup(cfg) {
                    save(it)
                    if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                inSettings -> {
                    BackHandler { inSettings = false }
                    SettingsScreen(cfg, { save(it); inSettings = false }, { inSettings = false })
                }
                else -> Home(cfg, save) { inSettings = true }
            }
        }
    }
}

private fun pickTime(c: Context, minute: Int, done: (Int) -> Unit) =
    TimePickerDialog(c, { _, h, m -> done(h * 60 + m) }, minute / 60, minute % 60, false).show()

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge, align: TextAlign? = null) =
    Text(text, modifier.semantics { heading() }, style = style, textAlign = align)

@Composable
private fun ErrorText(text: String) = Text(text,
    Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    color = MaterialTheme.colorScheme.error)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled) {
    Text(text, textAlign = TextAlign.Center)
}

@Composable
private fun TimeRow(cfg: Config, label: String, minute: Int, set: (Int) -> Unit) {
    val c = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(
            onClickLabel = cfg.t("সময় বদলান", "Change time"), role = Role.Button) { pickTime(c, minute, set) },
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text(cfg.fullTime(minute), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, set: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(checked, role = Role.Switch, onValueChange = set),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f))
    Switch(checked, null)
}

@Composable
private fun Choice(label: String, selected: Boolean, pick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .selectable(selected, role = Role.RadioButton, onClick = pick),
    verticalAlignment = Alignment.CenterVertically) {
    RadioButton(selected, null)
    Spacer(Modifier.width(12.dp))
    Text(label, Modifier.weight(1f))
}

@Composable
private fun RiskText(cfg: Config) = Text(cfg.t(
    "শরীর ফোলা, শ্বাসকষ্ট, হার্ট বা লিভারের রোগ, রক্তে সোডিয়াম কম, প্রস্রাব বাড়ানোর ওষুধ, প্রস্রাব খুব কমে যাওয়া, বা ডাক্তারের পানি কম খাওয়ার নির্দেশ",
    "Swelling, breathlessness, heart or liver disease, low sodium, diuretics, passing much less urine, or a doctor's advice to limit fluids"))

@Composable
fun Setup(initial: Config, finish: (Config) -> Unit) {
    val c = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var cfg by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    fun set(wake: Int = cfg.wake, sleep: Int = cfg.sleep) {
        cfg = cfg.copy(wake = wake, sleep = sleep, times = Routine.times(wake, sleep, 10))
    }
    fun back() { error = null; step-- }
    fun done(risk: Boolean, mode: Mode) {
        val result = cfg.copy(ready = true, risk = risk, mode = mode)
        error = result.problem()
        if (error == null) finish(result)
    }
    BackHandler(step > 0) { back() }
    key(step) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                if (step > 0) TextButton({ back() }) { Text(cfg.t("ফিরে যান", "Back")) }
                else Spacer(Modifier)
                TextButton({ error = null; cfg = cfg.copy(english = !cfg.english) }) {
                    Text(if (cfg.english) "বাংলা" else "English")
                }
            }
            Heading(when (step) {
                0 -> cfg.t("কখন ঘুম থেকে ওঠেন?", "When do you wake up?")
                1 -> cfg.t("কখন ঘুমান?", "When do you go to sleep?")
                else -> cfg.t("এগুলোর কোনোটি কি আছে?", "Do any of these apply?")
            }, style = MaterialTheme.typography.headlineMedium, align = TextAlign.Center)
            if (step < 2) {
                val minute = if (step == 0) cfg.wake else cfg.sleep
                WaterDrop {
                    Column(Modifier.padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(cfg.period(minute), color = Color(0xFFCFF4FA))
                        Text(cfg.clock(minute), color = Color.White, style = MaterialTheme.typography.displayMedium)
                    }
                }
                OutlinedButton({
                    pickTime(c, minute) { if (step == 0) set(wake = it) else set(sleep = it) }
                }, Modifier.heightIn(min = 48.dp)) { Text(cfg.t("সময় বদলান", "Change time")) }
                if (step == 1) cfg.problem()?.let { ErrorText(it) }
                BigButton(cfg.t("পরের ধাপ", "Next"), step == 0 || cfg.times.isNotEmpty()) { step++ }
            } else {
                Panel { RiskText(cfg) }
                error?.let { ErrorText(it) }
                BigButton(cfg.t("না, কোনোটিই নেই", "No, none of these")) { done(false, Mode.GUIDE) }
                OutlinedButton({ done(true, Mode.TONE) },
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(cfg.t("হ্যাঁ, বা নিশ্চিত নই", "Yes, or not sure"), textAlign = TextAlign.Center)
                }
                Text(cfg.t(
                    "হ্যাঁ বা নিশ্চিত না হলে শুধু টোন বাজবে। কতটা পানি খাবেন, ডাক্তারের কাছ থেকে জেনে নিন।",
                    "If yes or unsure, only the tone will play. Ask your doctor how much to drink."),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Home(cfg: Config, save: (Config) -> Unit, openSettings: () -> Unit) {
    val c = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(10_000) } }
    val allowed = remember(now, cfg.tone) { Notifier.allowed(c, cfg) }
    val next = Routine.nextAfter(cfg.times, now)
    val nextMin = next?.let { it.hour * 60 + it.minute } ?: 0
    val left = next?.let { ((Duration.between(now, it).seconds + 59) / 60).toInt() } ?: 0
    val nowRel = Routine.sinceWake(now.hour * 60 + now.minute, cfg.wake)
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Heading(cfg.t("পানির সময়", "Water time"), Modifier.weight(1f),
                MaterialTheme.typography.headlineMedium)
            TextButton(openSettings) { Text(cfg.t("সেটিংস", "Settings")) }
        }
        if (!allowed) Panel {
            ErrorText(cfg.t("নোটিফিকেশন বন্ধ আছে, তাই টোন বাজবে না।", "Notifications are off, so no tone will play."))
            Button({
                c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
            }) { Text(cfg.t("চালু করুন", "Turn on")) }
        }
        WaterDrop {
            Column(Modifier.padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (cfg.on) {
                    Text(cfg.t("পরের টোন", "Next tone"), color = Color(0xFFCFF4FA))
                    Text(cfg.clock(nextMin), color = Color.White, style = MaterialTheme.typography.displayMedium)
                    Text(cfg.period(nextMin), color = Color.White)
                } else Text(cfg.t("বন্ধ আছে", "Off"), color = Color.White,
                    style = MaterialTheme.typography.headlineMedium)
            }
        }
        if (cfg.on) Text(
            if (left >= 60) cfg.t("আর ${cfg.num(left / 60)} ঘণ্টা ${cfg.num(left % 60)} মিনিট বাকি",
                "${left / 60} h ${left % 60} min left")
            else cfg.t("আর ${cfg.num(left)} মিনিট বাকি", "$left min left"),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        if (cfg.mode != Mode.TONE) {
            val total = cfg.mlEach * cfg.times.size
            Text(if (cfg.mode == Mode.GUIDE) cfg.t(
                "দিনে মোট সর্বোচ্চ ${cfg.num(total)} মিলি, চা, দুধ ও স্যুপসহ। সাধারণ গাইডলাইন, ডাক্তারের নির্দেশ নয়।",
                "Up to $total ml a day, including tea, milk and soup. General guide, not a doctor's instruction.")
            else cfg.t("ডাক্তারের বলা পরিমাণ: দিনে ${cfg.num(cfg.dailyMl)} মিলি",
                "Doctor's amount: ${cfg.dailyMl} ml a day"),
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium)
        }
        Panel {
            SwitchRow(cfg.t("রিমাইন্ডার চালু", "Reminders on"), cfg.on) { save(cfg.copy(on = it)) }
        }
        Panel {
            Heading(cfg.t("আজকের রুটিন", "Today's routine"))
            Text(cfg.t("সময় বদলাতে চাপুন", "Tap a time to change it"),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            cfg.times.forEach { m ->
                val isNext = cfg.on && next != null && m == nextMin
                val past = !isNext && Routine.sinceWake(m, cfg.wake) <= nowRel
                val tint = when {
                    isNext -> colors.onPrimaryContainer
                    past -> colors.onSurfaceVariant
                    else -> colors.onSurface
                }
                // Wraps to two lines when the phone's font is large.
                FlowRow(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (isNext) colors.primaryContainer else Color.Transparent)
                        .clickable(onClickLabel = cfg.t("সময় বদলান", "Change time"), role = Role.Button) {
                            pickTime(c, m) { new ->
                                val changed = cfg.copy(times = (cfg.times - m + new)
                                    .sortedBy { Routine.sinceWake(it, cfg.wake) })
                                val error = if (new != m && new in cfg.times)
                                    cfg.t("এই সময়ে আগে থেকেই একটি টোন আছে।", "There is already a tone at this time.")
                                else changed.problem()
                                if (error == null) save(changed)
                                else Toast.makeText(c, error, Toast.LENGTH_LONG).show()
                            }
                        }
                        .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cfg.fullTime(m), Modifier.padding(end = 12.dp).align(Alignment.CenterVertically),
                        color = tint, style = MaterialTheme.typography.titleMedium)
                    val note = when {
                        past -> cfg.t("সময় পার হয়েছে", "Time passed")
                        isNext && cfg.mode == Mode.TONE -> cfg.t("পরের টোন", "Next tone")
                        else -> cfg.amount()
                    }
                    if (note.isNotEmpty()) Text(note, Modifier.align(Alignment.CenterVertically),
                        color = tint, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(initial: Config, save: (Config) -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    var d by rememberSaveable { mutableStateOf(initial) }
    var count by rememberSaveable { mutableIntStateOf(initial.times.size.coerceIn(1, 16)) }
    var daily by rememberSaveable { mutableStateOf(if (initial.dailyMl > 0) "${initial.dailyMl}" else "") }
    var hourly by rememberSaveable { mutableStateOf(if (initial.hourLimit > 0) "${initial.hourLimit}" else "") }
    var confirmed by rememberSaveable { mutableStateOf(initial.mode == Mode.DOCTOR) }
    var error by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    fun digits(s: String) = s.map { if (it in '০'..'৯') '0' + (it - '০') else it }
        .filter { it in '0'..'9' }.joinToString("").take(5)
    fun routine(wake: Int = d.wake, sleep: Int = d.sleep) {
        d = d.copy(wake = wake, sleep = sleep, times = Routine.times(wake, sleep, count))
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading(d.t("সেটিংস", "Settings"), Modifier.weight(1f), MaterialTheme.typography.headlineMedium)
            TextButton(close) { Text(d.t("ফিরে যান", "Back")) }
        }
        Panel {
            Heading(d.t("পানির পরিমাণ", "Water amount"))
            Choice(d.t("সাধারণ গাইডলাইন: প্রতিবার সর্বোচ্চ ২০০ মিলি", "General guide: up to 200 ml each time"),
                d.mode == Mode.GUIDE) { d = d.copy(mode = Mode.GUIDE) }
            Choice(d.t("শুধু টোন, পরিমাণ দেখাবে না", "Tone only, no amount"),
                d.mode == Mode.TONE) { d = d.copy(mode = Mode.TONE) }
            Choice(d.t("ডাক্তারের বলা পরিমাণ", "Doctor's amount"),
                d.mode == Mode.DOCTOR) { d = d.copy(mode = Mode.DOCTOR) }
            if (d.mode == Mode.DOCTOR) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                val dailyLabel = d.t("দিনে মোট কত মিলি", "Total ml a day")
                Text(dailyLabel, Modifier.padding(top = 8.dp))
                OutlinedTextField(daily, {
                    daily = digits(it); confirmed = false
                    d = d.copy(dailyMl = daily.toIntOrNull() ?: 0)
                }, Modifier.fillMaxWidth().semantics { contentDescription = dailyLabel },
                    keyboardOptions = number, singleLine = true)
                val hourlyLabel = d.t("ঘণ্টায় সর্বোচ্চ মিলি (ঐচ্ছিক)", "Hourly limit in ml (optional)")
                Text(hourlyLabel, Modifier.padding(top = 8.dp))
                OutlinedTextField(hourly, {
                    hourly = digits(it)
                    d = d.copy(hourLimit = hourly.toIntOrNull() ?: 0)
                }, Modifier.fillMaxWidth().semantics { contentDescription = hourlyLabel },
                    keyboardOptions = number, singleLine = true)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(confirmed, role = Role.Checkbox) { confirmed = it },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(confirmed, null)
                    Spacer(Modifier.width(12.dp))
                    Text(d.t("এই পরিমাণ আমার ডাক্তার বলেছেন", "My doctor gave me this amount"), Modifier.weight(1f))
                }
            }
        }
        Panel {
            Heading(d.t("স্বাস্থ্যঝুঁকি", "Health risks"))
            RiskText(d)
            Choice(d.t("কোনোটিই নেই", "None of these"), !d.risk) { d = d.copy(risk = false) }
            Choice(d.t("আছে, বা নিশ্চিত নই", "Yes, or not sure"), d.risk) {
                d = d.copy(risk = true, mode = if (d.mode == Mode.GUIDE) Mode.TONE else d.mode)
            }
        }
        Panel {
            Heading(d.t("সময়", "Times"))
            TimeRow(d, d.t("ঘুম থেকে ওঠা", "Wake up"), d.wake) { routine(wake = it) }
            TimeRow(d, d.t("ঘুমানো", "Sleep"), d.sleep) { routine(sleep = it) }
            Text(d.t("দিনে কতবার", "Reminders a day"), Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val less = d.t("একটি রিমাইন্ডার কমান", "One reminder less")
                val more = d.t("একটি রিমাইন্ডার বাড়ান", "One reminder more")
                OutlinedButton({ count--; routine() }, Modifier.semantics { contentDescription = less },
                    enabled = count > 1) { Text(d.t("কমান", "Less")) }
                Text(d.num(count), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                OutlinedButton({ count++; routine() }, Modifier.semantics { contentDescription = more },
                    enabled = count < 16) { Text(d.t("বাড়ান", "More")) }
            }
            SwitchRow(d.t("অফিসে শুধু ভাইব্রেশন", "Vibrate only at work"), d.officeStart >= 0) {
                d = if (it) d.copy(officeStart = 540, officeEnd = 1080)
                else d.copy(officeStart = -1, officeEnd = -1)
            }
            if (d.officeStart >= 0) {
                TimeRow(d, d.t("অফিস শুরু", "Work starts"), d.officeStart) { d = d.copy(officeStart = it) }
                TimeRow(d, d.t("অফিস শেষ", "Work ends"), d.officeEnd) { d = d.copy(officeEnd = it) }
            }
        }
        Panel {
            Heading(d.t("টোন", "Tone"))
            TONES.forEachIndexed { n, res ->
                Choice(d.t("পানির ফোঁটা ${d.num(n + 1)}", "Water drop ${n + 1}"), d.tone == n) {
                    d = d.copy(tone = n)
                    player?.release()
                    player = MediaPlayer.create(c, res)?.apply { start() }
                }
            }
            OutlinedButton({
                Alarms.test(c, d.tone)
                Toast.makeText(c, d.t("২ থেকে ৪ মিনিটের মধ্যে বাজবে। স্ক্রিন বন্ধ করে রাখুন।",
                    "It will play in 2 to 4 minutes. Turn the screen off."), Toast.LENGTH_LONG).show()
            }, Modifier.heightIn(min = 48.dp)) {
                Text(d.t("২ মিনিট পর পরীক্ষা করুন", "Test in 2 minutes"), textAlign = TextAlign.Center)
            }
        }
        Panel {
            Heading(d.t("টোন না বাজলে", "If the tone does not play"))
            Text(d.t("টোন ১৫ মিনিট পর্যন্ত দেরিতে বাজতে পারে। ফোন সাইলেন্ট বা Do Not Disturb-এ থাকলে টোন শোনা যাবে না।",
                "The tone can be up to 15 minutes late. It is not heard in silent mode or Do Not Disturb."))
            Text(d.t("Samsung: Battery, তারপর Background usage limits, তারপর Never sleeping apps-এ অ্যাপটি যোগ করুন।",
                "Samsung: Battery, Background usage limits, then add this app to Never sleeping apps."))
            Text(d.t("Samsung, Android 10: Device care, তারপর Battery, তারপর App power management, তারপর Apps that won't be put to sleep-এ অ্যাপটি যোগ করুন।",
                "Samsung with Android 10: Device care, Battery, App power management, then add this app to Apps that won't be put to sleep."))
            Text(d.t("Xiaomi: অ্যাপের সেটিংসে Autostart চালু করুন এবং Battery saver-এ No restrictions দিন।",
                "Xiaomi: turn on Autostart and set Battery saver to No restrictions."))
            OutlinedButton({
                c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${c.packageName}")))
            }, Modifier.heightIn(min = 48.dp)) {
                Text(d.t("অ্যাপের সেটিংস খুলুন", "Open app settings"), textAlign = TextAlign.Center)
            }
        }
        Panel {
            Heading("ভাষা / Language")
            Choice("বাংলা", !d.english) { d = d.copy(english = false) }
            Choice("English", d.english) { d = d.copy(english = true) }
        }
        Text(d.t("ডাক্তারের পরামর্শ মেনে চলুন। এই অ্যাপ চিকিৎসা পরামর্শ দেয় না।",
            "Follow your doctor's advice. This app does not give medical advice."),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { ErrorText(it) }
        BigButton(d.t("সেভ করুন", "Save")) {
            error = d.problem() ?: if (d.mode == Mode.DOCTOR && !confirmed)
                d.t("ডাক্তার এই পরিমাণ বলেছেন কি না, টিক দিন।", "Confirm that your doctor gave this amount.") else null
            if (error == null) save(d)
        }
    }
}
