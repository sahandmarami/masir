package app.masir.engine

/**
 * موتورهای نصب‌شده + سیاست ترتیب تلاش.
 * ترتیب ثابت نیست: موتورهایی که لوکیشن انتخابی را می‌پذیرند اول می‌آیند،
 * بعد اولویت پیش‌فرض، و در انتها «حافظهٔ مسیر موفق» آخرین جابه‌جایی را می‌کند.
 */
class EngineRegistry(
    private val engines: List<MasirEngine>,
    private val lastGood: () -> String?,
) {

    fun all(): List<MasirEngine> = engines

    fun byId(id: String): MasirEngine? = engines.firstOrNull { it.info.id == id }

    /** ترتیب تلاش برای failover؛ فقط موتورهایی که واقعاً می‌توانند این درخواست را بدهند. */
    fun ordered(requested: VpnLocation?): List<MasirEngine> {
        val available = engines.filter { it.info.available && it.canServe(requested) }
        return available
            .map { engine ->
                var score = engine.info.priority
                if (requested != null && requested.countryCode != "AUTO") {
                    // موتوری که لوکیشن مشخص نمی‌پذیرد فقط اگر مسیر اصلی شکست بخورد امتحان می‌شود
                    if (engine.info.supportsLocation) score -= 50 else score += 50
                }
                if (lastGood() == engine.info.id) score -= 75
                engine to score
            }
            .sortedBy { it.second }
            .map { it.first }
    }
}
