package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.NaturezaRubrica
import pt.haconnect.predit.domain.model.ReciboLinha
import pt.haconnect.predit.domain.model.ReciboMes
import pt.haconnect.predit.domain.model.Rubrica
import java.time.LocalDate
import java.time.YearMonth

/**
 * 3.0.1-B: um mês **sem tabela salarial do CCT** deixou de ficar preso em "A carregar catálogo e
 * parâmetros...".
 *
 * As tabelas semeadas começam a 01/01/2025, portanto qualquer mês de 2024 caía em `vigente == null`
 * e o ecrã devolvia `carregando = true` para sempre — sem lista, sem totais, sem Guardar. Abril de
 * 2024 é o exemplo do ticket.
 *
 * A decisão está em [estadoSemTabelaSalarial], função pura: estimado a 0,00 em todas as rubricas
 * (não se chama o estimador sem parâmetros nem se usam os de outro ano), real editável, totais
 * reais certos — os descontos saem do líquido — e a nota do topo.
 *
 * 3.0.1-C: a lista do mês passou a ser a mesma dos outros meses ([separarRubricas]): só as linhas
 * com valor, e o resto no "+ Adicionar rubrica · N escondidas a 0,00 €" — antes o catálogo inteiro
 * abria a 0,00, com as `ACR_NOT_*` esbatidas. É o último teste desta classe.
 */
class ReciboSemTabelaSalarialTest {

    private val abril2024 = YearMonth.of(2024, 4)

    private val rubricas = listOf(
        rubrica(ID_VENC, "VENC", 1),
        rubrica(ID_FERIAS, "FERIAS", 15),
        rubrica(ID_D01, "D01", 20),
        rubrica(ID_ATRASO, "ATRASO", 25),
        // As duas rubricas de conferência desligada do catálogo semeado (3.0.1-A): a zero não
        // dizem nada, mas continuam a poder ser escritas à mão pelo "+ Adicionar rubrica".
        rubrica(ID_ACR_NOT_FER, "ACR_NOT_FER", 30, ativaConferencia = false),
        rubrica(ID_ACR_NOT_DESC, "ACR_NOT_DESC", 31, ativaConferencia = false)
    )

    @Test
    fun `abril de 2024 abre o ecra com o estimado a zero e a nota`() {
        val estado = estado(edicoes = emptyMap())

        assertFalse("o mês não pode continuar a carregar", estado.carregando)
        assertFalse(estado.precisaContrato)
        assertTrue(estado.linhas.isNotEmpty())
        assertTrue(
            "todas as rubricas ficam com o estimado a 0,00",
            estado.linhas.all { it.valorEstimado == 0L }
        )
        assertEquals(
            "Não há tabela salarial do CCT para 2024: o estimado fica a 0,00 e só se confere o real.",
            estado.avisoSemTabelaSalarial
        )
        // A nota é o que a UI mostra no topo, e é ela que desliga os ⚠ de divergência.
        assertTrue(estado.semTabelaSalarial)
        assertEquals(0L, estado.totalAbonosEstimado)
        assertEquals(0L, estado.totalDescontosEstimado)
        assertEquals(0L, estado.liquidoEstimado)
    }

    @Test
    fun `sem nada escrito os totais reais estao a zero e o mes pode ser guardado`() {
        val estado = estado(edicoes = emptyMap())

        assertEquals(0L, estado.totalAbonosReal)
        assertEquals(0L, estado.totalDescontosReal)
        assertEquals(0L, estado.liquidoReal)
        assertFalse(estado.realIntroduzido)
        assertFalse(estado.temAlteracoes)
        assertTrue("o Guardar tem de estar ativo num mês sem tabela", estado.podeGuardar)
        assertFalse(estado.podeApagar)
    }

    /** O real escrito (ou importado) é o que se confere: os descontos saem do líquido. */
    @Test
    fun `o real conta nos totais e nas naturezas do catalogo`() {
        val estado = estado(
            edicoes = mapOf(
                ID_VENC to Edicao("1 000,00", 10_000_000L),
                ID_D01 to Edicao("110,00", 1_100_000L)
            )
        )

        val venc = estado.linhas.first { it.codigo == "VENC" }
        val d01 = estado.linhas.first { it.codigo == "D01" }

        // Uma rubrica de desconto continua a ser desconto: sem a natureza do catálogo somava aos
        // abonos e o líquido real saía 1 110,00 em vez de 890,00.
        assertEquals(NaturezaRubrica.ABONO, venc.natureza)
        assertEquals(NaturezaRubrica.DESCONTO, d01.natureza)
        // As ausências são informativas: aparecem sem somar nem descontar.
        assertEquals(NaturezaRubrica.INFORMATIVA, estado.linhas.first { it.codigo == "ATRASO" }.natureza)

        assertEquals(10_000_000L, estado.totalAbonosReal)
        assertEquals(1_100_000L, estado.totalDescontosReal)
        assertEquals(8_900_000L, estado.liquidoReal)
        assertTrue(estado.realIntroduzido)
        assertTrue(estado.temAlteracoes)
    }

    /** Um mês já gravado: guardado, sem alterações, com o cabeçalho do recibo. */
    @Test
    fun `o real igual ao gravado nao acende o Guardar`() {
        val estado = estado(
            edicoes = emptyMap(),
            mesGuardado = mes(DATA_FECHO, IRS_RETIDO, null),
            linhasGuardadas = listOf(linhaGravada(ID_VENC, 10_000_000L))
        )

        assertTrue(estado.guardado)
        assertFalse(estado.temAlteracoes)
        assertTrue(estado.podeApagar)
        assertEquals("30/04/2024", estado.dataFechoTexto)
        assertEquals("107,00", estado.irsRetidoAnoTexto)
    }

    /** O catálogo vai no estado (3.0.1-B): é dele que o modal do mapeamento tira as escolhas. */
    @Test
    fun `o catalogo vai no estado para o modal de mapeamento`() {
        val estado = estado(edicoes = emptyMap())

        assertEquals(
            listOf("VENC", "FERIAS", "D01", "ATRASO", "ACR_NOT_FER", "ACR_NOT_DESC"),
            estado.rubricasDoCatalogo.map { it.codigo }
        )
        assertEquals(rubricas.size, estado.linhas.size)
    }

    /** A nota é por ano: o texto vem de um sítio só. */
    @Test
    fun `a nota diz o ano do mes`() {
        assertEquals(
            "Não há tabela salarial do CCT para 2023: o estimado fica a 0,00 e só se confere o real.",
            textoAvisoSemTabelaSalarial(YearMonth.of(2023, 11))
        )
    }

    /**
     * 3.0.1-C: antes de importar não há nada para conferir. A lista abre vazia e as rubricas ficam
     * todas no "+ Adicionar rubrica": o ecrã mostra a nota, o cartão e a lista das escondidas.
     */
    @Test
    fun `sem tabela e sem real o ecra mostra so a nota o cartao e o Adicionar`() {
        val separadas = separarRubricas(linhasDoEcra(estado(edicoes = emptyMap())))

        assertTrue("sem real escrito não há linha nenhuma à vista", separadas.comValor.isEmpty())
        // O que `linhasVisiveis` não esconde por regra do mês continua a poder ser pedido.
        assertEquals(
            listOf("VENC", "D01", "ACR_NOT_FER", "ACR_NOT_DESC"),
            separadas.escondidas.map { it.codigo }
        )
    }

    /**
     * Três linhas com valor dão três visíveis — e o resto fica escondido a 0,00 €, na lista do
     * "+ Adicionar rubrica", como em qualquer outro mês. É esta a diferença para a 3.0.1-B, em que o
     * catálogo inteiro (as `ACR_NOT_*` incluídas) abria a 0,00.
     */
    @Test
    fun `sem tabela as linhas com valor aparecem e o resto fica escondido`() {
        val estado = estado(
            edicoes = mapOf(
                ID_VENC to Edicao("1 000,00", 10_000_000L),
                ID_FERIAS to Edicao("850,00", 8_500_000L),
                ID_D01 to Edicao("110,00", 1_100_000L)
            )
        )

        val separadas = separarRubricas(linhasDoEcra(estado))

        // O subsídio de férias aparece pelo valor que o recibo traz (rede de segurança de
        // `linhasVisiveis`), mesmo num mês em que o calendário não o justifica; as ausências a 0,00
        // saem do ecrã de vez (não vão para o "+ Adicionar": são informativas).
        assertEquals(listOf("VENC", "FERIAS", "D01"), separadas.comValor.map { it.codigo })
        assertEquals(listOf("ACR_NOT_FER", "ACR_NOT_DESC"), separadas.escondidas.map { it.codigo })
    }

    /**
     * O primeiro dos dois filtros do ecrã, com os sinais do estado — o mesmo que o
     * `ConferenciaReciboScreen` faz antes de [separarRubricas]. Fica aqui para o teste correr a
     * lista pela ordem certa, e não só a segunda metade.
     */
    private fun linhasDoEcra(estado: ReciboUiState): List<LinhaConferencia> = linhasVisiveis(
        estado.linhas,
        estado.temFeriado,
        estado.mostrarSubsidioNatal,
        estado.mostrarSubsidioFerias,
        estado.mostrarSubsidioFuncao,
        estado.mostrarSindicato
    )

    private fun estado(
        edicoes: Map<Long, Edicao>,
        mesGuardado: ReciboMes? = null,
        linhasGuardadas: List<ReciboLinha> = emptyList()
    ): ReciboUiState = estadoSemTabelaSalarial(
        anoMes = abril2024,
        cabecalhoEditado = null,
        rubricas = rubricas,
        linhasGuardadas = linhasGuardadas,
        edicoes = edicoes,
        mesGuardado = mesGuardado,
        temFeriado = true,
        mensagemErro = null
    )

    private fun rubrica(id: Long, codigo: String, ordem: Int, ativaConferencia: Boolean = true) = Rubrica(
        id = id,
        codigo = codigo,
        nome = codigo,
        incideSS = false,
        incideIRS = false,
        incideSindicato = false,
        tipoCalculo = "DERIVADO",
        ativaConferencia = ativaConferencia,
        ordem = ordem
    )

    private fun linhaGravada(rubricaId: Long, real: Long) = ReciboLinha(
        reciboMesId = "2024-04",
        rubricaId = rubricaId,
        valorEstimado = 0L,
        valorReal = real,
        natureza = NaturezaRubrica.ABONO,
        ordem = 1
    )

    private fun mes(dataFecho: Long, irsRetido: Long, nota: String?) = ReciboMes(
        anoMes = "2024-04",
        dataFecho = dataFecho,
        vencimentoBase = 10_000_000L,
        vencimentoHora = 0L,
        numDiasUteis = 22,
        irsRetidoAno = irsRetido,
        totalAbonos = 10_000_000L,
        totalDescontos = 1_100_000L,
        liquido = 8_900_000L,
        nota = nota,
        dataCriacao = 0L
    )

    private companion object {
        const val ID_VENC = 1L
        const val ID_FERIAS = 15L
        const val ID_D01 = 20L
        const val ID_ATRASO = 25L
        const val ID_ACR_NOT_FER = 30L
        const val ID_ACR_NOT_DESC = 31L

        /** 30/04/2024 e 107,00 € acumulados no ano. */
        val DATA_FECHO: Long = LocalDate.of(2024, 4, 30).toEpochDay()
        const val IRS_RETIDO = 1_070_000L
    }
}
