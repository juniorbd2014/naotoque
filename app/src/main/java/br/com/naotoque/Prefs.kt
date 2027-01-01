package br.com.naotoque

import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

/** Configurações salvas do app. */
object Prefs {
    const val MODE_DEVICE = "device"
    const val MODE_PIN = "pin"

    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("naotoque", Context.MODE_PRIVATE)

    /** Minutos com a tela visível antes de ficar preta. 0 = nunca escurece. */
    fun blackoutMin(c: Context) = sp(c).getInt("blackoutMin", 30)
    fun setBlackoutMin(c: Context, v: Int) = sp(c).edit().putInt("blackoutMin", v).apply()

    /** Links permitidos com o cadeado fechado, no formato de [Links.normalize]. */
    fun links(c: Context): List<String> =
        (sp(c).getString("links", "") ?: "").split('\n').filter { it.isNotEmpty() }

    fun setLinks(c: Context, v: List<String>) =
        sp(c).edit().putString("links", v.joinToString("\n")).apply()

    /** Se os links permitidos estão ligados. Só tem efeito com pelo menos um link na lista. */
    fun linksOn(c: Context) = sp(c).getBoolean("linksOn", true)
    fun setLinksOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("linksOn", v).apply()

    /** Com o cadeado fechado, abrir o navegador dos links permitidos em vez de travar tudo. */
    fun linkMode(c: Context) = linksOn(c) && links(c).isNotEmpty()

    fun mode(c: Context): String {
        sp(c).getString("mode", null)?.let { return it }
        val km = c.getSystemService(KeyguardManager::class.java)
        return if (km.isDeviceSecure) MODE_DEVICE else MODE_PIN
    }

    fun setMode(c: Context, v: String) = sp(c).edit().putString("mode", v).apply()

    fun hasPin(c: Context) = sp(c).contains("pinHash")

    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        sp(c).edit().putString("pinSalt", salt).putString("pinHash", hash(salt, pin)).apply()
    }

    fun checkPin(c: Context, pin: String): Boolean {
        val salt = sp(c).getString("pinSalt", null) ?: return false
        val expected = sp(c).getString("pinHash", null) ?: return false
        return MessageDigest.isEqual(expected.toByteArray(), hash(salt, pin).toByteArray())
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).toHex()

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
}
