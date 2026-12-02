package pt.haconnect.predit.domain.importacao

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/**
 * O PDF "Planning individuel" do Planete Online lido pelas posições das palavras, contra os dois
 * PDFs reais (anonimizados) e o que o protótipo Python leu deles.
 *
 * As fixtures vivem em `app/src/test/resources/privado/`, fora do repositório (ver `.gitignore`):
 * são a escala do utilizador. Quando a pasta não existe, os testes saltam com `assumeTrue` em vez de
 * falharem — quem não tem os PDFs não tem como correr isto.
 *
 * - `palavras-escala-dez2026-anon.json`: o PDF do Hugo (francês, A4), 31 dias, tudo turnos de dia;
 * - `esperado-escala-dez2026.json`: os dias desse PDF, como o protótipo os leu;
 * - `palavras-colega-en-dez2026-anon.json`: o PDF de um colega (inglês, Letter), com células
 *   partidas em duas linhas, postos a mais e turnos que passam a meia-noite;
 * - `esperado-colega-en-dez2026.json`: os dias desse PDF.
 */
class LeitorPdfPlaneteTest {

    private fun lerJson(nome: String): JSONArray {
        val fluxo = javaClass.getResourceAsStream("/privado/$nome")
        assumeTrue("fixture privada em falta: app/src/test/resources/privado/$nome", fluxo != null)
        return JSONArray(fluxo!!.use { String(it.readBytes(), Charsets.UTF_8) })
    }

    /** As palavras de um PDF, como o `pdftotext -bbox` as deu (página, caixa e texto). */
    private fun palavrasDe(nome: String): List<PalavraPdf> {
        val json = lerJson(nome)
        return (0 until json.length()).map { indice ->
            val palavra = json.getJSONObject(indice)
            PalavraPdf(
                pagina = palavra.getInt("p"),
                x0 = palavra.getDouble("x0").toFloat(),
                y0 = palavra.getDouble("y0").toFloat(),
                x1 = palavra.getDouble("x1").toFloat(),
                y1 = palavra.getDouble("y1").toFloat(),
                texto = palavra.getString("t")
            )
        }
    }

    private fun esperadoDe(nome: String): JSONObject {
        val fluxo = javaClass.getResourceAsStream("/privado/$nome")
        assumeTrue("esperado em falta: app/src/test/resources/privado/$nome", fluxo != null)
        return JSONObject(fluxo!!.use { String(it.readBytes(), Charsets.UTF_8) })
    }

    private fun leituraDe(nome: String): LeituraPortal {
        val palavras = palavrasDe(nome)
        assertTrue("o cabeçalho de 11 colunas não foi reconhecido", temCabecalhoPlanete(palavras))
        return lerPdfPlanete(palavras) ?: throw AssertionError("o cabeçalho de 11 colunas não foi lido")
    }

    private fun diaDe(nome: String, data: String): DiaPortal =
        leituraDe(nome).dias.single { it.data == LocalDate.parse(data) }

    @Test
    fun `T1 - o pdf em frances da os 31 dias do esperado sem avisos`() {
        val esperado = esperadoDe("esperado-escala-dez2026.json")
        val leitura = leituraDe(FRANCES)

        assertTrue("avisos: ${leitura.avisos}", leitura.avisos.isEmpty())
        val dias = esperado.getJSONArray("dias")
        assertEquals("dias lidos", dias.length(), leitura.dias.size)
        for (indice in 0 until dias.length()) {
            compararDia(dias.getJSONObject(indice), leitura.dias[indice])
        }
    }

    @Test
    fun `T2 - o pdf do colega em ingles da os 31 dias do esperado`() {
        val esperado = esperadoDe("esperado-colega-en-dez2026.json")
        val leitura = leituraDe(INGLES)

        val avisos = esperado.getJSONArray("avisos")
        assertEquals("avisos", (0 until avisos.length()).map { avisos.getString(it) }, leitura.avisos)
        val dias = esperado.getJSONArray("dias")
        assertEquals("dias lidos", dias.length(), leitura.dias.size)
        for (indice in 0 until dias.length()) {
            compararDia(dias.getJSONObject(indice), leitura.dias[indice])
        }
    }

    @Test
    fun `T3 - o turno de 01-12 em ingles passa a meia-noite e nao repete o posto`() {
        val dia = diaDe(INGLES, "2026-12-01")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(16 * 60, dia.inicioMin)
        assertEquals(7 * 60, dia.fimMin)
        assertEquals(15 * 60, dia.duracaoMin)
        // O PDF repete `LIS StaffCrPr - ES` duas vezes: o dia tem dois postos, não três.
        assertEquals(listOf("StaffCrPr ES", "FigoM ES"), dia.postos)
        assertEquals("LIS StaffCrPr - ES, LIS StaffCrPr - ES, LIS FigoM - ES", dia.postoOriginal)
        assertNull(dia.aviso)
    }

    @Test
    fun `T4 - o dia 03-12 em ingles tem os tres postos da tarefa`() {
        val dia = diaDe(INGLES, "2026-12-03")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(17 * 60, dia.inicioMin)
        assertEquals(7 * 60, dia.fimMin)
        assertEquals(14 * 60, dia.duracaoMin)
        assertEquals(listOf("CC CE", "PMR ES", "FigoM ES"), dia.postos)
    }

    @Test
    fun `T5 - o dia 18-12 so com duracao e tarefa fica sem horario`() {
        val dia = diaDe(INGLES, "2026-12-18")

        assertEquals(TipoDiaPortal.SEM_HORARIO, dia.tipo)
        assertNull(dia.inicioMin)
        assertNull(dia.fimMin)
        assertEquals(8 * 60, dia.duracaoMin)
        assertEquals(listOf("FigoM ES"), dia.postos)
        assertEquals(
            "O PDF diz 8h em FigoM ES, mas sem hora de início e de fim. Regista este dia à mão.",
            dia.aviso
        )
        // O cartão da revisão diz o que se sabe do dia; o código interno não aparece lá.
        assertEquals("Sem horário · 08:00 · FigoM ES", ditoDoPortal(dia))
    }

    @Test
    fun `T6 - o dia 04-12 em ingles e folga`() {
        assertEquals(TipoDiaPortal.FOLGA, diaDe(INGLES, "2026-12-04").tipo)
    }

    /**
     * O dia 01/12 do PDF francês como ele sai quando não há `Off`: sobra a duração e, na coluna do
     * código, `FFERIAS` (`x0=640`, `x1=676`). É o caso do dia sem horário nem `Off` que o PDF do
     * Hugo não traz mas a página do Planete Pocket escreve.
     */
    @Test
    fun `T7 - um FFERIAS na coluna da ausencia e um codigo`() {
        val original = palavrasDe(FRANCES)
        // A âncora diz onde está a linha do 01/12: o JSON não está por ordem de leitura, por isso
        // não se pode ir buscar o primeiro `Off` que aparece.
        val ancora = original.first { it.pagina == 1 && it.texto == "01/12/2026" && it.meioX < 200f }
        val naLinhaDoDia: (PalavraPdf) -> Boolean = { palavra ->
            palavra.pagina == ancora.pagina && abs(palavra.meioY - ancora.meioY) <= 6f
        }
        val palavras = original
            .filterNot { naLinhaDoDia(it) && (it.texto == "Off" || it.texto == "00:00") }
            .plus(PalavraPdf(ancora.pagina, 640f, ancora.y0, 676f, ancora.y1, "FFERIAS"))

        val leitura = lerPdfPlanete(palavras)!!
        val dia = leitura.dias.single { it.data == LocalDate.of(2026, 12, 1) }

        assertEquals(TipoDiaPortal.CODIGO, dia.tipo)
        assertEquals("FFERIAS", dia.codigo)
        assertNull(dia.inicioMin)
    }

    @Test
    fun `T8 - o titulo e o rodape nunca contam como dias`() {
        for (ficheiro in listOf(FRANCES, INGLES)) {
            val dias = leituraDe(ficheiro).dias
            assertEquals("dias de $ficheiro", 31, dias.size)
            assertEquals(
                "datas de $ficheiro",
                (1..31).map { LocalDate.of(2026, 12, it) },
                dias.map { it.data }
            )
        }
    }

    @Test
    fun `T9 - sem o cabecalho de 11 colunas nao e esta tabela`() {
        val palavras = listOf(
            PalavraPdf(1, 10f, 10f, 40f, 20f, "Contrato"),
            PalavraPdf(1, 50f, 10f, 90f, 20f, "176")
        )

        assertFalse(temCabecalhoPlanete(palavras))
        assertFalse(temCabecalhoPlanete(emptyList()))
        assertNull(lerPdfPlanete(palavras))
        assertNull(lerPdfPlanete(emptyList()))
    }

    @Test
    fun `T10 - com o cabecalho mas sem linhas de dia o formato mudou`() {
        // Título e cabeçalho do PDF francês, sem as linhas dos dias: o cabeçalho lê-se, os dias não.
        val palavras = palavrasDe(FRANCES).filter { it.pagina == 1 && it.meioY <= 130f }

        val erro = try {
            lerPdfPlanete(palavras)
            throw AssertionError("devia ter dado erro")
        } catch (e: IllegalArgumentException) {
            e.message.orEmpty()
        }
        assertEquals("o formato do PDF mudou", erro)
    }

    /** Um dia lido tem de ser o dia esperado, campo a campo (e não só o total). */
    private fun compararDia(esperado: JSONObject, obtido: DiaPortal) {
        val dia = esperado.getString("data")

        assertEquals("data de $dia", LocalDate.parse(dia), obtido.data)
        assertEquals("tipo de $dia", esperado.getString("tipo"), obtido.tipo.name)
        assertEquals("início de $dia", esperado.optString("inicio"), horaDe(obtido.inicioMin))
        assertEquals("fim de $dia", esperado.optString("fim"), horaDe(obtido.fimMin))
        assertEquals("duração de $dia", esperado.optInt("duracao", -1), obtido.duracaoMin ?: -1)
        assertEquals("postos de $dia", textosDe(esperado, "postos"), obtido.postos)
        assertEquals(
            "posto original de $dia",
            esperado.optString("postoOriginal"),
            obtido.postoOriginal.orEmpty()
        )
        assertEquals(
            "passa a meia-noite de $dia",
            esperado.optBoolean("passaMeiaNoite", false),
            obtido.inicioMin != null && obtido.fimMin != null && obtido.fimMin!! <= obtido.inicioMin!!
        )
        // O aviso de cada dia só está no esperado quando o dia é o SEM_HORARIO, que traz a frase que
        // o cartão da revisão mostra. Os outros dias não podem ter aviso nenhum.
        if (obtido.tipo != TipoDiaPortal.SEM_HORARIO) {
            assertEquals("aviso de $dia", esperado.optString("aviso"), obtido.aviso.orEmpty())
        }
    }

    private fun horaDe(minutos: Int?): String =
        minutos?.let { String.format(Locale.ROOT, "%02d:%02d", it / 60, it % 60) }.orEmpty()

    private fun textosDe(objeto: JSONObject, campo: String): List<String> {
        val lista = objeto.optJSONArray(campo) ?: return emptyList()
        return (0 until lista.length()).map { lista.getString(it) }
    }

    private companion object {
        const val FRANCES = "palavras-escala-dez2026-anon.json"
        const val INGLES = "palavras-colega-en-dez2026-anon.json"
    }
}