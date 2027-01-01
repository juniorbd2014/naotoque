package br.com.naotoque

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import java.lang.ref.WeakReference

/**
 * Navegador do próprio NãoToque, usado com o cadeado fechado quando há links permitidos.
 *
 * Mostra a lista dos links cadastrados; a pessoa toca em um e navega dentro dele. Qualquer
 * endereço fora da lista ([Links.isAllowed]) é recusado. O [LockService] mantém o cadeado por
 * cima e refaz o bloqueio total se esta tela sair da frente.
 */
@SuppressLint("SetTextI18n")
class BrowserActivity : Activity() {

    companion object {
        private var current = WeakReference<BrowserActivity>(null)

        /** Fecha o navegador (chamado quando o cadeado é aberto). */
        fun close() {
            current.get()?.finish()
        }
    }

    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private lateinit var back: TextView
    private lateinit var title: TextView
    private lateinit var listScroll: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var web: WebView

    private var allowed: List<String> = emptyList()
    private var fullScreenView: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null
    private var refusedAt = 0L
    private val chrome = Chrome()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)

        back = TextView(this).apply {
            text = "‹ Links"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), 0, dp(16), 0)
            contentDescription = "Voltar para a lista de links"
            setOnClickListener { showList() }
        }
        title = TextView(this).apply {
            textSize = 16f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, 0, 0)
        }
        // À direita fica livre o lugar do cadeado, que o serviço desenha por cima.
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF1E1E1E.toInt())
            setPadding(0, 0, dp(80), 0)
            addView(back, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        listScroll = ScrollView(this).apply { addView(list) }

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            webViewClient = Client()
            webChromeClient = chrome
        }

        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72)))
            addView(listScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        root = FrameLayout(this).apply {
            setBackgroundColor(0xFF121212.toInt())
            addView(column)
            // O conteúdo fica fora das barras do sistema; o serviço cobre essas barras com faixas
            // que engolem o toque (notificações, início, voltar).
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = systemBars(insets)
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                LockService.instance?.onBrowserInsets(bars)
                insets
            }
        }
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { handleBack() }
        }
        showList()
    }

    override fun onResume() {
        super.onResume()
        val svc = LockService.instance
        if (svc == null || !svc.isLinkLocked()) {
            // Só existe com o cadeado fechado e os links ligados.
            finish()
            return
        }
        allowed = Prefs.links(this)
        if (listScroll.visibility == View.VISIBLE) showList()
        web.onResume()
        svc.onBrowserFront(true)
    }

    override fun onPause() {
        web.onPause()
        LockService.instance?.onBrowserFront(false)
        super.onPause()
    }

    override fun onDestroy() {
        if (current.get() === this) current = WeakReference(null)
        web.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = handleBack()

    // ---------------------------------------------------------------- telas

    private fun showList() {
        allowed = Prefs.links(this)
        web.stopLoading()
        web.loadUrl("about:blank")
        web.clearHistory()
        web.visibility = View.GONE
        back.visibility = View.GONE
        title.text = "Links permitidos"
        list.removeAllViews()
        for (link in allowed) {
            val item = TextView(this).apply {
                text = link
                textSize = 18f
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(18), dp(16), dp(18))
                setOnClickListener { open(link) }
            }
            list.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })
        }
        listScroll.visibility = View.VISIBLE
    }

    private fun open(link: String) {
        listScroll.visibility = View.GONE
        back.visibility = View.VISIBLE
        title.text = link
        web.visibility = View.VISIBLE
        web.clearHistory()
        web.loadUrl(Links.toUrl(link))
    }

    private fun handleBack() {
        when {
            fullScreenView != null -> chrome.onHideCustomView()
            web.visibility == View.VISIBLE && canGoBackToPage() -> web.goBack()
            web.visibility == View.VISIBLE -> showList()
            // Na lista o "voltar" não faz nada: não há para onde sair com o cadeado fechado.
        }
    }

    /** Endereço fora da lista: avisa e volta para onde estava (ou para a lista). */
    private fun refuse(view: WebView, url: String?) {
        val now = SystemClock.elapsedRealtime()
        if (now - refusedAt < 500) return // o mesmo endereço avisado por dois caminhos
        refusedAt = now
        toastRefused(url)
        view.stopLoading()
        if (canGoBackToPage()) view.goBack() else showList()
    }

    /** Mostra qual endereço foi recusado, para dar para saber o que falta cadastrar. */
    private fun toastRefused(url: String?) {
        val shown = (url ?: "").substringAfter("://").removePrefix("www.").take(70)
        Toast.makeText(this, "Endereço não permitido:\n$shown", Toast.LENGTH_LONG).show()
    }

    /** Há uma página de verdade para voltar (a página em branco da lista não conta). */
    private fun canGoBackToPage(): Boolean {
        val history = web.copyBackForwardList()
        val i = history.currentIndex
        return i > 0 && history.getItemAtIndex(i - 1).url != "about:blank"
    }

    private fun isAllowed(url: String?): Boolean = url != null && Links.isAllowed(url, allowed)

    // ---------------------------------------------------------------- regras do navegador

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            if (isAllowed(request.url.toString())) return false
            toastRefused(request.url.toString())
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (url != "about:blank" && !isAllowed(url)) refuse(view, url)
        }

        // Também pega as trocas de endereço feitas pela própria página, sem carregar outra.
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (url != "about:blank" && !isAllowed(url)) refuse(view, url)
        }
    }

    /** Vídeo em tela cheia dentro do próprio navegador. */
    private inner class Chrome : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (fullScreenView != null) {
                callback.onCustomViewHidden()
                return
            }
            fullScreenView = view
            fullScreenCallback = callback
            column.visibility = View.GONE
            root.addView(view, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        override fun onHideCustomView() {
            val view = fullScreenView ?: return
            root.removeView(view)
            fullScreenView = null
            column.visibility = View.VISIBLE
            fullScreenCallback?.onCustomViewHidden()
            fullScreenCallback = null
        }
    }

    // ---------------------------------------------------------------- utilidades

    private fun systemBars(insets: WindowInsets): Rect =
        if (Build.VERSION.SDK_INT >= 30) {
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            Rect(i.left, i.top, i.right, i.bottom)
        } else {
            @Suppress("DEPRECATION")
            Rect(
                insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom
            )
        }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
