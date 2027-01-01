package br.com.naotoque

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Serviço de acessibilidade que mantém o cadeado e a camada de bloqueio por cima de todos os apps.
 *
 * Estados:
 *  - armado: um cadeado ABERTO flutua na tela, com um botão de fechar; o toque funciona normalmente;
 *  - travado: o cadeado está FECHADO e uma camada cobre a tela inteira engolindo os toques.
 *
 * Tocar no cadeado aberto trava; a senha destrava e volta ao estado armado. O estado fica só na
 * memória: só desligar ou reiniciar o celular remove o bloqueio; apagar a tela não remove.
 *
 * Links permitidos ([Prefs.linkMode]): travado, em vez de só cobrir a tela, o serviço abre o
 * navegador do NãoToque ([BrowserActivity]). Enquanto ele está na frente, a camada sai e ficam o
 * cadeado fechado e faixas que engolem o toque sobre as barras do sistema; se o navegador sai da
 * frente, a camada volta na hora e o navegador é reaberto.
 */
class LockService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: LockService? = null
            private set

        private const val CREDENTIAL_TIMEOUT_MS = 60_000L
        private const val REOPEN_BROWSER_MS = 1_500L
        private const val KEYGUARD_POLL_MS = 300L
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var km: KeyguardManager

    private var armed = false
    private var locked = false
    private var blackoutMin = 0
    private var awaitingCredential = false
    private var awaitingKeyguard = false
    private var foregroundPkg: String? = null
    private var promptBasePkg: String? = null
    private var keyguardHint: View? = null

    private var armedView: View? = null
    private var overlay: LockOverlayView? = null
    private var overlayAttached = false

    // Links permitidos
    private var linkMode = false
    private var browserFront = false
    private var blackedOut = false
    private var screenOff = false
    private var browserInsets = Rect()
    private var frame: List<View> = emptyList()

    private val blackoutRunnable = Runnable {
        blackedOut = true
        hideFrame()
        overlay?.setBlack(true)
        attachOverlay()
    }
    private val reopenBrowser = object : Runnable {
        override fun run() {
            if (!locked || !linkMode || blackedOut || awaitingCredential || screenOff || browserFront) return
            // Na tela de bloqueio do sistema o navegador não consegue vir para a frente: espera.
            if (!km.isKeyguardLocked) openBrowser()
            handler.postDelayed(this, REOPEN_BROWSER_MS * 2)
        }
    }
    private val credentialTimeout = Runnable { if (awaitingCredential) onCredentialResult(false) }

    /**
     * Enquanto se espera o celular ser destravado na tela de bloqueio do sistema, confere
     * diretamente se ela já saiu. O aviso do sistema (USER_PRESENT) nem sempre chega em todos os
     * aparelhos; sem esta conferência o cadeado ficava sumido, nem aberto nem fechado.
     */
    private val keyguardPoll = object : Runnable {
        override fun run() {
            if (!locked || !awaitingKeyguard) return
            if (!km.isKeyguardLocked && !km.isDeviceLocked && km.isDeviceSecure) {
                unlock()
            } else {
                handler.postDelayed(this, KEYGUARD_POLL_MS)
            }
        }
    }

    /**
     * Apagar e acender a tela NÃO remove o bloqueio: o cadeado e a camada continuam por cima,
     * inclusive sobre a tela de bloqueio do sistema. Aqui só se confere, a cada mudança, que as
     * janelas estão no lugar. Com a senha do celular como forma de desbloqueio, destravar a tela
     * de bloqueio do sistema depois de tocar no cadeado vale como a senha (ver
     * [requestDeviceCredential]).
     */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!armed) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOff = true
                    if (awaitingCredential) onCredentialResult(false)
                    handler.removeCallbacks(reopenBrowser)
                    ensureWindows()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOff = false
                    ensureWindows()
                }
                Intent.ACTION_USER_PRESENT -> {
                    screenOff = false
                    if (locked && awaitingKeyguard && km.isDeviceSecure) unlock() else ensureWindows()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WindowManager::class.java)
        km = getSystemService(KeyguardManager::class.java)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        instance = this
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        hideArmed()
        hideFrame()
        detachOverlay()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (!awaitingCredential) {
            // Guarda qual app está na frente (o vídeo, por exemplo).
            if (!isSystemPackage(pkg)) foregroundPkg = pkg
            return
        }
        // Enquanto a senha do celular está sendo pedida a camada fica escondida. Se OUTRO app
        // vier para a frente (ex.: apertaram "início"), o bloqueio volta imediatamente. O app que
        // já estava na frente não conta: ele continua mandando avisos (um vídeo tocando, a tela
        // reaparecendo depois da tela de bloqueio) e isso derrubava o pedido da senha.
        // Na tela de bloqueio do sistema nada é conferido: ela mesma protege o celular.
        if (!locked || awaitingKeyguard) return
        if (pkg == promptBasePkg || isSystemPackage(pkg)) return
        onCredentialResult(false)
    }

    /** Pacotes do próprio sistema que aparecem durante o pedido da senha (e o NãoToque). */
    private fun isSystemPackage(pkg: String): Boolean =
        pkg == packageName || pkg == "android" || pkg == currentKeyboardPackage() ||
            listOf("systemui", "settings", "biometrics", "keyguard").any { pkg.contains(it) }

    // ---------------------------------------------------------------- API usada pelas telas

    /**
     * Mostra o cadeado aberto flutuando. [blackoutMin] é o tempo, em minutos, com a tela visível
     * depois de travar, antes de ela ficar preta (0 = nunca escurece).
     */
    fun arm(blackoutMin: Int) {
        if (locked) {
            ensureWindows()
            return
        }
        this.blackoutMin = blackoutMin
        armed = true
        showArmed()
    }

    /** Pedido pelo bloco das Configurações rápidas: fecha o painel e mostra o cadeado aberto. */
    fun armFromTile(blackoutMin: Int) {
        if (locked) return
        performGlobalAction(
            if (Build.VERSION.SDK_INT >= 31) GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
            else GLOBAL_ACTION_BACK
        )
        arm(blackoutMin)
    }

    /** Abre o menu do sistema para desligar/reiniciar. */
    fun showPowerDialog() {
        performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
    }

    /** Resultado do pedido da senha do celular (feito pela [UnlockActivity]). */
    fun onCredentialResult(ok: Boolean) {
        cancelAwaitingCredential()
        if (!locked) return
        if (ok) {
            unlock()
        } else {
            attachOverlay()
            if (linkMode && !blackedOut) handler.postDelayed(reopenBrowser, REOPEN_BROWSER_MS)
        }
    }

    // ---------------------------------------------------------------- API usada pelo navegador

    /** Travado com os links permitidos liberados (o navegador só existe nesse estado). */
    fun isLinkLocked(): Boolean = locked && linkMode && !blackedOut

    /** O navegador avisa quando passa para a frente e quando sai dela. */
    fun onBrowserFront(front: Boolean) {
        browserFront = front
        if (!locked || !linkMode) return
        if (front) {
            handler.removeCallbacks(reopenBrowser)
            if (!blackedOut && !awaitingCredential && overlay?.padOpen != true) {
                detachOverlay()
                showFrame()
            }
        } else {
            hideFrame()
            if (awaitingCredential) return
            attachOverlay()
            if (!blackedOut && !screenOff) handler.postDelayed(reopenBrowser, REOPEN_BROWSER_MS)
        }
    }

    /** O navegador informa o tamanho das barras do sistema, para as faixas ficarem sobre elas. */
    fun onBrowserInsets(insets: Rect) {
        if (insets == browserInsets) return
        browserInsets = Rect(insets)
        if (frame.isNotEmpty()) {
            hideFrame()
            showFrame()
        }
    }

    // ---------------------------------------------------------------- cadeado aberto (armado)

    private fun showArmed() {
        if (!armed || locked || armedView != null) return

        fun roundButton(sizeDp: Int): LinearLayout.LayoutParams =
            LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))

        val close = TextView(this).apply {
            text = "✕"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = oval(0x99000000.toInt())
            contentDescription = "Fechar o NãoToque"
            setOnClickListener { disarm() }
        }
        val lock = ImageView(this).apply {
            setImageResource(R.drawable.ic_lock_open)
            val p = dp(10)
            setPadding(p, p, p, p)
            background = oval(0x99000000.toInt())
            contentDescription = "Travar a tela"
            setOnClickListener { lockNow() }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(close, roundButton(36).apply { marginEnd = dp(10) })
            addView(lock, roundButton(48))
        }
        // Mesma posição do cadeado fechado da camada de bloqueio (canto superior direito).
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(LockOverlayView.LOCK_MARGIN_END_DP)
            y = dp(LockOverlayView.LOCK_MARGIN_TOP_DP)
            applyFullScreen()
        }
        wm.addView(box, params)
        armedView = box
    }

    private fun hideArmed() {
        armedView?.let { v -> runCatching { wm.removeViewImmediate(v) } }
        armedView = null
    }

    /** Botão de fechar: tira o cadeado da tela. */
    private fun disarm() {
        armed = false
        hideArmed()
    }

    // ---------------------------------------------------------------- bloqueio (travado)

    private fun lockNow() {
        if (locked) return
        locked = true
        hideArmed()
        overlay = LockOverlayView(
            context = this,
            usePin = Prefs.mode(this) == Prefs.MODE_PIN,
            checkPin = { Prefs.checkPin(this, it) },
            onPinOk = { unlock() },
            onDeviceUnlockRequested = { requestDeviceCredential() },
            onPadClosed = { onPadClosed() }
        )
        linkMode = Prefs.linkMode(this)
        blackedOut = false
        attachOverlay()
        if (linkMode) openBrowser()
        handler.removeCallbacks(blackoutRunnable)
        if (blackoutMin > 0) handler.postDelayed(blackoutRunnable, blackoutMin * 60_000L)
    }

    /** Senha correta: o cadeado abre e volta a aparecer junto com o botão de fechar. */
    private fun unlock() {
        locked = false
        linkMode = false
        blackedOut = false
        cancelAwaitingCredential()
        handler.removeCallbacks(blackoutRunnable)
        handler.removeCallbacks(reopenBrowser)
        hideFrame()
        detachOverlay()
        overlay = null
        BrowserActivity.close()
        showArmed()
    }

    private fun requestDeviceCredential() {
        awaitingCredential = true
        promptBasePkg = foregroundPkg
        handler.removeCallbacks(reopenBrowser)
        hideFrame()
        detachOverlay()
        handler.postDelayed(credentialTimeout, CREDENTIAL_TIMEOUT_MS)
        if (km.isKeyguardLocked) {
            // Na tela de bloqueio do sistema a própria tela já pede a senha do celular: a camada
            // sai da frente e, se o celular for destravado dentro do prazo, o cadeado abre.
            awaitingKeyguard = true
            showKeyguardHint()
            handler.postDelayed(keyguardPoll, KEYGUARD_POLL_MS)
            return
        }
        startActivity(
            Intent(this, UnlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }

    private fun cancelAwaitingCredential() {
        awaitingCredential = false
        awaitingKeyguard = false
        handler.removeCallbacks(credentialTimeout)
        handler.removeCallbacks(keyguardPoll)
        keyguardHint?.let { v -> runCatching { wm.removeViewImmediate(v) } }
        keyguardHint = null
    }

    /** Aviso (que não pega toque) enquanto se espera o celular ser destravado. */
    private fun showKeyguardHint() {
        if (keyguardHint != null) return
        val view = TextView(this).apply {
            text = "Destrave o celular para abrir o cadeado"
            textSize = 15f
            setTextColor(Color.WHITE)
            val p = dp(14)
            setPadding(p, p / 2, p, p / 2)
            background = GradientDrawable().apply {
                setColor(0xDDD32F2F.toInt())
                cornerRadius = dp(24).toFloat()
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(LockOverlayView.LOCK_MARGIN_TOP_DP)
        }
        wm.addView(view, params)
        keyguardHint = view
    }

    /** Garante que as janelas do estado atual estão na tela (não faz nada se já estiverem). */
    private fun ensureWindows() {
        when {
            !locked -> showArmed()
            awaitingCredential -> Unit
            linkMode && browserFront && !blackedOut && overlay?.padOpen != true -> showFrame()
            else -> {
                attachOverlay()
                if (linkMode && !blackedOut && !screenOff) {
                    handler.removeCallbacks(reopenBrowser)
                    handler.postDelayed(reopenBrowser, REOPEN_BROWSER_MS)
                }
            }
        }
    }

    // ---------------------------------------------------------------- links permitidos

    private fun openBrowser() {
        startActivity(
            Intent(this, BrowserActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }

    /**
     * Com o navegador na frente: o cadeado fechado no canto e uma faixa sobre cada barra do
     * sistema, que engole o toque (não dá para puxar as notificações nem tocar em início/voltar).
     */
    private fun showFrame() {
        if (!locked || !linkMode || blackedOut || frame.isNotEmpty()) return
        val views = mutableListOf<View>()

        fun strip(width: Int, height: Int, gravity: Int) {
            if (width == 0 || height == 0) return
            val v = View(this).apply { isClickable = true }
            wm.addView(v, frameParams(width, height, gravity))
            views += v
        }
        val match = WindowManager.LayoutParams.MATCH_PARENT
        strip(match, browserInsets.top, Gravity.TOP)
        strip(match, browserInsets.bottom, Gravity.BOTTOM)
        strip(browserInsets.left, match, Gravity.START)
        strip(browserInsets.right, match, Gravity.END)

        val lock = ImageView(this).apply {
            setImageResource(R.drawable.ic_lock)
            val p = dp(10)
            setPadding(p, p, p, p)
            background = oval(0x99000000.toInt())
            contentDescription = "Desbloquear"
            setOnClickListener { onFrameLockTapped() }
        }
        wm.addView(lock, frameParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply {
            x = dp(LockOverlayView.LOCK_MARGIN_END_DP)
            y = dp(LockOverlayView.LOCK_MARGIN_TOP_DP)
        })
        views += lock
        frame = views
    }

    private fun frameParams(width: Int, height: Int, gravity: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        this.gravity = gravity
        applyFullScreen()
    }

    private fun hideFrame() {
        for (v in frame) runCatching { wm.removeViewImmediate(v) }
        frame = emptyList()
    }

    /** Cadeado fechado tocado sobre o navegador: a camada volta e pede a senha. */
    private fun onFrameLockTapped() {
        hideFrame()
        attachOverlay()
        overlay?.requestUnlock()
    }

    /** Teclado da senha fechado sem destravar: com o navegador na frente, volta a liberá-lo. */
    private fun onPadClosed() {
        if (locked && linkMode && browserFront && !blackedOut && !screenOff) {
            detachOverlay()
            showFrame()
        }
    }

    private fun attachOverlay() {
        val view = overlay ?: return
        if (overlayAttached || !locked) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            applyFullScreen()
        }
        view.resetPad()
        wm.addView(view, params)
        overlayAttached = true
    }

    private fun detachOverlay() {
        val view = overlay ?: return
        if (!overlayAttached) return
        runCatching { wm.removeViewImmediate(view) }
        overlayAttached = false
    }

    /** Faz a janela usar a tela inteira, inclusive sob as barras do sistema e o recorte da câmera. */
    private fun WindowManager.LayoutParams.applyFullScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        } else if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun currentKeyboardPackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
