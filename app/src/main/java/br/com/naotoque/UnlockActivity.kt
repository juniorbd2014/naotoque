package br.com.naotoque

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle

/** Tela transparente que pede a senha do próprio celular e devolve o resultado ao serviço. */
class UnlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val km = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val intent = km.createConfirmDeviceCredentialIntent(
            "NãoToque",
            "Confirme a senha do celular para voltar a usar a tela"
        )
        if (intent == null) {
            finishWith(false)
        } else {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_CREDENTIAL)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CREDENTIAL) finishWith(resultCode == RESULT_OK)
    }

    private fun finishWith(ok: Boolean) {
        LockService.instance?.onCredentialResult(ok)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private companion object {
        const val REQUEST_CREDENTIAL = 1
    }
}
