package br.com.naotoque

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView

/** Tela inicial: o botão grande bloqueia o toque mantendo a tela visível. */
class MainActivity : Activity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvHint: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus)
        tvHint = findViewById(R.id.tvHint)

        findViewById<Button>(R.id.btnLock).setOnClickListener {
            // Botão da tela inicial: mostra o cadeado aberto; travado, a tela nunca escurece.
            Locker.start(this, blackoutMin = 0) { openSettings() }
        }
        findViewById<Button>(R.id.btnConfig).setOnClickListener { openSettings() }
        tvStatus.setOnClickListener {
            if (LockService.instance == null) Locker.askEnableService(this)
        }
    }

    override fun onResume() {
        super.onResume()
        val warnings = mutableListOf<String>()
        if (LockService.instance == null) {
            warnings += "⚠ O serviço do NãoToque está desativado. Toque aqui para ativar."
        }
        // 2 = navegação por gestos: o sistema lê os gestos de "início/voltar" antes de qualquer app.
        if (Settings.Secure.getInt(contentResolver, "navigation_mode", 0) == 2) {
            warnings += "⚠ Seu celular usa navegação por gestos. O gesto de voltar/início ainda pode " +
                "fechar o vídeo (o toque continua bloqueado). Para bloqueio total, mude para a " +
                "navegação com 3 botões em Configurações → Sistema → Gestos."
        }
        tvStatus.text = warnings.joinToString("\n\n")
        tvStatus.visibility = if (warnings.isEmpty()) View.GONE else View.VISIBLE

        tvHint.text = "Um cadeado aberto aparece na tela. Abra o vídeo ou app que vai ficar " +
            "aparecendo e toque no cadeado para travar."
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))
}
