package app.masir.engine

import app.masir.core.ConnectTrace

/**
 * موتور Xray (VLESS/VMess/Trojan + REALITY) — مسیر پیشرفتهٔ کاربر.
 * هستهٔ Go و صفحهٔ ورود کانفیگ/اشتراک در نقشهٔ راه 0.3 است؛ اینجا فقط اسلات صادقانه.
 */
class XrayEngine : MasirEngine {

    override val info = EngineInfo(
        id = "xray",
        titleFa = "Xray (کانفیگ شما)",
        titleEn = "Xray (your config)",
        supportsLocation = false,
        noteFa = "ورود کانفیگ و هستهٔ Go در نسخهٔ 0.3 («حالت سخت»).",
        noteEn = "Config import and the Go core land in v0.3 (“hard mode”).",
        available = false,
        priority = 30,
    )

    override suspend fun start(location: VpnLocation?) =
        throw IllegalStateException("Xray core ships in v0.3")

    override suspend fun probe(): Boolean = false

    override suspend fun stop() = Unit
}
