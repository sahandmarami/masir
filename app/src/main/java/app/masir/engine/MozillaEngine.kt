package app.masir.engine

import app.masir.core.ConnectTrace
import app.masir.core.ServerlistRepository

/**
 * تونل رایگان موزیلا (MASQUE روی Fastly) — مسیر اصلی نقشهٔ راه.
 *
 * الزام پروژه: لاگین فایرفاکس مجاز است و این موتور ۳۳ لوکیشن واقعی دارد.
 * اما هستهٔ MASQUE (مشخصاً quiche + اثرانگشت uTLS فایرفاکس) در نسخهٔ 0.1
 * همراه اپ نیست؛ فیلترشکنی که وانمود کند وصل است و نیست، دقیقاً همان چیزی است
 * که مسیر عمداً نیست. پس در 0.1 با وضعیت صادقانه حاضر است و در 0.2 فعال می‌شود.
 */
class MozillaEngine(private val serverlist: ServerlistRepository) : MasirEngine {

    override val info = EngineInfo(
        id = "mozilla",
        titleFa = "تونل موزیلا",
        titleEn = "Mozilla tunnel",
        supportsLocation = true,
        noteFa = "۳۳ کشور؛ فعال‌سازی در نسخهٔ 0.2 (لاگین فایرفاکس).",
        noteEn = "33 countries; goes live in v0.2 (Firefox login).",
        available = false,
        priority = 10,
    )

    override suspend fun locations(): List<VpnLocation> =
        serverlist.load().filter { it.countryCode != "AUTO" }

    override suspend fun start(location: VpnLocation?) =
        throw IllegalStateException("Mozilla MASQUE core ships in v0.2")

    override suspend fun probe(): Boolean = false

    override suspend fun stop() = Unit
}
