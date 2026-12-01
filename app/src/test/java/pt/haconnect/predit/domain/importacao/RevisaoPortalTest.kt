package pt.haconnect.predit.domain.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.DiaProjetado
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate
import java.time.YearMonth

/**
 * O que o ecrã de revisão faz com a leitura da página: quais os dias que entram, o que já estava
 * previsto, e o que vai ser gravado.
 *
 * Tudo aqui é domínio puro — nenhum `Context`, nenhum `DataStore`: a revisão é uma função dos dias
 * lidos, das correspondências guardadas e do que a app já sabia.
 */
class RevisaoPortalTest {

    private val tarde = TipoTurno(
        id = 1,
        nome = "Tarde 8h",
        abreviatura = "T08H",
        cor = 0L,
        inicioMin = 13 * 60,
        fimMin = 21 * 60,
        categoria = CategoriaTurno.TRABALHO
    )
    private val folga = TipoTurno(
        id = 2,
        nome = "Folga",
        abreviatura = "F",
        cor = 0L,
        categoria = CategoriaTurno.FOLGA
    )
    private val ferias = TipoTurno(
        id = 3,
        nome = "Férias",
        abreviatura = "FER",
        cor = 0L,
        categoria = CategoriaTurno.FERIAS
    )
    private val tipos = listOf(tarde, folga, ferias)

    /** A data de referência dos testes: 30/11/2026, o dia que a fixture marca como hoje. */
    private val hoje = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun turno(
        data: String,
        inicio: Int,
        fim: Int,
        duracao: Int,
        postos: List<String> = emptyList(),
        aviso: String? = null
    ) = DiaPortal(
        data = LocalDate.parse(data),
        horasDiaMin = 0,
        tipo = TipoDiaPortal.TURNO,
        inicioMin = inicio,
        fimMin = fim,
        duracaoMin = duracao,
        postos = postos,
        aviso = aviso
    )

    private fun folgaEm(data: String) = DiaPortal(
        data = LocalDate.parse(data),
        horasDiaMin = 0,
        tipo = TipoDiaPortal.FOLGA
    )

    private fun codigoEm(data: String, texto: String) = DiaPortal(
        data = LocalDate.parse(data),
        horasDiaMin = 0,
        tipo = TipoDiaPortal.CODIGO,
        codigo = texto
    )

    private fun naoPublicadoEm(data: String) = DiaPortal(
        data = LocalDate.parse(data),
        horasDiaMin = 0,
        tipo = TipoDiaPortal.NAO_PUBLICADO
    )

    private fun linha(dia: DiaPortal, incluido: Boolean = true) =
        DiaRevisao(
            dia = dia,
            ditoPortal = ditoDoPortal(dia),
            previsao = SEM_ESCALA,
            diferenca = false,
            incluido = incluido
        )

    @Test
    fun `T1 - o destino guarda-se como texto e volta igual`() {
        assertEquals(
            DestinoCodigo.Tipo(3),
            destinoDoTexto(DestinoCodigo.Tipo(3).paraTexto())
        )
        assertEquals(DestinoCodigo.Ignorar, destinoDoTexto(DestinoCodigo.Ignorar.paraTexto()))

        // Um valor que não é um destino não pode virar "tipo 0" nem rebentar a importação.
        assertNull(destinoDoTexto(null))
        assertNull(destinoDoTexto("lixo"))
        assertNull(destinoDoTexto("0"))
        assertNull(destinoDoTexto("-4"))
    }

    @Test
    fun `T2 - os dias passados existem mas vêm desmarcados`() {
        val ontem = turno("2026-11-29", 13 * 60, 21 * 60, 480)
        val hojeDia = turno("2026-11-30", 13 * 60, 21 * 60, 480)

        assertFalse(entraPorOmissao(ontem, null, hoje))
        assertTrue(entraPorOmissao(hojeDia, null, hoje))

        val revisao = revisaoDoPortal(
            leitura = LeituraPortal(listOf(ontem, hojeDia)),
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = emptyMap(),
            hoje = hoje
        )

        assertEquals(2, revisao.size)
        assertFalse("o dia passado não pode vir marcado", revisao[0].incluido)
        assertTrue("o dia de hoje vem marcado", revisao[1].incluido)
    }

    @Test
    fun `T3 - um código sem correspondência fica desmarcado`() {
        val dia = codigoEm("2026-11-30", "FFERIAS")

        assertFalse("ainda ninguém disse o que é", entraPorOmissao(dia, null, hoje))
        assertTrue(entraPorOmissao(dia, DestinoCodigo.Tipo(ferias.id), hoje))
        assertFalse("ignorar não é importar", entraPorOmissao(dia, DestinoCodigo.Ignorar, hoje))
    }

    @Test
    fun `T4 - Not available nunca entra na revisão`() {
        assertFalse(entraPorOmissao(naoPublicadoEm("2027-01-01"), null, hoje))

        val revisao = revisaoDoPortal(
            leitura = LeituraPortal(
                listOf(
                    naoPublicadoEm("2027-01-01"),
                    turno("2027-01-02", 13 * 60, 21 * 60, 480)
                )
            ),
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = emptyMap(),
            hoje = hoje
        )

        assertEquals(1, revisao.size)
        assertEquals(LocalDate.of(2027, 1, 2), revisao.single().dia.data)
    }

    @Test
    fun `T5 - a correspondência guardada aplica-se sozinha na importação seguinte`() {
        val revisao = revisaoDoPortal(
            leitura = LeituraPortal(listOf(codigoEm("2026-12-05", "FFERIAS"))),
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = mapOf("FFERIAS" to DestinoCodigo.Tipo(ferias.id)),
            hoje = hoje
        )

        val dia = revisao.single()
        assertEquals(DestinoCodigo.Tipo(ferias.id), dia.escolha)
        assertEquals("FFERIAS", dia.ditoPortal)
        assertTrue("com correspondência entra sem perguntar", dia.incluido)
    }

    @Test
    fun `T6 - a diferença destaca o que a empresa mudou`() {
        val previsto = PrevisaoDoDia(
            descricao = "Turno 13:00–21:00",
            inicioMin = 13 * 60,
            fimMin = 21 * 60,
            temEscala = true
        )
        val previstoFolga = PrevisaoDoDia("Folga", ehFolga = true, temEscala = true)

        assertFalse(
            "as mesmas horas não são diferença",
            portalDiferenteDaPrevisao(turno("2026-12-01", 13 * 60, 21 * 60, 480), previsto)
        )
        assertTrue(
            "outro turno é diferença",
            portalDiferenteDaPrevisao(turno("2026-12-01", 11 * 60, 19 * 60, 480), previsto)
        )
        assertTrue(
            "um turno onde a escala previa folga",
            portalDiferenteDaPrevisao(turno("2026-12-01", 13 * 60, 21 * 60, 480), previstoFolga)
        )
        assertFalse(
            "folga contra folga",
            portalDiferenteDaPrevisao(folgaEm("2026-12-02"), previstoFolga)
        )
        assertTrue(
            "folga onde a escala previa turno",
            portalDiferenteDaPrevisao(folgaEm("2026-12-02"), previsto)
        )
        assertTrue(
            "um código onde a escala previa turno",
            portalDiferenteDaPrevisao(codigoEm("2026-12-03", "FFERIAS"), previsto)
        )
        assertFalse(
            "um código onde a escala previa folga",
            portalDiferenteDaPrevisao(codigoEm("2026-12-03", "FFERIAS"), previstoFolga)
        )
        assertTrue(
            "um turno sem nada previsto é diferença (é escala nova)",
            portalDiferenteDaPrevisao(turno("2026-12-04", 9 * 60, 17 * 60, 480), SEM_ESCALA)
        )
    }

    @Test
    fun `T7 - o turno leva a pausa que separa o horario da duracao do portal`() {
        val dia = turno(
            data = "2026-12-03",
            inicio = 9 * 60,
            fim = 18 * 60,
            duracao = 480,
            postos = listOf("P1 ES", "PMR CE")
        )

        val importado = diaImportadoDe(dia, null, tipos)!!

        assertEquals(9 * 60, importado.inicioMin)
        assertEquals(18 * 60, importado.fimMin)
        assertEquals("uma hora de pausa: 9h de horário para 8h contadas", 60, importado.pausaMin)
        assertEquals(480, importado.duracaoMin)
        assertEquals("P1 ES + PMR CE", importado.posto)
        assertNull(importado.tipoAusenciaId)
    }

    @Test
    fun `T8 - o código vai para a ausência ou para a folga, conforme o tipo`() {
        val dia = codigoEm("2026-12-05", "FFERIAS")

        val comoFerias = diaImportadoDe(dia, DestinoCodigo.Tipo(ferias.id), tipos)!!
        assertEquals(
            "a ausência tem de ser uma linha da tabela das ausências",
            ferias.id,
            comoFerias.tipoAusenciaId
        )
        assertEquals(0, comoFerias.duracaoMin)

        val comoFolga = diaImportadoDe(dia, DestinoCodigo.Tipo(folga.id), tipos)!!
        assertNull("uma folga não é uma ausência", comoFolga.tipoAusenciaId)
        assertEquals(0, comoFolga.duracaoMin)

        assertNull("ignorar não grava nada", diaImportadoDe(dia, DestinoCodigo.Ignorar, tipos))
        assertNull("sem correspondência não grava nada", diaImportadoDe(dia, null, tipos))
    }

    @Test
    fun `T9 - o plano leva so os dias marcados e o mes com mais dias`() {
        val dias = listOf(
            linha(turno("2026-11-29", 13 * 60, 21 * 60, 480), incluido = false),
            linha(turno("2026-12-01", 13 * 60, 21 * 60, 480)),
            linha(folgaEm("2026-12-02")),
            linha(turno("2026-12-03", 9 * 60, 17 * 60, 480))
        )

        val plano = planoDaRevisao(dias, tipos)

        assertEquals("só os dias marcados", 3, plano.dias.size)
        assertEquals(YearMonth.of(2026, 12), plano.mesReferencia)
        assertEquals(480 + 0 + 480, plano.totalMinutos)
        assertEquals(
            LocalDate.of(2026, 12, 1),
            LocalDate.ofEpochDay(plano.dias.first().epochDay)
        )
        assertTrue("os dias vão por ordem", plano.dias.zipWithNext().all { (a, b) -> a.epochDay < b.epochDay })
    }

    @Test
    fun `T10 - a previsao mostra o que a escala ja tinha`() {
        val diaDoPdf = DiaReal(
            data = hoje,
            tipoTurnoId = null,
            inicioMin = 14 * 60,
            fimMin = 17 * 60,
            pausaMin = 0,
            origem = "MANUAL",
            previstoInicioMin = 13 * 60,
            previstoFimMin = 21 * 60,
            previstoPausaMin = 0
        )
        // Um dia editado pelo utilizador mostra o **previsto**, e não as horas que ele registou.
        assertEquals("Turno 13:00–21:00", previsaoDoDia(diaDoPdf, null, tipos).descricao)

        assertEquals("Folga", previsaoDoDia(null, DiaProjetado(hoje, folga.id), tipos).descricao)
        assertEquals(
            "Turno 13:00–21:00",
            previsaoDoDia(null, DiaProjetado(hoje, tarde.id), tipos).descricao
        )
        assertEquals("Férias", previsaoDoDia(null, DiaProjetado(hoje, ferias.id), tipos).descricao)
        assertEquals("Sem escala", previsaoDoDia(null, null, tipos).descricao)
    }

    @Test
    fun `T11 - a reimportacao substitui o dia da escala e nao decide pelo manual`() {
        val doPortal = DiaReal(
            id = 7,
            data = hoje,
            tipoTurnoId = null,
            inicioMin = 13 * 60,
            fimMin = 21 * 60,
            pausaMin = 0,
            origem = "PDF"
        )
        val manual = doPortal.copy(id = 8, origem = "MANUAL")

        assertEquals(
            AcaoImportacaoDia.INSERIR,
            decidirImportacaoPortalDia(null, substituirManuais = false)
        )
        assertEquals(
            AcaoImportacaoDia.ATUALIZAR,
            decidirImportacaoPortalDia(doPortal, substituirManuais = false)
        )
        assertEquals(
            "sem confirmação, o registo do utilizador fica",
            AcaoImportacaoDia.MANTER_MANUAL,
            decidirImportacaoPortalDia(manual, substituirManuais = false)
        )
        assertEquals(
            "com a confirmação do ecrã, é substituído",
            AcaoImportacaoDia.ATUALIZAR,
            decidirImportacaoPortalDia(manual, substituirManuais = true)
        )
    }

    @Test
    fun `T12 - a pagina real da uma revisao sem os dias nao publicados`() {
        val fluxo = javaClass.getResourceAsStream("/privado/portal-anon-binary.mht")
        assumeTrue("fixture privada em falta: app/src/test/resources/privado/", fluxo != null)

        val leitura = lerPortalIcts(fluxo!!.use { LeitorMhtml.html(it.readBytes()) })
        val revisao = revisaoDoPortal(
            leitura = leitura,
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = emptyMap(),
            hoje = hoje
        )

        val esperados = leitura.dias.count { it.tipo != TipoDiaPortal.NAO_PUBLICADO }
        assertEquals(esperados, revisao.size)
        assertFalse(
            "nenhum Not available pode chegar ao ecrã",
            revisao.any { it.dia.tipo == TipoDiaPortal.NAO_PUBLICADO }
        )

        val diaDasFerias = revisao.single { it.dia.data == LocalDate.of(2026, 11, 30) }
        assertEquals("FFERIAS", diaDasFerias.dia.codigo)
        assertEquals("FFERIAS", diaDasFerias.ditoPortal)
        assertFalse("sem correspondência não vem marcado", diaDasFerias.incluido)
        assertEquals(null, diaDasFerias.escolha)

        // Com a correspondência (é o que o DataStore guarda), o dia entra e o plano leva-o.
        val comCorrespondencia = revisaoDoPortal(
            leitura = leitura,
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = mapOf("FFERIAS" to DestinoCodigo.Tipo(ferias.id)),
            hoje = hoje
        )
        val plano = planoDaRevisao(comCorrespondencia, tipos)

        assertTrue("a página tem de dar dias para importar", plano.dias.isNotEmpty())
        assertTrue(
            "o dia das férias entra como ausência",
            plano.dias.any { it.epochDay == hoje && it.tipoAusenciaId == ferias.id }
        )
    }

    // ---------------------------------------------------------------------------------------------
    // A cor de cada cartão: a do tipo do catálogo, a mesma que o calendário mostra depois de importar
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `T13 - o cartao de um turno usa o tipo com as mesmas horas`() {
        assertEquals(tarde, tipoDoDiaDeRevisao(linha(turno("2026-11-30", 13 * 60, 21 * 60, 480)), tipos))

        // Sem nenhum tipo com estas horas, o cartão fica com o primeiro de trabalho — o mesmo tipo
        // que o chip do calendário deriva depois da importação. Um dia nunca fica sem cor por o
        // utilizador não ter um tipo com o horário exacto da empresa.
        assertEquals(tarde, tipoDoDiaDeRevisao(linha(turno("2026-11-30", 8 * 60, 16 * 60, 480)), tipos))
    }

    @Test
    fun `T14 - o cartao de uma folga usa o tipo de folga do catalogo`() {
        assertEquals(folga, tipoDoDiaDeRevisao(linha(folgaEm("2026-11-30")), tipos))
    }

    @Test
    fun `T15 - um codigo sem correspondencia nao tem cor de tipo`() {
        assertNull(tipoDoDiaDeRevisao(linha(codigoEm("2026-11-30", "FFERIAS")), tipos))
    }

    @Test
    fun `T16 - ao escolher Ferias o cartao passa a cor das Ferias`() {
        val antes = linha(codigoEm("2026-11-30", "FFERIAS"))
        assertNull("ainda ninguém disse o que é", tipoDoDiaDeRevisao(antes, tipos))

        // É o que escolherDestino faz: a linha passa a ter a escolha, e é dela que sai a cor — o
        // cartão muda no momento, sem esperar pela gravação no DataStore.
        val depois = antes.copy(escolha = DestinoCodigo.Tipo(ferias.id))
        assertEquals(ferias, tipoDoDiaDeRevisao(depois, tipos))
    }

    @Test
    fun `T17 - um codigo para ignorar ou para um tipo apagado nao tem cor`() {
        val ignorar = linha(codigoEm("2026-11-30", "FFERIAS"))
            .copy(escolha = DestinoCodigo.Ignorar)
        assertNull(tipoDoDiaDeRevisao(ignorar, tipos))

        val tipoApagado = linha(codigoEm("2026-11-30", "FFERIAS"))
            .copy(escolha = DestinoCodigo.Tipo(99))
        assertNull("o tipo já não existe na base de dados", tipoDoDiaDeRevisao(tipoApagado, tipos))
    }

    /**
     * A página do Planete Pocket repete o turno que o PDF já tinha importado, sem postos.
     *
     * Não é uma alteração da escala: as horas são as mesmas e o posto não é coisa que a página saiba
     * dizer. O cartão fica sem o sinal `≠`, as duas colunas dizem o mesmo, e o dia conta como igual
     * à escala — o posto é que fica (ver `postoQueSobrevive`).
     */
    @Test
    fun `T18 - a pagina sem postos com as mesmas horas nao e uma diferenca`() {
        val doPdf = DiaReal(
            data = hoje,
            tipoTurnoId = null,
            inicioMin = 12 * 60,
            fimMin = 20 * 60,
            pausaMin = 0,
            origem = "PDF",
            posto = "CC ES",
            previstoInicioMin = 12 * 60,
            previstoFimMin = 20 * 60,
            previstoPausaMin = 0
        )
        val daPagina = turno("2026-11-30", 12 * 60, 20 * 60, 480)

        val previsao = previsaoDoDia(doPdf, null, tipos)
        assertEquals("Turno 12:00–20:00", ditoDoPortal(daPagina))
        assertEquals("Turno 12:00–20:00", previsao.descricao)
        assertFalse(portalDiferenteDaPrevisao(daPagina, previsao))

        val revisao = revisaoDoPortal(
            leitura = LeituraPortal(listOf(daPagina)),
            previsoes = mapOf(hoje to previsao),
            registos = mapOf(hoje to doPdf),
            codigos = emptyMap(),
            hoje = hoje
        )

        val dia = revisao.single()
        assertFalse("o cartão fica sem o sinal ≠", dia.diferenca)
        assertEquals("o portal e a escala dizem o mesmo", dia.previsao.descricao, dia.ditoPortal)
    }

    /**
     * O dia que o ficheiro não identifica (só a duração, sem horário nem código), como o 30/11 do
     * PDF de novembro do Planete Pocket.
     *
     * A revisão mostra o que se sabe do dia — a duração — e não o código interno; enquanto ninguém
     * responder o dia não entra, e a resposta grave-o na tabela das ausências (ou como folga, ou
     * ignorado), como qualquer outro código.
     */
    @Test
    fun `T19 - um dia sem horario pergunta-se pelo dia e entra como ausencia`() {
        val semHorario = DiaPortal(
            data = LocalDate.of(2026, 11, 30),
            horasDiaMin = 8 * 60,
            tipo = TipoDiaPortal.CODIGO,
            duracaoMin = 8 * 60,
            codigo = CODIGO_SEM_HORARIO
        )

        assertEquals(
            "o dia mostra a duração, não o código interno",
            "Sem horário · 08:00",
            ditoDoPortal(semHorario)
        )
        assertFalse("ninguém disse ainda o que é", entraPorOmissao(semHorario, null, hoje))

        val revisao = revisaoDoPortal(
            leitura = LeituraPortal(listOf(semHorario)),
            previsoes = emptyMap(),
            registos = emptyMap(),
            codigos = emptyMap(),
            hoje = hoje
        )

        val linha = revisao.single()
        assertNull(linha.escolha)
        assertFalse("o dia fica à espera da resposta", linha.incluido)
        assertNull("sem resposta não há cor de tipo", tipoDoDiaDeRevisao(linha, tipos))

        // As respostas do seletor: Férias/Baixa (ausência), Folga, e Ignorar.
        assertEquals(
            "a resposta grava uma linha da tabela das ausências",
            ferias.id,
            diaImportadoDe(semHorario, DestinoCodigo.Tipo(ferias.id), tipos)?.tipoAusenciaId
        )
        val comoFolga = diaImportadoDe(semHorario, DestinoCodigo.Tipo(folga.id), tipos)!!
        assertNull("uma folga não é uma ausência", comoFolga.tipoAusenciaId)
        assertEquals(0, comoFolga.duracaoMin)
        assertNull("ignorar não grava nada", diaImportadoDe(semHorario, DestinoCodigo.Ignorar, tipos))
    }
}

