package com.panirsomoy.app

import android.content.Context
import java.io.Serializable
import java.util.Locale

enum class Mode { GUIDE, TONE, DOCTOR }

/** Serializable so that half-finished edits survive screen rotation. */
data class Config(
    val ready: Boolean = false,
    val on: Boolean = true,
    val english: Boolean = false,
    val risk: Boolean = true,
    val mode: Mode = Mode.TONE,
    val dailyMl: Int = 0,
    val hourLimit: Int = 0,
    val wake: Int = 420,
    val sleep: Int = 1380,
    val times: List<Int> = Routine.times(420, 1380, 10),
    val tone: Int = 0,
    val officeStart: Int = -1,
    val officeEnd: Int = -1,
) : Serializable {
    val mlEach: Int
        get() = when (mode) {
            Mode.GUIDE -> Routine.GUIDE_ML
            Mode.TONE -> 0
            Mode.DOCTOR -> if (times.isEmpty()) 0 else dailyMl / times.size
        }

    fun isOffice(minute: Int): Boolean = officeStart >= 0 && officeEnd >= 0 &&
        (minute - officeStart + Routine.DAY) % Routine.DAY <
        (officeEnd - officeStart + Routine.DAY) % Routine.DAY

    fun t(bn: String, en: String) = if (english) en else bn

    fun num(v: Any): String = if (english) "$v" else
        "$v".map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")

    fun clock(m: Int): String {
        val h = if (m / 60 % 12 == 0) 12 else m / 60 % 12
        return num(String.format(Locale.US, "%d:%02d", h, m % 60))
    }

    fun period(m: Int): String = if (english) (if (m < 720) "AM" else "PM") else when (m / 60) {
        in 4..5 -> "ভোর"
        in 6..11 -> "সকাল"
        in 12..14 -> "দুপুর"
        in 15..17 -> "বিকাল"
        in 18..19 -> "সন্ধ্যা"
        else -> "রাত"
    }

    fun fullTime(m: Int) = if (english) "${clock(m)} ${period(m)}" else "${period(m)} ${clock(m)}"

    fun amount(): String = when (mode) {
        Mode.TONE -> ""
        Mode.GUIDE -> t("সর্বোচ্চ ${num(mlEach)} মিলি", "up to $mlEach ml")
        Mode.DOCTOR -> t("${num(mlEach)} মিলি", "$mlEach ml")
    }

    fun problem(): String? {
        val limit = if (hourLimit > 0) hourLimit else Routine.DEFAULT_HOUR_LIMIT
        return when {
            times.isEmpty() -> t("ঘুম থেকে ওঠা ও ঘুমানোর সময় ঠিক করুন।", "Check the wake and sleep times.")
            mode == Mode.GUIDE && risk -> t(
                "স্বাস্থ্যঝুঁকি থাকলে সাধারণ গাইডলাইন চলবে না। ডাক্তারের পরিমাণ দিন বা শুধু টোন বেছে নিন।",
                "The general guide is not available with a health risk. Enter a doctor's amount or use tone only.")
            mode == Mode.GUIDE && times.size > Routine.GUIDE_MAX_COUNT -> t(
                "সাধারণ গাইডলাইনে দিনে সর্বোচ্চ ১০ বার।", "The general guide allows up to 10 reminders a day.")
            mode == Mode.DOCTOR && mlEach <= 0 -> t("ডাক্তারের বলা পরিমাণ লিখুন।", "Enter the doctor's amount.")
            Routine.maxPerHour(times, mlEach) > limit -> t(
                "এক ঘণ্টায় ${num(limit)} মিলির বেশি হয়ে যাচ্ছে। সময় বা পরিমাণ ঠিক করুন।",
                "This is more than $limit ml in one hour. Change the times or amount.")
            else -> null
        }
    }
}

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun load(c: Context): Config {
        val p = prefs(c)
        val d = Config()
        return Config(
            ready = p.getBoolean("ready", d.ready),
            on = p.getBoolean("on", d.on),
            english = p.getBoolean("english", d.english),
            risk = p.getBoolean("risk", d.risk),
            mode = Mode.entries.getOrElse(p.getInt("mode", d.mode.ordinal)) { Mode.TONE },
            dailyMl = p.getInt("dailyMl", 0),
            hourLimit = p.getInt("hourLimit", 0),
            wake = p.getInt("wake", d.wake),
            sleep = p.getInt("sleep", d.sleep),
            times = p.getString("times", null)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: d.times,
            tone = p.getInt("tone", 0).coerceIn(0, 2),
            officeStart = p.getInt("officeStart", -1),
            officeEnd = p.getInt("officeEnd", -1),
        )
    }

    fun save(c: Context, v: Config) {
        prefs(c).edit()
            .putBoolean("ready", v.ready).putBoolean("on", v.on)
            .putBoolean("english", v.english).putBoolean("risk", v.risk)
            .putInt("mode", v.mode.ordinal).putInt("dailyMl", v.dailyMl)
            .putInt("hourLimit", v.hourLimit).putInt("wake", v.wake)
            .putInt("sleep", v.sleep).putString("times", v.times.joinToString(","))
            .putInt("tone", v.tone).putInt("officeStart", v.officeStart)
            .putInt("officeEnd", v.officeEnd).commit()
    }

    /** Time of the tone we are waiting for, or 0. */
    fun due(c: Context): Long = prefs(c).getLong("due", 0)

    fun setDue(c: Context, due: Long) {
        prefs(c).edit().putLong("due", due).commit()
    }
}
