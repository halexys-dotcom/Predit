package pt.haconnect.predit.ui.notificacoes

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.TurnoDoDiaRepository
import pt.haconnect.predit.domain.calc.MENSAGEM_VESPERA
import pt.haconnect.predit.domain.calc.atrasoAteHora
import pt.haconnect.predit.domain.calc.instanteDeInicio
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Quem marca os avisos de turno no WorkManager.
 *
 * São três pedidos, e a razão de serem três é o que o Android garante:
 *
 * 1. **véspera** — periódico (de 24h em 24h) com o primeiro disparo às 20:00. O WorkManager não tem
 *    "todos os dias às 20:00": tem "de X em X tempo", por isso o atraso inicial é que acerta a
 *    hora. Se o sistema atrasar uma execução, as seguintes mantêm a cadência — a hora volta a
 *    acertar-se quando o utilizador liga a opção outra vez;
 * 2. **planeador** — periódico com o primeiro disparo às 00:05. À meia-noite o "hoje" já mudou, e é
 *    a única hora a que um turno do próprio dia ainda não começou;
 * 3. **1 hora antes** — um pedido único por turno, com o atraso exato até 60 minutos antes da hora
 *    de entrada. Um periódico não serve: a hora muda todos os dias com o turno.
 *
 * Os dois periódicos usam `enqueueUniquePeriodicWork`, por isso ligar as notificações duas vezes
 * (ou a app voltar a arrancar) não duplica avisos — substitui os pedidos que lá estão.
 */
object AgendadorNotificacoes {

    private const val TAG = "Predit"

    /** Hora do aviso da véspera. O pedido do utilizador: 20:00. */
    private const val HORA_VESPERA = 20

    /** Hora do planeador: 00:05, já depois da meia-noite do dia do turno. */
    private const val HORA_PLANEADOR = 0
    private const val MINUTO_PLANEADOR = 5

    /** Quantos minutos antes da entrada toca o segundo aviso. */
    private const val MINUTOS_ANTES_DO_TURNO = 60L

    private const val NOME_VESPERA = "notificacoes_vespera"
    private const val NOME_PLANEADOR = "notificacoes_planeador"
    private const val NOME_PLANEADOR_HOJE = "notificacoes_planeador_hoje"
    private const val PREFIXO_HORA_ANTES = "notificacao_hora_antes_"

    /** Etiqueta dos pedidos únicos, para os cancelar todos de uma vez. */
    private const val TAG_HORA_ANTES = "notificacoes_hora_antes"

    /**
     * Liga os avisos: cria o canal, agenda os dois periódicos e corre já o planeador de hoje.
     *
     * Não é `suspend` de propósito — a UI chama-o logo a seguir a obter a permissão, e a leitura da
     * base de dados fica no worker, não no ecrã.
     */
    fun agendar(context: Context) {
        NotificationHelper.garantirCanal(context)
        val workManager = WorkManager.getInstance(context)

        workManager.enqueueUniquePeriodicWork(
            NOME_VESPERA,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<NotificacaoVesperaWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(atrasoAteHora(HORA_VESPERA, 0), TimeUnit.MILLISECONDS)
                .build()
        )

        workManager.enqueueUniquePeriodicWork(
            NOME_PLANEADOR,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<NotificacaoPlaneadorWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(
                    atrasoAteHora(HORA_PLANEADOR, MINUTO_PLANEADOR),
                    TimeUnit.MILLISECONDS
                )
                .build()
        )

        // O planeador periódico só corre às 00:05 de amanhã. Este corre já, para o turno de hoje
        // não ficar sem aviso só porque as notificações foram ligadas depois da meia-noite.
        workManager.enqueueUniqueWork(
            NOME_PLANEADOR_HOJE,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<NotificacaoPlaneadorWorker>().build()
        )
    }

    /** Desliga tudo: os periódicos, o planeador de hoje e os avisos de 1 hora já marcados. */
    fun cancelar(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(NOME_VESPERA)
        workManager.cancelUniqueWork(NOME_PLANEADOR)
        workManager.cancelUniqueWork(NOME_PLANEADOR_HOJE)
        workManager.cancelAllWorkByTag(TAG_HORA_ANTES)
        // Tira do ecrã o que já esteja a ser mostrado. A app só usa notificações para estes avisos,
        // por isso o cancelAll não apanha mais nada.
        NotificationManagerCompat.from(context).cancelAll()
    }

    /**
     * Marca (ou remarca) o aviso de 1 hora antes do turno de hoje.
     *
     * Se o turno de hoje não existe, já começou, ou começa dentro de menos de 1 hora, não há nada a
     * marcar: um pedido com atraso negativo dispararia imediatamente e [deveAnunciarHoraAntes]
     * calava-o de seguida — melhor nem o criar.
     */
    suspend fun agendarHoraAntesDeHoje(context: Context) {
        val app = context.applicationContext as? PreditApplication ?: return
        val hoje = LocalDate.now()
        val turno = TurnoDoDiaRepository(app.database).obter(hoje.toEpochDay()) ?: return

        val agora = LocalDateTime.now()
        val disparo = instanteDeInicio(turno.epochDay, turno.inicioMin)
            .minusMinutes(MINUTOS_ANTES_DO_TURNO)
        if (!disparo.isAfter(agora)) {
            Log.i(
                TAG,
                "Sem aviso de 1 hora antes para hoje: o turno já começou ou começa demasiado cedo"
            )
            return
        }

        val pedido = OneTimeWorkRequestBuilder<NotificacaoHoraAntesWorker>()
            .setInitialDelay(
                Duration.between(agora, disparo).toMillis(),
                TimeUnit.MILLISECONDS
            )
            .setInputData(workDataOf(NotificacaoHoraAntesWorker.CHAVE_EPOCH_DAY to turno.epochDay))
            .addTag(TAG_HORA_ANTES)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "$PREFIXO_HORA_ANTES${turno.epochDay}",
            ExistingWorkPolicy.REPLACE,
            pedido
        )
    }

    /**
     * Mostra já, sem esperar por nenhuma hora, o aviso da véspera do próximo turno que houver —
     * amanhã ou, se amanhã não houver turno, hoje. É o botão "Testar aviso" do ecrã Mais.
     *
     * Devolve `false` quando não há turno nenhum para anunciar, para a UI poder dizê-lo em vez de
     * ficar à espera de uma notificação que nunca sai.
     */
    suspend fun mostrarAvisoDeTeste(context: Context): Boolean {
        val app = context.applicationContext as? PreditApplication ?: return false
        val repositorio = TurnoDoDiaRepository(app.database)
        val hoje = LocalDate.now()
        val turno = repositorio.obter(hoje.plusDays(1).toEpochDay())
            ?: repositorio.obter(hoje.toEpochDay())
            ?: return false

        NotificationHelper.mostrarNotificacaoTurno(
            context = context,
            id = NotificationHelper.ID_TESTE,
            turno = turno,
            mensagem = MENSAGEM_VESPERA
        )
        return true
    }
}
