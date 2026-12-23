package app.masir.engine

/**
 * قرارداد مشترک همهٔ موتورهای مسیر (Engine SPI).
 * هر موتورِ آینده (Mozilla MASQUE، Xray، Psiphon، Tor) باید فقط این را پیاده کند.
 */
interface MasirEngine {
    val info: EngineInfo

    /** فهرست لوکیشن‌هایی که موتور می‌پذیرد؛ خالی یعنی «خودکار». */
    suspend fun locations(): List<VpnLocation> = emptyList()

    /**
     * صادق‌گویی انتخابی: این موتور واقعاً می‌تواند این درخواست را ارائه دهد؟
     * AUTO (location=null) یعنی «بدون تعیین کشور». موتوری که false بدهد از
     * failover حذف می‌شود تا چیزی که نمی‌تواند بدهد، وعده داده نشود.
     */
    fun canServe(location: VpnLocation?): Boolean = info.available

    /** آماده‌سازی قبل از اتصال: ثبت‌نام، لاگین، دانلود کانفیگ. */
    suspend fun prepare(): Unit = Unit

    /** برقراری تونل. اگر location داده شود موتور باید به همان کشور برود. */
    suspend fun start(location: VpnLocation?)

    /** بررسی سلامت دادهٔ واقعی روی تونل. */
    suspend fun probe(): Boolean

    /** بستن نرم تونل. */
    suspend fun stop()

    /** [rxBytes, txBytes] وقتی متصل است. */
    fun stats(): LongArray = longArrayOf(0, 0)
}

data class EngineInfo(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    /** آیا موتور انتخاب کشور می‌پذیرد؟ */
    val supportsLocation: Boolean,
    /** توضیح صادقانهٔ وضعیت موتور در این نسخه. */
    val noteFa: String = "",
    val noteEn: String = "",
    /** آیا این موتور در نسخهٔ فعلی واقعاً قابل اتصال است؟ */
    val available: Boolean = true,
    /** اولویت پیش‌فرض (کمتر = اولویت بالاتر) وقتی لوکیشن اجازه ندهد. */
    val priority: Int = 100,
)

data class VpnLocation(
    val countryCode: String,
    val titleFa: String,
    val titleEn: String,
    /** سرورهای این کشور توسط سرویس‌دهنده قرنطینه شده‌اند. */
    val disabled: Boolean = false,
    /** میزبان سرور واقعی برای پینگ (از snapshot رسمی موزیلا). */
    val serverHost: String? = null,
    val serverPort: Int = 443,
) {
    val flagEmoji: String
        get() = countryCode.map { Character.toChars(0x1F1E6 + (it.code - 65)) }.joinToString("")
}
