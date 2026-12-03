package pt.haconnect.predit.data.repository

import pt.haconnect.predit.data.local.PreditDatabase
import pt.haconnect.predit.domain.calc.DiaProjetado
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_ROTACAO
import pt.haconnect.predit.domain.calc.TurnoDoDia
import pt.haconnect.predit.domain.calc.aplicarAusencias
import pt.haconnect.predit.domain.calc.diasProjetadosPara
import pt.haconnect.predit.domain.calc.turnoParaAnuncio

/**
 * O turno de um dia, tal como os avisos de notificação o devem anunciar.
 *
 * Junta as mesmas fontes que a grelha da Escala — contrato (modo de escala), catálogo de tipos,
 * aplicações de rotação, a linha de `dia_real` do dia e as ausências — e entrega-as ao
 * [turnoParaAnuncio], que é quem decide. A regra fica lá (domínio, testável num JVM); aqui só se
 * lê a base de dados.
 *
 * Ler os dados todos de uma vez, e não em fluxo, é de propósito: um worker acorda, responde a uma
 * pergunta ("há turno amanhã?") e morre. Não há ecrã a observar.
 */
class TurnoDoDiaRepository(private val database: PreditDatabase) {

    suspend fun obter(epochDay: Long): TurnoDoDia? {
        val contrato = ContratoRepository(database.contratoDao()).obter()
        val tipoEscala = contrato?.tipoEscala ?: TIPO_ESCALA_ROTACAO

        val tipos = TipoTurnoRepository(database.tipoTurnoDao()).obterTodos()
        val aplicacoes = RotacaoRepository(database.rotacaoDao()).obterTodasAplicacoes()
        val diaReal = DiaRealRepository(database.diaRealDao()).obterPorData(epochDay)
        val ausencias = AusenciaRepository(database.ausenciaDao()).obterNoIntervalo(epochDay, epochDay)

        // A projeção da grelha. No modo PDF um dia que não veio de um PDF fica de fora dela, mas a
        // ausência desse dia continua a ter de valer: o DiaProjetado de recurso garante que uma
        // folga ou umas férias silenciam o aviso em vez de ele passar ao lado.
        val projecao = diasProjetadosPara(
            tipoEscala = tipoEscala,
            diasReais = listOfNotNull(diaReal),
            deEpochDay = epochDay,
            ateEpochDay = epochDay,
            aplicacoes = aplicacoes
        ).ifEmpty { listOf(DiaProjetado(epochDay, diaReal?.tipoTurnoId)) }

        val estado = aplicarAusencias(
            dias = projecao,
            ausencias = ausencias,
            categoriasPorTipo = tipos.associate { it.id to it.categoria },
            diasReais = listOfNotNull(diaReal)
        ).firstOrNull { it.epochDay == epochDay }

        val tipoEfetivo = estado?.tipoTurnoEfetivoId?.let { id -> tipos.firstOrNull { it.id == id } }

        return turnoParaAnuncio(
            epochDay = epochDay,
            tipoEscala = tipoEscala,
            diaReal = diaReal,
            ausenciaEfetiva = estado?.ausenciaEfetiva,
            tipoProjetado = tipoEfetivo
        )
    }
}
