package app.masir.core

import android.content.Context
import app.masir.engine.VpnLocation
import org.json.JSONObject

/**
 * لیست لوکیشن‌ها از snapshot منبع رسمی موزیلا (Firefox Remote Settings — vpn-serverlist).
 * نکتهٔ ضدخرابی: حتی اگر خواندن asset روی هر دستگاهی شکست بخورد، لیست ۳۳ کشور
 * داخلی همیشه نمایش داده می‌شود — صفحهٔ لوکیشن هرگز خالی نمی‌ماند.
 */
class ServerlistRepository(private val context: Context) {

    fun load(): List<VpnLocation> {
        val fromAsset = try {
            val raw = context.assets.open("mozilla/vpn-serverlist.json").bufferedReader().readText()
            parse(raw)
        } catch (_: Exception) {
            emptyList()
        }
        // ادغام: دادهٔ asset ملاک است؛ هر کشوری که در asset نبود از لیست داخلی می‌آید
        val byCode = fromAsset.associateBy { it.countryCode }
        val merged = FALLBACK.map { fb -> byCode[fb.code] ?: fb.toLocation() }
        return (listOf(AUTO) + merged.sortedBy { it.titleEn })
    }

    private fun parse(raw: String): List<VpnLocation> {
        val records = JSONObject(raw).optJSONArray("records") ?: return emptyList()
        return buildList {
            for (i in 0 until records.length()) {
                val r = records.getJSONObject(i)
                val code = r.optString("code", "").uppercase()
                val name = r.optString("name", code)
                if (code.length != 2) continue
                val cities = r.optJSONArray("cities")
                var total = 0
                var quarantined = 0
                var host: String? = null
                var port = 443
                for (c in 0 until (cities?.length() ?: 0)) {
                    val servers = cities!!.getJSONObject(c).optJSONArray("servers")
                    for (s in 0 until (servers?.length() ?: 0)) {
                        val srv = servers!!.getJSONObject(s)
                        total++
                        if (srv.optBoolean("quarantined")) quarantined++
                        if (host == null) {
                            host = srv.optString("hostname", "").takeIf { it.isNotBlank() }
                            port = srv.optInt("port", 443)
                        }
                    }
                }
                add(
                    VpnLocation(
                        countryCode = code,
                        titleFa = faByCode[code] ?: name,
                        titleEn = name,
                        disabled = total > 0 && quarantined == total,
                        serverHost = host,
                        serverPort = port,
                    )
                )
            }
        }
    }

    private data class Fb(val code: String, val fa: String, val en: String) {
        fun toLocation() = VpnLocation(code, fa, en)
    }

    companion object {
        /** گزینهٔ «خودکار (بهترین مسیر)» همیشه بالای لیست است. */
        val AUTO = VpnLocation("AUTO", "خودکار (بهترین مسیر)", "Auto (best path)")

        private val FALLBACK = listOf(
            Fb("AR", "آرژانتین", "Argentina"), Fb("AU", "استرالیا", "Australia"),
            Fb("AT", "اتریش", "Austria"), Fb("BE", "بلژیک", "Belgium"),
            Fb("BR", "برزیل", "Brazil"), Fb("BG", "بلغارستان", "Bulgaria"),
            Fb("CA", "کانادا", "Canada"), Fb("CL", "شیلی", "Chile"),
            Fb("CO", "کلمبیا", "Colombia"), Fb("DK", "دانمارک", "Denmark"),
            Fb("FI", "فنلاند", "Finland"), Fb("FR", "فرانسه", "France"),
            Fb("DE", "آلمان", "Germany"), Fb("GH", "غنا", "Ghana"),
            Fb("IE", "ایرلند", "Ireland"), Fb("IT", "ایتالیا", "Italy"),
            Fb("JP", "ژاپن", "Japan"), Fb("KR", "کرهٔ جنوبی", "South Korea"),
            Fb("MY", "مالزی", "Malaysia"), Fb("MX", "مکزیک", "Mexico"),
            Fb("NL", "هلند", "Netherlands"), Fb("NZ", "نیوزیلند", "New Zealand"),
            Fb("NO", "نروژ", "Norway"), Fb("PE", "پرو", "Peru"),
            Fb("PH", "فیلیپین", "Philippines"), Fb("PT", "پرتغال", "Portugal"),
            Fb("SG", "سنگاپور", "Singapore"), Fb("ZA", "آفریقای جنوبی", "South Africa"),
            Fb("ES", "اسپانیا", "Spain"), Fb("SE", "سوئد", "Sweden"),
            Fb("TH", "تایلند", "Thailand"), Fb("GB", "بریتانیا", "United Kingdom"),
            Fb("US", "ایالات متحده", "United States"),
        )

        /** نام فارسی هر کشور — برای دادهٔ asset و لیست fallback مشترک است. */
        private val faByCode = FALLBACK.associate { it.code to it.fa }

        /** نام فارسی کد کشور (برای موتور موزیلا و جاهای دیگر). */
        fun faName(code: String): String? = faByCode[code.uppercase()]
    }
}
