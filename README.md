<div dir="rtl">

# مسیر (Masir)

**سادگی در ظاهر، هوش در باطن.** فیلترشکن اندرویدی متن‌باز با یک دکمه: لوکیشن را انتخاب می‌کنی، بقیه‌اش با ما. اگر یک مسیر قطع شد، خودکار و بی‌سروصدا به مسیر بعدی می‌رویم.

[English](#masir) · دانلود: [Releases](../../releases) · سند معماری: `docs/masir-architecture.pdf`

## وضعیت نسخهٔ 0.2.0 — صادقانه

| موتور | وضعیت | توضیح |
|---|---|---|
| **WARP کلادفلر** | ✅ **واقعی و فعال** | تونل WireGuard با هستهٔ GoBackend؛ ثبت‌نام ناشناس از API رسمی کلاینت 1.1.1.1. **ضدفیلتر: چرخش خودکار پورت UDP (2408→500→1701→4500)** + از 0.2: **پروب واقعی (rx از رله + DoH روی تونل)** — دیگر روی شبکهٔ سیاه‌چالهٔ UDP، «متصل» وانمود نمی‌شود |
| **تونل موزیلا** | ✅ **واقعی و فعال (نیازمند اشتراک)** | بازسازی جریان کلاینت رسمی mozilla-vpn-client از سورس متن‌بازش: لاگین فایرفاکس با PKCE (S256) → ثبت دستگاه با کلید WG همین گوشی → نقشهٔ رله‌های واقعی از guardian API (`/api/v1/vpn/servers`) → تونل WireGuard به رلهٔ انتخابی کشور. **Mozilla VPN سرویس پولی است** — بدون اشتراک فعال، اپ صادقانه می‌گوید؛ هرگز وانمود نمی‌کند |
| **Xray** (VLESS/REALITY) | 🔜 نسخهٔ 0.3 | ورود کانفیگ/اشتراک + هستهٔ Go («حالت سخت») |

مسئولیت‌پذیری: اپی که وانمود کند وصل است و نیست، دقیقاً همان چیزی است که مسیر **نیست**. پروب سلامت فقط با «دادهٔ واقعی» (استعلام DoH روی تونل) داوری می‌کند و اگر هیچ مسیری وصل نشد، صادقانه می‌گوید.

## قابلیت‌های نسخهٔ 0.2.0

- ✅ **تونل موزیلا**: WebView لاگین فایرفاکس با PKCE، رهگیری ریدایرکت localhost (همان الگوی دسکتاپ رسمی)، ثبت/حذف دستگاه، انتخاب کشور از رله‌های واقعی با وزن‌دهی رسمی، پروب rx — کارت وضعیت اکانت (ایمیل/اشتراک/تعداد دستگاه) در تنظیمات
- ✅ **انتخاب صادقانهٔ مسیر**: موتوری که درخواست را نمی‌تواند (مثلاً کشورِ انتخابی فقط با موزیلا) از failover حذف می‌شود؛ اگر هیچ موتوری نتواند، پیام شفاف — نه اتصال بی‌مکان
- ✅ **پروب سلامت واقعاً wired شد**: قبل از اعلام «متصل»، هم rx از رله و هم استعلام DoH روی تونل باید جواب بدهد؛ نظارت دوره‌ای هم همین داوری را دارد

- ✅ یک دکمه؛ حالت‌های قطع/در حال اتصال/متصل با رنگ (کهربایی/فیروزه‌ای) + **سرعت لحظه‌ای دانلود/آپلود**
- ✅ **failover خودکار**: ترتیب هوشمند موتورها + پروب سه‌مرحله‌ای + تعویض بی‌سروصدا + **۴ تلاش با چرخش پورت** برای هر مسیر
- ✅ **کارت «مسیری که امتحان شد»**: ردیابی گام‌به‌گام شفاف اتصال
- ✅ **۳۳ لوکیشن با پرچم + پینگ واقعی** (زمان دست‌دادن TCP به سرور رسمی همان کشور؛ سبز/زرد/قرمز) + جست‌وجو و مرتب‌سازی بر اساس پینگ — الگوی Armenia VPN، ولی با دادهٔ واقعی نه ساختگی
- ✅ **اسپلیت تونلینگ واقعی روی اپ‌ها**: انتخاب اپ‌های نصب‌شده (خارج از تونل / فقط در تونل) — همان قابلیتِ اپ رسمی WireGuard
- ✅ **کلید قطع اضطراری** + دکمهٔ مستقیم تنظیم Always-on VPN اندروید (قطع کامل اینترنت هنگام افت تونل)
- ✅ **اتصال خودکار** هنگام باز شدن اپ (قابل خاموش‌کردن)
- ✅ حالت هوشمند، DNS رمزگذاری‌شده، بلاک تبلیغات و مسیرهای داخلی (پرچم‌های 0.2)
- ✅ رابط فارسی RTL پیش‌فرض + انگلیسی، با یک ضربه جابه‌جا می‌شوند
- ✅ هیچ آنالیتیکس، هیچ سرور واسطی؛ کلیدها فقط روی دستگاه (SharedPreferences)

## ساخت و اجرا

```bash
./gradlew :app:assembleRelease     # APK امضانشدهٔ release
./gradlew :app:assembleDebug       # APK دیباگ
```

نیازمندی: JDK 17+ و Android SDK 34 (در CI خودکار نصب می‌شود).

- **امضا برای انتشار**: کلید release در ریپو نیست (`keystore/` در `.gitignore`). با `keytool` کلید بساز و با `apksigner` امضا کن.
- **اجازهٔ VPN**: در اولین اتصال، پنجرهٔ رضایت اندروید باز می‌شود.
- **WARP**: استفاده از سرویس رایگان کلادفلر مشمول شرایط خدمات آن‌هاست؛ ثبت‌نام ناشناس و بدون لاگین است.

## معماری (خلاصه)

```
UI (Jetpack Compose, RTL-first, fa/en)
        │ StateFlow
Orchestrator (FailoverManager · HealthProbe · LocationMapper)
        │
Engine SPI (MasirEngine: prepare/start/probe/stop/stats)
        │
Engines (MozillaEngine ✅ · WarpEngine ✅ · XrayEngine 🔜)
        │
Cores (MASQUE · wireguard-go · Xray core) → Android VpnService (TUN)
```

مستند کامل: [`docs/masir-architecture.pdf`](docs/masir-architecture.pdf) — پنج لایه با مرزهای سخت، ماشین حالت اتصال، سیاست پروب و نقشهٔ راه.

## لایسنس

**GPLv3** — چون ایده و الگوی معماری از پروژه‌های GPLv3 الهام گرفته شده. هیچ‌کس — حتی خودمان — نمی‌تواند نسخهٔ بستهٔ پولی از این پایه بسازد. متن کامل: [LICENSE](LICENSE).

</div>

---

<div dir=”ltr”>

# Masir

**Simple outside, smart inside.** An open-source Android VPN with one button: pick a location, we handle the rest. If a path dies, we silently fall over to the next one.

[فارسی](#مسیر-masir) · Download: [Releases](../../releases) · Architecture doc: `docs/masir-architecture.pdf`

## v0.2.0 status — honest

| Engine | Status | Notes |
|---|---|---|
| **Cloudflare WARP** | ✅ **real & live** | WireGuard tunnel via the GoBackend; anonymous registration against the official 1.1.1.1 client API. **Anti-censorship: automatic UDP port hopping (2408→500→1701→4500)** + since 0.2: **a real health probe (relay rx + DoH through the tunnel)** — no more fake “connected” on UDP-black-holed networks |
| **Mozilla tunnel** | ✅ **real & live (subscription required)** | Faithful rebuild of the official mozilla-vpn-client flow from its open source: Firefox login with PKCE (S256) → device registration with this phone's WG key → real relay map from the guardian API (`/api/v1/vpn/servers`) → WireGuard tunnel to the chosen country's relay. **Mozilla VPN is a paid service** — without an active subscription the app says so honestly |
| **Xray** (VLESS/REALITY) | 🔜 v0.3 | Config/subscription import + Go core (“hard mode”) |

We do not fake connectivity. The health probe only trusts **real data** (a DoH query through the tunnel); if no path works, the app says so.

## v0.2.0 features

- ✅ **Mozilla tunnel**: Firefox login in a WebView with PKCE, localhost-redirect interception (the official desktop pattern), device register/remove, per-country relay selection with the official weighted choice, rx probe — account card (email/subscription/devices) in settings
- ✅ **Honest path selection**: an engine that cannot serve the request (e.g. a chosen country only Mozilla offers) is dropped from failover; if nothing can serve it, the app says so instead of connecting without a location
- ✅ **Health probe actually wired**: “Connected” is now announced only if both relay rx and a DoH query through the tunnel succeed; periodic monitoring uses the same judgment

- ✅ One button; state shown by color (amber / teal) + **live download/upload speed**
- ✅ **Automatic failover**: smart engine ordering + 3-attempt probe + silent switching + **4 attempts with port rotation** per path
- ✅ **“Paths that were tried” card**: transparent, step-by-step connect trace
- ✅ **33 locations with flags + real ping** (TCP handshake to each country's official server; green/yellow/red) + search + ping sorting — Armenia-VPN style, but with real data, never fake
- ✅ **Real per-app split tunneling**: pick installed apps (bypass tunnel / only-through tunnel) — the WireGuard-app feature
- ✅ **Kill switch** + direct Always-on VPN settings shortcut (full internet cut when the tunnel drops)
- ✅ **Auto-connect** on app launch (toggleable)
- ✅ Smart mode, encrypted DNS, ad-block / local-routing flags (0.2)
- ✅ Persian RTL-first UI + English, one tap apart
- ✅ No analytics, no middle servers; keys stay on device (SharedPreferences)

## Build & run

```bash
./gradlew :app:assembleRelease     # unsigned release APK
./gradlew :app:assembleDebug       # debug APK
```

Requires JDK 17+ and Android SDK 34 (CI installs them automatically).

- **Release signing**: the signing key is not in the repo (`keystore/` is git-ignored). Generate one with `keytool` and sign with `apksigner`.
- **VPN permission**: Android's consent dialog appears on first connect.
- **WARP**: using Cloudflare's free service is subject to their terms; registration is anonymous and login-free.

## Architecture (summary)

```
UI (Jetpack Compose, RTL-first, fa/en)
        │ StateFlow
Orchestrator (FailoverManager · HealthProbe · LocationMapper)
        │
Engine SPI (MasirEngine: prepare/start/probe/stop/stats)
        │
Engines (MozillaEngine ✅ · WarpEngine ✅ · XrayEngine 🔜)
        │
Cores (MASQUE · wireguard-go · Xray core) → Android VpnService (TUN)
```

Full document: [`docs/masir-architecture.pdf`](docs/masir-architecture.pdf).

## License

**GPLv3** — see [LICENSE](LICENSE).
</div>
