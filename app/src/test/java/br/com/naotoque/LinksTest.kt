package br.com.naotoque

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {

    @Test
    fun oLinkEGuardadoSemEsquemaSemWwwESemBarraNoFim() {
        assertEquals("khanacademy.org", Links.normalize("  https://www.KhanAcademy.org/  "))
        assertEquals("youtube.com/watch?v=abc", Links.normalize("http://youtube.com/watch?v=abc#t=3"))
        assertEquals("site.com.br/aulas", Links.normalize("site.com.br/aulas/"))
    }

    @Test
    fun oQueNaoEEnderecoDeSiteERecusado() {
        assertNull(Links.normalize(""))
        assertNull(Links.normalize("duas palavras"))
        assertNull(Links.normalize("semponto"))
        assertNull(Links.normalize("ftp://site.com"))
        assertNull(Links.normalize("javascript:alert(1)"))
        assertNull(Links.normalize(".com"))
    }

    @Test
    fun oSiteInteiroLiberaAsPaginasEOsSubenderecosDele() {
        val lista = listOf("khanacademy.org")
        assertTrue(Links.isAllowed("https://khanacademy.org", lista))
        assertTrue(Links.isAllowed("https://www.khanacademy.org/math/algebra?x=1", lista))
        assertTrue(Links.isAllowed("http://pt.khanacademy.org/", lista))
        assertFalse(Links.isAllowed("https://khanacademy.org.falso.com/", lista))
        assertFalse(Links.isAllowed("https://falsokhanacademy.org/", lista))
        assertFalse(Links.isAllowed("https://google.com/?q=khanacademy.org", lista))
    }

    @Test
    fun oLinkDeUmaPaginaLiberaSoEla() {
        val lista = listOf("youtube.com/watch?v=abc")
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=abc", lista))
        assertTrue(Links.isAllowed("https://www.youtube.com/watch?v=abc&t=30", lista))
        assertTrue(Links.isAllowed("https://youtube.com/watch?v=abc#topo", lista))
        assertFalse(Links.isAllowed("https://youtube.com/watch?v=abcd", lista))
        assertFalse(Links.isAllowed("https://youtube.com/watch?v=xyz", lista))
        assertFalse(Links.isAllowed("https://youtube.com/", lista))
    }

    @Test
    fun oLinkDeCompartilharDoYouTubeLiberaOVideoEmQualquerFormato() {
        val lista = listOf(Links.normalize("https://youtu.be/AbC-123_x?si=QwErTy")!!)
        assertTrue(Links.isAllowed("https://youtu.be/AbC-123_x?si=QwErTy", lista))
        assertTrue(Links.isAllowed("https://www.youtube.com/watch?v=AbC-123_x&feature=youtu.be", lista))
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?si=QwErTy&v=AbC-123_x", lista))
        assertFalse(Links.isAllowed("https://m.youtube.com/watch?v=outro", lista))
        assertFalse(Links.isAllowed("https://m.youtube.com/", lista))

        val watch = listOf("youtube.com/watch?v=AbC-123_x&pp=ygUK")
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=AbC-123_x", watch))
        assertTrue(Links.isAllowed("https://youtu.be/AbC-123_x", watch))
        assertTrue(Links.isAllowed("https://youtube.com/shorts/AbC-123_x", watch))
    }

    @Test
    fun oLinkDeUmaPlaylistDoYouTubeLiberaTodosOsVideosDela() {
        val lista = listOf(Links.normalize("https://www.youtube.com/playlist?list=PL123")!!)
        assertTrue(Links.isAllowed("https://m.youtube.com/playlist?list=PL123", lista))
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=um&list=PL123&index=1", lista))
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=dois&list=PL123&index=2", lista))
        assertFalse(Links.isAllowed("https://m.youtube.com/watch?v=um", lista))
        assertFalse(Links.isAllowed("https://m.youtube.com/watch?v=um&list=PL1234", lista))
        assertFalse(Links.isAllowed("https://malvado.com/watch?v=um&list=PL123", lista))

        // Vídeo copiado de dentro de uma playlist: vale o vídeo e a playlist.
        val dentro = listOf("youtube.com/watch?v=um&list=PL123")
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=dois&list=PL123", dentro))
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=um", dentro))
        assertFalse(Links.isAllowed("https://m.youtube.com/watch?v=tres", dentro))
    }

    @Test
    fun oYouTubeInteiroOuUmCanalContinuamNaRegraGeral() {
        assertTrue(Links.isAllowed("https://m.youtube.com/watch?v=qualquer", listOf("youtube.com")))
        val canal = listOf("youtube.com/@canal")
        assertTrue(Links.isAllowed("https://m.youtube.com/@canal/videos", canal))
        assertFalse(Links.isAllowed("https://m.youtube.com/watch?v=qualquer", canal))
    }

    @Test
    fun oCaminhoLiberaOQueEstaDentroDele() {
        val lista = listOf("site.com.br/aulas")
        assertTrue(Links.isAllowed("https://site.com.br/aulas", lista))
        assertTrue(Links.isAllowed("https://site.com.br/aulas/1", lista))
        assertFalse(Links.isAllowed("https://site.com.br/aulas-pagas", lista))
        assertFalse(Links.isAllowed("https://site.com.br/", lista))
    }

    @Test
    fun soEnderecosHttpEHttpsPassam() {
        val lista = listOf("site.com")
        assertFalse(Links.isAllowed("intent://site.com/#Intent;end", lista))
        assertFalse(Links.isAllowed("file:///sdcard/site.com", lista))
        assertFalse(Links.isAllowed("javascript:alert(1)", lista))
        assertFalse(Links.isAllowed("about:blank", lista))
        assertFalse(Links.isAllowed("https://site.com", emptyList()))
    }

    @Test
    fun usuarioEPortaNoEnderecoNaoEnganamARegra() {
        val lista = listOf("site.com")
        assertTrue(Links.isAllowed("https://site.com:8443/a", lista))
        assertFalse(Links.isAllowed("https://site.com@malvado.com/", lista))
        assertFalse(Links.isAllowed("https://site.com:x@malvado.com/", lista))
    }
}
