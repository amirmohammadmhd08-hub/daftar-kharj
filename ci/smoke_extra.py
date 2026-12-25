# مرحله ۲: تقویم شمسی، تعداد اقساط، پشتیبان خودکار
tap("جزئیات"); adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("۱۴۰۵"); expect("انتخاب تاریخ", "jalali picker"); shot("20-picker"); tap("انصراف")
tap("بستن جزئیات")
tap("قسط‌ها"); tap("قسط جدید"); expect("تعداد کل اقساط", "installment count"); shot("21-plan"); tap("انصراف"); tap("بازگشت")
tap("تنظیمات"); expect("پشتیبان خودکار", "auto backup"); shot("22-settings"); tap("بازگشت")

# مرحله ۳: بودجه، دسته دلخواه، مقایسه، قفل
def top():
    for _ in range(4):
        adb("shell", "input", "swipe", "500", "900", "500", "150", "200")
    time.sleep(1)

def enter(value):
    adb("shell", "input", "text", value); time.sleep(1)

def tap_field():
    for n in nodes():
        if "EditText" in n.get("class", ""):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)); time.sleep(1)
            return
    failures.append("no input field")

def scroll():
    adb("shell", "input", "swipe", "500", "1100", "500", "400", "300"); time.sleep(1)

tap("تنظیمات"); tap("تعیین بودجه"); tap_field(); enter("100"); shot("30-budget-dialog"); tap("ذخیره"); tap("بازگشت")
expect("بودجه ماه:", "budget card"); expect("تومان مانده", "budget left"); shot("31-home-budget")
tap("تنظیمات"); tap("دسته‌ها (کم و زیاد)"); find("＋ دسته خرج") or scroll(); find("＋ دسته خرج") or scroll()
tap("＋ دسته خرج"); tap_field(); enter("Cafe"); tap("افزودن")
find("Cafe") or scroll(); find("Cafe") or scroll(); expect("Cafe", "custom category list"); shot("32-cats")
for _ in range(3):
    adb("shell", "input", "swipe", "500", "400", "500", "1500", "200")
time.sleep(1); tap("بازگشت")
tap("بیشتر"); find("Cafe") or scroll(); expect("Cafe", "custom category tile"); shot("33-tiles")
start(); top(); tap("گزارش"); expect("مقایسه با", "comparison"); shot("34-compare"); tap("بازگشت")

# مرحله ۴: جستجوی همه ماه‌ها، میانبر، اینترو
# بستن کامل تا کادر مبلغ خالی باشد
adb("shell", "am", "force-stop", PKG); start(); tap("بیشتر"); find("Cafe") or scroll()
enter("7"); tap("Cafe"); shot("40-saved-cafe")
adb("shell", "am", "force-stop", PKG); start(); tap("گزارش"); tap("ماه قبل"); tap("جستجو در همه"); enter("Cafe"); adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
find("در همه ماه‌ها:") or scroll(); expect("در همه ماه‌ها:", "search all months"); shot("41-search")
if b"quick" not in adb("shell", "dumpsys shortcut | grep -A3 idafterkharj.app"):
    failures.append("shortcut not registered")
# باز شدن مثل لمس آیکون، تا اینترو هم اجرا شود
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
    "-n", PKG + "/ir.daftarkharj.app.MainActivity")
time.sleep(8); shot("42-after-intro")
expect("جزئیات", "home after intro")
if find("طراحی توسط"):
    failures.append("intro did not close")

# مرحله ۵: طلب، بدهی و چک
tap("قسط‌ها"); tap("طلب و بدهی و چک"); tap("＋ مورد جدید"); tap_field(); enter("Ali")
adb("shell", "input", "keyevent", "KEYCODE_TAB"); time.sleep(1); enter("200"); shot("50-due-dialog")
tap("تاریخ سررسید"); tap("تأیید"); tap("ذخیره")
shot("50b-permission")
if find("ALLOW"):
    tap("ALLOW")
expect("بدهی به Ali", "due saved"); expect("امروز سررسید است", "due today"); shot("51-dues"); tap("بازگشت")
find("سررسید: بدهی") or scroll(); expect("سررسید: بدهی به Ali", "home due card"); shot("52-home-due")
adb("shell", "am", "force-stop", PKG); start()
tap("قسط‌ها"); tap("طلب و بدهی و چک"); tap("تسویه شد"); shot("53-settle"); tap("تأیید تسویه")
expect("تسویه‌شده‌های اخیر", "settled"); shot("54-settled"); tap("بازگشت")
find("بدهی به Ali") or scroll(); expect("بدهی به Ali", "settled entry recorded"); shot("55-entry")
# صفحه اسکرول شده؛ برای مراحل بعد از نو باز کن
adb("shell", "am", "force-stop", PKG); start()

# مرحله ۶: سقف دسته و خرج تکراری
def reveal(label):
    for _ in range(5):
        if find(label):
            return True
        scroll()
    return False

tap("تنظیمات"); tap("بودجه هر دسته"); tap("خوراک"); tap_field(); enter("50"); tap("ذخیره")
expect("از ۵۰٬۰۰۰", "category limit saved"); shot("60-limits"); tap("بازگشت")
reveal("بیشتر از سقف"); expect("بیشتر از سقف", "limit warning on home"); shot("61-warning")
adb("shell", "am", "force-stop", PKG); start()
tap("تنظیمات"); tap("خرج‌های تکراری"); tap("＋ خرج تکراری"); tap_field(); enter("Rent")
adb("shell", "input", "keyevent", "KEYCODE_TAB"); time.sleep(1); enter("30"); shot("62-template-dialog"); tap("ذخیره")
expect("Rent", "template saved"); shot("63-templates"); tap("بازگشت")
reveal("Rent"); tap("Rent"); expect("برگرداندن", "template recorded"); shot("64-recorded")
if find("خرج‌های تکراری (لمس = ثبت)") and not (find("سقف دسته‌ها") or find("آخرین ثبت‌ها")):
    scroll()
    if not (find("سقف دسته‌ها") or find("آخرین ثبت‌ها")):
        failures.append("blank gap after the recurring row")
tap("Rent"); expect("امروز یک بار ثبت شده", "template repeat guard"); shot("65-repeat"); tap("انصراف")
adb("shell", "am", "force-stop", PKG); start()

# مرحله ۷: نمودار چندماهه و PDF
tap("گزارش"); reveal("نمودار ۶ ماه"); tap("نمودار ۶ ماه"); reveal("خرج ۶ ماه اخیر")
expect("خرج ۶ ماه اخیر", "trend chart"); scroll(); shot("70-trend")
reveal("گزارش PDF"); adb("shell", "am", "force-stop", PKG); start(); tap("گزارش"); reveal("گزارش PDF")
tap("گزارش PDF"); time.sleep(3); shot("71-picker"); tap("SAVE"); time.sleep(4); shot("72-saved")
expect("فایل PDF ذخیره شد", "pdf saved"); tap("بستن")
head = adb("shell", "head -c 8 /sdcard/Download/kharj-*.pdf; echo; ls -l /sdcard/Download/")
print("SCREEN pdf", head.decode("utf-8", "replace").replace("\n", " | "))
if b"%PDF" not in head:
    failures.append("pdf file missing")
adb("shell", "am", "force-stop", PKG); start()

# مرحله ۸: حساب‌ها
def add_account(name, value):
    tap("＋ حساب"); tap_field(); enter(name)
    if value:
        adb("shell", "input", "keyevent", "KEYCODE_TAB"); time.sleep(1); enter(value)
    tap("ذخیره")

tap("تنظیمات"); tap("حساب‌ها و موجودی"); add_account("Cash", "500")
expect("۵۰۰٬۰۰۰ تومان", "account saved"); shot("80-accounts"); tap("بازگشت")
expect("از حساب: Cash", "account picker"); type_amount("20"); tap("خوراک")
expect("موجودی ۴۸۰٬۰۰۰", "balance after expense"); shot("81-home-account")
adb("shell", "am", "force-stop", PKG); start()
tap("تنظیمات"); tap("حساب‌ها و موجودی"); add_account("Bank", "")
tap("جابه‌جایی"); tap_field(); enter("80"); shot("82-transfer"); tap("ذخیره")
expect("۴۰۰٬۰۰۰ تومان", "transfer from"); expect("۸۰٬۰۰۰ تومان", "transfer to"); shot("83-after-transfer")
adb("shell", "am", "force-stop", PKG); start()

# مرحله ۹: پیامک بانک (عددها ساختگی‌اند)
adb("shell", "pm", "grant", PKG, "android.permission.RECEIVE_SMS")
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
tap("تنظیمات"); reveal("پیامک بانک: خاموش"); tap("پیامک بانک: خاموش"); shot("90-sms-dialog"); tap("ادامه")
reveal("پیامک بانک: روشن"); expect("پیامک بانک: روشن", "sms enabled"); shot("91-sms-on")
adb("shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(2)
print("SCREEN sms-send", adb("emu", "sms", "send", "1000",
    "برداشت مبلغ 992,000 ریال مانده: 5,000 ریال").decode("utf-8", "replace"))
time.sleep(8)
adb("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(3); shot("92-notification")
expect("۹۹٬۲۰۰", "sms notification"); tap("۹۹٬۲۰۰"); time.sleep(3); shot("93-confirm")
expect("با لمس دسته", "sms confirm window"); tap("خوراک"); time.sleep(2)
adb("shell", "cmd", "statusbar", "collapse"); adb("shell", "am", "force-stop", PKG); start()
reveal("برداشت") ; shot("94-after-sms")
tap("گزارش"); reveal("۹۹٬۲۰۰"); expect("۹۹٬۲۰۰", "sms entry saved"); shot("95-sms-entry")
adb("shell", "am", "force-stop", PKG); start()

# پشتیبان: ذخیره، پاک کردن کامل اپ، بازیابی (دو بار) و مقایسه
import json

tap("قسط‌ها"); tap("قسط جدید"); tap_field(); enter("Loan")
for value in ("100", "5"):
    adb("shell", "input", "keyevent", "KEYCODE_TAB"); time.sleep(1); enter(value)
tap("ذخیره"); expect("Loan", "installment saved"); shot("96-installment")
adb("shell", "am", "force-stop", PKG); start()

def save_backup(tag):
    adb("shell", "rm -f /sdcard/Download/daftar-kharj-*.json")
    tap("تنظیمات"); reveal("ذخیره فایل پشتیبان"); tap("ذخیره فایل پشتیبان"); time.sleep(3)
    shot(tag); tap("SAVE"); time.sleep(4)
    raw = adb("shell", "cat /sdcard/Download/daftar-kharj-*.json").decode("utf-8", "replace")
    adb("shell", "am", "force-stop", PKG); start()
    try:
        data = json.loads(raw)
    except ValueError:
        failures.append(tag + ": backup not readable: " + raw[:80])
        return {}
    for key, value in data.items():
        if isinstance(value, list):
            value.sort(key=lambda v: v["id"] if isinstance(v, dict) else v)
    return data

before = save_backup("97-save")
print("SCREEN backup counts", {k: len(v) if isinstance(v, (list, dict)) else v for k, v in before.items()})
for key in ("entries", "installments", "dues", "templates", "catBudgets", "accounts", "defaultAccount", "budget", "catsOut"):
    if not before.get(key):
        failures.append("backup is missing " + key)
# فایلی که بازیابی می‌شود باید بماند
adb("shell", "rm -f /sdcard/Download/daftar-kharj-*.json")
tap("تنظیمات"); reveal("ذخیره فایل پشتیبان"); tap("ذخیره فایل پشتیبان"); time.sleep(3); tap("SAVE"); time.sleep(4)
adb("shell", "pm", "clear", PKG); start(); shot("98-cleared")
if not reveal("اولین خرجت"):
    failures.append("data still there after clear")
for round_ in (1, 2):
    tap("تنظیمات"); reveal("بازیابی از فایل"); tap("بازیابی از فایل"); time.sleep(3); shot("99-open%d" % round_)
    tap("daftar-kharj-"); time.sleep(4)
    adb("shell", "am", "force-stop", PKG); start()
shot("99-restored")
after = save_backup("99-save-again")
if after != before:
    for key in sorted(set(before) | set(after)):
        if before.get(key) != after.get(key):
            print("SCREEN diff", key, "| before:", before.get(key), "| after:", after.get(key))
    failures.append("restore does not reproduce the data")
else:
    print("SCREEN restore identical")

def pin():
    time.sleep(2); enter("1234"); adb("shell", "input", "keyevent", "KEYCODE_ENTER"); time.sleep(4)

adb("shell", "locksettings", "set-pin", "1234")
tap("تنظیمات"); tap("قفل اپ: خاموش"); shot("35-prompt"); pin(); expect("قفل اپ: روشن", "lock enable"); shot("36-lock-on")
adb("shell", "am", "force-stop", PKG); start(); shot("37-locked")
expect("دفتر خرج", "lock prompt")
# برگشت اول فقط کیبورد رمز را می‌بندد
for _ in range(2):
    adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(2)
    if find("قفل است"):
        break
shot("38-cancelled")
expect("قفل است", "lock screen"); 
if find("آخرین ثبت‌ها"):
    failures.append("data visible while locked")
tap("باز کردن"); pin(); expect("بودجه ماه:", "unlock"); shot("39-unlocked")
adb("shell", "locksettings", "clear", "--old", "1234")
