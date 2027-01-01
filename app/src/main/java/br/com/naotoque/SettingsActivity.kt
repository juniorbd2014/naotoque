package br.com.naotoque

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/** Configuração do tempo de tela visível, da senha, dos links permitidos, início do bloqueio e desligar. */
class SettingsActivity : Activity() {

    private lateinit var etBlackout: EditText
    private lateinit var rgMode: RadioGroup
    private lateinit var rbDevice: RadioButton
    private lateinit var rbPin: RadioButton
    private lateinit var btnSetPin: Button
    private lateinit var cbLinks: CheckBox
    private lateinit var llLinks: LinearLayout
    private lateinit var etLink: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        etBlackout = findViewById(R.id.etBlackout)
        rgMode = findViewById(R.id.rgMode)
        rbDevice = findViewById(R.id.rbDevice)
        rbPin = findViewById(R.id.rbPin)
        btnSetPin = findViewById(R.id.btnSetPin)

        etBlackout.setText(Prefs.blackoutMin(this).toString())

        val deviceSecure = getSystemService(KeyguardManager::class.java).isDeviceSecure
        if (!deviceSecure) {
            rbDevice.isEnabled = false
            rbDevice.text = "Senha do celular (indisponível: o celular não tem bloqueio de tela)"
        }
        if (Prefs.mode(this) == Prefs.MODE_DEVICE && deviceSecure) rbDevice.isChecked = true
        else rbPin.isChecked = true

        rgMode.setOnCheckedChangeListener { _, id ->
            if (id == R.id.rbPin && !Prefs.hasPin(this)) showPinDialog()
        }
        btnSetPin.setOnClickListener { showPinDialog() }
        updatePinButton()

        cbLinks = findViewById(R.id.cbLinks)
        llLinks = findViewById(R.id.llLinks)
        etLink = findViewById(R.id.etLink)
        cbLinks.isChecked = Prefs.linksOn(this)
        findViewById<Button>(R.id.btnAddLink).setOnClickListener { addLink() }
        refreshLinks()

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            save()
            Locker.start(this, Prefs.blackoutMin(this))
        }
        findViewById<Button>(R.id.btnPower).setOnClickListener {
            val svc = LockService.instance
            if (svc == null) Locker.askEnableService(this) else svc.showPowerDialog()
        }
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun save() {
        Prefs.setBlackoutMin(this, (etBlackout.text.toString().toIntOrNull() ?: 0).coerceIn(0, 1440))
        Prefs.setMode(this, if (rbDevice.isChecked) Prefs.MODE_DEVICE else Prefs.MODE_PIN)
        Prefs.setLinksOn(this, cbLinks.isChecked)
    }

    // ---------------------------------------------------------------- links permitidos

    private fun addLink() {
        val link = Links.normalize(etLink.text.toString())
        val links = Prefs.links(this)
        when {
            link == null -> etLink.error = "Digite o endereço de um site, como khanacademy.org"
            link in links -> etLink.error = "Este link já está na lista"
            else -> {
                Prefs.setLinks(this, links + link)
                etLink.setText("")
                refreshLinks()
            }
        }
    }

    /** Mostra a lista salva: cada link com um botão para tirá-lo. */
    private fun refreshLinks() {
        llLinks.removeAllViews()
        val pad = (12 * resources.displayMetrics.density).toInt()
        for (link in Prefs.links(this)) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@SettingsActivity).apply {
                    text = link
                    textSize = 15f
                    setTextColor(0xFFFFFFFF.toInt())
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(this@SettingsActivity).apply {
                    text = "✕"
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(0xFFFFFFFF.toInt())
                    setPadding(pad, pad, pad, pad)
                    contentDescription = "Tirar $link da lista"
                    setOnClickListener {
                        Prefs.setLinks(this@SettingsActivity, Prefs.links(this@SettingsActivity) - link)
                        refreshLinks()
                    }
                })
            }
            llLinks.addView(row)
        }
    }

    private fun updatePinButton() {
        btnSetPin.text = if (Prefs.hasPin(this)) "Alterar senha própria" else "Definir senha própria"
    }

    private fun showPinDialog() {
        fun pinField(hint: String) = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(8))
        }

        val first = pinField("Senha (4 a 8 números)")
        val second = pinField("Repita a senha")
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(first)
            addView(second)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Senha própria do NãoToque")
            .setView(box)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val a = first.text.toString()
                val b = second.text.toString()
                when {
                    a.length < 4 -> first.error = "Use de 4 a 8 números"
                    a != b -> second.error = "As senhas não são iguais"
                    else -> {
                        Prefs.setPin(this, a)
                        rbPin.isChecked = true
                        updatePinButton()
                        Toast.makeText(this, "Senha salva", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.setOnDismissListener {
            // Sem senha própria definida, volta para a senha do celular quando possível.
            if (!Prefs.hasPin(this) && rbPin.isChecked && rbDevice.isEnabled) rbDevice.isChecked = true
        }
        dialog.show()
    }
}
