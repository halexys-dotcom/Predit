package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate

/**
 * O painel do rodapé da Escala e a hora da célula seguem o que o **chip do dia** mostra (fase 5,
 * ronda 10).
 *
 * O bug que isto fecha: uma troca de folga — Folga (ausência) a 10 de dezembro e o dia 12, que a
 * escala dava como folga, registado como CC — deixava o dia 12 com o chip CC **sem hora** por baixo
 * e o rodapé a dizer Turnos 19 · Folgas 11, quando os chips do mês eram 20 de turno e 10 de folga.
 * O painel e a hora liam o tipo **efetivo** da escala (a folga prevista) em vez do tipo do chip (o
 * CC do registo real). Agora os dois leem o chip, e as ausências e o total de horas ficam como
 * estavam.
 *
 * Cada teste passa pelo caminho do `EscalaViewModel`: a projeção ([diasProjetadosPara]), as
 * ausências ([aplicarAusencias]), o tipo do chip ([tipoDoChip]), a hora da célula
 * ([horaDeEntradaNaCelula]) e a contagem ([contarTurnosEFolgas]) — as peças puras que o ViewModel
 * só encadeia. Dezembro de 2026: dia 5 é sábado, 8 terça, 9 quarta, 10 quinta, 11 sexta, 12 sábado.
 */
class PainelDaEscalaTest {

    private fun tipo(
        id: Long,
        nome: String,
        abreviatura: String,
        categoria: CategoriaTurno,
        inicioMin: Int = 0,
        fimMin: Int = 0
    ) = TipoTurno(
        id = id,
        nome = nome,
        abreviatura = abreviatura,
        cor = 0,
        inicioMin = inicioMin,
        fimMin = fimMin,
        categoria = categoria
    )

    /** O turno CC da escala: 13:00-21:00, como no .debug. */
    private val CC = tipo(7, "Turno", "Turno", CategoriaTurno.TRABALHO, 13 * 60, 21 * 60)
    private val FOLGA = tipo(8, "Folga", "Folga", CategoriaTurno.FOLGA)
    private val BAIXA = tipo(9, "Baixa Médica", "Baixa", CategoriaTurno.BAIXA)
    private val FERIAS = tipo(10, "Férias", "Férias", CategoriaTurno.FERIAS)
    private val FERIADO = tipo(12, "Feriado", "Feriado", CategoriaTurno.FERIADO)

    private val tipos = listOf(CC, FOLGA, BAIXA, FERIAS, FERIADO)
    private val categorias = tipos.associate { it.id to it.categoria }

    /** Sem rotação em vigor para o dia: o `tipoTurnoId` que [diasProjetadosPara] devolve. */
    private val SEM_TIPO = -1L

    private fun dezembro(dia: Int): Long = LocalDate.of(2026, 12, dia).toEpochDay()

    /** Um registo real (`dia_real`) com o tipo que o editor do dia guarda. */
    private fun registoReal(
        epochDay: Long,
        tipo: TipoTurno?,
        inicioMin: Int,
        fimMin: Int,
        origem: String = "MANUAL"
    ) = DiaReal(
        data = epochDay,
        tipoTurnoId = tipo?.id,
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = 0,
        origem = origem
    )

    private fun ausenciaDe(tipo: TipoTurno, epochDay: Long) =
        Ausencia(tipoTurnoId = tipo.id, dataInicio = epochDay, dataFim = epochDay)

    /** O que o calendário e o rodapé mostram para um dia: chip, hora da célula e contagem. */
    private data class PainelDoDia(
        val chip: TipoTurno?,
        val hora: String?,
        val turnos: Int,
        val folgas: Int,
        val ausenciaEfetiva: Ausencia?
    )

    private fun medir(
        epochDay: Long,
        previsto: TipoTurno?,
        tipoEscala: String = TIPO_ESCALA_ROTACAO,
        registo: DiaReal? = null,
        ausencia: Ausencia? = null
    ): PainelDoDia {
        val aplicacoes = listOf(
            AplicacaoVigente(
                validoDe = epochDay,
                validoAte = null,
                dataAncora = epochDay,
                slots = listOf(previsto?.id ?: SEM_TIPO)
            )
        )
        val diasReais = listOfNotNull(registo)
        val estado = aplicarAusencias(
            diasProjetadosPara(tipoEscala, diasReais, epochDay, epochDay, aplicacoes),
            listOfNotNull(ausencia),
            categorias,
            diasReais
        ).first()

        val chip = tipoDoChip(estado, tipoEscala, tipos)
        val contagem = contarTurnosEFolgas(listOf(DiaDaContagem(chip, estado.ausenciaEfetiva)))

        return PainelDoDia(
            chip = chip,
            hora = horaDeEntradaNaCelula(
                tipoChip = chip,
                diaReal = estado.diaReal,
                ausenciaEfetiva = estado.ausenciaEfetiva,
                categoriaDoRegistoReal = estado.diaReal?.tipoTurnoId?.let { id ->
                    tipos.firstOrNull { it.id == id }?.categoria
                }
            ),
            turnos = contagem.numTurnos,
            folgas = contagem.numFolgas,
            ausenciaEfetiva = estado.ausenciaEfetiva
        )
    }

    // --- (a) a troca de folga: chip de turno vindo do registo real ------------------------------

    @Test
    fun `a - dia previsto folga com registo CC conta turno e mostra a hora do registo`() {
        val doze = dezembro(12) // sábado, folga na escala, trabalhado como CC (o caso do .debug)

        val painel = medir(epochDay = doze, previsto = FOLGA, registo = registoReal(doze, CC, 13 * 60, 21 * 60))

        assertEquals(CC, painel.chip)
        assertEquals(1, painel.turnos)    // antes contava Folga
        assertEquals(0, painel.folgas)
        assertEquals("13:00", painel.hora) // antes a célula ficava sem hora
    }

    @Test
    fun `a - a hora do chip de turno e a do registo quando ele diz outra hora`() {
        val doze = dezembro(12)

        val painel = medir(epochDay = doze, previsto = FOLGA, registo = registoReal(doze, CC, 12 * 60, 20 * 60))

        // O tipo do chip começa às 13:00 e o registo às 12:00: a célula diz o registo, como o cartão
        // "Registo real" do detalhe do dia.
        assertEquals("12:00", painel.hora)
    }

    // --- (b) o sentido inverso: dia de turno com registo de folga --------------------------------

    @Test
    fun `b - dia previsto turno com registo de folga sem horas conta folga e nao mostra hora`() {
        val onze = dezembro(11) // sexta, turno na escala, registado como folga (00:00-00:00)

        val painel = medir(epochDay = onze, previsto = CC, registo = registoReal(onze, FOLGA, 0, 0))

        assertEquals(FOLGA, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(1, painel.folgas)
        assertNull(painel.hora)
        assertNull(painel.ausenciaEfetiva) // uma folga registada não é ausência
    }

    // --- (c) folga da escala, sem registo -------------------------------------------------------

    @Test
    fun `c - dia previsto folga sem registo conta folga e nao mostra hora`() {
        val treze = dezembro(13) // domingo

        val painel = medir(epochDay = treze, previsto = FOLGA)

        assertEquals(FOLGA, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(1, painel.folgas)
        assertNull(painel.hora)
    }

    // --- (d) ausência de folga sobre um turno ---------------------------------------------------

    @Test
    fun `d - ausencia de folga sobre um turno conta folga e ausencia e nao mostra hora`() {
        val dez = dezembro(10) // quinta, turno na escala, folga marcada

        val painel = medir(epochDay = dez, previsto = CC, ausencia = ausenciaDe(FOLGA, dez))

        assertEquals(FOLGA, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(1, painel.folgas)         // conta em Folgas...
        assertNotNull(painel.ausenciaEfetiva)  // ...e em Ausências
        assertNull(painel.hora)
    }

    // --- (e) férias num dia útil ----------------------------------------------------------------

    @Test
    fun `e - ferias num dia util nao contam como turno nem folga e nao mostram hora`() {
        val nove = dezembro(9) // quarta, turno na escala

        val painel = medir(epochDay = nove, previsto = CC, ausencia = ausenciaDe(FERIAS, nove))

        assertEquals(FERIAS, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(0, painel.folgas)
        assertNotNull(painel.ausenciaEfetiva)
        assertNull(painel.hora)
    }

    @Test
    fun `e - baixa num dia util nao conta como turno nem folga e nao mostra hora`() {
        val onze = dezembro(11) // sexta, turno na escala

        val painel = medir(epochDay = onze, previsto = CC, ausencia = ausenciaDe(BAIXA, onze))

        assertEquals(BAIXA, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(0, painel.folgas)
        assertNotNull(painel.ausenciaEfetiva)
        assertNull(painel.hora)
    }

    // --- (f) férias num sábado de turno (a regra do fim de semana torna o dia folga) -------------

    @Test
    fun `f - ferias num sabado de turno contam como folga`() {
        val cinco = dezembro(5) // sábado, turno na escala

        val painel = medir(epochDay = cinco, previsto = CC, ausencia = ausenciaDe(FERIAS, cinco))

        assertEquals(FOLGA, painel.chip)     // a folga que aplicarAusencias lhe dá
        assertEquals(0, painel.turnos)
        assertEquals(1, painel.folgas)       // como sempre contou
        assertNull(painel.ausenciaEfetiva)   // e não conta em Ausências
        assertNull(painel.hora)
    }

    // --- (g) feriado ----------------------------------------------------------------------------

    @Test
    fun `g - feriado nao conta como turno nem folga e nao mostra hora`() {
        val oito = dezembro(8) // terça, feriado na rotação

        val painel = medir(epochDay = oito, previsto = FERIADO)

        assertEquals(FERIADO, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(0, painel.folgas)
        assertNull(painel.hora)
    }

    // --- modo PDF: o chip vem do registo do PDF --------------------------------------------------

    @Test
    fun `pdf - dia importado sem tipo conta turno pela hora do registo`() {
        val dois = dezembro(2)

        val painel = medir(
            epochDay = dois,
            previsto = null,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            registo = registoReal(dois, tipo = null, inicioMin = 12 * 60, fimMin = 20 * 60, origem = ORIGEM_PDF)
        )

        // O dia não tem tipo guardado: o chip vem do tipo derivado das horas (TRABALHO). Antes, sem
        // tipo efetivo, o painel não o contava como turno e a célula não mostrava hora.
        assertEquals(CategoriaTurno.TRABALHO, painel.chip?.categoria)
        assertEquals(1, painel.turnos)
        assertEquals(0, painel.folgas)
        assertEquals("12:00", painel.hora)
    }

    @Test
    fun `pdf - dia do PDF sem horas conta folga e nao mostra hora`() {
        val tres = dezembro(3)

        val painel = medir(
            epochDay = tres,
            previsto = null,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            registo = registoReal(tres, tipo = null, inicioMin = 0, fimMin = 0, origem = ORIGEM_PDF)
        )

        assertEquals(FOLGA, painel.chip)
        assertEquals(0, painel.turnos)
        assertEquals(1, painel.folgas)
        assertNull(painel.hora)
    }
}
