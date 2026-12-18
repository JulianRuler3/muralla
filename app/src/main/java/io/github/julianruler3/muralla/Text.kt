package io.github.julianruler3.muralla

import java.text.Normalizer

/** Detección de avisos de verificación de edad a partir del texto de la pantalla. */
object Text {
    private val accents = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    fun normalize(s: String): String {
        val noAccents = accents.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")
        return spaces.replace(noAccents.lowercase().replace('’', '\'').replace('´', '\''), " ").trim()
    }

    /** Frases típicas de los botones o casillas del aviso de edad: una sola basta. */
    val STRONG = listOf(
        // Español
        "soy mayor de 18", "soy mayor de edad", "tengo 18 anos o mas", "tengo mas de 18",
        "si, soy mayor", "si soy mayor", "confirmo que soy mayor", "confirmo que tengo 18",
        "confirmo que tengo mas de 18", "acepto que soy mayor", "entrar si eres mayor",
        "eres mayor de 18", "eres mayor de edad", "tienes 18 anos o mas", "tienes mas de 18",
        "solo para mayores de 18", "solo mayores de 18", "exclusivo para mayores de 18",
        // Inglés
        "i am 18 or older", "i'm 18 or older", "i am 18 years or older", "i'm 18 years or older",
        "i am over 18", "i'm over 18", "i am 18+", "i'm 18+", "yes, i am 18", "yes i am 18",
        "i am of legal age", "i'm of legal age", "i am at least 18", "i'm at least 18",
        "are you 18 or older", "are you over 18", "are you 18+", "you must be 18 or older",
        "you must be at least 18", "enter if you are 18", "confirm that you are 18",
        "confirm you are 18", "confirm that you are at least 18", "confirm you are over 18",
        "adults only", "18+ only", "this website contains adult", "this site contains adult",
        "contains sexually explicit", "age-restricted content",
    )

    /** Pistas de edad que por sí solas no bastan (pueden salir en noticias o foros). */
    val WEAK = listOf(
        "verificacion de edad", "verifica tu edad", "verificar tu edad", "verificar la edad",
        "age verification", "verify your age", "age check", "age gate",
        "contenido para adultos", "contenido adulto", "contenido explicito", "contenido sexual",
        "adult content", "explicit content", "sexually explicit", "mature content",
        "mayores de 18", "legal age", "nsfw",
    )

    /** Palabras de los botones típicos del aviso («Entrar / Salir»). */
    private val BUTTONS = listOf("entrar", "salir", "enter", "exit", "leave", "acepto", "i agree")

    /**
     * Devuelve true si el texto parece un aviso de edad.
     * En navegadores: 1 frase fuerte, o 2 pistas de edad + un botón típico.
     * En otras apps: 1 frase fuerte + otra pista (para no saltar con un chat cualquiera).
     */
    fun looksLikeAgeGate(text: String, isBrowser: Boolean, extra: List<String>): Boolean {
        if (extra.any { text.contains(it) }) return true
        val strong = STRONG.count { text.contains(it) }
        val weak = WEAK.count { text.contains(it) }
        val buttons = BUTTONS.count { text.contains(it) }
        return if (isBrowser) strong >= 1 || (weak >= 2 && buttons >= 1)
        else strong >= 1 && (weak >= 1 || buttons >= 1)
    }

    fun hostOf(urlText: String): String? {
        var s = urlText.trim().lowercase()
        if (s.isEmpty() || s.contains(' ')) return null
        s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        if (!s.contains('.')) return null
        return s.removePrefix("www.")
    }

    fun hostMatches(host: String, domains: Collection<String>) = domains.any { d ->
        val dd = d.removePrefix("http://").removePrefix("https://").removePrefix("www.").trimEnd('/')
        dd.isNotEmpty() && (host == dd || host.endsWith(".$dd"))
    }
}
