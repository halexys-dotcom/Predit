package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
 * Os avisos de turno: que turno se anuncia, com que palavras e a que horas toca.
 *
 * O que se testa aqui é o que o utilizador lê na notificação e o instante de cada alarme — tudo
 * aritmética. O AlarmManager, o canal de notificações e o receiver não entram: a regra vive em
 * AgendaTurnos.kt, independente do Android.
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

    private fun turno(
        inicioMin: Int = 13 * 60,
        fimMin: Int = 21 * 60,
        posto: String? = "CC ES",
        epochDay: Long = diaDoPdf
    ) = TurnoDoDia(epochDay = epochDay, inicioMin = inicioMin, fimMin = fimMin, posto = posto)

    // ------------------------------------------------------------------------------------------
    // Que turno se anuncia
    // ------------------------------------------------------------------------------------------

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

    // ------------------------------------------------------------------------------------------
    // O título: uma linha, com o contexto à frente das horas e sem postos
    // ------------------------------------------------------------------------------------------

    @Test fun `o titulo da vespera diz amanha e as horas`() {
        val titulo = tituloDoAviso(turno(), TipoAviso.VESPERA)

        assertEquals("Amanhã · 13:00-21:00", titulo)
        // O posto é o que pode ser comprido e o título tem uma linha só: fica no corpo.
        assertFalse(titulo.contains("CC ES"))
    }

    @Test fun `o titulo da hora antes diz daqui a uma hora`() {
        assertEquals("Daqui a 1 hora · 13:00-21:00", tituloDoAviso(turno(), TipoAviso.HORA_ANTES))
    }

    @Test fun `o aviso de teste nao se anuncia como amanha`() {
        // O teste pode apanhar o turno de hoje: "Amanhã" seria mentira.
        assertEquals("Aviso de teste · 13:00-21:00", tituloDoAviso(turno(), TipoAviso.TESTE))
    }

    @Test fun `um turno que passa a meia-noite mostra as horas dos dois dias`() {
        val noite = turno(inicioMin = 16 * 60, fimMin = 7 * 60, posto = "FigoM ES")

        assertEquals("16:00-07:00", noite.horario)
        assertEquals(900, noite.duracaoMin)
        assertEquals("15 h", noite.duracaoCurta)
        assertEquals("Amanhã · 16:00-07:00", tituloDoAviso(noite, TipoAviso.VESPERA))
    }

    // ------------------------------------------------------------------------------------------
    // O corpo: os postos, e o bigText sem repetir o título
    // ------------------------------------------------------------------------------------------

    @Test fun `com um posto o corpo e o posto e o big text junta a duracao`() {
        val umPosto = turno(posto = "CC ES")

        assertEquals("CC ES", umPosto.postosFormatados)
        assertEquals("CC ES", textoDoAviso(umPosto))
        assertEquals("CC ES\nTurno de 8 h", textoExpandidoDoAviso(umPosto))
    }

    @Test fun `com tres postos o corpo mostra-os todos separados por barra`() {
        // É assim que o dia chega da base de dados: os postos do PDF unidos por " + ".
        val tresPostos = turno(inicioMin = 17 * 60, fimMin = 7 * 60, posto = "CC CE + PMR ES + FigoM ES")

        assertEquals("CC CE / PMR ES / FigoM ES", tresPostos.postosFormatados)
        assertEquals("CC CE / PMR ES / FigoM ES", textoDoAviso(tresPostos))
        assertEquals(
            "CC CE / PMR ES / FigoM ES\nTurno de 14 h",
            textoExpandidoDoAviso(tresPostos)
        )
    }

    @Test fun `sem posto o corpo diz a duracao e nao um posto inventado`() {
        val semPosto = turno(posto = null)

        assertEquals("", semPosto.postosFormatados)
        assertEquals("Turno de 8 h", textoDoAviso(semPosto))
        // Sem postos, o bigText é o mesmo texto: não há uma segunda linha para dizer.
        assertEquals("Turno de 8 h", textoExpandidoDoAviso(semPosto))

        // Um posto em branco conta como nenhum.
        assertEquals("", turno(posto = "   ").postosFormatados)
    }

    @Test fun `os postos nao se repetem`() {
        val repetido = turno(posto = "CC ES + CC ES + PMR ES")
        assertEquals("CC ES / PMR ES", repetido.postosFormatados)

        // Também vale para um texto já separado por barras, com espaços à volta.
        val comBarras = turno(posto = "CC ES / PMR ES / CC ES")
        assertEquals("CC ES / PMR ES", comBarras.postosFormatados)
    }

    @Test fun `o big text nunca repete o titulo`() {
        // O Android mostra o título já por cima do bigText: repeti-lo dava a mesma linha duas vezes.
        listOf(TipoAviso.VESPERA, TipoAviso.HORA_ANTES, TipoAviso.TESTE).forEach { tipo ->
            listOf(turno(posto = "CC CE + PMR ES"), turno(posto = null)).forEach { turno ->
                val titulo = tituloDoAviso(turno, tipo)
                val bigText = textoExpandidoDoAviso(turno)

                assertFalse(
                    "O bigText \"$bigText\" repete o título \"$titulo\"",
                    bigText.contains(titulo)
                )
                assertFalse(bigText.contains(turno.horario))
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Formatação das durações
    // ------------------------------------------------------------------------------------------

    @Test fun `a duracao escreve-se em horas e minutos`() {
        assertEquals("14 h", formatarDuracaoCurta(840))
        assertEquals("7 h 30 min", formatarDuracaoCurta(450))
        assertEquals("8 h", formatarDuracaoCurta(480))
        assertEquals("30 min", formatarDuracaoCurta(30))
    }

    @Test fun `um turno de sete horas e meia diz sete h trinta`() {
        // 08:00-15:30 sem pausa: 450 minutos, a duração que o texto tem de dizer por extenso.
        val manha = turno(inicioMin = 8 * 60, fimMin = 15 * 60 + 30, posto = null)

        assertEquals(450, manha.duracaoMin)
        assertEquals("7 h 30 min", manha.duracaoCurta)
        assertEquals("Turno de 7 h 30 min", textoDoAviso(manha))
    }

    // ------------------------------------------------------------------------------------------
    // O aviso "1 hora antes" só sai se ainda servir para alguma coisa
    // ------------------------------------------------------------------------------------------

    @Test fun `o aviso da hora antes vale entre cinco minutos depois e setenta e cinco antes`() {
        assertTrue(deveAnunciarHoraAntes(75))
        assertTrue(deveAnunciarHoraAntes(60))
        assertTrue(deveAnunciarHoraAntes(1))
        // O alarme chegou com o turno já a começar por segundos: ainda avisa.
        assertTrue(deveAnunciarHoraAntes(-5))

        // Muito cedo ou tarde demais não avisa nada.
        assertFalse(deveAnunciarHoraAntes(76))
        assertFalse(deveAnunciarHoraAntes(-6))
        assertFalse(deveAnunciarHoraAntes(300))
    }

    @Test fun `um turno da noite conta os minutos ate ao inicio no proprio dia`() {
        val agora = LocalDateTime.of(2026, 12, 3, 15, 0)

        // 15:00 -> 16:00 são 60 minutos.
        assertEquals(60L, minutosAteInicio(diaDoPdf, 16 * 60, agora))
        // Às 21:00 o turno das 16:00 já começou há 5 horas.
        assertEquals(-300L, minutosAteInicio(diaDoPdf, 16 * 60, agora.withHour(21)))
    }

    // ------------------------------------------------------------------------------------------
    // Que alarmes se marcam
    // ------------------------------------------------------------------------------------------

    @Test fun `um turno amanha da dois alarmes vinte horas e uma hora antes`() {
        val amanha = diaDoPdf + 1
        val agora = LocalDateTime.of(2026, 12, 3, 10, 0)

        val avisos = avisosAMarcar(
            agora = agora,
            turnos = mapOf(amanha to turno(epochDay = amanha))
        )

        assertEquals(
            listOf(
                AvisoAgendado(amanha, TipoAviso.VESPERA, LocalDateTime.of(2026, 12, 3, 20, 0)),
                AvisoAgendado(amanha, TipoAviso.HORA_ANTES, LocalDateTime.of(2026, 12, 4, 12, 0))
            ),
            avisos
        )
        // Por ordem de disparo: a véspera das 20:00 vem primeiro.
        assertTrue(avisos[0].instante.isBefore(avisos[1].instante))
    }

    @Test fun `um turno as meia-noite e meia avisado as vinte e tres e meia da vespera`() {
        val dia = diaDoPdf + 2
        val agora = LocalDateTime.of(2026, 12, 3, 10, 0)

        val avisos = avisosAMarcar(
            agora = agora,
            turnos = mapOf(dia to turno(inicioMin = 30, fimMin = 8 * 60, posto = null, epochDay = dia))
        )

        // Os dois avisos caem no dia anterior ao turno: às 20:00 e às 23:30.
        assertEquals(
            listOf(
                AvisoAgendado(dia, TipoAviso.VESPERA, LocalDateTime.of(2026, 12, 4, 20, 0)),
                AvisoAgendado(dia, TipoAviso.HORA_ANTES, LocalDateTime.of(2026, 12, 4, 23, 30))
            ),
            avisos
        )
    }

    @Test fun `um turno ja comecado hoje nao tem aviso nenhum`() {
        // Às 15:00 o turno das 13:00 já vai a meio: nem a véspera nem a hora antes fazem sentido.
        val agora = LocalDateTime.of(2026, 12, 3, 15, 0)

        val avisos = avisosAMarcar(agora = agora, turnos = mapOf(diaDoPdf to turno()))

        assertTrue(avisos.isEmpty())
    }

    @Test fun `de manha o turno de hoje ainda tem o aviso da hora antes`() {
        val agora = LocalDateTime.of(2026, 12, 3, 11, 0)

        val avisos = avisosAMarcar(agora = agora, turnos = mapOf(diaDoPdf to turno()))

        // A véspera de ontem às 20:00 já passou; o das 12:00 ainda vem.
        assertEquals(
            listOf(AvisoAgendado(diaDoPdf, TipoAviso.HORA_ANTES, LocalDateTime.of(2026, 12, 3, 12, 0))),
            avisos
        )
    }

    @Test fun `um turno fora da janela de dias nao e marcado`() {
        val agora = LocalDateTime.of(2026, 12, 3, 10, 0)
        val dentro = diaDoPdf + 2
        val fora = diaDoPdf + 9

        val avisos = avisosAMarcar(
            agora = agora,
            turnos = mapOf(
                dentro to turno(epochDay = dentro),
                fora to turno(epochDay = fora)
            ),
            dias = 2
        )

        assertTrue(avisos.all { it.epochDay == dentro })
        assertEquals(2, avisos.size)
    }

    @Test fun `os avisos saem por ordem de disparo mesmo com dias trocados no mapa`() {
        val agora = LocalDateTime.of(2026, 12, 3, 10, 0)
        val primeiro = diaDoPdf + 1
        val segundo = diaDoPdf + 2

        val avisos = avisosAMarcar(
            agora = agora,
            turnos = mapOf(
                segundo to turno(epochDay = segundo),
                primeiro to turno(epochDay = primeiro)
            )
        )

        assertEquals(avisos.sortedBy { it.instante }, avisos)
        assertEquals(4, avisos.size)
        assertEquals(primeiro, avisos.first().epochDay)
    }

    @Test fun `sem turnos nao se marca nada`() {
        assertTrue(avisosAMarcar(LocalDateTime.of(2026, 12, 3, 10, 0), emptyMap()).isEmpty())
    }

    // ------------------------------------------------------------------------------------------
    // O código de cada alarme
    // ------------------------------------------------------------------------------------------

    @Test fun `o request code distingue o dia e o tipo`() {
        assertNotEquals(
            requestCode(diaDoPdf, TipoAviso.VESPERA),
            requestCode(diaDoPdf, TipoAviso.HORA_ANTES)
        )
        assertNotEquals(
            requestCode(diaDoPdf, TipoAviso.VESPERA),
            requestCode(diaDoPdf, TipoAviso.TESTE)
        )
        assertNotEquals(
            requestCode(diaDoPdf, TipoAviso.VESPERA),
            requestCode(diaDoPdf + 1, TipoAviso.VESPERA)
        )
    }

    @Test fun `o request code do mesmo dia e tipo e sempre o mesmo`() {
        // É esta estabilidade que deixa cancelar o alarme sem guardar nada: pede-se o mesmo código.
        assertEquals(
            requestCode(diaDoPdf, TipoAviso.VESPERA),
            requestCode(diaDoPdf, TipoAviso.VESPERA)
        )
        assertEquals(
            requestCode(diaDoPdf, TipoAviso.HORA_ANTES),
            requestCode(diaDoPdf, TipoAviso.HORA_ANTES)
        )
    }

    @Test fun `os request codes de uma janela de oito dias nao colidem`() {
        val codigos = (diaDoPdf..(diaDoPdf + DIAS_DE_AVISOS))
            .flatMap { dia -> TipoAviso.values().map { tipo -> requestCode(dia, tipo) } }

        assertEquals((DIAS_DE_AVISOS + 1) * TipoAviso.values().size, codigos.size)
        assertEquals(codigos.size, codigos.toSet().size)
    }

    // ------------------------------------------------------------------------------------------
    // Quem manda nos avisos são as Definições do Android
    // ------------------------------------------------------------------------------------------

    @Test fun `com permissao e o canal desbloqueado os avisos estao ativos`() {
        assertTrue(avisosAtivos(notificacoesPermitidas = true, canalBloqueado = false))
    }

    @Test fun `sem permissao de notificacoes nao ha avisos`() {
        assertFalse(avisosAtivos(notificacoesPermitidas = false, canalBloqueado = false))
        assertFalse(avisosAtivos(notificacoesPermitidas = false, canalBloqueado = true))
    }

    @Test fun `o canal bloqueado cala os avisos mesmo com permissao`() {
        assertFalse(avisosAtivos(notificacoesPermitidas = true, canalBloqueado = true))
    }

    @Test fun `o pedido de avisos so aparece na primeira vez e sem permissao`() {
        assertTrue(deveMostrarPedido(pedidoInicialFeito = false, jaPermitido = false))
        assertFalse(deveMostrarPedido(pedidoInicialFeito = true, jaPermitido = false))
        assertFalse(deveMostrarPedido(pedidoInicialFeito = false, jaPermitido = true))
        assertFalse(deveMostrarPedido(pedidoInicialFeito = true, jaPermitido = true))
    }

    // Em Honor e Huawei o sistema congela a app com o ecrã bloqueado e o alarme fica na fila (foi o
    // que se viu no telemóvel de teste). Só a esses a app mostra o menu onde isso se autoriza.
    @Test fun `o aviso de bateria so aparece em Honor e Huawei`() {
        assertTrue(precisaDeAvisoDeBateria("HONOR"))
        assertTrue(precisaDeAvisoDeBateria("huawei"))
        assertTrue(precisaDeAvisoDeBateria(" Huawei "))
        assertFalse(precisaDeAvisoDeBateria("samsung"))
        assertFalse(precisaDeAvisoDeBateria(""))
        assertFalse(precisaDeAvisoDeBateria(null))
    }

    @Test fun `o paragrafo do aviso de bateria cita o menu das definicoes`() {
        // O texto é o que o utilizador lê no diálogo e no Acerca: fica escrito aqui por extenso, e
        // não montado a partir da constante, para uma mudança de caminho não passar despercebida.
        val esperado = "Neste telemóvel, para os avisos chegarem com a app fechada: " +
            "Definições › Bateria › toca no Predit › Definições de iniciação. Desliga " +
            "«Gestão automática» e liga «Iniciação automática», «Iniciação secundária» e " +
            "«Execução em segundo plano»."

        assertEquals(esperado, avisoDeBateria("HONOR"))
        assertEquals(esperado, avisoDeBateria("HUAWEI"))
        // Nas outras marcas não há parágrafo nenhum: a secção do Acerca nem aparece.
        assertNull(avisoDeBateria("samsung"))
    }
}
