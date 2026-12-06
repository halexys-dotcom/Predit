package pt.haconnect.predit.ui.escala

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.MunicipioRepository
import pt.haconnect.predit.data.repository.PlanejamentoMesRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.AplicacaoVigente
import pt.haconnect.predit.domain.calc.DiaDaContagem
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_ROTACAO
import pt.haconnect.predit.domain.calc.Troco
import pt.haconnect.predit.domain.calc.aplicarAusencias
import pt.haconnect.predit.domain.calc.contarTurnosEFolgas
import pt.haconnect.predit.domain.calc.diasProjetadosPara
import pt.haconnect.predit.domain.calc.feriadosParaIntervalo
import pt.haconnect.predit.domain.calc.horaDeEntradaNaCelula
import pt.haconnect.predit.domain.calc.minutosDoDiaNaEscala
import pt.haconnect.predit.domain.calc.temEscalaAplicada
import pt.haconnect.predit.domain.calc.tipoDoChip
import pt.haconnect.predit.domain.calc.veioDoPdf
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.ContratoUtilizador
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.PlanejamentoMes
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class DiaMesEscala(
    val data: LocalDate,
    val pertenceAoMesAtual: Boolean,
    val ehHoje: Boolean,
    /** Feriado nacional ou municipal (do contrato): pinta o chip de azul na grelha. */
    val ehFeriado: Boolean = false,
    val tipoTurnoProjetado: TipoTurno?,
    val ausenciaBruta: Ausencia?,
    val ausenciaEfetiva: Ausencia?,
    val tipoTurnoEfetivo: TipoTurno?,
    val diaReal: DiaReal? = null,
    val tipoTurnoChip: TipoTurno? = null,
    /**
     * A hora de entrada que a célula mostra por baixo do chip ("12:00"), ou null nos dias que não
     * levam segunda linha (fase 5, ronda 8).
     *
     * Vem calculada daqui, e não do ecrã, por uma razão só: a categoria do tipo guardado no registo
     * real (`DiaReal.tipoTurnoId`) resolve-se no mapa de tipos, que o `EscalaScreen` não tem. A
     * regra em si é pura e vive no domínio ([horaDeEntradaNaCelula]) — o ViewModel limita-se a
     * passar-lhe o tipo do chip, o registo real, a ausência efetiva e essa categoria. É a categoria
     * do **chip** que decide se o dia leva hora (ronda 10): o dia 12 de dezembro, que a escala dava
     * como folga e o registo real como CC, mostra a hora do registo.
     */
    val horaDeEntrada: String? = null
) {
    val ausencia: Ausencia? get() = ausenciaBruta
}

enum class FonteEstatistica { PROJECAO, PLANEJAMENTO }

data class EstatisticasMes(
    val numTurnos: Int,
    val numFolgas: Int,
    val numAusencias: Int,
    val totalMinutosTrabalho: Int,
    val fonte: FonteEstatistica = FonteEstatistica.PROJECAO
)

data class EscalaUiState(
    val anoMesAtual: YearMonth = YearMonth.now(),
    val diasGrelha: List<DiaMesEscala> = emptyList(),
    val estatisticas: EstatisticasMes = EstatisticasMes(0, 0, 0, 0),
    val temEscalaAplicada: Boolean = false,
    /** Modo de escala do contrato (Fase 19): decide a mensagem do estado vazio. */
    val tipoEscala: String = TIPO_ESCALA_ROTACAO
)

/**
 * O que o modo de seleção da Escala precisa para contar e marcar dias.
 *
 * Existe à parte do [EscalaUiState] porque não é do mês visível: a seleção atravessa meses e
 * anos (umas férias de Natal), e a projeção tem de valer para qualquer dia escolhido, não só
 * para os 42 da grelha. Os três fluxos já estavam ligados neste ViewModel — é a mesma fonte.
 */
data class ContextoDeMarcacao(
    val aplicacoes: List<AplicacaoVigente> = emptyList(),
    val tiposTurno: List<TipoTurno> = emptyList(),
    val ausencias: List<Ausencia> = emptyList()
)

/** Como acabou um lote de ausências marcado de uma vez. */
sealed interface ResultadoMarcacao {
    /** [ids] são as ausências criadas, pela ordem dos troços: o "Desfazer" apaga-as por eles. */
    data class Sucesso(val ids: List<Long>) : ResultadoMarcacao

    /** Nada ficou gravado — o que já tinha entrado neste lote foi apagado antes de chegar aqui. */
    data object Falha : ResultadoMarcacao
}

class EscalaViewModel(
    private val rotacaoRepository: RotacaoRepository,
    private val tipoTurnoRepository: TipoTurnoRepository,
    private val ausenciaRepository: AusenciaRepository,
    private val diaRealRepository: DiaRealRepository,
    private val planejamentoMesRepository: PlanejamentoMesRepository,
    private val municipioRepository: MunicipioRepository,
    private val contratoRepository: ContratoRepository
) : ViewModel() {

    private val _anoMesAtual = MutableStateFlow(YearMonth.now())
    val anoMesAtual: StateFlow<YearMonth> = _anoMesAtual.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val planejamentoDoMes: StateFlow<PlanejamentoMes?> = _anoMesAtual
        .flatMapLatest { mes ->
            planejamentoMesRepository.observarPorMes("%04d-%02d".format(mes.year, mes.monthValue))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val aplicacoesVigentes: StateFlow<List<AplicacaoVigente>> =
        rotacaoRepository.observarTodasAplicacoes()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val tiposTurno: StateFlow<List<TipoTurno>> =
        tipoTurnoRepository.observarTodos()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val ausencias: StateFlow<List<Ausencia>> =
        ausenciaRepository.observarTodas()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val diasReais: StateFlow<List<DiaReal>> =
        diaRealRepository.observarTodos()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Contrato: traz o modo de escala (Fase 19) e o município dos feriados (12b). */
    private val contratoAtual: StateFlow<ContratoUtilizador?> =
        contratoRepository.observar()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val uiState: StateFlow<EscalaUiState> = combine(
        combine(_anoMesAtual, planejamentoDoMes) { mes, plan -> mes to plan },
        aplicacoesVigentes,
        tiposTurno,
        ausencias,
        // Fase 19: o contrato entra aninhado com os dias reais — o combine externo já usa as
        // cinco fontes que a API oferece sem varargs.
        combine(diasReais, contratoAtual) { dias, contrato -> dias to contrato }
    ) { (mes, planejamento), aplicacoes, tipos, listaAusencias, (listaDiasReais, contrato) ->
        val tipoEscala = contrato?.tipoEscala ?: TIPO_ESCALA_ROTACAO
        val mapaTipos = tipos.associateBy { it.id }
        val categoriasPorTipo = tipos.associate { it.id to it.categoria }

        val primeiroDiaMes = mes.atDay(1)
        val offsetSegunda = (primeiroDiaMes.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
        val inicioGrelha = primeiroDiaMes.minusDays(offsetSegunda.toLong())

        val ultimoDiaMes = mes.atEndOfMonth()
        val offsetDomingo = (DayOfWeek.SUNDAY.value - ultimoDiaMes.dayOfWeek.value + 7) % 7
        val fimGrelha = ultimoDiaMes.plusDays(offsetDomingo.toLong())

        val hoje = LocalDate.now()

        // Feriados de todos os anos que a grelha atravessa: nacionais + o municipal do contrato
        // (Fase 12b). A grelha mostra os dias do mês anterior e do seguinte, por isso em dezembro
        // chega a janeiro e em janeiro vem de dezembro — com os feriados do ano visível só, o 1 de
        // janeiro aparecia sem o destaque de feriado na grelha de dezembro. A união vive em
        // feriadosParaIntervalo (domínio), testável à parte.
        // O município e o contrato são fixos — buscá-los por mês visível é barato.
        val feriadoDoMunicipio = contrato?.municipioId
            ?.let { municipioRepository.obterPorId(it) }
        val feriadosDaGrelha = feriadosParaIntervalo(
            inicio = inicioGrelha,
            fim = fimGrelha,
            municipioFeriadoDia = feriadoDoMunicipio?.feriadoDia ?: 0,
            municipioFeriadoMes = feriadoDoMunicipio?.feriadoMes ?: 0
        )

        val diasProjetados = diasProjetadosPara(
            tipoEscala = tipoEscala,
            diasReais = listaDiasReais,
            deEpochDay = inicioGrelha.toEpochDay(),
            ateEpochDay = fimGrelha.toEpochDay(),
            aplicacoes = aplicacoes
        )

        val diasComEstado = aplicarAusencias(diasProjetados, listaAusencias, categoriasPorTipo, listaDiasReais)
        val mapaComEstado = diasComEstado.associateBy { it.epochDay }

        val listaDiasGrelha = mutableListOf<DiaMesEscala>()
        var curr = inicioGrelha
        while (!curr.isAfter(fimGrelha)) {
            val estado = mapaComEstado[curr.toEpochDay()]
            val tipoProjetado = estado?.tipoTurnoProjetadoId?.let { mapaTipos[it] }
            val tipoEfetivo = estado?.tipoTurnoEfetivoId?.let { mapaTipos[it] }
            val ausenciaBruta = estado?.ausenciaBruta
            val ausenciaEfetiva = estado?.ausenciaEfetiva
            val diaReal = estado?.diaReal
            // Fase 19: no modo PDF o dia_real guarda só horas e posto (o tipo é null), por isso o
            // chip deriva-se das horas do PDF; o texto continua a ser o posto (EscalaScreen).
            // O tipo do chip está em tipoDoChip (domínio, testável à parte): uma ausência efetiva
            // (Férias, Baixa, Folga) manda sobre o turno do PDF — é o dia que o utilizador vê.
            //
            // Fase 29: os dias do PDF editados pelo utilizador (a linha passou a MANUAL mas guarda
            // o previsto, [veioDoPdf]) continuam na grelha e mostram o tipo do próprio registo —
            // é o turno que ele diz ter trabalhado. Sem tipo no registo, deriva-se das horas
            // reais, como se fazia com os dias importados; o previsto só serve de régua ao
            // estimador, nunca ao chip (uma folga do PDF trabalhada mostra o turno que se fez).
            val tipoChip = estado?.let { tipoDoChip(it, tipoEscala, tipos) }

            // Fase 5, rondas 8 e 10 — a hora da célula: a do registo real quando ele tem horas (é a
            // mesma que o cartão "Registo real" do Detalhe mostra), senão a do turno do chip (a do
            // cartão "Horário"). A categoria que decide se o dia leva hora é a do chip: numa troca
            // de folga o chip mostra o turno que o utilizador registou e o tipo efetivo continua a
            // ser a folga da escala. A categoria do registo real só se conhece aqui, no mapa.
            val horaDeEntrada = horaDeEntradaNaCelula(
                tipoChip = tipoChip,
                diaReal = diaReal,
                ausenciaEfetiva = ausenciaEfetiva,
                categoriaDoRegistoReal = diaReal?.tipoTurnoId?.let { mapaTipos[it]?.categoria }
            )

            listaDiasGrelha.add(
                DiaMesEscala(
                    data = curr,
                    pertenceAoMesAtual = curr.year == mes.year && curr.month == mes.month,
                    ehHoje = curr == hoje,
                    ehFeriado = curr.toEpochDay() in feriadosDaGrelha,
                    tipoTurnoProjetado = tipoProjetado,
                    ausenciaBruta = ausenciaBruta,
                    ausenciaEfetiva = ausenciaEfetiva,
                    tipoTurnoEfetivo = tipoEfetivo,
                    diaReal = diaReal,
                    tipoTurnoChip = tipoChip,
                    horaDeEntrada = horaDeEntrada
                )
            )
            curr = curr.plusDays(1)
        }

        val diasDoMesAtual = listaDiasGrelha.filter { it.pertenceAoMesAtual }

        val totalMinutos = diasDoMesAtual.sumOf { dia ->
            // A conta de cada dia vive em minutosDoDiaNaEscala (domínio), testável à parte: aqui só
            // se soma. Com a regra dentro do ViewModel, uma ausência marcada num dia que já era
            // folga somava 8h ao total do rodapé.
            minutosDoDiaNaEscala(
                categoriaAusenciaEfetiva = dia.ausenciaEfetiva?.tipoTurnoId?.let { categoriasPorTipo[it] },
                tipoProjetado = dia.tipoTurnoProjetado,
                tipoEfetivo = dia.tipoTurnoEfetivo,
                diaReal = dia.diaReal
            )
        }

        // Ronda 10 — o painel conta pelo tipo do CHIP, o mesmo que o calendário desenha: uma troca
        // de folga (Folga a 10 e o dia 12, que era folga na escala, registado como CC) punha o chip
        // CC no dia 12 e ele contava como Folga. A conta vive em contarTurnosEFolgas (domínio); o
        // número de ausências e o total de horas não mudam.
        val contagem = contarTurnosEFolgas(
            diasDoMesAtual.map { dia -> DiaDaContagem(dia.tipoTurnoChip, dia.ausenciaEfetiva) }
        )

        val numAusencias = diasDoMesAtual.count { it.ausenciaEfetiva != null }

        val fonte = if (planejamento != null) FonteEstatistica.PLANEJAMENTO else FonteEstatistica.PROJECAO

        EscalaUiState(
            anoMesAtual = mes,
            diasGrelha = listaDiasGrelha,
            estatisticas = EstatisticasMes(
                numTurnos = contagem.numTurnos,
                numFolgas = contagem.numFolgas,
                numAusencias = numAusencias,
                totalMinutosTrabalho = totalMinutos,
                fonte = fonte
            ),
            temEscalaAplicada = temEscalaAplicada(tipoEscala, listaDiasReais, aplicacoes, mes),
            tipoEscala = tipoEscala
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EscalaUiState())

    /**
     * O contexto do modo de seleção: a projeção, o catálogo e as ausências que já existem.
     * Vem dos mesmos fluxos que alimentam a grelha, para o painel contar o mesmo que o
     * calendário mostra.
     */
    val contextoDeMarcacao: StateFlow<ContextoDeMarcacao> = combine(
        aplicacoesVigentes,
        tiposTurno,
        ausencias
    ) { aplicacoes, tipos, listaAusencias ->
        ContextoDeMarcacao(
            aplicacoes = aplicacoes,
            tiposTurno = tipos,
            ausencias = listaAusencias
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ContextoDeMarcacao())

    fun mesAnterior() {
        _anoMesAtual.update { it.minusMonths(1) }
    }

    fun mesSeguinte() {
        _anoMesAtual.update { it.plusMonths(1) }
    }

    fun irParaHoje() {
        _anoMesAtual.value = YearMonth.now()
    }

    fun removerAusencia(ausenciaId: Long, onConcluido: () -> Unit = {}) {
        viewModelScope.launch {
            ausenciaRepository.apagar(ausenciaId)
            onConcluido()
        }
    }

    /**
     * Marca uma ausência por cada troço de dias seguidos (férias ou baixa em lote).
     *
     * Grava pela mesma porta do editor de ausências ([AusenciaRepository.salvar]), com a nota
     * vazia: o modo de seleção não pede nota. Os troços já vêm sem os dias que tinham ausência,
     * por isso aqui não há fusão com registos antigos.
     *
     * Se um troço falhar, apaga os que já entraram nesta operação: um lote gravado a meio
     * deixaria o utilizador com dias marcados e a mensagem de erro, sem saber quais. Devolve em
     * [onConcluido] os ids criados, que é o que o "Desfazer" precisa de ter à mão.
     */
    fun marcarAusencias(
        tipoTurnoId: Long,
        trocos: List<Troco>,
        onConcluido: (ResultadoMarcacao) -> Unit = {}
    ) {
        if (trocos.isEmpty()) {
            onConcluido(ResultadoMarcacao.Falha)
            return
        }
        viewModelScope.launch {
            val criadas = mutableListOf<Long>()
            try {
                trocos.forEach { troco ->
                    val id = ausenciaRepository.salvar(
                        Ausencia(
                            tipoTurnoId = tipoTurnoId,
                            dataInicio = troco.dataInicio,
                            dataFim = troco.dataFim,
                            nota = null
                        )
                    )
                    criadas.add(id)
                }
                onConcluido(ResultadoMarcacao.Sucesso(criadas))
            } catch (_: Exception) {
                criadas.forEach { id -> runCatching { ausenciaRepository.apagar(id) } }
                onConcluido(ResultadoMarcacao.Falha)
            }
        }
    }

    /**
     * Desfaz um lote: apaga exatamente as ausências que a operação criou.
     *
     * Não há nada a repor nos dias — os turnos nunca foram apagados, a substituição é feita a
     * cada leitura por [aplicarAusencias]. Apagar a ausência devolve o dia ao que a escala dizia.
     */
    fun apagarAusencias(ausenciaIds: List<Long>, onConcluido: () -> Unit = {}) {
        if (ausenciaIds.isEmpty()) {
            onConcluido()
            return
        }
        viewModelScope.launch {
            ausenciaIds.forEach { id -> runCatching { ausenciaRepository.apagar(id) } }
            onConcluido()
        }
    }

    class Factory(
        private val rotacaoRepository: RotacaoRepository,
        private val tipoTurnoRepository: TipoTurnoRepository,
        private val ausenciaRepository: AusenciaRepository,
        private val diaRealRepository: DiaRealRepository,
        private val planejamentoMesRepository: PlanejamentoMesRepository,
        private val municipioRepository: MunicipioRepository,
        private val contratoRepository: ContratoRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EscalaViewModel(
                rotacaoRepository,
                tipoTurnoRepository,
                ausenciaRepository,
                diaRealRepository,
                planejamentoMesRepository,
                municipioRepository,
                contratoRepository
            ) as T
        }
    }
}
