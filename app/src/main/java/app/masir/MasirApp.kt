package app.masir

import android.app.Application
import android.annotation.SuppressLint
import com.wireguard.android.backend.GoBackend

/** Masir — سادگی در ظاهر، هوش در باطن. */
class MasirApp : Application() {

    /** تک‌نمونهٔ GoBackend — مالکِ تنها VpnService اپ. اگر راه‌اندازی ناموفق بود، اپ باز می‌ماند و موتور خطا را صادقانه می‌گوید. */
    companion object {
        @SuppressLint("StaticFieldLeak")
        var backend: GoBackend? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        backend = try {
            GoBackend(this)
        } catch (_: Throwable) {
            null
        }
    }
}
