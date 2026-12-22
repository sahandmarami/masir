package app.masir.core

import android.content.Context
import app.masir.engine.VpnLocation
import org.json.JSONObject

/**
 * لیست لوکیشن‌ها عیناً از منبع رسمی موزیلا (Firefox Remote Settings — vpn-serverlist)
 * به‌صورت snapshot داخلی؛ در نسخهٔ 0.2 به‌روزرسانی زنده هم اضافه می‌شود.
 * سرورهای قرنطینه‌شده (مثل مالزی در snapshot فعلی) غیرفعال رند می‌شوند —
 * اپ هیچ‌وقت کاربر را به سروری نمی‌فرستد که خود سرویس‌دهنده منع کرده است.
 */
class ServerlistRepository(private val context: Context) {

    fun load(): List<VpnLocation> = try {
        val raw = context.assets.open("mozilla/vpn-serverlist.json").bufferedReader().readText()
        val records = JSONObject(raw).optJSONArray("records") ?: return AUTO_ONLY
        val list = buildList {
            for (i in 0 until records.length()) {
                val r = records.getJSONObject(i)
                val code = r.optString("code", "").uppercase()
                val name = r.optString("name", code)
                if (code.length != 2) continue
                val cities = r.optJSONArray("cities")
                var total = 0
                var quarantined = 0
                for (c in 0 until (cities?.length() ?: 0)) {
                    val servers = cities!!.getJSONObject(c).optJSONArray("servers")
                    for (s in 0 until (servers?.length() ?: 0)) {
                        total++
                        if (servers!!.getJSONObject(s).optBoolean("quarantined")) quarantined++
                    }
                }
                add(
                    VpnLocation(
                        countryCode = code,
                        titleFa = faNames[code] ?: name,
                        titleEn = name,
                        disabled = total > 0 && quarantined == total,
                    )
                )
            }
        }
        (AUTO_ONLY + list.sortedBy { it.titleEn }).distinctBy { it.countryCode }
    } catch (_: Exception) {
        AUTO_ONLY
    }

    companion object {
        /** گزینهٔ «خودکار (بهترین مسیر)» همیشه بالای لیست است. */
        val AUTO = VpnLocation("AUTO", "خودکار (بهترین مسیر)", "Auto (best path)")
        private val AUTO_ONLY = listOf(AUTO)

        private val faNames = mapOf(
            "AR" to "آرژانتین", "AU" to "استرالیا", "AT" to "اتریش", "BE" to "بلژیک",
            "BR" to "برزیل", "BG" to "بلغارستان", "CA" to "کانادا", "CL" to "شیلی",
            "CO" to "کلمبیا", "DK" to "دانمارک", "FI" to "فنلاند", "FR" to "فرانسه",
            "DE" to "آلمان", "GH" to "غنا", "IE" to "ایرلند", "IT" to "ایتالیا",
            "JP" to "ژاپن", "KR" to "کرهٔ جنوبی", "MY" to "مالزی", "MX" to "مکزیک",
            "NL" to "هلند", "NZ" to "نیوزیلند", "NO" to "نروژ", "PE" to "پرو",
            "PH" to "فیلیپین", "PT" to "پرتغال", "SG" to "سنگاپور", "ZA" to "آفریقای جنوبی",
            "ES" to "اسپانیا", "SE" to "سوئد", "TH" to "تایلند", "GB" to "بریتانیا",
            "US" to "ایالات متحده",
        )
    }
}
