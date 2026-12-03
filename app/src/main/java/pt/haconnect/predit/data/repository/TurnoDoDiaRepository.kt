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
 * Ler os dados todos de uma vez, e não em fluxo, é de propósito: um alarme acorda, responde a uma
 * pergunta ("há turno amanhã?") e morre. Não há ecrã a observar.
 */
class TurnoDoDiaRepository(private val database: PreditDatabase) {

    /** O turno de um dia. Ver [obterVarios]. */
    suspend fun obter(epochDay: Long): TurnoDoDia? = obterVarios(epochDay, epochDay)[epochDay]

    /**
     * Os turnos a anunciar de [deEpochDay] a [ateEpochDay], por dia.
     *
     * Os dias sem turno (folga, ausência, dia que a escala não tem) não entram no mapa. Uma janela
     * de nove dias é uma leitura de cada tabela, e não nove: o contrato, o catálogo, as aplicações
     * de rotação e as ausências são os mesmos para todos os dias, e só o `dia_real` é por dia.
     */
    suspend fun obterVarios(deEpochDay: Long, ateEpochDay: Long): Map<Long, TurnoDoDia> {
        val contrato = ContratoRepository(database.contratoDao()).obter()
        val tipoEscala = contrato?.tipoEscala ?: TIPO_ESCALA_ROTACAO

        val tipos = TipoTurnoRepository(database.tipoTurnoDao()).obterTodos()
        val aplicacoes = RotacaoRepository(database.rotacaoDao()).obterTodasAplicacoes()
        val diasReais = DiaRealRepository(database.diaRealDao()).obterNoIntervalo(deEpochDay, ateEpochDay)
        val ausencias = AusenciaRepository(database.ausenciaDao()).obterNoIntervalo(deEpochDay, ateEpochDay)

        // A projeção da grelha. No modo PDF um dia que não veio de um PDF fica de fora dela, mas a
        // ausência desse dia continua a ter de valer: o DiaProjetado de recurso garante que uma
        // folga ou umas férias silenciam o aviso em vez de ele passar ao lado.
        val projetados = diasProjetadosPara(
            tipoEscala = tipoEscala,
            diasReais = diasReais,
            deEpochDay = deEpochDay,
            ateEpochDay = ateEpochDay,
            aplicacoes = aplicacoes
        ).associateBy { it.epochDay }
        val diasReaisPorDia = diasReais.associateBy { it.data }

        val projecao = (deEpochDay..ateEpochDay).map { epochDay ->
            projetados[epochDay]
                ?: DiaProjetado(epochDay, diasReaisPorDia[epochDay]?.tipoTurnoId)
        }

        val estados = aplicarAusencias(
            dias = projecao,
            ausencias = ausencias,
            categoriasPorTipo = tipos.associate { it.id to it.categoria },
            diasReais = diasReais
        ).associateBy { it.epochDay }

        return projecao.mapNotNull { dia ->
            val estado = estados[dia.epochDay]
            val tipoEfetivo = estado?.tipoTurnoEfetivoId?.let { id -> tipos.firstOrNull { it.id == id } }

            turnoParaAnuncio(
                epochDay = dia.epochDay,
                tipoEscala = tipoEscala,
                diaReal = diasReaisPorDia[dia.epochDay],
                ausenciaEfetiva = estado?.ausenciaEfetiva,
                tipoProjetado = tipoEfetivo
            )
        }.associateBy { it.epochDay }
    }
}
