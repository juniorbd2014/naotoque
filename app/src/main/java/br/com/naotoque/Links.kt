package br.com.naotoque

/**
 * A regra dos links permitidos: decide se um endereço pode ser aberto com o cadeado fechado.
 *
 * Um link permitido é guardado sem "http(s)://", sem "www." e sem a barra do fim, com o nome do
 * site em minúsculas: "khanacademy.org" ou "youtube.com/watch?v=abc". Um endereço é permitido
 * quando:
 *  - começa com http:// ou https://;
 *  - o site é o do link ou um subendereço dele ("m.youtube.com" vale para "youtube.com");
 *  - o caminho começa pelo caminho do link e para nele ou continua depois de "/", "?", "&" ou "#"
 *    (assim "watch?v=abc" não libera "watch?v=abcd").
 *
 * Links de vídeo ou de playlist do YouTube têm regra própria: ver [youtube].
 *
 * Não depende do Android: pode ser testada no computador.
 */
object Links {

    /** Deixa o link no formato guardado; devolve null se o texto não for um endereço de site. */
    fun normalize(text: String): String? {
        var t = text.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        t = t.substringBefore('#')
        val scheme = t.substringBefore("://", "")
        if (scheme.isNotEmpty()) {
            if (!scheme.equals("http", true) && !scheme.equals("https", true)) return null
            t = t.substringAfter("://")
        }
        val cut = t.indexOfFirst { it == '/' || it == '?' }
        var host = (if (cut < 0) t else t.substring(0, cut)).lowercase()
        val rest = (if (cut < 0) "" else t.substring(cut)).trimEnd('/')
        if (host.startsWith("www.")) host = host.removePrefix("www.")
        if (!isHost(host)) return null
        return host + rest
    }

    /** Diz se [url] pode ser aberto com a lista [allowed] (links já normalizados). */
    fun isAllowed(url: String, allowed: List<String>): Boolean {
        val scheme = url.substringBefore("://", "")
        if (!scheme.equals("http", true) && !scheme.equals("https", true)) return false
        val full = url.substringAfter("://").substringBefore('#')
        val cut = full.indexOfFirst { it == '/' || it == '?' }
        val host = (if (cut < 0) full else full.substring(0, cut))
            .substringAfterLast('@').substringBefore(':').lowercase()
        val rest = if (cut < 0) "" else full.substring(cut)
        return allowed.any { matches(host, rest, it) }
    }

    /** O endereço completo para abrir um link guardado. */
    fun toUrl(link: String): String = "https://$link"

    private fun matches(host: String, rest: String, link: String): Boolean {
        val cut = link.indexOfFirst { it == '/' || it == '?' }
        val linkHost = if (cut < 0) link else link.substring(0, cut)
        val linkRest = if (cut < 0) "" else link.substring(cut)
        val linkYt = youtube(linkHost, linkRest)
        if (linkYt != null) {
            val urlYt = youtube(host, rest) ?: return false
            return (linkYt.video != null && linkYt.video == urlYt.video) ||
                (linkYt.list != null && linkYt.list == urlYt.list)
        }
        if (host != linkHost && !host.endsWith(".$linkHost")) return false
        if (linkRest.isEmpty()) return true
        if (!rest.startsWith(linkRest)) return false
        return rest.length == linkRest.length || rest[linkRest.length] in "/?&#"
    }

    /** O vídeo e/ou a playlist de um endereço do YouTube. */
    private class YouTube(val video: String?, val list: String?)

    /**
     * Um mesmo vídeo do YouTube tem vários endereços (youtu.be/ID, youtube.com/watch?v=ID,
     * m.youtube.com/..., /shorts/ID) e o site troca de um para outro sozinho; numa playlist, cada
     * vídeo tem um endereço diferente que só repete o "list=". Por isso links de vídeo ou de
     * playlist do YouTube são comparados pelo vídeo e pela playlist, e não pelo texto: o link de um
     * vídeo libera esse vídeo em qualquer formato e o de uma playlist libera todos os vídeos dela.
     * Devolve null se o endereço não for de um vídeo nem de uma playlist do YouTube.
     */
    private fun youtube(host: String, rest: String): YouTube? {
        val short = host == "youtu.be"
        val site = listOf("youtube.com", "youtube-nocookie.com")
            .any { host == it || host.endsWith(".$it") }
        if (!short && !site) return null
        val query = rest.substringAfter('?', "").substringBefore('#')
        fun param(name: String): String? = query.split('&')
            .firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }

        val path = rest.substringBefore('?').substringBefore('#').trim('/').split('/')
        val video = when {
            short -> path[0].takeIf { it.isNotEmpty() }
            path[0] == "watch" -> param("v")
            path[0] in listOf("shorts", "embed", "live", "v") -> path.getOrNull(1)
            else -> null
        }
        val list = param("list")
        return if (video == null && list == null) null else YouTube(video, list)
    }

    private fun isHost(host: String): Boolean =
        host.contains('.') && !host.startsWith('.') && !host.endsWith('.') &&
            !host.contains("..") && host.all { it.isLetterOrDigit() || it == '.' || it == '-' }
}
