package app.masir

import android.app.Application
import android.annotation.SuppressLint
import com.wireguard.android.backend.GoBackend

/** Masir — سادگی در ظاهر، هوش در باطن. */
class MasirApp : Application() {

    /** تک‌نمونهٔ GoBackend — مالکِ تنها VpnService اپ. */
    companion object {
        @SuppressLint("StaticFieldLeak")
        lateinit var backend: GoBackend
            private set
    }

    override fun onCreate() {
        super.onCreate()
        backend = GoBackend(this)
    }
}
