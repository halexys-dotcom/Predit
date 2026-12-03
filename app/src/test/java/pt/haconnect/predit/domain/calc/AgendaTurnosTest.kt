package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Os avisos de turno: que turno se anuncia, com que palavras e a que horas.
 *
 * O que se testa aqui é o que o utilizador lê na notificação e a hora a que ela toca — tudo
 * aritmética. O WorkManager e o canal de notificações não entram: a regra vive em AgendaTurnos.kt,
 * independente do Android.
 */
class AgendaTurnosTest {

    private val diaDoPdf = LocalDate.of(2026, 12, 3).toEpochDay()   // quinta-feira

    private val tipos = listOf(
        TipoTurno(
            id = 1, nome = "Tarde 8h", abreviatura = "T08H", cor = 0xFFC0392B,
            inicioMin = 13 * 60, fimMin = 21 * 60, categoria = CategoriaTurno.TRABALHO
        ),
        TipoTurno(
            id = 2, nome = "Folga", abreviatura = "F", cor = 0xFF1ABC9C,
            categoria = CategoriaTurno.FOLGA
        )
    )
    private val tarde = tipos[0]
    private val folga = tipos[1]

    private fun diaReal(
        inicioMin: Int = 16 * 60,
        fimMin: Int = 7 * 60,
        pausaMin: Int = 0,
        posto: String? = "FigoM ES"
    ) = DiaReal(
        data = diaDoPdf,
        tipoTurnoId = null,
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = pausaMin,
        origem = "PDF",
        posto = posto
    )

    @Test fun `dia importado do PDF anuncia o posto e as horas`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = diaReal(),
            ausenciaEfetiva = null,
            tipoProjetado = null
        )

        assertEquals("FigoM ES", turno?.posto)
        assertEquals("16:00-07:00", turno?.horario)
        assertEquals(900, turno!!.duracaoMin)   // 15h, atravessando a meia-noite
    }

    @Test fun `sem posto na linha o aviso usa o nome do tipo`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = diaReal(posto = null),
            ausenciaEfetiva = null,
            tipoProjetado = tarde
        )

        assertEquals("Tarde 8h", turno?.posto)
    }

    @Test fun `sem posto e sem tipo o aviso nao inventa um posto`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = diaReal(posto = "   "),
            ausenciaEfetiva = null,
            tipoProjetado = null
        )

        assertNull(turno?.posto)
    }

    @Test fun `um dia de ferias nao tem aviso`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = diaReal(),
            ausenciaEfetiva = Ausencia(tipoTurnoId = folga.id, dataInicio = diaDoPdf, dataFim = diaDoPdf),
            tipoProjetado = tarde
        )

        assertNull(turno)
    }

    @Test fun `uma folga escrita a mao (00h-00h) nao tem aviso`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = diaReal(inicioMin = 0, fimMin = 0, posto = null),
            ausenciaEfetiva = null,
            tipoProjetado = folga
        )

        assertNull(turno)
    }

    @Test fun `no modo PDF um dia sem linha nao anuncia nada`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_PDF_MENSAL,
            diaReal = null,
            ausenciaEfetiva = null,
            tipoProjetado = null
        )

        assertNull(turno)
    }

    @Test fun `na rotacao o aviso e o tipo projetado`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_ROTACAO,
            diaReal = null,
            ausenciaEfetiva = null,
            tipoProjetado = tarde
        )

        assertEquals("Tarde 8h", turno?.posto)
        assertEquals("13:00-21:00", turno?.horario)
    }

    @Test fun `na rotacao um dia de folga projetado nao tem aviso`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_ROTACAO,
            diaReal = null,
            ausenciaEfetiva = null,
            tipoProjetado = folga
        )

        assertNull(turno)
    }

    @Test fun `sem tipo projetado a rotacao nao anuncia nada`() {
        val turno = turnoParaAnuncio(
            epochDay = diaDoPdf,
            tipoEscala = TIPO_ESCALA_ROTACAO,
            diaReal = null,
            ausenciaEfetiva = null,
            tipoProjetado = null
        )

        assertNull(turno)
    }

    @Test fun `o titulo da notificacao diz os postos e as horas`() {
        val turno = TurnoDoDia(diaDoPdf, 13 * 60, 21 * 60, "CC ES")

        // Posto e horas na mesma linha: o corpo fica só com o contexto, sem repetir nada.
        assertEquals("CC ES · 13:00-21:00", turno.titulo)
        assertEquals("CC ES", turno.postosFormatados)
        assertEquals("13:00-21:00", turno.horario)
    }

    @Test fun `varios postos ficam separados por barra com espacos`() {
        // É assim que o dia chega da base de dados: os postos do PDF unidos por " + ".
        val turno = TurnoDoDia(diaDoPdf, 17 * 60, 7 * 60, "CC CE + PMR ES + FigoM ES")

        assertEquals("CC CE / PMR ES / FigoM ES", turno.postosFormatados)
        assertEquals("CC CE / PMR ES / FigoM ES · 17:00-07:00", turno.titulo)
    }

    @Test fun `os postos nao se repetem`() {
        val repetido = TurnoDoDia(diaDoPdf, 13 * 60, 21 * 60, "CC ES + CC ES + PMR ES")
        assertEquals("CC ES / PMR ES", repetido.postosFormatados)

        // Também vale para um texto já separado por barras, com espaços à volta.
        val comBarras = TurnoDoDia(diaDoPdf, 13 * 60, 21 * 60, "CC ES / PMR ES / CC ES")
        assertEquals("CC ES / PMR ES", comBarras.postosFormatados)
    }

    @Test fun `sem posto o titulo fica so com as horas`() {
        val semPosto = TurnoDoDia(diaDoPdf, 13 * 60, 21 * 60, null)
        assertEquals("", semPosto.postosFormatados)
        assertEquals("13:00-21:00", semPosto.titulo)

        assertEquals("13:00-21:00", TurnoDoDia(diaDoPdf, 13 * 60, 21 * 60, "   ").titulo)
    }

    @Test fun `o corpo da notificacao diz de que dia e o turno`() {
        // O corpo é curto de propósito: não repete o que o título já diz.
        assertEquals("Turno de amanhã", MENSAGEM_VESPERA)
        assertEquals("Turno de hoje", MENSAGEM_HORA_ANTES)
    }

    @Test fun `expandida a notificacao repete o titulo e junta o contexto`() {
        val turno = TurnoDoDia(diaDoPdf, 17 * 60, 7 * 60, "CC CE + PMR ES")

        assertEquals(
            "CC CE / PMR ES · 17:00-07:00\nTurno de amanhã",
            avisoExpandido(turno, MENSAGEM_VESPERA)
        )
    }

    @Test fun `um turno da noite conta os minutos ate ao inicio no proprio dia`() {
        val agora = LocalDateTime.of(2026, 12, 3, 15, 0)

        // 15:00 -> 16:00 são 60 minutos.
        assertEquals(60L, minutosAteInicio(diaDoPdf, 16 * 60, agora))
        // Às 21:00 o turno das 16:00 já começou há 5 horas.
        assertEquals(-300L, minutosAteInicio(diaDoPdf, 16 * 60, agora.withHour(21)))
    }

    @Test fun `so se avisa uma hora antes enquanto falta entre 1 e 60 minutos`() {
        assertTrue(deveAnunciarHoraAntes(60))
        assertTrue(deveAnunciarHoraAntes(45))
        assertTrue(deveAnunciarHoraAntes(1))
        assertFalse(deveAnunciarHoraAntes(61))
        assertFalse(deveAnunciarHoraAntes(0))
        assertFalse(deveAnunciarHoraAntes(-5))
    }

    @Test fun `o atraso do pedido periodico acerta a proxima hora`() {
        // Antes das 20:00 de hoje: o atraso é ainda hoje.
        val manha = LocalDateTime.of(2026, 12, 3, 10, 0)
        assertEquals(10 * 60 * 60 * 1000L, atrasoAteHora(20, 0, manha))

        // Depois das 20:00: já só amanhã (23 horas).
        val noite = LocalDateTime.of(2026, 12, 3, 21, 0)
        assertEquals(23 * 60 * 60 * 1000L, atrasoAteHora(20, 0, noite))

        // À hora exata, o alvo tem de ser amanhã — um atraso de 0 disparava o aviso duas vezes.
        val exato = LocalDateTime.of(2026, 12, 3, 20, 0)
        assertEquals(24 * 60 * 60 * 1000L, atrasoAteHora(20, 0, exato))
    }
}
