# مرحله ۲: تقویم شمسی، تعداد اقساط، پشتیبان خودکار
tap("جزئیات"); adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("۱۴۰۵"); expect("انتخاب تاریخ", "jalali picker"); shot("20-picker"); tap("انصراف")
tap("بستن جزئیات")
tap("قسط‌ها"); tap("قسط جدید"); expect("تعداد کل اقساط", "installment count"); shot("21-plan"); tap("انصراف"); tap("بازگشت")
tap("تنظیمات"); expect("پشتیبان خودکار", "auto backup"); shot("22-settings"); tap("بازگشت")

# مرحله ۳: بودجه، دسته دلخواه، مقایسه، قفل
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
tap("تنظیمات"); tap("دسته‌های دلخواه"); tap("＋ دسته خرج"); tap_field(); enter("Cafe"); tap("افزودن")
expect("Cafe", "custom category list"); shot("32-cats"); tap("بازگشت")
tap("بیشتر"); find("Cafe") or scroll(); expect("Cafe", "custom category tile"); shot("33-tiles")
start(); tap("گزارش"); expect("مقایسه با", "comparison"); shot("34-compare"); tap("بازگشت")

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
