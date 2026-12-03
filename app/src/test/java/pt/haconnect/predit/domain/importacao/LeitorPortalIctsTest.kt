package pt.haconnect.predit.domain.importacao

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * A leitura da página `mon-planning` do portal ICTS, contra a escala real (anonimizada).
 *
 * As fixtures vivem em `app/src/test/resources/privado/`, fora do repositório (ver `.gitignore`):
 * são a escala do utilizador. Quando a pasta não existe, os testes que precisam dela saltam com
 * `assumeTrue` em vez de falharem — quem não tem a página não tem como correr isto.
 *
 * Os ficheiros são três:
 * - `portal-anon-binary.mht`: a página guardada pelo Chrome com o HTML em `binary`;
 * - `portal-anon-qp.mht`: a mesma página com o HTML em `quoted-printable` (os acentos codificados);
 * - `esperado-portal-mht.json`: os 77 dias, tal como o protótipo Python os leu.
 */
class LeitorPortalIctsTest {

    /** O HTML de um `.mht` da pasta privada, passado pelo leitor de MHTML como a app o lê. */
    private fun htmlDaFixture(nome: String): String {
        val fluxo = javaClass.getResourceAsStream("/privado/$nome")
        assumeTrue("fixture privada em falta: app/src/test/resources/privado/$nome", fluxo != null)
        return fluxo!!.use { LeitorMhtml.html(it.readBytes()) }
    }

    /** Os 77 dias esperados, do JSON do protótipo. */
    private fun esperado(): JSONArray {
        val nome = "esperado-portal-mht.json"
        val fluxo = javaClass.getResourceAsStream("/privado/$nome")
        assumeTrue("esperado em falta: app/src/test/resources/privado/$nome", fluxo != null)
        return JSONArray(fluxo!!.use { String(it.readBytes(), Charsets.UTF_8) })
    }

    /** Os dias de um `.mht`, já lidos. */
    private fun diasDe(nome: String): LeituraPortal = lerPortalIcts(htmlDaFixture(nome))

    private fun diaDe(data: String): DiaPortal =
        diasDe("portal-anon-binary.mht").dias.single { it.data == LocalDate.parse(data) }

    /**
     * Um portal de um dia só, com [turno] na célula do turno.
     *
     * É a tabela mínima que [lerPortalIcts] aceita: a linha das datas (`td.jour`) e, logo abaixo, a
     * dos turnos (`td.heure`) com o mesmo número de células. Serve para os formatos de célula que a
     * fixture real não tem, sem inventar um `.mht` inteiro.
     */
    private fun diaDoHtml(turno: String, postos: List<String> = emptyList()): DiaPortal {
        val spans = postos.joinToString(separator = "") { "<span>$it</span>" }
        val html = "<html><body><table>" +
            "<tr><td class=\"jour date_bleu\">02/11/2026 (08:00)</td></tr>" +
            "<tr><td class=\"heure\">$turno$spans</td></tr>" +
            "</table></body></html>"
        return lerPortalIcts(html).dias.single()
    }

    @Test
    fun `T1 - o mht com o html em binary le os 77 dias do esperado`() {
        val esperado = esperado()
        val leitura = diasDe("portal-anon-binary.mht")

        assertTrue("avisos: ${leitura.avisos}", leitura.avisos.isEmpty())
        assertEquals("dias lidos", esperado.length(), leitura.dias.size)
        for (indice in 0 until esperado.length()) {
            compararDia(esperado.getJSONObject(indice), leitura.dias[indice])
        }
    }

    @Test
    fun `T2 - o mht em quoted-printable da exactamente os mesmos dias`() {
        val esperado = esperado()
        val html = htmlDaFixture("portal-anon-qp.mht")
        // O quoted-printable é o que o Chrome usa quando a página tem acentos: `=C3=A7` é um `ç`.
        // Se a descodificação falhasse, o HTML saía com `=C3=A7` à vista e o cabeçalho da escala
        // (o único texto com acentos) vinha estragado.
        assertTrue("o HTML descodificado tem de ter a cedilha", html.contains("ç"))

        val leitura = lerPortalIcts(html)
        assertTrue("avisos: ${leitura.avisos}", leitura.avisos.isEmpty())
        assertEquals(esperado.length(), leitura.dias.size)
        for (indice in 0 until esperado.length()) {
            compararDia(esperado.getJSONObject(indice), leitura.dias[indice])
        }
    }


    @Test
    fun `T3 - o dia 29-11 tem dois postos e nao repete o que o portal repete`() {
        val dia = diaDe("2026-11-29")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(13 * 60, dia.inicioMin)
        assertEquals(21 * 60, dia.fimMin)
        // O portal repete o mesmo posto em dois `<span>`: o dia tem dois postos, não três.
        assertEquals(listOf("StaffCrPr ES", "PMR CE"), dia.postos)
    }

    @Test
    fun `T4 - o dia 03-12 comeca as 11-59 e nao as 12-00`() {
        val dia = diaDe("2026-12-03")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(11 * 60 + 59, dia.inicioMin)
        assertEquals(19 * 60 + 59, dia.fimMin)
        assertEquals(8 * 60, dia.duracaoMin)
        assertNull(dia.aviso)
        assertEquals(listOf("CC ES"), dia.postos)
    }

    @Test
    fun `T5 - o dia mais longo de 16-11 da 9 horas e sem aviso`() {
        val dia = diaDe("2026-11-16")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(12 * 60, dia.inicioMin)
        assertEquals(21 * 60, dia.fimMin)
        // A duração é a que o portal conta em `12:00-21:00 (09:00)`, e bate com o horário.
        assertEquals(9 * 60, dia.duracaoMin)
        assertEquals(9 * 60, dia.horasDiaMin)
        assertNull(dia.aviso)
    }

    @Test
    fun `T6 - ferias de 30-11 e um codigo e o dia de hoje`() {
        val dia = diaDe("2026-11-30")

        assertEquals(TipoDiaPortal.CODIGO, dia.tipo)
        assertEquals("FFERIAS", dia.codigo)
        assertEquals(EstadoDia.HOJE, dia.estado)
        assertTrue("um código não tem turno", dia.postos.isEmpty())
    }

    @Test
    fun `T7 - o dia 01-01-2027 ainda nao esta publicado`() {
        val dia = diaDe("2027-01-01")

        assertEquals(TipoDiaPortal.NAO_PUBLICADO, dia.tipo)
        assertNull(dia.inicioMin)
        assertTrue(dia.postos.isEmpty())
    }

    @Test
    fun `T11 - o turno repetido em parenteses continua a ser um turno`() {
        // A célula real que falhou no telemóvel: o horário, a duração e o horário outra vez. Lida
        // como código, a revisão perguntava o que era o dia e a importação ficava à espera da
        // resposta para um turno que estava à vista.
        val dia = diaDoHtml("13:00-21:00 (08:00) (13:00-21:00)", postos = listOf("CC ES"))

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertNull("um turno não tem código para responder", dia.codigo)
        assertEquals(13 * 60, dia.inicioMin)
        assertEquals(21 * 60, dia.fimMin)
        assertEquals(8 * 60, dia.duracaoMin)
        assertEquals(listOf("CC ES"), dia.postos)
        assertNull(dia.aviso)
    }

    @Test
    fun `T12 - um turno sem a duracao entre parenteses tambem e um turno`() {
        val dia = diaDoHtml("13:00-21:00")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        // Sem o `(08:00)` a duração é o tempo entre a entrada e a saída, e o dia não leva aviso.
        assertEquals(8 * 60, dia.duracaoMin)
        assertNull(dia.aviso)
    }

    @Test
    fun `T13 - o posto escrito em texto solto na celula tambem e lido`() {
        // Sem `<span>` à volta, o posto é o que sobra do texto depois do horário e dos parênteses.
        val dia = diaDoHtml("13:00-21:00 (08:00) (13:00-21:00) CC ES")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(listOf("CC ES"), dia.postos)
    }

    @Test
    fun `T8 - um ficheiro que nao e uma pagina guardada da erro claro`() {
        val erro = erroDe { LeitorMhtml.html("Uma nota de texto, não uma página.".toByteArray()) }

        assertEquals("o ficheiro não é uma página guardada", erro)
    }

    @Test
    fun `T9 - uma tabela sem td jour diz que o formato do portal mudou`() {
        val erro = erroDe {
            lerPortalIcts("<html><body><table><tr><td>olá</td></tr></table></body></html>")
        }

        assertEquals("o formato do portal mudou", erro)
    }

    @Test
    fun `T10 - um html simples tambem e aceite sem cabecalhos mime`() {
        val html = "<html><body><p>plano</p></body></html>"

        assertEquals(html, LeitorMhtml.html(html.toByteArray()))
    }

    /** A mensagem do erro que [bloco] tem de provocar. */
    private fun erroDe(bloco: () -> Unit): String =
        try {
            bloco()
            throw AssertionError("devia ter dado erro")
        } catch (e: IllegalArgumentException) {
            e.message.orEmpty()
        }

    /** Um dia lido tem de ser o dia esperado, campo a campo (e não só o total). */
    private fun compararDia(esperado: JSONObject, obtido: DiaPortal) {
        val dia = esperado.getString("data")

        assertEquals("data de $dia", LocalDate.parse(dia), obtido.data)
        assertEquals("horas do dia de $dia", esperado.getInt("horasDia"), obtido.horasDiaMin)
        assertEquals("tipo de $dia", esperado.getString("tipo"), tipoParaOJson(obtido.tipo))
        assertEquals("entrada de $dia", esperado.optString("inicio"), horaDe(obtido.inicioMin))
        assertEquals("saida de $dia", esperado.optString("fim"), horaDe(obtido.fimMin))
        assertEquals("duracao de $dia", esperado.optInt("duracao", -1), obtido.duracaoMin ?: -1)
        assertEquals("postos de $dia", textosDe(esperado, "postos"), obtido.postos)
        assertEquals("codigo de $dia", esperado.optString("codigo"), obtido.codigo.orEmpty())
        assertEquals("estado de $dia", esperado.optString("estado"), obtido.estado.name.lowercase())
        assertEquals("cor de $dia", esperado.optString("cor"), obtido.cor.orEmpty())
        assertEquals("aviso de $dia", esperado.optString("aviso"), obtido.aviso.orEmpty())
    }

    /**
     * O tipo como o protótipo Python o escreveu no JSON.
     *
     * O código de ausência é `OUTRO` lá e [TipoDiaPortal.CODIGO] aqui: é o mesmo conceito (o dia que
     * não é turno, folga nem "not available", e cujo texto o utilizador associa a um tipo).
     */
    private fun tipoParaOJson(tipo: TipoDiaPortal): String = when (tipo) {
        TipoDiaPortal.TURNO -> "TURNO"
        TipoDiaPortal.FOLGA -> "FOLGA"
        TipoDiaPortal.NAO_PUBLICADO -> "NAO_PUBLICADO"
        TipoDiaPortal.CODIGO -> "OUTRO"
        // A página do portal não tem dias com duração e sem horário: isso é do PDF do Planete.
        TipoDiaPortal.SEM_HORARIO -> "SEM_HORARIO"
    }

    private fun horaDe(minutos: Int?): String =
        minutos?.let { String.format(Locale.ROOT, "%02d:%02d", it / 60, it % 60) }.orEmpty()

    private fun textosDe(objeto: JSONObject, campo: String): List<String> {
        val lista = objeto.optJSONArray(campo) ?: return emptyList()
        return (0 until lista.length()).map { lista.getString(it) }
    }
}
