package br.com.naotoque

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

/** Regras comuns para iniciar o bloqueio a partir das telas do app. */
object Locker {

    /** Retorna o motivo pelo qual a senha de desbloqueio ainda não está pronta, ou null se estiver. */
    fun credentialProblem(c: Context): String? {
        val km = c.getSystemService(KeyguardManager::class.java)
        return when (Prefs.mode(c)) {
            Prefs.MODE_DEVICE ->
                if (km.isDeviceSecure) null
                else "Este celular não tem senha de bloqueio de tela. Defina uma senha própria do NãoToque na configuração."
            else ->
                if (Prefs.hasPin(c)) null
                else "Defina primeiro a senha própria do NãoToque na configuração."
        }
    }

    fun askEnableService(a: Activity) {
        // Aviso destacado + consentimento exigidos pela política do Google Play para apps que
        // usam a API de Acessibilidade. Só depois do "Concordo" o usuário é levado às configurações.
        AlertDialog.Builder(a)
            .setTitle("Uso do serviço de acessibilidade")
            .setMessage(
                "O NãoToque usa a API de Acessibilidade do Android (AccessibilityService) para:\n\n" +
                    "• mostrar o cadeado e a camada por cima da tela que bloqueia os toques em " +
                    "qualquer app;\n" +
                    "• abrir o menu de desligar do sistema quando você toca em \"Desligar celular\";\n" +
                    "• saber qual app passou para a frente enquanto a senha do celular é pedida, " +
                    "apenas para refazer o bloqueio.\n\n" +
                    "O NãoToque não lê o conteúdo da tela, não registra o que você digita e não " +
                    "coleta, armazena nem compartilha nenhum dado. Ele só usa a internet para abrir, " +
                    "no navegador do próprio NãoToque, os links que você cadastrar como permitidos.\n\n" +
                    "Ao tocar em \"Concordo\", você será levado às configurações de acessibilidade: " +
                    "escolha NãoToque em Apps instalados (ou Serviços baixados) e ative."
            )
            .setPositiveButton("Concordo") { _, _ ->
                a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton("Agora não", null)
            .show()
    }

    /**
     * Mostra o cadeado aberto; o bloqueio começa quando ele é tocado. [blackoutMin] é o tempo,
     * em minutos, com a tela visível depois de travar, antes de ficar preta (0 = nunca escurece).
     */
    fun start(a: Activity, blackoutMin: Int, onNeedConfig: () -> Unit = {}) {
        val svc = LockService.instance
        if (svc == null) {
            askEnableService(a)
            return
        }
        val problem = credentialProblem(a)
        if (problem != null) {
            AlertDialog.Builder(a)
                .setTitle("Senha de desbloqueio")
                .setMessage(problem)
                .setPositiveButton("OK") { _, _ -> onNeedConfig() }
                .show()
            return
        }
        svc.arm(blackoutMin)
        Toast.makeText(
            a,
            "Cadeado aberto na tela. Abra o que deve ficar aparecendo e toque no cadeado para travar.",
            Toast.LENGTH_LONG
        ).show()
    }
}
