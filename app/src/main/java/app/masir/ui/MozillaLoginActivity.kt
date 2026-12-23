package app.masir.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.masir.engine.MozillaApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * لاگین موزیلا — همان فلو رسمی /api/v2/vpn/login/android با PKCE S256.
 *
 * کلاینت دسکتاپ رسمی یک HTTP-server روی 127.0.0.1 راه می‌اندازد تا ریدایرکت
 * پایانی (?code=…) را بگیرد؛ اینجا همان ریدایرکت را WebView رهگیری می‌کند —
 * بدون سرور، بدون scheme سفارشی، با همان پروتکل.
 */
class MozillaLoginActivity : ComponentActivity() {

    private var pkceVerifier: String = ""
    private var exchanged = false

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // verifier بین بازسازی‌های اکتیویتی حفظ می‌شود تا با چالشِ صفحهٔ باز جفت بماند
        pkceVerifier = savedInstanceState?.getString("verifier") ?: ""

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.rgb(9, 16, 27))
        webView = WebView(this)
        webView.setBackgroundColor(Color.rgb(9, 16, 27))
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.userAgentString = MozillaApi.UA
        root.addView(
            webView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )
        progress = ProgressBar(this)
        val pad = (resources.displayMetrics.density * 48).toInt()
        root.addView(
            progress,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = android.view.Gravity.CENTER
            },
        )
        (progress.layoutParams as FrameLayout.LayoutParams).setMargins(pad, pad, pad, pad)
        setContentView(root)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                // ریدایرکت پایانی فلو — همان چیزی که سرور دسکتاپ با port= می‌گیرد
                if (MozillaApi.isLoginRedirect(url)) {
                    val code = Uri.parse(url).getQueryParameter("code")
                    if (!code.isNullOrBlank() && !exchanged) {
                        exchanged = true
                        view.stopLoading()
                        exchange(code)
                    }
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.GONE
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && !exchanged) showError()
            }
        }

        if (savedInstanceState == null) {
            // جفتِ یکسان verifier/challenge — دقیقاً یک بار ساخته می‌شود
            val (verifier, challenge) = MozillaApi.generatePkce()
            pkceVerifier = verifier
            webView.loadUrl(MozillaApi.loginUrl(challenge))
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("verifier", pkceVerifier)
        webView.saveState(outState)
    }

    /** تبادل کد با /api/v2/vpn/login/verify — خروجی: توکن برای MozillaEngine. */
    private fun exchange(code: String) {
        val verifier = pkceVerifier
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result = MozillaApi.verify(code, verifier)
                withContext(Dispatchers.Main) {
                    setResult(Activity.RESULT_OK, android.content.Intent().apply {
                        putExtra("token", result.token)
                        putExtra("email", result.user.email)
                    })
                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(this@MozillaLoginActivity)
                        .setTitle("تبادل کد ناموفق")
                        .setMessage("ورود انجام شد اما تبادل کد جواب نداد: ${e.message}")
                        .setPositiveButton("تلاش دوباره") { d, _ ->
                            d.dismiss()
                            exchanged = false
                            val (verifier2, challenge2) = MozillaApi.generatePkce()
                            pkceVerifier = verifier2
                            webView.loadUrl(MozillaApi.loginUrl(challenge2))
                        }
                        .setNegativeButton("بستن") { d, _ ->
                            d.dismiss()
                            finish()
                        }
                        .show()
                }
            }
        }
    }

    private fun showError() {
        AlertDialog.Builder(this)
            .setTitle("صفحهٔ ورود باز نشد")
            .setMessage("اتصال به accounts.firefox.com برقرار نشد. شبکه را چک کن و دوباره امتحان کن.")
            .setPositiveButton("دوباره") { d, _ ->
                d.dismiss()
                val (verifier, challenge) = MozillaApi.generatePkce()
                pkceVerifier = verifier
                webView.loadUrl(MozillaApi.loginUrl(challenge))
            }
            .setNegativeButton("بستن") { d, _ ->
                d.dismiss()
                finish()
            }
            .show()
    }
}
