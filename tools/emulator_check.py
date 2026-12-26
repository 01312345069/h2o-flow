"""Checks the installed debug APK on a running emulator and takes screenshots.

Usage: python3 tools/emulator_check.py OUTPUT_FOLDER [screens|alarms|large]
Without a part, all three run one after another.
"""
import datetime, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.panirsomoy.app"
APK = "app/build/outputs/apk/debug/app-debug.apk"
OUT = sys.argv[1]
PARTS = sys.argv[2:] or ["screens", "alarms", "large"]
os.makedirs(OUT, exist_ok=True)
failed = []


def adb(*args, check=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=180)
    if check and r.returncode:
        raise RuntimeError(f"adb {args}: {r.stderr.decode()}")
    return r.stdout


def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")


def check(name, ok, info=""):
    print(("PASS " if ok else "FAIL ") + name, info, flush=True)
    if not ok:
        failed.append(name)


def shot(name):
    time.sleep(1.5)
    with open(f"{OUT}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


def nodes():
    for _ in range(5):
        said = sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml 2>&1")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(xml).iter("node"))
        except ET.ParseError:
            print("screen not readable:", said.strip()[:200], flush=True)
            time.sleep(1)
    return []


def find(text):
    close_launcher_error()
    # Exact matches first, so "Allow" is the button and not the question.
    for n in sorted(nodes(), key=lambda n: text not in (n.get("text"), n.get("content-desc"))):
        if text in n.get("text", "") or text in n.get("content-desc", ""):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            if x2 > x1 and y2 > y1:
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def close_launcher_error():
    """A slow emulator's own launcher can cover the app with "isn't responding"."""
    seen = nodes()
    if any("isn't responding" in n.get("text", "") for n in seen):
        for n in seen:
            if n.get("text") == "Wait":
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(2)


def scroll(down=True):
    a, b = (1500, 700) if down else (700, 1500)
    sh(f"input swipe 540 {a} 540 {b} 400")
    time.sleep(1)


def tap(text, scrolls=0):
    for i in range(scrolls + 1):
        p = find(text)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(1.5)
            return True
        if i < scrolls:
            scroll()
    check(f"tap {text}", False, "not found. On screen: " + " | ".join(
        n.get("text") for n in nodes() if n.get("text"))[:600])
    return False


def launch(fresh=False):
    """fresh restarts the app, so that every page is at its top again."""
    sh(f"am start -W {'-S ' if fresh else ''}-n {PKG}/.MainActivity")
    time.sleep(3)


def stop():  # Unlike force-stop, this keeps the alarms.
    sh("input keyevent HOME")
    time.sleep(2)
    sh(f"am kill {PKG}")


def set_clock(hour, minute):
    t = datetime.datetime.now().replace(hour=hour, minute=minute, second=0)
    sh(t.strftime("su 0 date %m%d%H%M%Y.00"))
    time.sleep(4)


def alarms():
    text = sh("dumpsys alarm")
    return [l.strip() for l in text.splitlines() if PKG in l and "RTC_WAKEUP" in l]


def note():
    text = sh("dumpsys notification --noredact")
    m = re.search(r"NotificationRecord\([^\n]*pkg=" + re.escape(PKG) + r".*?(?=\n    NotificationRecord|\Z)", text, re.S)
    return m.group(0) if m else ""


def wait_note(seconds):
    end = time.time() + seconds
    while time.time() < end:
        n = note()
        if n:
            return n
        time.sleep(5)
    return ""


def screens():
    scroll(); scroll(); shot("06-routine")

    launch(fresh=True)
    tap("সেটিংস"); shot("07-settings")
    for i in range(5):
        scroll(); shot(f"08-settings-{i + 1}")
    launch(fresh=True)
    tap("সেটিংস")
    tap("আছে, বা নিশ্চিত নই", 3)
    for _ in range(4): scroll(False)
    tap("সাধারণ গাইডলাইন")
    tap("সেভ করুন", 9)
    check("guide is blocked with a health risk", bool(find("স্বাস্থ্যঝুঁকি থাকলে")))
    shot("09-guide-blocked")
    sh("input keyevent BACK"); time.sleep(1)


def alarm_checks():
    # A tone in deep sleep, with the app closed and the screen off.
    stop(); set_clock(8, 48)
    sh("input keyevent SLEEP"); sh("dumpsys battery unplug"); print(sh("dumpsys deviceidle force-idle"))
    n = wait_note(330)
    print("Tone came at", sh("date"), sh("dumpsys deviceidle get deep"))
    check("tone in deep sleep", "পানি খাওয়ার সময়" in n)
    check("guide amount in notification", "সর্বোচ্চ ২০০ মিলি" in n)
    check("tone sound", "raw/drop_1" in n, " | ".join(l.strip() for l in n.splitlines() if "ound" in l)[:400])
    print("\n".join(l for l in sh("dumpsys audio").splitlines() if "USAGE_NOTIFICATION" in l and "piid" in l)[-800:])
    check("next alarm is set", bool(alarms()), alarms())
    sh("dumpsys deviceidle unforce"); sh("dumpsys battery reset")
    sh("input keyevent WAKEUP"); shot("10-lock-screen")
    sh("wm dismiss-keyguard"); time.sleep(1)
    sh("cmd statusbar expand-notifications"); shot("11-notification"); sh("cmd statusbar collapse")

    # A tone that is missed by more than 30 minutes is dropped.
    sh("service call notification 1"); launch()
    sh("cmd statusbar expand-notifications"); time.sleep(1)
    p = find("পানি খাওয়ার সময়")
    if p: sh(f"input swipe {p[0]} {p[1]} 1070 {p[1]} 150")
    time.sleep(1); sh("cmd statusbar collapse")
    check("old notification removed", not note())
    stop(); set_clock(11, 10); time.sleep(15)
    check("missed tone is not carried over", not note())

    # Alarms come back after a restart without opening the app.
    adb("reboot"); time.sleep(20); adb("wait-for-device")
    for _ in range(60):
        if sh("getprop sys.boot_completed").strip() == "1": break
        time.sleep(3)
    found = []
    for _ in range(24):
        found = alarms()
        if found: break
        time.sleep(5)
    check("alarm is back after restart", bool(found), found)
    sh("wm dismiss-keyguard"); time.sleep(5)


def large():
    sh("settings put system font_scale 2.0"); time.sleep(3); launch()
    shot("12-large-font-home"); scroll(); scroll(); shot("13-large-font-routine")
    launch(fresh=True)
    tap("সেটিংস")
    for i in range(9):
        shot(f"14-large-font-settings-{i + 1}"); scroll()
    sh("input keyevent BACK")
    sh("settings put system font_scale 1.0"); sh("cmd uimode night yes"); time.sleep(3)
    launch(); shot("15-dark-home")


adb("root"); time.sleep(4); adb("wait-for-device")
sh("settings put global auto_time 0; settings put global auto_time_zone 0")
sh("setprop persist.sys.timezone Asia/Dhaka; su 0 service call alarm 3 s16 Asia/Dhaka")
adb("install", "-r", APK, check=True)
set_clock(7, 30)
# The moving water keeps the screen reader of this script waiting.
sh("settings put global animator_duration_scale 0")

perms = sh(f"dumpsys package {PKG}").split("requested permissions:")[1].split("install permissions")[0]
check("no internet permission", "INTERNET" not in perms)
check("no exact alarm permission", "EXACT_ALARM" not in perms, " ".join(perms.split()))

launch(); close_launcher_error(); shot("01-wake")
tap("পরের ধাপ"); shot("02-sleep")
tap("পরের ধাপ"); shot("03-risks")
tap("না, কোনোটিই নেই", 3)
if find("Allow"):
    shot("04-permission"); tap("Allow")
shot("05-home")
check("home shows next tone 8:50", bool(find("৮:৫০")))
check("alarm is set", bool(alarms()), alarms())
for name, run in (("screens", screens), ("alarms", alarm_checks), ("large", large)):
    if name in PARTS:
        run()

crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
check("no crash", PKG not in crash, crash[-1500:] if PKG in crash else "")

check("app never froze", f"ANR in {PKG}" not in adb("logcat", "-d").decode(errors="replace"))
print("FAILED: " + ", ".join(failed) if failed else "ALL PASSED")
sys.exit(1 if failed else 0)
