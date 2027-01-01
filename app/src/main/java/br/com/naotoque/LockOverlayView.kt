package br.com.naotoque

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Camada que cobre a tela inteira e engole todos os toques.
 *
 * Fica transparente (o conteúdo por baixo continua visível) ou preta. O único controle é um
 * cadeado no canto, que abre o teclado da senha própria ou pede a senha do celular.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility", "SetTextI18n")
class LockOverlayView(
    context: Context,
    private val usePin: Boolean,
    private val checkPin: (String) -> Boolean,
    private val onPinOk: () -> Unit,
    private val onDeviceUnlockRequested: () -> Unit,
    private val onPadClosed: () -> Unit = {},
) : FrameLayout(context) {

    companion object {
        /** Posição do cadeado; o cadeado aberto (flutuante) usa os mesmos valores. */
        const val LOCK_MARGIN_TOP_DP = 44
        const val LOCK_MARGIN_END_DP = 16

        private const val MAX_PIN = 8
        private const val FAILS_BEFORE_WAIT = 5
        private const val WAIT_MS = 30_000L
        private const val PAD_IDLE_MS = 20_000L
        private const val HINT_MS = 2_500L
    }

    private val ui = Handler(Looper.getMainLooper())
    private val hint: TextView
    private val pad: LinearLayout
    private val dots: TextView
    private val message: TextView

    private var typed = ""
    private var failures = 0
    private var blockedUntil = 0L

    private val hideHint = Runnable { hint.visibility = View.GONE }
    private val closePad = Runnable { showPad(false) }

    init {
        isClickable = true
        setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) flashHint()
            true
        }

        // Cadeado (canto superior direito)
        val lock = ImageView(context).apply {
            setImageResource(R.drawable.ic_lock)
            val p = dp(10)
            setPadding(p, p, p, p)
            background = oval(0x99000000.toInt())
            contentDescription = "Desbloquear"
            setOnClickListener { onLockTapped() }
        }
        addView(lock, LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(LOCK_MARGIN_TOP_DP)
            marginEnd = dp(LOCK_MARGIN_END_DP)
        })

        // Aviso rápido ao tocar na tela
        hint = TextView(context).apply {
            text = "Tela bloqueada · toque no cadeado para liberar"
            textSize = 13f
            setTextColor(Color.WHITE)
            val p = dp(12)
            setPadding(p, p / 2, p, p / 2)
            background = rounded(0xAA000000.toInt(), 20)
            visibility = View.GONE
        }
        addView(hint, LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(64) })

        // Teclado da senha própria
        dots = TextView(context).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            letterSpacing = 0.3f
        }
        message = TextView(context).apply {
            textSize = 13f
            setTextColor(0xFFFFB300.toInt())
            gravity = Gravity.CENTER
        }
        pad = buildPad()
        pad.visibility = View.GONE
        addView(pad, LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ))
    }

    /** Liga/desliga a tela preta. */
    fun setBlack(black: Boolean) {
        setBackgroundColor(if (black) Color.BLACK else Color.TRANSPARENT)
    }

    /** Fecha o teclado e limpa o que foi digitado (o contador de erros é mantido). */
    fun resetPad() = showPad(false, notify = false)

    /** Pede o desbloqueio como se o cadeado tivesse sido tocado (teclado ou senha do celular). */
    fun requestUnlock() {
        hideHint.run()
        if (usePin) showPad(true) else onDeviceUnlockRequested()
    }

    /** O teclado da senha própria está aberto. */
    val padOpen: Boolean get() = pad.visibility == View.VISIBLE

    // ---------------------------------------------------------------- interação

    private fun onLockTapped() {
        hideHint.run()
        if (usePin) showPad(pad.visibility != View.VISIBLE) else onDeviceUnlockRequested()
    }

    private fun flashHint() {
        if (pad.visibility == View.VISIBLE) return
        hint.visibility = View.VISIBLE
        ui.removeCallbacks(hideHint)
        ui.postDelayed(hideHint, HINT_MS)
    }

    private fun showPad(show: Boolean, notify: Boolean = true) {
        ui.removeCallbacks(closePad)
        typed = ""
        message.text = ""
        refreshDots()
        val wasOpen = pad.visibility == View.VISIBLE
        pad.visibility = if (show) View.VISIBLE else View.GONE
        if (show) ui.postDelayed(closePad, PAD_IDLE_MS)
        if (wasOpen && !show && notify) onPadClosed()
    }

    private fun touchPad() {
        ui.removeCallbacks(closePad)
        ui.postDelayed(closePad, PAD_IDLE_MS)
    }

    private fun waitingSeconds(): Long =
        ((blockedUntil - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)

    private fun onDigit(d: String) {
        touchPad()
        if (waitingSeconds() > 0) {
            message.text = "Muitas tentativas. Aguarde ${waitingSeconds()} s."
            return
        }
        if (typed.length < MAX_PIN) {
            typed += d
            message.text = ""
            refreshDots()
        }
    }

    private fun onBackspace() {
        touchPad()
        typed = typed.dropLast(1)
        refreshDots()
    }

    private fun onOk() {
        touchPad()
        if (waitingSeconds() > 0) {
            message.text = "Muitas tentativas. Aguarde ${waitingSeconds()} s."
            return
        }
        if (typed.isEmpty()) return
        if (checkPin(typed)) {
            failures = 0
            onPinOk()
            return
        }
        failures++
        typed = ""
        refreshDots()
        if (failures % FAILS_BEFORE_WAIT == 0) {
            blockedUntil = SystemClock.elapsedRealtime() + WAIT_MS
            message.text = "Muitas tentativas. Aguarde ${WAIT_MS / 1000} s."
        } else {
            message.text = "Senha incorreta"
        }
    }

    private fun refreshDots() {
        dots.text = if (typed.isEmpty()) "· · · ·" else "●".repeat(typed.length)
    }

    // ---------------------------------------------------------------- construção do teclado

    private fun buildPad(): LinearLayout {
        // O tamanho das teclas se adapta para caber também com o celular deitado.
        val dm = resources.displayMetrics
        val minSideDp = (minOf(dm.widthPixels, dm.heightPixels) / dm.density).toInt()
        val keyDp = ((minSideDp - 170) / 4 - 8).coerceIn(36, 64)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = "Digite a senha"
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                text = "✕"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                contentDescription = "Fechar"
                setOnClickListener { showPad(false) }
            }, LinearLayout.LayoutParams(dp(36), dp(36)))
        }

        val grid = GridLayout(context).apply { columnCount = 3 }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
        for (k in keys) {
            val key = TextView(context).apply {
                text = k
                textSize = if (k == "OK") 16f else 22f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                background = oval(if (k == "OK") 0xFFD32F2F.toInt() else 0x33FFFFFF)
                setOnClickListener {
                    when (k) {
                        "⌫" -> onBackspace()
                        "OK" -> onOk()
                        else -> onDigit(k)
                    }
                }
            }
            grid.addView(key, GridLayout.LayoutParams().apply {
                width = dp(keyDp)
                height = dp(keyDp)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            })
        }

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true // toques no painel não contam como toque "na tela"
            background = rounded(0xF01C1C1E.toInt(), 24)
            val p = dp(16)
            setPadding(p, dp(10), p, dp(12))
            addView(header, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(dots)
            addView(message)
            addView(grid)
        }
    }

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
