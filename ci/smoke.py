"""آزمایش دود روی گوشی مجازی: اپ را باز می‌کند، چند کار اصلی را انجام می‌دهد و عکس می‌گیرد."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "idafterkharj.app"
failures = []

def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, timeout=120).stdout

def nodes():
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(xml).iter("node"))
        except ET.ParseError:
            time.sleep(2)
    return []

def find(label):
    for n in nodes():
        if label in (n.get("text") or "") or label == n.get("content-desc"):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2

def tap(label):
    pos = find(label)
    if not pos:
        failures.append("not found: " + label)
        return False
    adb("shell", "input", "tap", str(pos[0]), str(pos[1]))
    time.sleep(2)
    return True

def expect(label, step):
    if not find(label):
        failures.append(step + ": expected " + label)

def shot(name):
    seen = [n.get("text") or n.get("content-desc") for n in nodes()]
    print("SCREEN", name, "|", " ¦ ".join(t for t in seen if t), flush=True)
    open(f"shots/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))

def type_amount(value):
    adb("shell", "input", "text", value)
    time.sleep(1)

def diag(tag):
    focused = [(n.get("class"), n.get("text"), n.get("package")) for n in nodes() if n.get("focused") == "true"]
    win = adb("shell", "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").decode("utf-8", "replace")
    ime = adb("shell", "dumpsys input_method | grep -E 'mInputShown|mServedView|mCurFocusedWindow'").decode("utf-8", "replace")
    print("SCREEN diag", tag, "| focused:", focused, "|", " / ".join((win + ime).split()), flush=True)

def start():
    adb("shell", "am", "start", "-n", PKG + "/ir.daftarkharj.app.MainActivity")
    time.sleep(6)
    # تا پنجره اپ فوکوس سیستم را نگرفته، کلیدها گم می‌شوند
    for _ in range(15):
        if PKG.encode() in adb("shell", "dumpsys window | grep mCurrentFocus"):
            break
        time.sleep(1)
    time.sleep(2)

subprocess.run(["mkdir", "-p", "shots"])
adb("logcat", "-c")
# باز کردن پی‌درپی: کادر مبلغ باید هر بار فوکوس داشته باشد
for attempt in range(6):
    adb("shell", "pm", "clear", PKG); start()
    has = any(n.get("focused") == "true" and "EditText" in n.get("class", "") for n in nodes())
    print("SCREEN attempt", attempt, "focused" if has else "NOT FOCUSED", flush=True)
    if not has:
        failures.append("autofocus on launch %d" % attempt)
adb("shell", "pm", "clear", PKG)
start(); time.sleep(3); shot("01-home"); diag("start")
type_amount("85"); shot("02-typed"); diag("typed")
if not find("۸۵"):
    failures.append("autofocus: typing without touching the field did nothing")
    tap("مبلغ (سه صفر"); pos = [n for n in nodes() if "EditText" in n.get("class", "")]
    if pos:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", pos[0].get("bounds")))
        adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)); time.sleep(2)
    type_amount("85"); shot("02b-after-tap"); diag("after-tap")
tap("خوراک"); shot("03-saved")
expect("برگرداندن", "save")
type_amount("50000"); tap("خرید")
expect("مبلغ بزرگ است", "large amount"); shot("04-confirm")
tap("اصلاح می‌کنم")
adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("گزارش"); shot("05-report"); tap("بازگشت")
tap("قسط‌ها"); shot("06-plans"); tap("قسط جدید"); shot("07-plan-dialog"); tap("انصراف"); tap("بازگشت")
tap("تنظیمات"); shot("08-settings")
# دکمه‌های تک در ردیف باید دیده شوند
expect("دسته‌ها (کم و زیاد)", "lone button"); expect("خروجی اکسل", "lone button"); tap("بازگشت")
extra = __import__("os").path.join(__import__("os").path.dirname(__file__), "smoke_extra.py")
if __import__("os").path.exists(extra):
    exec(open(extra, encoding="utf-8").read())

log = adb("logcat", "-d").decode("utf-8", "replace")
lines = log.splitlines()
for i, line in enumerate(lines):
    if "FATAL EXCEPTION" in line:
        failures.append("app crashed")
        print("\n".join("SCREEN crash " + l[-250:] for l in lines[i:i + 30]))
        break
print("SMOKE RESULT:", "OK" if not failures else failures)
sys.exit(1 if failures else 0)
