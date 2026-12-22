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

    /** حساب WARP ثبت‌شده (id + کلیدها) — فقط روی همین دستگاه. */
    var warpAccount: String?
        get() = sp.getString(KEY_WARP, null)
        set(value) = sp.edit().putString(KEY_WARP, value).apply()

    /** آخرین موتور موفق — «حافظهٔ مسیر موفق» برای اتصال تقریباً فوری بعدی. */
    var lastGoodEngine: String?
        get() = sp.getString(KEY_LASTGOOD, null)
        set(value) = sp.edit().putString(KEY_LASTGOOD, value).apply()

    companion object {
        private const val KEY_LANG = "lang"
        private const val KEY_SMART = "smart_mode"
        private const val KEY_DOH = "doh"
        private const val KEY_KILL = "kill_switch"
        private const val KEY_ADS = "adblock"
        private const val KEY_SPLIT = "split_tunnel"
        private const val KEY_WARP = "warp_account"
        private const val KEY_LASTGOOD = "last_good_engine"
    }
}
