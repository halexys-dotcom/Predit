package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate

/**
 * O chip do calendário: qual é o tipo que pinta cada dia ([tipoDoChip]).
 *
 * O chip é a única mancha de cor da grelha — se mostrar o tipo errado, o dia parece outra coisa: umas
 * férias importadas a cinzento, um turno do PDF por cima de uma baixa. Estes testes cobrem a ordem
 * das regras que o `EscalaViewModel` aplica a cada dia.
 */
class EscalaChipTest {

    private val turno = TipoTurno(
        id = 10,
        nome = "Tarde 8h",
        abreviatura = "T08H",
        cor = 0xFFC0392BL,
        inicioMin = 13 * 60,
        fimMin = 21 * 60,
        categoria = CategoriaTurno.TRABALHO
    )
    private val folga = TipoTurno(
        id = 20,
        nome = "Folga",
        abreviatura = "F",
        cor = 0xFF1ABC9CL,
        categoria = CategoriaTurno.FOLGA
    )
    private val ferias = TipoTurno(
        id = 30,
        nome = "Férias",
        abreviatura = "FER",
        cor = 0xFFF1C40FL,
        categoria = CategoriaTurno.FERIAS
    )
    private val tipos = listOf(turno, folga, ferias)

    private val dia = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun estado(
        projetado: Long? = null,
        ausencia: Ausencia? = null,
        diaReal: DiaReal? = null
    ) = DiaComEstado(
        epochDay = dia,
        tipoTurnoProjetadoId = projetado,
        ausenciaEfetiva = ausencia,
        diaReal = diaReal
    )

    private fun ausencia(tipoTurnoId: Long) =
        Ausencia(tipoTurnoId = tipoTurnoId, dataInicio = dia, dataFim = dia)

    private fun doPdf(inicioMin: Int, fimMin: Int) = DiaReal(
        data = dia,
        tipoTurnoId = null,   // o importador grava só horas e posto
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = 0,
        origem = ORIGEM_PDF
    )

    @Test
    fun `T1 - as ferias efetivas pintam o chip com o tipo das ferias`() {
        assertEquals(
            ferias,
            tipoDoChip(estado(projetado = turno.id, ausencia = ausencia(ferias.id)), TIPO_ESCALA_ROTACAO, tipos)
        )
    }

    @Test
    fun `T2 - a ausencia manda sobre a linha do PDF do mesmo dia`() {
        val comPdf = estado(
            projetado = turno.id,
            ausencia = ausencia(ferias.id),
            diaReal = doPdf(13 * 60, 21 * 60)
        )

        assertEquals(ferias, tipoDoChip(comPdf, TIPO_ESCALA_PDF_MENSAL, tipos))
    }

    @Test
    fun `T3 - a folga efetiva pinta o chip com o tipo de folga`() {
        assertEquals(
            folga,
            tipoDoChip(estado(projetado = turno.id, ausencia = ausencia(folga.id)), TIPO_ESCALA_ROTACAO, tipos)
        )
    }

    @Test
    fun `T4 - sem ausencia, um dia do PDF usa o tipo derivado das horas`() {
        assertEquals(
            turno,
            tipoDoChip(estado(diaReal = doPdf(13 * 60, 21 * 60)), TIPO_ESCALA_PDF_MENSAL, tipos)
        )
    }

    @Test
    fun `T5 - fora do modo PDF o chip vem do estado do dia`() {
        assertEquals(turno, tipoDoChip(estado(projetado = turno.id), TIPO_ESCALA_ROTACAO, tipos))
        assertNull(tipoDoChip(estado(projetado = null), TIPO_ESCALA_ROTACAO, tipos))
    }

    @Test
    fun `T6 - uma ausencia de um tipo apagado nao pinta o chip`() {
        assertNull(
            tipoDoChip(estado(projetado = turno.id, ausencia = ausencia(99)), TIPO_ESCALA_ROTACAO, tipos)
        )
    }
}
