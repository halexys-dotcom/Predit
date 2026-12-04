package pt.haconnect.predit.ui.importacao

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.haconnect.predit.data.pdf.extrairPalavrasPdf
import pt.haconnect.predit.data.pdf.extrairTextoPdf
import pt.haconnect.predit.data.prefs.CodigosAusenciaStore
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.PlanejamentoMesRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_ROTACAO
import pt.haconnect.predit.domain.calc.diasProjetadosPara
import pt.haconnect.predit.domain.importacao.AcaoImportacaoDia
import pt.haconnect.predit.domain.importacao.BYTES_DO_TIPO_FICHEIRO
import pt.haconnect.predit.domain.importacao.CODIGO_SEM_HORARIO
import pt.haconnect.predit.domain.importacao.DestinoCodigo
import pt.haconnect.predit.domain.importacao.DiaRevisao
import pt.haconnect.predit.domain.importacao.LeitorMhtml
import pt.haconnect.predit.domain.importacao.TipoFicheiro
import pt.haconnect.predit.domain.importacao.detetarTipoFicheiro
import pt.haconnect.predit.domain.importacao.LeituraPortal
import pt.haconnect.predit.domain.importacao.PlanoImportado
import pt.haconnect.predit.domain.importacao.decidirImportacaoDia
import pt.haconnect.predit.domain.importacao.decidirImportacaoPortalDia
import pt.haconnect.predit.domain.importacao.diaManualComPrevistoDoPdf
import pt.haconnect.predit.domain.importacao.diaRealDaImportacao
import pt.haconnect.predit.domain.importacao.diasNoMes
import pt.haconnect.predit.domain.importacao.entraPorOmissao
import pt.haconnect.predit.domain.importacao.lerPlanetePocket
import pt.haconnect.predit.domain.importacao.lerPdfPlanete
import pt.haconnect.predit.domain.importacao.lerPortalIcts
import pt.haconnect.predit.domain.importacao.lerTabelaPdf
import pt.haconnect.predit.domain.importacao.parsePdfPlanner
import pt.haconnect.predit.domain.importacao.planoDaRevisao
import pt.haconnect.predit.domain.importacao.previsaoDoDia
import pt.haconnect.predit.domain.importacao.revisaoDoPortal
import pt.haconnect.predit.domain.importacao.temCabecalhoPlanete
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.PlanejamentoMes
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.ui.notificacoes.AgendadorAvisos
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Abaixo disto um PDF não tem camada de texto utilizável.
 *
 * Um PDF de imagem (captura impressa para PDF) não dá texto nenhum; um PDF com uma dúzia de
 * caracteres de rodapé não dá plano nenhum. Vinte caracteres é o que um cabeçalho de plano tem de
 * ter para valer a pena tentar o caminho do texto.
 */
private const val MIN_CARACTERES_DE_TEXTO = 20

/**
 * O tamanho máximo de um `.mht` aceite.
 *
 * A página da escala guarda as imagens do portal em base64 dentro do próprio ficheiro e ocupa
 * alguns MB; dez chegam e sobram. Um ficheiro maior do que isto não é a página — e lê-lo todo para
 * memória seria a maneira mais fácil de a app morrer sem explicação.
 */
private const val LIMITE_BYTES_MHT = 10 * 1024 * 1024

/**
 * O que o utilizador lê quando o ficheiro escolhido não serve em nenhum dos dois caminhos.
 *
 * O seletor é único e não filtra tipos, por isso uma fotografia, um `.docx` ou um `.zip` chegam
 * cá. Quem os recusa é o leitor da página, com a frase dele; ao utilizador diz-se o que ele tem de
 * fazer e que ficheiros a app aceita. A frase do leitor não se toca — a tradução faz-se aqui.
 */
private const val MENSAGEM_FICHEIRO_DESCONHECIDO =
    "Este ficheiro não é um PDF nem uma página guardada (.mht). Escolhe outro."

/**
 * A recusa do leitor da página para um ficheiro que não é uma página guardada.
 *
 * Espelha a mensagem de `LeitorMhtml.html`; é por ela que se reconhece o caso e se troca pela
 * [MENSAGEM_FICHEIRO_DESCONHECIDO]. Se a frase do leitor mudar, a comparação deixa de casar e o
 * utilizador vê a frase dele — que continua a ser verdade, só não diz que ficheiros a app aceita.
 */
private const val MENSAGEM_NAO_E_PAGINA_GUARDADA = "o ficheiro não é uma página guardada"

/**
 * O que o utilizador lê quando o ficheiro é uma página guardada mas a escala não sai de lá.
 *
 * Duas frases do leitor levam aqui — "o formato do portal mudou" e "não encontrei a página da
 * escala" —, porque nenhuma diz o que ele pode fazer. A frase nova diz o que confirmar e o que
 * significa insistir: com um `.mht` que não é a escala, o problema é o ficheiro; se for a escala
 * certa, então o formato pode ter mudado.
 */
private const val MENSAGEM_ESCALA_NAO_LIDA =
    "Não consegui ler a escala deste ficheiro. Confirma que é a escala do mês (PDF ou página " +
        "guardada). Se for e continuar a falhar, o formato pode ter mudado."

/**
 * Espelham as frases de `LeitorPortalIcts` e de `LeitorMhtml`; é por elas que se reconhece o caso e
 * se troca pela [MENSAGEM_ESCALA_NAO_LIDA]. Se a frase do leitor mudar, a comparação deixa de casar
 * e o utilizador vê a frase dele — que continua a ser verdade, só não diz o que fazer.
 */
private const val MENSAGEM_FORMATO_DO_PORTAL_MUDOU = "o formato do portal mudou"
private const val MENSAGEM_NAO_ENCONTREI_A_ESCALA = "não encontrei a página da escala"

/** De onde veio o plano que está no ecrã. Decide a mensagem de erro e a regra de substituição. */
enum class ModoImportacao { NENHUM, PDF, PORTAL }

data class SubstituicaoAviso(
    val data: LocalDate,
    val mensagem: String
)

data class ImportacaoUiState(
    val aCarregar: Boolean = false,
    val modo: ModoImportacao = ModoImportacao.NENHUM,
    val nomeFicheiro: String? = null,
    /**
     * O que o botão de importar vai gravar. O PDF e a página do portal chegam aqui pelo mesmo
     * caminho: [PlanoImportado] é o plano da importação, independentemente de onde veio.
     */
    val plano: PlanoImportado? = null,
    /**
     * Os tipos de turno do utilizador, lidos ao mesmo tempo que o plano. Servem o fallback do
     * posto: um dia que o plano não identifica mostra o tipo cujas horas são as dele —
     * `12:00-20:00` só vira "Tarde 8h" se o utilizador tiver um tipo com essas horas.
     */
    val tiposTurno: List<TipoTurno> = emptyList(),
    val avisosSubstituicao: List<SubstituicaoAviso> = emptyList(),
    /** As linhas do ecrã de revisão. Vazio no caminho do PDF. */
    val revisao: List<DiaRevisao> = emptyList(),
    /** Os avisos da leitura da página (semanas que não se conseguiram ler). */
    val avisosPortal: List<String> = emptyList(),
    /** O filtro "Mostrar só a partir de hoje", ligado por omissão. */
    val soAPartirDeHoje: Boolean = true,
    /** O código cujo seletor está aberto, se algum. */
    val codigoAEscolher: String? = null,
    /**
     * O dia do código que está aberto no seletor.
     *
     * Um dia sem horário ([CODIGO_SEM_HORARIO]) não tem um código do portal, só a data: a resposta
     * vale para **este** dia e não pode ser aplicada aos outros dias sem horário do ficheiro.
     */
    val diaAEscolher: Long? = null,
    /** Há dias marcados com registo do utilizador: perguntar antes de os substituir. */
    val pedirConfirmacaoManual: Boolean = false,
    /** O dia de hoje em epochDay: a fronteira dos dias que vêm desmarcados. */
    val hoje: Long = LocalDate.now().toEpochDay(),
    val importadoComSucesso: Boolean = false,
    val mensagemSucesso: String? = null,
    val erro: String? = null
) {
    /** O que a lista mostra: com o filtro ligado, só de hoje para a frente. */
    val diasVisiveis: List<DiaRevisao>
        get() = if (soAPartirDeHoje) revisao.filter { it.epochDay >= hoje } else revisao

    /** Os dias que vão ser gravados. */
    val numDiasMarcados: Int get() = revisao.count { it.incluido }

    /** Os dias marcados que já têm um registo do utilizador (só esses pedem confirmação). */
    val diasManuais: List<LocalDate>
        get() = revisao.filter { it.incluido && it.temRegistoManual }.map { it.dia.data }
}

/**
 * A importação da escala, pelos dois caminhos que a empresa dá: a página do portal guardada no
 * telemóvel (`.mht`) e os PDFs antigos do planeador.
 *
 * O `ViewModel` não recebe o `Context` de quem o chama: os ficheiros são lidos pelo
 * `ContentResolver` da `Application` ([getApplication]), no IO, e nunca com o conteúdo no log — o
 * que se lê aqui é a escala de uma pessoa.
 */
class ImportacaoViewModel(
    application: Application,
    private val diaRealRepository: DiaRealRepository,
    private val planejamentoMesRepository: PlanejamentoMesRepository,
    private val tipoTurnoRepository: TipoTurnoRepository,
    private val ausenciaRepository: AusenciaRepository,
    private val rotacaoRepository: RotacaoRepository,
    private val contratoRepository: ContratoRepository,
    private val codigosStore: CodigosAusenciaStore
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ImportacaoUiState())
    val uiState: StateFlow<ImportacaoUiState> = _uiState.asStateFlow()

    /**
     * O ficheiro escolhido no seletor único do ecrã.
     *
     * Há um seletor só, que aceita todos os tipos de ficheiro: o `.mht` não tem um MIME em que se
     * possa confiar (cada gestor de ficheiros identifica-o à sua maneira) e um filtro deixava-o
     * invisível em alguns telemóveis. O tipo decide-se pelos primeiros bytes — [detetarTipoFicheiro]
     * — e o caminho de leitura é o de sempre: [selecionarPdf] ou [selecionarPortal]. Nada muda nos
     * leitores, incluindo as mensagens de erro: um ficheiro que não serve cai no leitor da página e
     * recebe a explicação dele.
     */
    fun escolherFicheiro(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(aCarregar = true, erro = null) }

            val inicio = try {
                withContext(Dispatchers.IO) { lerInicio(uri, BYTES_DO_TIPO_FICHEIRO) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aCarregar = false,
                        erro = "Não consegui abrir o ficheiro. Escolhe-o outra vez."
                    )
                }
                return@launch
            }

            when (detetarTipoFicheiro(inicio)) {
                TipoFicheiro.PDF -> selecionarPdf(uri)
                TipoFicheiro.PAGINA_PORTAL -> selecionarPortal(uri)
            }
        }
    }

    /**
     * Lê a página do portal escolhida e deixa a revisão no estado.
     *
     * `LeitorMhtml.html(bytes)` tira o HTML do `.mht` e `lerPortalIcts(html)` lê a tabela da
     * escala. Os dois falham com uma mensagem em português — ficheiro que não é uma página
     * guardada, página sem a escala, formato que mudou — e é [mensagemDoLeitor] que a traduz para o
     * que o utilizador lê: nunca uma lista vazia sem explicação.
     */
    fun selecionarPortal(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aCarregar = true,
                    modo = ModoImportacao.PORTAL,
                    erro = null,
                    plano = null,
                    nomeFicheiro = null,
                    revisao = emptyList(),
                    avisosPortal = emptyList(),
                    avisosSubstituicao = emptyList(),
                    codigoAEscolher = null,
                    diaAEscolher = null
                )
            }
            try {
                val nome = obterNomeFicheiro(uri, "Escala.mht")
                val bytes = lerBytes(uri)

                // O parsing é CPU puro (Jsoup) e não pode travar a thread principal. O conteúdo do
                // ficheiro não vai para o log em nenhum caminho.
                val html = withContext(Dispatchers.Default) { LeitorMhtml.html(bytes) }
                // A página nova (Planete Pocket, um calendário) ou a antiga `mon-planning` (tabela).
                val leitura = withContext(Dispatchers.Default) {
                    lerPlanetePocket(html) ?: lerPortalIcts(html)
                }
                mostrarRevisao(nome, leitura)
            } catch (e: Exception) {
                _uiState.update { it.copy(aCarregar = false, erro = mensagemDoLeitor(e)) }
            }
        }
    }

    /** Deixa no estado a revisão de uma escala lida no formato do portal (página ou PDF em tabela). */
    private suspend fun mostrarRevisao(nome: String, leitura: LeituraPortal) {
        val tipos = tipoTurnoRepository.obterTodos()
        val hoje = LocalDate.now().toEpochDay()
        val revisao = montarRevisao(leitura, tipos, hoje)

        // Um dia que o ficheiro não identificou (só a duração) não pode ser importado sem resposta:
        // o seletor abre-se no primeiro desses dias que a lista está a mostrar.
        val semHorario = primeiroDiaSemHorario(revisao, _uiState.value.soAPartirDeHoje, hoje)

        _uiState.update {
            it.copy(
                aCarregar = false,
                modo = ModoImportacao.PORTAL,
                nomeFicheiro = nome,
                tiposTurno = tipos,
                revisao = revisao,
                avisosPortal = leitura.avisos,
                plano = planoDaRevisao(revisao, tipos),
                hoje = hoje,
                codigoAEscolher = semHorario?.dia?.codigo,
                diaAEscolher = semHorario?.epochDay
            )
        }
    }

    /**
     * O primeiro dia sem horário por responder.
     *
     * Só conta com os dias que a lista está a mostrar: abrir o seletor para um dia escondido pelo
     * filtro "Mostrar só a partir de hoje" era pedir uma resposta a uma linha que não se vê.
     */
    private fun primeiroDiaSemHorario(
        revisao: List<DiaRevisao>,
        soAPartirDeHoje: Boolean,
        hoje: Long
    ): DiaRevisao? = revisao.firstOrNull { linha ->
        linha.dia.codigo == CODIGO_SEM_HORARIO &&
            linha.escolha == null &&
            (!soAPartirDeHoje || linha.epochDay >= hoje)
    }

    /**
     * Lê o PDF escolhido e deixa o plano no estado.
     *
     * É o caminho dos planeamentos exportados pelo planeador: os glifos do PDF, sem adivinhar nada.
     * Um PDF sem texto utilizável não é um plano — e um PDF de imagem, que antes se lia por OCR,
     * agora não se lê: a mensagem manda o utilizador para a página do portal.
     */
    fun selecionarPdf(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aCarregar = true,
                    modo = ModoImportacao.PDF,
                    erro = null,
                    plano = null,
                    nomeFicheiro = null,
                    revisao = emptyList(),
                    avisosPortal = emptyList(),
                    avisosSubstituicao = emptyList(),
                    // Um seletor aberto da importação anterior não sobrevive a um ficheiro novo.
                    codigoAEscolher = null,
                    diaAEscolher = null
                )
            }
            try {
                val nome = obterNomeFicheiro(uri, "Horario.pdf")

                // A escala do Planete Online (11 colunas, uma linha por dia) lê-se pelas posições
                // das palavras: é o que atravessa o francês/A4 e o inglês/Letter. Sem o cabeçalho de
                // 11 colunas não é esta tabela, e o PDF segue os leitores de sempre.
                val palavras = extrairPalavrasPdf(uri, getApplication())
                if (temCabecalhoPlanete(palavras)) {
                    val leitura = withContext(Dispatchers.Default) { lerPdfPlanete(palavras) }
                    if (leitura != null) {
                        mostrarRevisao(nome, leitura)
                        return@launch
                    }
                }

                val texto = extrairTextoPdf(uri, getApplication())

                if (texto.count { !it.isWhitespace() } < MIN_CARACTERES_DE_TEXTO) {
                    _uiState.update {
                        it.copy(
                            aCarregar = false,
                            erro = "Este PDF não tem texto. Usa a página do portal (.mht)."
                        )
                    }
                    return@launch
                }

                // Um PDF de tabela que o leitor novo não reconheceu (outro cabeçalho) ainda pode ser
                // a tabela antiga: segue pela revisão do portal, que tem folgas e códigos como a
                // página. Os PDFs em lista vertical (`01-Julho 13:00 21:00`) continuam no parser de
                // sempre.
                val tabela = withContext(Dispatchers.Default) { lerTabelaPdf(texto) }
                if (tabela != null) {
                    mostrarRevisao(nome, tabela)
                    return@launch
                }

                val plano = parsePdfPlanner(texto, nome)
                val tipos = tipoTurnoRepository.obterTodos()

                _uiState.update {
                    it.copy(
                        aCarregar = false,
                        nomeFicheiro = nome,
                        plano = plano,
                        tiposTurno = tipos,
                        avisosSubstituicao = avisosDeSubstituicao(plano)
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aCarregar = false,
                        erro = "Erro ao processar o ficheiro: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    /** Marca ou desmarca um dia da revisão. */
    fun alternarDia(epochDay: Long) {
        _uiState.update { estado ->
            val revisao = estado.revisao.map { linha ->
                if (linha.epochDay == epochDay) linha.copy(incluido = !linha.incluido) else linha
            }
            atualizarPlano(estado.copy(revisao = revisao))
        }
    }

    /**
     * O filtro dos dias passados.
     *
     * Só muda o que a lista mostra: os dias passados ficam na revisão (desmarcados) e continuam a
     * poder ser marcados à mão.
     */
    fun definirFiltroHoje(mostrarSoAPartirDeHoje: Boolean) {
        _uiState.update { it.copy(soAPartirDeHoje = mostrarSoAPartirDeHoje) }
    }

    /** Abre o seletor "O código FFERIAS corresponde a…" para o dia indicado. */
    fun abrirEscolhaCodigo(codigo: String, epochDay: Long) {
        _uiState.update { it.copy(codigoAEscolher = codigo, diaAEscolher = epochDay) }
    }

    fun fecharEscolhaCodigo() {
        _uiState.update { it.copy(codigoAEscolher = null, diaAEscolher = null) }
    }

    /**
     * A correspondência escolhida para um código.
     *
     * Aplica-se a todos os dias com esse código (o FFERIAS do mês inteiro é a mesma coisa), marca-os
     * por omissão — um código sem correspondência fica desmarcado — e fica guardada no DataStore,
     * para a importação seguinte não voltar a perguntar.
     *
     * Um dia sem horário ([CODIGO_SEM_HORARIO]) é a exceção: não tem código nenhum do portal, só a
     * duração, e o dia seguinte sem horário pode ser outra coisa. A resposta vale só para o dia que
     * estava aberto, não se guarda no DataStore, e o seletor passa ao dia seguinte por responder.
     */
    fun escolherDestino(codigo: String, destino: DestinoCodigo) {
        val diaAberto = _uiState.value.diaAEscolher
        val semHorario = codigo == CODIGO_SEM_HORARIO
        _uiState.update { estado ->
            val revisao = estado.revisao.map { linha ->
                val eODia = if (semHorario) {
                    linha.epochDay == diaAberto && linha.dia.codigo == codigo
                } else {
                    linha.dia.codigo == codigo
                }
                if (!eODia) return@map linha
                linha.copy(
                    escolha = destino,
                    // Um dia passado que o utilizador já tinha marcado à mão fica marcado.
                    incluido = if (linha.epochDay < estado.hoje) {
                        linha.incluido
                    } else {
                        entraPorOmissao(linha.dia, destino, estado.hoje)
                    }
                )
            }
            val seguinte = if (semHorario) {
                primeiroDiaSemHorario(revisao, estado.soAPartirDeHoje, estado.hoje)
            } else {
                null
            }
            atualizarPlano(
                estado.copy(
                    revisao = revisao,
                    codigoAEscolher = seguinte?.dia?.codigo,
                    diaAEscolher = seguinte?.epochDay
                )
            )
        }

        // O dia sem horário não tem um código com significado: a resposta não serve para a
        // importação seguinte, que tem de voltar a perguntar.
        if (!semHorario) {
            viewModelScope.launch { codigosStore.guardar(codigo, destino) }
        }
    }

    /**
     * O botão "Importar N dias".
     *
     * Nada é gravado sem ele. Se algum dia marcado já tiver um registo do utilizador, o ecrã
     * pergunta primeiro ([ImportacaoUiState.pedirConfirmacaoManual]); a confirmação chama
     * [importarSubstituindoManuais].
     */
    fun importar(onConcluido: (Int) -> Unit) {
        if (_uiState.value.diasManuais.isNotEmpty()) {
            _uiState.update { it.copy(pedirConfirmacaoManual = true) }
            return
        }
        gravar(substituirManuais = false, onConcluido = onConcluido)
    }

    /** O utilizador confirmou: os dias dele são substituídos pela escala nova. */
    fun importarSubstituindoManuais(onConcluido: (Int) -> Unit) {
        _uiState.update { it.copy(pedirConfirmacaoManual = false) }
        gravar(substituirManuais = true, onConcluido = onConcluido)
    }

    fun cancelarConfirmacaoManual() {
        _uiState.update { it.copy(pedirConfirmacaoManual = false) }
    }

    /**
     * Grava o plano revisto.
     *
     * - Um turno ou uma folga vão para o `dia_real` com a origem da escala da empresa (`PDF` — é o
     *   valor que a grelha e o estimador usam para reconhecer um dia da escala), pelo que uma
     *   reimportação **substitui** o que lá estava, sem perguntar: é a escala mais recente.
     * - Uma ausência (`FFERIAS` → Férias) vai para a tabela das ausências; o `dia_real` do dia, se
     *   existia, é apagado. Um dia de zero horas no `dia_real` contaria como folga no recibo, e as
     *   férias não são folgas.
     * - Um dia do utilizador só é substituído com [substituirManuais] — a confirmação do ecrã.
     */
    private fun gravar(substituirManuais: Boolean, onConcluido: (Int) -> Unit) {
        val estado = _uiState.value
        val plano = estado.plano
        val mesRef = plano?.mesReferencia

        if (plano == null || mesRef == null || plano.dias.isEmpty()) {
            _uiState.update {
                it.copy(
                    pedirConfirmacaoManual = false,
                    erro = "Não há dias marcados para importar."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(aCarregar = true, pedirConfirmacaoManual = false) }

            try {
                // A janela é a dos dias do plano, não a do mês: um plano de dezembro abre com a
                // última semana de novembro, e esses dias também podem já existir na base de dados.
                val de = plano.dias.minOf { it.epochDay }
                val ate = plano.dias.maxOf { it.epochDay }
                val existentesMap = diaRealRepository.obterNoIntervalo(de, ate)
                    .associateBy { it.data }

                var contagemImportados = 0
                var contagemManuaisPreservados = 0

                for (diaImp in plano.dias) {
                    val existente = existentesMap[diaImp.epochDay]
                    val acao = acaoDoDia(estado.modo, existente, substituirManuais)

                    val tipoAusencia = diaImp.tipoAusenciaId
                    if (tipoAusencia != null) {
                        // A ausência substitui o dia: a linha do dia_real sai, porque um dia de zero
                        // horas contaria como folga no recibo. Um registo do utilizador só sai com a
                        // confirmação do ecrã — sem ela o dia dele fica intacto e a ausência não
                        // entra, que é a regra de sempre: uma importação nunca perde trabalho feito.
                        if (acao == AcaoImportacaoDia.MANTER_MANUAL) {
                            contagemManuaisPreservados++
                            continue
                        }
                        guardarAusencia(tipoAusencia, diaImp.epochDay)
                        if (existente != null) diaRealRepository.apagar(existente.id)
                        contagemImportados++
                        continue
                    }

                    when (acao) {
                        AcaoImportacaoDia.INSERIR, AcaoImportacaoDia.ATUALIZAR -> {
                            // Fase 29: grava as horas da escala também nas colunas previstas.
                            // A página do portal não tem postos: o posto que o dia já tinha fica,
                            // desde que seja o mesmo turno (ver `postoQueSobrevive`).
                            diaRealRepository.guardar(diaRealDaImportacao(diaImp, existente))
                            contagemImportados++
                        }
                        AcaoImportacaoDia.MANTER_MANUAL -> {
                            // O utilizador já corrigiu este dia: horas reais, tipo, nota e posto
                            // ficam como estão. Só o previsto da escala é reposto — é isto que
                            // devolve a escala aos dias editados.
                            if (existente != null) {
                                diaRealRepository.guardar(diaManualComPrevistoDoPdf(existente, diaImp))
                            }
                            contagemManuaisPreservados++
                        }
                    }
                }

                // Gravar o total e contadores do mês. Só os dias **deste** mês entram nos
                // contadores: um plano pode abrir com a última semana do mês anterior, e esses
                // dias já foram importados (para o dia deles) mas não são turnos deste mês.
                val anoMesStr = "%04d-%02d".format(mesRef.year, mesRef.monthValue)
                val diasDoMes = diasNoMes(plano.dias, mesRef)
                val numTurnos = diasDoMes.count { it.duracaoMin > 0 }
                val totalMinutosDoMes = diasDoMes.sumOf { it.duracaoMin }
                // A página do portal diz quais são as folgas e quais são as ausências: contam-se
                // as que ele listou. O PDF não as lista, e aí as folgas são os dias sem turno.
                val numFolgas = if (estado.modo == ModoImportacao.PORTAL) {
                    diasDoMes.count { it.tipoAusenciaId == null && it.duracaoMin == 0 }
                } else {
                    (mesRef.lengthOfMonth() - numTurnos).coerceAtLeast(0)
                }

                planejamentoMesRepository.upsert(
                    PlanejamentoMes(
                        anoMes = anoMesStr,
                        totalMinutos = totalMinutosDoMes,
                        numTurnos = numTurnos,
                        numFolgas = numFolgas,
                        contratoMinutos = plano.contratoTrabalhoMin,
                        dataImportacao = System.currentTimeMillis()
                    )
                )

                // A escala destes dias acabou de mudar: os alarmes da janela têm de passar a ser os
                // novos. Em segundo plano: a importação está feita e um erro de agendamento não pode
                // estragá-la.
                AgendadorAvisos.reagendarEmSegundoPlano(getApplication())

                _uiState.update {
                    it.copy(
                        aCarregar = false,
                        importadoComSucesso = true,
                        mensagemSucesso = "$contagemImportados dias importados, " +
                            "$contagemManuaisPreservados manuais preservados"
                    )
                }
                onConcluido(contagemImportados)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aCarregar = false,
                        erro = "Erro ao gravar a importação: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    /**
     * A acção da importação para um dia que já pode ter um registo.
     *
     * O portal pergunta antes de substituir um dia do utilizador (o ecrã de revisão avisa e ele
     * confirma); o PDF preserva-o em silêncio, como sempre fez. Vive numa função só para o caminho
     * do turno e o da ausência não poderem divergir — uma ausência que substituísse um dia do
     * utilizador sem confirmação apagava-lhe o trabalho registado.
     */
    private fun acaoDoDia(
        modo: ModoImportacao,
        existente: DiaReal?,
        substituirManuais: Boolean
    ): AcaoImportacaoDia = if (modo == ModoImportacao.PORTAL) {
        decidirImportacaoPortalDia(existente, substituirManuais)
    } else {
        decidirImportacaoDia(existente)
    }

    /**
     * A linha da ausência de um dia.
     *
     * Não se duplica: importar a mesma página outra vez passa pela mesma linha, e uma ausência de
     * vários dias que já cubra o dia também conta como registada (o utilizador já a tinha marcado).
     */
    private suspend fun guardarAusencia(tipoTurnoId: Long, epochDay: Long) {
        val existentes = ausenciaRepository.obterNoIntervalo(epochDay, epochDay)
        if (existentes.any { it.tipoTurnoId == tipoTurnoId }) return

        ausenciaRepository.salvar(
            Ausencia(tipoTurnoId = tipoTurnoId, dataInicio = epochDay, dataFim = epochDay)
        )
    }

    /**
     * As linhas da revisão: cada dia da página, com o que a escala previa para ele.
     *
     * A previsão vem do que a app já sabe — o registo do dia, e a projeção da escala (a rotação em
     * vigor, ou o modo PDF do contrato). É o que permite destacar os dias em que a empresa mudou a
     * escala em relação ao que estava.
     */
    private suspend fun montarRevisao(
        leitura: LeituraPortal,
        tipos: List<TipoTurno>,
        hoje: Long
    ): List<DiaRevisao> {
        val de = leitura.dias.minOf { it.data.toEpochDay() }
        val ate = leitura.dias.maxOf { it.data.toEpochDay() }

        val registos = diaRealRepository.obterNoIntervalo(de, ate).associateBy { it.data }
        val aplicacoes = rotacaoRepository.obterTodasAplicacoes()
        val tipoEscala = contratoRepository.obter()?.tipoEscala ?: TIPO_ESCALA_ROTACAO
        val projetados = diasProjetadosPara(
            tipoEscala = tipoEscala,
            diasReais = registos.values.toList(),
            deEpochDay = de,
            ateEpochDay = ate,
            aplicacoes = aplicacoes
        ).associateBy { it.epochDay }

        val previsoes = leitura.dias.associate { dia ->
            val epochDay = dia.data.toEpochDay()
            epochDay to previsaoDoDia(registos[epochDay], projetados[epochDay], tipos)
        }

        return revisaoDoPortal(
            leitura = leitura,
            previsoes = previsoes,
            registos = registos,
            codigos = codigosStore.ler(),
            hoje = hoje
        )
    }

    /** O plano recalculado a partir das linhas marcadas — é o que o botão vai gravar. */
    private fun atualizarPlano(estado: ImportacaoUiState): ImportacaoUiState =
        estado.copy(plano = planoDaRevisao(estado.revisao, estado.tiposTurno))

    /** Avisos dos dias do plano do PDF que já têm um registo MANUAL (que é preservado). */
    private suspend fun avisosDeSubstituicao(plano: PlanoImportado): List<SubstituicaoAviso> {
        val formatter = DateTimeFormatter.ofPattern("dd/MM")
        val reais = diaRealRepository.observarTodos().first().associateBy { it.data }

        return plano.dias.mapNotNull { diaImp ->
            val existente = reais[diaImp.epochDay] ?: return@mapNotNull null
            if (existente.origem != "MANUAL") return@mapNotNull null

            val data = LocalDate.ofEpochDay(diaImp.epochDay)
            SubstituicaoAviso(
                data = data,
                mensagem = "Dia ${data.format(formatter)}: registo manual será preservado"
            )
        }
    }

    /**
     * A mensagem que o utilizador lê quando o ficheiro não se lê.
     *
     * Três frases do leitor não passam: as duas que dizem que a página não serve de escala
     * ([MENSAGEM_FORMATO_DO_PORTAL_MUDOU], [MENSAGEM_NAO_ENCONTREI_A_ESCALA]) trocam-se por
     * [MENSAGEM_ESCALA_NAO_LIDA], e a recusa do ficheiro que não é página nenhuma
     * ([MENSAGEM_NAO_E_PAGINA_GUARDADA]) por [MENSAGEM_FICHEIRO_DESCONHECIDO] — com o seletor único,
     * quem escolhe uma fotografia precisa de saber que a app aceita PDF e `.mht`. O resto passa tal e
     * qual: já é uma frase em português sobre o ficheiro, e o contexto de um erro que ele não pode
     * resolver é o que o leitor sabe e o ecrã não.
     */
    private fun mensagemDoLeitor(e: Exception): String = when (e) {
        is IllegalArgumentException -> when (e.message) {
            MENSAGEM_NAO_E_PAGINA_GUARDADA -> MENSAGEM_FICHEIRO_DESCONHECIDO
            MENSAGEM_FORMATO_DO_PORTAL_MUDOU, MENSAGEM_NAO_ENCONTREI_A_ESCALA -> MENSAGEM_ESCALA_NAO_LIDA
            else -> e.message ?: "o ficheiro não é uma página do portal"
        }

        else -> "Não consegui ler o ficheiro: ${e.localizedMessage ?: "erro desconhecido"}"
    }

    /**
     * Os primeiros [quantos] bytes do ficheiro escolhido.
     *
     * Só a assinatura, não o ficheiro todo: uma fotografia de 8 MB escolhida por engano não pode ser
     * lida para a memória só para se saber que não é uma escala. Um ficheiro mais curto do que
     * [quantos] devolve o que tiver (um ficheiro vazio devolve um `ByteArray` vazio).
     */
    private suspend fun lerInicio(uri: Uri, quantos: Int): ByteArray = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        val entrada = resolver.openInputStream(uri)
            ?: throw IllegalArgumentException("não consegui abrir o ficheiro")

        entrada.use { fluxo ->
            val bloco = ByteArray(quantos)
            val lidos = fluxo.read(bloco)
            if (lidos <= 0) ByteArray(0) else bloco.copyOf(lidos)
        }
    }

    /**
     * Os bytes do ficheiro escolhido, com o limite de [LIMITE_BYTES_MHT].
     *
     * Lê-se em blocos e desiste assim que passa do limite: um ficheiro de 200 MB escolhido por
     * engano não pode encher a memória da app antes de se saber que não serve.
     */
    private suspend fun lerBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        val entrada = resolver.openInputStream(uri)
            ?: throw IllegalArgumentException("não consegui abrir o ficheiro")

        entrada.use { fluxo ->
            val destino = ByteArrayOutputStream()
            val bloco = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val lidos = fluxo.read(bloco)
                if (lidos < 0) break
                total += lidos
                if (total > LIMITE_BYTES_MHT) {
                    throw IllegalArgumentException(
                        "o ficheiro tem mais de ${LIMITE_BYTES_MHT / (1024 * 1024)} MB — " +
                            "não é a página da escala"
                    )
                }
                destino.write(bloco, 0, lidos)
            }
            destino.toByteArray()
        }
    }

    private fun obterNomeFicheiro(uri: Uri, nomePorOmissao: String): String {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = it.getString(nameIndex)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/') ?: -1
            if (cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result ?: nomePorOmissao
    }

    class Factory(
        private val application: Application,
        private val diaRealRepository: DiaRealRepository,
        private val planejamentoMesRepository: PlanejamentoMesRepository,
        private val tipoTurnoRepository: TipoTurnoRepository,
        private val ausenciaRepository: AusenciaRepository,
        private val rotacaoRepository: RotacaoRepository,
        private val contratoRepository: ContratoRepository,
        private val codigosAusenciaStore: CodigosAusenciaStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ImportacaoViewModel(
                application,
                diaRealRepository,
                planejamentoMesRepository,
                tipoTurnoRepository,
                ausenciaRepository,
                rotacaoRepository,
                contratoRepository,
                codigosAusenciaStore
            ) as T
        }
    }
}

