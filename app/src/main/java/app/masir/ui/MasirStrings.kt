package app.masir.ui

/** دوزبانهٔ درون‌کد — فارسی پیش‌فرض و RTL، انگلیسی آینهٔ همان صفحه. */
object MasirStrings {
    val fa: Map<String, String> = mapOf(
        "appName" to "مسیر", "appSub" to "سادگی در ظاهر، هوش در باطن",
        "dHome" to "خانه", "dLoc" to "لوکیشن", "dSet" to "تنظیمات",
        "idle" to "قطع", "idleSub" to "برای اتصال، دکمه را بزن",
        "btnConnect" to "وصل شو", "btnConnectSub" to "امن و خودکار",
        "btnStop" to "قطع کن", "btnStopSub" to "ضربه برای پایان",
        "busy" to "در حال اتصال…", "busySub" to "بهترین مسیر را خودم پیدا می‌کنم",
        "done" to "متصل", "doneSub" to "ترافیک شما رمزگذاری‌شده است",
        "failed" to "اتصال برقرار نشد", "failedSub" to "بعداً دوباره امتحان کن",
        "traceTitle" to "مسیری که امتحان شد",
        "rx" to "دانلود", "tx" to "آپلود", "dur" to "مدت", "engine" to "موتور",
        "locH" to "لوکیشن", "locSub" to "۳۳ کشور — سرورهای رسمی موزیلا روی Fastly",
        "phSearch" to "جست‌وجوی کشور…", "locEmpty" to "چیزی پیدا نشد",
        "autoLoc" to "خودکار (بهترین مسیر)", "autoSub" to "انتخاب خودکار کشور", "offBadge" to "غیرفعال",
        "setH" to "تنظیمات", "gCore" to "اتصال", "gLocal" to "بهینه‌سازی ایران", "gEngines" to "موتورها",
        "gDemo" to "درباره",
        "tSmart" to "حالت هوشمند", "dSmart" to "اگر یک مسیر جواب نداد، خودکار به مسیر بعدی می‌رود",
        "tKill" to "کلید قطع اضطراری", "dKill" to "با افت تونل، ترافیک اینترنت بلافاصله قطع شود",
        "tDoh" to "DNS رمزگذاری‌شده", "dDoh" to "استعلام دامنه‌ها با DoH گوگل",
        "tSplit" to "جداسازی ترافیک داخلی", "dSplit" to "سایت‌های ایرانی مستقیم وصل شوند (0.2)",
        "tAds" to "بلاک تبلیغات", "dAds" to "حذف تبلیغ‌ها در سطح DNS (0.2)",
        "lic" to "متن‌باز تحت GPLv3", "off" to "بدون تبلیغ · بدون ثبت اطلاعات · بدون سرور واسط",
        "langBtn" to "English", "consent" to "برای اولین اتصال، اجازهٔ VPN اندروید را تأیید کن",
        "enginesNote" to "موتورها برای کاربر وجود ندارند؛ فقط برای برنامه.",
        "vNote" to "نسخهٔ 0.1 با موتور WARP واقعی کار می‌کند؛ تونل موزیلا در 0.2 و Xray در 0.3 فعال می‌شود.",
    )
    val en: Map<String, String> = mapOf(
        "appName" to "Masir", "appSub" to "Simple outside, smart inside",
        "dHome" to "Home", "dLoc" to "Location", "dSet" to "Settings",
        "idle" to "Disconnected", "idleSub" to "Tap the button to connect",
        "btnConnect" to "Connect", "btnConnectSub" to "Secure & automatic",
        "btnStop" to "Disconnect", "btnStopSub" to "Tap to end",
        "busy" to "Connecting…", "busySub" to "I will find the best path myself",
        "done" to "Connected", "doneSub" to "Your traffic is encrypted",
        "failed" to "Could not connect", "failedSub" to "Try again later",
        "traceTitle" to "Paths that were tried",
        "rx" to "Down", "tx" to "Up", "dur" to "Time", "engine" to "Engine",
        "locH" to "Location", "locSub" to "33 countries — official Mozilla servers on Fastly",
        "phSearch" to "Search country…", "locEmpty" to "Nothing found",
        "autoLoc" to "Auto (best path)", "autoSub" to "Pick the country for me", "offBadge" to "N/A",
        "setH" to "Settings", "gCore" to "Connection", "gLocal" to "Iran optimization", "gEngines" to "Engines",
        "gDemo" to "About",
        "tSmart" to "Smart mode", "dSmart" to "If one path fails, fall over to the next automatically",
        "tKill" to "Kill switch", "dKill" to "Cut internet when the tunnel drops",
        "tDoh" to "Encrypted DNS", "dDoh" to "Resolve domains via Google DoH",
        "tSplit" to "Local traffic split", "dSplit" to "Iranian sites bypass the VPN (0.2)",
        "tAds" to "Ad blocking", "dAds" to "Block ads at DNS level (0.2)",
        "lic" to "Open source under GPLv3", "off" to "No ads · No tracking · No middle servers",
        "langBtn" to "فارسی", "consent" to "Grant the Android VPN permission for the first connect",
        "enginesNote" to "Engines exist for the app, not for the user.",
        "vNote" to "v0.1 ships a real WARP engine; Mozilla tunnel goes live in 0.2, Xray in 0.3.",
    )

    fun t(lang: String, key: String): String = (if (lang == "fa") fa else en)[key] ?: key
}
