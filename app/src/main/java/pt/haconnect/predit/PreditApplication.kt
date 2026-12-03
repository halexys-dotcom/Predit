package pt.haconnect.predit

import android.app.Application
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pt.haconnect.predit.data.backup.BackupManager
import pt.haconnect.predit.data.local.CATEGORIAS_CCT
import pt.haconnect.predit.data.local.ContratoUtilizadorEntity
import pt.haconnect.predit.data.local.MunicipioEntity
import pt.haconnect.predit.data.local.PreditDatabase
import pt.haconnect.predit.data.local.RubricaEntity
import pt.haconnect.predit.data.local.TipoCalculo
import pt.haconnect.predit.data.local.TipoTurnoEntity
import pt.haconnect.predit.data.local.TABELAS_IRS_2026
import pt.haconnect.predit.data.local.para2025
import pt.haconnect.predit.data.local.para2026
import pt.haconnect.predit.data.prefs.NotificacoesStore
import pt.haconnect.predit.data.repository.CicloJornadaRepository
import pt.haconnect.predit.data.repository.PlanejamentoMesRepository
import pt.haconnect.predit.data.repository.ReciboRepository
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.ui.notificacoes.AgendadorAvisos
import java.time.LocalDate

class PreditApplication : Application() {

    companion object {
        /** Ano das tabelas de retenção carregadas. */
        const val ANO_IRS = 2026
    }

    lateinit var database: PreditDatabase
        private set

    val planejamentoMesRepository by lazy {
        PlanejamentoMesRepository(database.planejamentoMesDao())
    }

    val cicloJornadaRepository by lazy {
        CicloJornadaRepository(database.cicloJornadaDao())
    }

    val reciboRepository by lazy {
        ReciboRepository(database)
    }

    /** Cópias de segurança internas, criadas por arranque e a pedido (Fase 11b). */
    val backupManager by lazy {
        BackupManager(this, database)
    }

    override fun onCreate() {
        super.onCreate()
        // Antes de o Room abrir a BD: se a sessão anterior deixou um restauro marcado, é aqui
        // que ele entra — com o ficheiro já aberto, substituí-lo deixaria ligações penduradas.
        BackupManager.aplicarRestauroPendente(this)
        database = Room.databaseBuilder(
            applicationContext,
            PreditDatabase::class.java,
            "predit.db"
        ).addMigrations(
            PreditDatabase.MIGRATION_1_2,
            PreditDatabase.MIGRATION_2_3,
            PreditDatabase.MIGRATION_3_4,
            PreditDatabase.MIGRATION_4_5,
            PreditDatabase.MIGRATION_5_6,
            PreditDatabase.MIGRATION_6_7,
            PreditDatabase.MIGRATION_7_8,
            PreditDatabase.MIGRATION_8_9,
            PreditDatabase.MIGRATION_9_10,
            PreditDatabase.MIGRATION_10_11,
            PreditDatabase.MIGRATION_11_12,
            PreditDatabase.MIGRATION_12_13,
            PreditDatabase.MIGRATION_13_14,
            PreditDatabase.MIGRATION_14_15,
            PreditDatabase.MIGRATION_15_16,
            PreditDatabase.MIGRATION_16_17,
            PreditDatabase.MIGRATION_17_18,
            PreditDatabase.MIGRATION_18_19,
            PreditDatabase.MIGRATION_19_20,
            PreditDatabase.MIGRATION_20_21,
            PreditDatabase.MIGRATION_21_22,
            PreditDatabase.MIGRATION_22_23,
            PreditDatabase.MIGRATION_23_24
        )
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    preencherDadosIniciais()
                }
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // O SQLite não impõe as FOREIGN KEY sem este pragma, e o Room 2.6.1 não tem
                // sequer opção no builder para isso. Sem ele o CASCADE de
                // recibo_mes→recibo_linha e o RESTRICT de rubrica ficavam inertes.
                // O onOpen corre fora de transação (RoomOpenHelper.onOpen), logo pega.
                db.execSQL("PRAGMA foreign_keys = ON")
                // 12e B - higiene: se ficaram varias aplicacoes abertas, fecha todas menos a mais recente.
                fecharAplicacoesOrfas(db)
                CoroutineScope(Dispatchers.IO).launch {
                    garantirContratoInicial()
                    garantirParametrosCCT()
                    garantirRubricas()
                    garantirTabelasIRS()
                    garantirMunicipios()
                }
            }
        }).build()

        // Tarefas de segundo plano do arranque: os avisos de turno (se ligados) e o auto-backup.
        // Nenhuma segura a UI, e nenhuma pode impedir a app de abrir.
        CoroutineScope(Dispatchers.IO).launch {
            // Avisos de turno. Os alarmes do AlarmManager perdem-se num reinício do telemóvel e numa
            // atualização da app — o ReagendarAvisosReceiver trata desses dois casos —, mas voltar a
            // marcá-los aqui é idempotente e apanha também quem tenha limpado os alarmes do sistema.
            // Primeiro a limpeza única dos pedidos do WorkManager da versão anterior, senão os dois
            // mecanismos corriam em paralelo e o aviso saía duas vezes.
            try {
                limparWorkManagerDosAvisos()
                AgendadorAvisos.reagendar(this@PreditApplication)
            } catch (e: Exception) {
                // Um DataStore ilegível não pode levar consigo o auto-backup abaixo.
                Log.w("Predit", "Não foi possível reagendar os avisos de turno", e)
            }

            // Auto-backup: a cópia pode apanhar uma escrita em curso (os seeds correm no
            // onCreate/onOpen), por isso tenta três vezes e desiste em silêncio, com registo.
            for (tentativa in 1..3) {
                try {
                    backupManager.criar(ehAutomatico = true)
                    backupManager.limparAntigos(manterUltimos = 10)
                    return@launch
                } catch (e: Exception) {
                    if (tentativa == 3) {
                        Log.w("Predit", "Auto-backup falhou", e)
                    } else {
                        delay(2_000L * tentativa)
                    }
                }
            }
        }
    }

    /**
     * Cancela, uma vez por instalação, os pedidos do WorkManager que faziam os avisos de turno.
     *
     * Os avisos passaram ao [android.app.AlarmManager] (uma hora certa, mesmo em Doze). Mas os
     * pedidos antigos vivem na base de dados do WorkManager e sobrevivem à atualização da app: sem
     * esta limpeza, o `NotificacaoVesperaWorker` continuava a acordar às 20:00 e o utilizador via o
     * aviso da véspera duas vezes. Os nomes são os que o `AgendadorNotificacoes` usava.
     *
     * A marca fica nas preferências (e não numa verificação dos pedidos) porque cancelar um pedido
     * que já não existe é barato, mas correr isto em cada arranque não é preciso. Se o WorkManager
     * não estiver disponível, a exceção sobe: a marca não é escrita e a próxima abertura tenta outra
     * vez.
     */
    private suspend fun limparWorkManagerDosAvisos() {
        val store = NotificacoesStore(this)
        if (store.limpezaDoWorkManagerFeita()) return

        val workManager = WorkManager.getInstance(this)
        workManager.cancelUniqueWork("notificacoes_vespera")
        workManager.cancelUniqueWork("notificacoes_planeador")
        workManager.cancelUniqueWork("notificacoes_planeador_hoje")
        workManager.cancelAllWorkByTag("notificacoes_hora_antes")

        store.marcarLimpezaDoWorkManager()
    }

    private suspend fun garantirContratoInicial() {
        val dao = database.contratoDao()
        if (dao.contar() == 0) {
            dao.guardar(
                ContratoUtilizadorEntity(
                    id = 1,
                    categoriaNivel = "XIII, Vigilante Aeroportuário/APA-A",
                    dataAdmissao = null,
                    regimeHorario = "NORMAL",
                    horarioSemanalH = 40,
                    numeroDependentes = 0,
                    estadoCivil = "SOLTEIRO",
                    titulares = 1,
                    primeiroArranqueConcluido = false
                )
            )
        }
    }

    /**
     * Parâmetros do CCT, versionados por vigência e por categoria (13a).
     *
     * Idempotente por chave composta (codigoCategoria, validoDe): uma BD que já tenha as linhas
     * APAA não as duplica, e as outras 23 categorias entram na primeira vez que a app abrir
     * depois da migração 13→14. Unidade: 1/10000 € (ver domain/model/Dinheiro.kt).
     */
    private suspend fun garantirParametrosCCT() {
        val dao = database.parametrosCCTDao()
        val vigencia2025 = LocalDate.of(2025, 1, 1).toEpochDay()
        val vigencia2026 = LocalDate.of(2026, 1, 1).toEpochDay()
        for (linha in CATEGORIAS_CCT) {
            if (!dao.existe(linha.codigo, vigencia2025)) {
                dao.inserir(linha.para2025(vigencia2025))
            }
            if (!dao.existe(linha.codigo, vigencia2026)) {
                dao.inserir(linha.para2026(vigencia2026))
            }
        }
    }

    /**
     * Catálogo de rubricas do recibo. Idempotente. As 12 primeiras e os três descontos
     * derivados entram ligados à conferência; as restantes ficam na BD mas fora dela por
     * omissão (ligam-se na 8.3).
     * Argumentos por ordem: id (0 = autoGenerate), codigo, nome, incideSS, incideIRS,
     * incideSindicato, tipoCalculo, ativaConferencia, ordem.
     *
     * A inserção é feita por código individual: um catálogo que já exista recebe as
     * rubricas que faltarem (as três de desconto, da Fase 8.2b) sem as duplicar.
     */
    private suspend fun garantirRubricas() {
        val dao = database.rubricaDao()
        val iniciais = listOf(
            RubricaEntity(0L, "VENC", "Vencimento", true, true, true, TipoCalculo.FIXO, true, 1),
            RubricaEntity(0L, "HNOT", "Horas noturnas", true, true, true, TipoCalculo.HORAS, true, 2),
            RubricaEntity(0L, "HSUP_DN", "Sup. diurno dia normal", true, true, true, TipoCalculo.HORAS, true, 3),
            RubricaEntity(0L, "HSUP_NT", "Sup. noturno dia normal", true, true, true, TipoCalculo.HORAS, true, 4),
            RubricaEntity(0L, "HSUP_DN_FER", "Sup. diurno feriado", true, true, true, TipoCalculo.HORAS, true, 5),
            RubricaEntity(0L, "HSUP_NT_FER", "Sup. noturno feriado", true, true, true, TipoCalculo.HORAS, true, 6),
            RubricaEntity(0L, "HSUP_DN_DESC", "Sup. diurno descanso", true, true, true, TipoCalculo.HORAS, true, 7),
            RubricaEntity(0L, "HSUP_NT_DESC", "Sup. noturno descanso", true, true, true, TipoCalculo.HORAS, true, 8),
            RubricaEntity(0L, "SUP_ALIM", "Sub. alimentação", false, false, false, TipoCalculo.FIXO, true, 9),
            RubricaEntity(0L, "SUP_TRAN", "Sub. transporte", true, true, false, TipoCalculo.FIXO, true, 10),
            RubricaEntity(0L, "DESC_FER", "Dia feriado trabalhado", true, true, true, TipoCalculo.HORAS, true, 11),
            RubricaEntity(0L, "DESC_DESC", "Dia descanso trabalhado", true, true, true, TipoCalculo.HORAS, true, 12),
            RubricaEntity(0L, "ACR_NOT_FER", "Acrésc. noite feriado", true, true, true, TipoCalculo.HORAS, false, 13),
            RubricaEntity(0L, "ACR_NOT_DESC", "Acrésc. noite descanso", true, true, true, TipoCalculo.HORAS, false, 14),
            // 2026-11-21: os dois subsídios incidem SS e IRS. Na semente original o IRS estava a
            // false — por engano: são matéria coletável. O IRS não vai para a base mensal, tem
            // retenção autónoma (ver EstimadorRecibo), mas o flag do catálogo tem de dizer a verdade.
            RubricaEntity(0L, "FERIAS", "Subsídio de férias", true, true, false, TipoCalculo.FIXO, false, 15),
            RubricaEntity(0L, "NATAL", "Subsídio de Natal", true, true, false, TipoCalculo.FIXO, false, 16),
            // Descontos derivados: calculados sobre as bases de incidência (Fase 8.2b.1).
            // Não incidem sobre si mesmas — são descontos, não matéria colectável.
            RubricaEntity(0L, "D01", "Segurança Social (11%)", false, false, false, TipoCalculo.DERIVADO, true, 20),
            RubricaEntity(0L, "D02", "IRS", false, false, false, TipoCalculo.DERIVADO, true, 21),
            RubricaEntity(0L, "D04", "Sindicato (1%)", false, false, false, TipoCalculo.DERIVADO, true, 22),
            // 13a: subsídio de função. Só as categorias que o têm (hoje o Team Leader) o trazem
            // a valores; nas outras o valor é 0. Incide SS e IRS, não incide sindicato.
            RubricaEntity(0L, "SUP_FUNCAO", "Subsídio de função", true, true, false, TipoCalculo.DERIVADO, true, 23),
            // 28i: complemento de baixa (R51 do recibo). Tem rubrica própria — não vai para
            // "Outros", que é o balde do R118 (média de horas noturnas) — porque é uma linha
            // própria do recibo e a app mostra-a e edita-a à parte.
            // 2026-10-21: NÃO é isento. O recibo real de maio/2026 traz D01 = 31,51 € sobre
            // 286,41 € de complemento (286,41 × 11% = 31,505), por isso incide SS e IRS: entra
            // nas duas bases e é a tabela de retenção que decide o IRS (em maio deu 0 por o
            // valor ficar abaixo do 1.º escalão, não por isenção). Sindicato não: o D04 incide
            // só sobre o VENC. Não é estimado: vem do PDF ou à mão.
            RubricaEntity(0L, "COMP_BAIXA", "Complemento de baixa", true, true, false, TipoCalculo.MANUAL, true, 24),
            // 2026-10-21: deduz-se UMA vez, no próprio VENC (proporcional aos dias efetivos e
            // líquido das horas em falta). A linha é informativa — não é desconto, senão o mesmo
            // valor saía duas vezes do líquido — e editável no ecrã do recibo.
            RubricaEntity(0L, "ATRASO", "Ausências", false, false, false, TipoCalculo.DERIVADO, true, 25),
            // 2026-10-21: descontos que o recibo traz e o catálogo não conhece (o D05 da Fundação,
            // "Desconto Subsídio Alimentação") vão para aqui em vez de bloquear a importação. É
            // manual como o "Outros", mas de desconto: entra nos totais a subtrair, nunca a somar.
            // 2026-10-21: o nome passou a ser só "Outros" (era "Outros (Desconto)"): as duas linhas
            // de recurso chamam-se agora "Outros", e o grupo do ecrã (ABONOS/DESCONTOS) é que as
            // distingue. Onde o nome é uma escolha do utilizador, o "(desconto)" volta (ver o modal
            // de mapeamento em ConferenciaReciboScreen).
            RubricaEntity(0L, "OUTROS_DESC", "Outros", false, false, false, TipoCalculo.MANUAL, false, 98),
            RubricaEntity(0L, "OUTROS", "Outros", true, true, true, TipoCalculo.MANUAL, false, 99)
        )
        iniciais.forEach { rubrica ->
            if (dao.contarPorCodigo(rubrica.codigo) == 0) dao.inserir(rubrica)
        }
        // O nome pode mudar entre versões (a 2.1.0 renomeou a "Desconto de atraso" para
        // "Ausências"). Quem actualiza já tem a linha na BD e o seeder não a volta a inserir:
        // o rename vai por aqui, sem precisar de migração.
        dao.renomear("ATRASO", "Ausências")
        // 2026-10-21: a rubrica dos descontos de recurso passou a chamar-se "Outros" (era "Outros
        // (Desconto)"). Mesmo caso: quem já tem a linha na BD não a volta a semear, por isso o nome
        // vai por UPDATE. É o mesmo `renomear` do ATRASO — só há um UPDATE de nome no DAO.
        dao.renomear("OUTROS_DESC", "Outros")
        // 2026-10-21: o complemento de baixa deixou de ser isento — incide SS e IRS (o recibo real
        // de maio/2026 tem D01 = 31,51 € sobre 286,41 €). Mesmo caso do rename: a linha já existe
        // em quem actualiza, por isso os flags vão por UPDATE e não por uma migração Room (não há
        // coluna nem tabela nova — o schema não muda).
        dao.atualizarIncidencia(
            codigo = "COMP_BAIXA",
            incideSS = true,
            incideIRS = true,
            incideSindicato = false
        )
        // 2026-11-21: a semente marcava os subsídios de férias e de Natal como isentos de IRS por
        // engano — são tributados em SS e IRS. Mesmo caso do COMP_BAIXA: a linha já existe em quem
        // actualiza, por isso os flags vão por UPDATE. O IRS destes subsídios é retido à parte
        // (autónomo), mas o catálogo tem de dizer que incidem.
        dao.atualizarIncidencia(
            codigo = "FERIAS",
            incideSS = true,
            incideIRS = true,
            incideSindicato = false
        )
        dao.atualizarIncidencia(
            codigo = "NATAL",
            incideSS = true,
            incideIRS = true,
            incideSindicato = false
        )
    }

    /**
     * Tabelas de retenção na fonte de 2026 (3 regiões × 11 tabelas). Idempotente.
     * Os dados estão em TabelasIRSIniciais.kt, gerados dos XLSX oficiais
     * (tools/extrair-tabelas-irs.py) — não se escrevem à mão.
     */
    private suspend fun garantirTabelasIRS() {
        val dao = database.tabelaIRSDao()
        if (dao.contarPorAno(ANO_IRS) != 0) return
        dao.inserirTodas(TABELAS_IRS_2026)
    }

    /**
     * Catálogo de municípios com feriado municipal (Fase 10). Idempotente: só escreve se a
     * tabela estiver vazia, porque os ids são fixos e apontados pelo contrato — reinserir
     * com REPLACE seria inofensivo, mas reescrever 22 linhas em cada arranque não.
     *
     * [MunicipioEntity.verificado] = false marca os que ainda não foram confirmados com a
     * fonte oficial; nesses, o próprio nome do feriado leva "(por verificar)" para a UI o
     * poder mostrar como aviso. Corrigir aqui à medida que forem validados.
     */
    private suspend fun garantirMunicipios() {
        val dao = database.municipioDao()
        if (dao.contar() != 0) return
        dao.inserirTodos(
            listOf(
                // Confirmados (verificado = true)
                MunicipioEntity(1, "Aveiro", "Aveiro", "CONTINENTE", 12, 5, "Santa Joana Princesa", true),
                MunicipioEntity(3, "Braga", "Braga", "CONTINENTE", 24, 6, "São João", true),
                MunicipioEntity(4, "Bragança", "Bragança", "CONTINENTE", 22, 8, "Nossa Senhora das Graças", true),
                MunicipioEntity(6, "Coimbra", "Coimbra", "CONTINENTE", 4, 7, "Rainha Santa Isabel", true),
                MunicipioEntity(7, "Évora", "Évora", "CONTINENTE", 29, 6, "São Pedro", true),
                MunicipioEntity(11, "Lisboa", "Lisboa", "CONTINENTE", 13, 6, "Santo António", true),
                MunicipioEntity(13, "Porto", "Porto", "CONTINENTE", 24, 6, "São João", true),
                MunicipioEntity(15, "Setúbal", "Setúbal", "CONTINENTE", 15, 9, "Bocage", true),
                MunicipioEntity(16, "Viana do Castelo", "Viana do Castelo", "CONTINENTE", 20, 8, "Nossa Senhora da Agonia", true),
                MunicipioEntity(18, "Viseu", "Viseu", "CONTINENTE", 21, 9, "São Mateus", true),
                MunicipioEntity(22, "Funchal", "Funchal", "MADEIRA", 21, 8, "Nossa Senhora do Monte", true),

                // Por verificar (verificado = false)
                MunicipioEntity(2, "Beja", "Beja", "CONTINENTE", 6, 3, "São Tiago (por verificar)", false),
                MunicipioEntity(5, "Castelo Branco", "Castelo Branco", "CONTINENTE", 23, 4, "Nossa Senhora de Mércoles (por verificar)", false),
                MunicipioEntity(8, "Faro", "Faro", "CONTINENTE", 7, 9, "Nossa Senhora do Carmo (por verificar)", false),
                MunicipioEntity(9, "Guarda", "Guarda", "CONTINENTE", 27, 11, "Nossa Senhora da Guia (por verificar)", false),
                MunicipioEntity(10, "Leiria", "Leiria", "CONTINENTE", 22, 5, "Nossa Senhora da Encarnação (por verificar)", false),
                MunicipioEntity(12, "Portalegre", "Portalegre", "CONTINENTE", 23, 5, "São Tomé (por verificar)", false),
                MunicipioEntity(14, "Santarém", "Santarém", "CONTINENTE", 19, 3, "São José (por verificar)", false),
                MunicipioEntity(17, "Vila Real", "Vila Real", "CONTINENTE", 13, 6, "Santo António (por verificar)", false),
                MunicipioEntity(19, "Angra do Heroísmo", "Açores", "ACORES", 24, 6, "São João (por verificar)", false),
                MunicipioEntity(20, "Horta", "Açores", "ACORES", 24, 6, "São João (por verificar)", false),
                MunicipioEntity(21, "Ponta Delgada", "Açores", "ACORES", 29, 6, "São Pedro (por verificar)", false)
            )
        )
    }

    /**
     * 12e B: fecha aplicações de rotação órfãs (mais do que uma linha com validoAte = NULL).
     * Antes da correção do aplicarNovaRotacao (12e A) podiam ficar várias abertas; aqui só a
     * mais recente continua aberta e as restantes são encerradas no dia anterior. É idempotente
     * (com uma só aberta não faz nada) e não precisa de migração: mexe apenas em dados, em bruto,
     * porque no onOpen ainda não há DAO utilizável.
     */
    private fun fecharAplicacoesOrfas(db: SupportSQLiteDatabase) {
        val cursor = db.query("SELECT MAX(validoDe) FROM aplicacao_rotacao WHERE validoAte IS NULL")
        val maisRecente: Long? = if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        cursor.close()
        if (maisRecente == null) return
        db.execSQL(
            "UPDATE aplicacao_rotacao SET validoAte = ? WHERE validoAte IS NULL AND validoDe < ?",
            arrayOf(maisRecente - 1, maisRecente)
        )
    }

    private suspend fun preencherDadosIniciais() {
        val dao = database.tipoTurnoDao()
        val iniciais = listOf(
            TipoTurnoEntity(
                nome = "Tarde 8h",
                abreviatura = "T08H",
                cor = 0xFFC0392BL, // vermelho-tijolo
                emoji = "🔴",
                inicioMin = 13 * 60, // 13:00
                fimMin = 21 * 60,    // 21:00
                pausaMin = 0,
                categoria = CategoriaTurno.TRABALHO,
                ativo = true
            ),
            TipoTurnoEntity(
                nome = "Folga",
                abreviatura = "F",
                cor = 0xFF1ABC9CL, // verde-água
                emoji = "🟢",
                inicioMin = 0,
                fimMin = 0,
                pausaMin = 0,
                categoria = CategoriaTurno.FOLGA,
                ativo = true
            ),
            TipoTurnoEntity(
                nome = "Férias",
                abreviatura = "FER",
                cor = 0xFF2980B9L, // azul
                emoji = "🏖️",
                inicioMin = 0,
                fimMin = 0,
                pausaMin = 0,
                categoria = CategoriaTurno.FERIAS,
                ativo = true
            ),
            TipoTurnoEntity(
                nome = "Baixa médica",
                abreviatura = "BM",
                cor = 0xFF8E44ADL, // roxo
                emoji = "🏥",
                inicioMin = 0,
                fimMin = 0,
                pausaMin = 0,
                categoria = CategoriaTurno.BAIXA,
                ativo = true
            )
        )
        iniciais.forEach { dao.inserir(it) }
    }
}
