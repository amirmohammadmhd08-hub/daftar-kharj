# مرحله ۲: تقویم شمسی، تعداد اقساط، پشتیبان خودکار
tap("جزئیات"); adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("۱۴۰۵"); expect("انتخاب تاریخ", "jalali picker"); shot("20-picker"); tap("انصراف")
tap("بستن جزئیات")
tap("قسط‌ها"); tap("قسط جدید"); expect("تعداد کل اقساط", "installment count"); shot("21-plan"); tap("انصراف"); tap("بازگشت")
tap("تنظیمات"); expect("پشتیبان خودکار", "auto backup"); shot("22-settings"); tap("بازگشت")
