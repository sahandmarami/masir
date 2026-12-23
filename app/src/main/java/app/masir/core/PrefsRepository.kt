package app.masir.core

import android.content.Context

/** ترجیحات کاربر — هیچ آنالیتیکسی، هیچ سرور واسطی؛ فقط تنظیمات محلی. */
class PrefsRepository(context: Context) {
    private val sp = context.getSharedPreferences("masir_prefs", Context.MODE_PRIVATE)

    var lang: String
        get() = sp.getString(KEY_LANG, "fa") ?: "fa"
        set(value) = sp.edit().putString(KEY_LANG, value).apply()

    /** حالت هوشمند: اگر یک مسیر جواب نداد، خودکار به مسیر بعدی برو. */
    var smartMode: Boolean
        get() = sp.getBoolean(KEY_SMART, true)
        set(value) = sp.edit().putBoolean(KEY_SMART, value).apply()

    /** استعلام DoH برای پروب سلامت. */
    var doh: Boolean
        get() = sp.getBoolean(KEY_DOH, true)
        set(value) = sp.edit().putBoolean(KEY_DOH, value).apply()

    var killSwitch: Boolean
        get() = sp.getBoolean(KEY_KILL, true)
        set(value) = sp.edit().putBoolean(KEY_KILL, value).apply()

    var adblock: Boolean
        get() = sp.getBoolean(KEY_ADS, true)
        set(value) = sp.edit().putBoolean(KEY_ADS, value).apply()

    var splitTunnel: Boolean
        get() = sp.getBoolean(KEY_SPLIT, true)
        set(value) = sp.edit().putBoolean(KEY_SPLIT, value).apply()

    /** اتصال خودکار هنگام باز شدن اپ. */
    var autoConnect: Boolean
        get() = sp.getBoolean(KEY_AUTO, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO, value).apply()

    /** حالت اسپلیت تونلینگ واقعی: "exclude" (این اپ‌ها مستقیم بروند) یا "include" (فقط این اپ‌ها از تونل). */
    var splitMode: String
        get() = sp.getString(KEY_SPLIT_MODE, "exclude") ?: "exclude"
        set(value) = sp.edit().putString(KEY_SPLIT_MODE, value).apply()

    /** اپ‌های انتخاب‌شده برای اسپلیت تونلینگ. */
    var splitApps: Set<String>
        get() = sp.getStringSet(KEY_SPLIT_APPS, emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet(KEY_SPLIT_APPS, value).apply()

    /** حساب WARP ثبت‌شده (id + کلیدها) — فقط روی همین دستگاه. */
    var warpAccount: String?
        get() = sp.getString(KEY_WARP, null)
        set(value) = sp.edit().putString(KEY_WARP, value).apply()

    /** آخرین موتور موفق — «حافظهٔ مسیر موفق» برای اتصال تقریباً فوری بعدی. */
    var lastGoodEngine: String?
        get() = sp.getString(KEY_LASTGOOD, null)
        set(value) = sp.edit().putString(KEY_LASTGOOD, value).apply()

    /** آخرین پورت WARP که جواب داد — دفعهٔ بعد اول همین امتحان می‌شود. */
    var warpLastGoodPort: Int
        get() = sp.getInt(KEY_WARP_PORT, 0)
        set(value) = sp.edit().putInt(KEY_WARP_PORT, value).apply()

    // ---------- موزیلا ----------

    /** توکن لاگین (JWT از login/verify) — بدون آن هیچ تماس guardian ممکن نیست. */
    var mozillaToken: String?
        get() = sp.getString(KEY_MZ_TOKEN, null)
        set(value) = sp.edit().putString(KEY_MZ_TOKEN, value).apply()

    /** خلاصهٔ اکانت (ایمیل، وضعیت اشتراک، سقف دستگاه‌ها) — کش برای UI و انتخاب مسیر. */
    var mozillaAccount: String?
        get() = sp.getString(KEY_MZ_ACCOUNT, null)
        set(value) = sp.edit().putString(KEY_MZ_ACCOUNT, value).apply()

    /** دستگاه ثبت‌شدهٔ همین گوشی: کلید خصوصی WG + ipv4/ipv6 اختصاصی. */
    var mozillaDevice: String?
        get() = sp.getString(KEY_MZ_DEVICE, null)
        set(value) = sp.edit().putString(KEY_MZ_DEVICE, value).apply()

    /** کش لیست کشورها از guardian /servers. */
    var mozillaServers: String?
        get() = sp.getString(KEY_MZ_SERVERS, null)
        set(value) = sp.edit().putString(KEY_MZ_SERVERS, value).apply()

    companion object {
        private const val KEY_LANG = "lang"
        private const val KEY_SMART = "smart_mode"
        private const val KEY_DOH = "doh"
        private const val KEY_KILL = "kill_switch"
        private const val KEY_ADS = "adblock"
        private const val KEY_SPLIT = "split_tunnel"
        private const val KEY_AUTO = "auto_connect"
        private const val KEY_SPLIT_MODE = "split_mode"
        private const val KEY_SPLIT_APPS = "split_apps"
        private const val KEY_WARP = "warp_account"
        private const val KEY_LASTGOOD = "last_good_engine"
        private const val KEY_WARP_PORT = "warp_last_good_port"
        private const val KEY_MZ_TOKEN = "mozilla_token"
        private const val KEY_MZ_ACCOUNT = "mozilla_account"
        private const val KEY_MZ_DEVICE = "mozilla_device"
        private const val KEY_MZ_SERVERS = "mozilla_servers"
    }
}
