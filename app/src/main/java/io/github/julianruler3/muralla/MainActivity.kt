package io.github.julianruler3.muralla

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    /** Solo se desbloquea mientras la pantalla está abierta; al salir vuelve a bloquearse. */
    private var unlocked = false
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Que la contraseña no salga en capturas ni en la vista de apps recientes.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val pad = dp(20)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { addView(box) })
    }

    override fun onResume() {
        super.onResume()
        if (Store.isActive(this)) {
            Policy.apply(this)
            GuardService.start(this)
        }
        render()
    }

    override fun onPause() {
        super.onPause()
        unlocked = false
    }

    // ---------- Pantallas ----------

    private fun render() {
        box.removeAllViews()
        title("Muralla")
        status()
        when {
            !Policy.isOwner(this) -> notOwner()
            !Store.hasPassword(this) -> createPassword()
            !unlocked -> locked()
            else -> settings()
        }
    }

    private fun status() {
        val owner = Policy.isOwner(this)
        val a11y = A11y.isEnabled(this)
        val write = A11y.canWrite(this)
        val active = Store.isActive(this)
        para(
            "${mark(owner)} Propietario del dispositivo\n" +
                "${mark(a11y)} Lectura de pantalla (accesibilidad)\n" +
                "${mark(write)} Permiso para reactivarse (ADB)\n" +
                "${mark(active)} Protección " + if (active) "ACTIVA" else "apagada",
        )
    }

    private fun notOwner() {
        para(
            "Falta activar Muralla desde el ordenador.\n\n" +
                "Sigue la guía del repositorio (README): instalar con ADB, dar los permisos " +
                "y ejecutar «dpm set-device-owner». Después vuelve a abrir esta app.",
        )
    }

    private fun createPassword() {
        heading("Crear contraseña")
        para(
            "Esto debe hacerlo la OTRA persona, sin que tú veas la contraseña. " +
                "Al guardarla, la protección se activa y no se puede quitar sin ella.\n\n" +
                "Si se pierde, la única salida es borrar el móvil entero desde el modo recuperación.",
        )
        val p1 = password("Contraseña (mínimo 8 caracteres)")
        val p2 = password("Repite la contraseña")
        button("Guardar y activar protección") {
            val a = p1.text.toString()
            when {
                a.length < 8 -> toast("Mínimo 8 caracteres")
                a != p2.text.toString() -> toast("Las contraseñas no coinciden")
                else -> {
                    Store.setPassword(this, a)
                    Store.setActive(this, true)
                    Policy.apply(this)
                    GuardService.start(this)
                    toast("Protección activada")
                    render()
                }
            }
        }
    }

    private fun locked() {
        heading("Ajustes bloqueados")
        val wait = Store.lockoutRemaining(this)
        if (wait > 0) {
            para("Demasiados intentos. Espera ${wait / 60_000 + 1} min.")
            return
        }
        val p = password("Contraseña")
        button("Desbloquear ajustes") {
            if (Store.checkPassword(this, p.text.toString())) {
                unlocked = true
            } else {
                toast("Contraseña incorrecta")
            }
            render()
        }
    }

    private fun settings() {
        heading("Ajustes")
        val browsers = check("Solo Chrome (bloquear los demás navegadores)", Store.blockOtherBrowsers(this))
        val installs = check("Bloquear la instalación de apps", Store.blockInstalls(this))
        val dns = check("Filtro DNS familiar (AdGuard)", Store.familyDns(this))
        val vpn = check("Permitir VPN (el resto del filtro sigue activo)", Store.allowVpn(this))

        label("Webs bloqueadas además de TikTok (una por línea)")
        val extra = multiline(Store.rawExtraDomains(this), "ejemplo.com")
        label("Webs permitidas aunque pidan la edad (una por línea)")
        val allow = multiline(Store.rawAllowDomains(this), "store.steampowered.com")
        label("Frases extra que bloquean la página (una por línea)")
        val phrases = multiline(Store.rawExtraPhrases(this), "texto que quieras bloquear")

        button("Guardar y aplicar") {
            Store.saveSettings(
                this, browsers.isChecked, installs.isChecked, dns.isChecked, vpn.isChecked,
                extra.text.toString(), allow.text.toString(), phrases.text.toString(),
            )
            Policy.apply(this)
            toast("Guardado")
        }

        heading("Contraseña")
        val n1 = password("Nueva contraseña")
        val n2 = password("Repite la nueva contraseña")
        button("Cambiar contraseña") {
            val a = n1.text.toString()
            when {
                a.length < 8 -> toast("Mínimo 8 caracteres")
                a != n2.text.toString() -> toast("No coinciden")
                else -> { Store.setPassword(this, a); toast("Contraseña cambiada") }
            }
        }

        heading("Quitar Muralla")
        para("Desactiva todas las reglas y deja de ser propietaria del dispositivo. Después se puede desinstalar.")
        button("Quitar todo") {
            AlertDialog.Builder(this)
                .setTitle("¿Quitar Muralla?")
                .setMessage("Se desbloqueará todo: TikTok, navegadores, VPN, modo seguro…")
                .setPositiveButton("Quitar") { _, _ ->
                    Policy.removeAll(this)
                    stopService(android.content.Intent(this, GuardService::class.java))
                    toast("Muralla desactivada. Ya puedes desinstalarla.")
                    unlocked = false
                    render()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        button("Bloquear de nuevo") {
            unlocked = false
            render()
        }
    }

    // ---------- Utilidades de interfaz ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun mark(ok: Boolean) = if (ok) "✅" else "❌"

    private fun title(s: String) = box.addView(TextView(this).apply {
        text = s
        textSize = 30f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, 0, 0, dp(12))
    })

    private fun heading(s: String) = box.addView(TextView(this).apply {
        text = s
        textSize = 20f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(8))
    })

    private fun para(s: String) = box.addView(TextView(this).apply {
        text = s
        textSize = 16f
        setPadding(0, dp(4), 0, dp(8))
    })

    private fun label(s: String) = box.addView(TextView(this).apply {
        text = s
        textSize = 14f
        setPadding(0, dp(12), 0, 0)
    })

    private fun password(hint: String): EditText = EditText(this).apply {
        this.hint = hint
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        isSingleLine = true
    }.also { box.addView(it) }

    private fun multiline(value: String, hint: String): EditText = EditText(this).apply {
        setText(value)
        this.hint = hint
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        minLines = 2
    }.also { box.addView(it) }

    private fun check(s: String, value: Boolean): CheckBox = CheckBox(this).apply {
        text = s
        isChecked = value
    }.also { box.addView(it) }

    private fun button(s: String, onClick: (View) -> Unit) = box.addView(Button(this).apply {
        text = s
        setOnClickListener(onClick)
    })

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
