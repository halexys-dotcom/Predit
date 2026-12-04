package pt.haconnect.predit.domain.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * A decisão do seletor único: PDF ou página do portal, só pelos primeiros bytes.
 *
 * O `.mht` de exemplo é a página real anonimizada que os testes dos leitores já usam
 * (`app/src/test/resources/privado/`, fora do repositório). Quando a pasta privada não existe, o
 * teste da página salta com `assumeTrue` em vez de falhar — os outros casos não dependem dela.
 */
class TipoFicheiroTest {

    private fun bytesDe(texto: String): ByteArray = texto.toByteArray(Charsets.ISO_8859_1)

    private fun primeirosBytesDaFixture(nome: String): ByteArray {
        val fluxo = javaClass.getResourceAsStream("/privado/$nome")
        assumeTrue("fixture privada em falta: app/src/test/resources/privado/$nome", fluxo != null)
        return fluxo!!.use { it.readBytes() }
    }

    @Test
    fun `1 - Um ficheiro que comeca pela assinatura PDF e um PDF`() {
        assertEquals(TipoFicheiro.PDF, detetarTipoFicheiro(bytesDe("%PDF-1.7\n1 0 obj")))
    }

    @Test
    fun `2 - A assinatura sozinha (os 5 bytes lidos do Uri) ja chega para ser PDF`() {
        val lidos = bytesDe("%PDF-1.7").copyOf(BYTES_DO_TIPO_FICHEIRO)
        assertEquals(5, lidos.size)
        assertEquals(TipoFicheiro.PDF, detetarTipoFicheiro(lidos))
    }

    @Test
    fun `3 - A pagina do portal guardada no Chrome e uma pagina do portal`() {
        val bytes = primeirosBytesDaFixture("portal-anon-binary.mht")
        assertEquals(TipoFicheiro.PAGINA_PORTAL, detetarTipoFicheiro(bytes))
    }

    @Test
    fun `4 - Um ficheiro vazio e uma pagina do portal (quem valida e o LeitorMhtml)`() {
        assertEquals(TipoFicheiro.PAGINA_PORTAL, detetarTipoFicheiro(ByteArray(0)))
    }

    @Test
    fun `5 - Um ficheiro de texto qualquer e uma pagina do portal`() {
        assertEquals(
            TipoFicheiro.PAGINA_PORTAL,
            detetarTipoFicheiro(bytesDe("Isto não é uma escala, é uma nota de compras.\n"))
        )
    }

    @Test
    fun `6 - Uma assinatura incompleta, sem o hifen, nao e um PDF`() {
        assertEquals(TipoFicheiro.PAGINA_PORTAL, detetarTipoFicheiro(bytesDe("%PDF")))
    }

    @Test
    fun `7 - A assinatura fora do inicio nao conta`() {
        assertEquals(TipoFicheiro.PAGINA_PORTAL, detetarTipoFicheiro(bytesDe(" \n%PDF-1.4")))
    }

    @Test
    fun `8 - Os bytes de uma imagem (JPEG) sao uma pagina do portal e caem no erro do leitor`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00)
        assertEquals(TipoFicheiro.PAGINA_PORTAL, detetarTipoFicheiro(jpeg))
        assertTrue(jpeg.isNotEmpty())
    }
}
