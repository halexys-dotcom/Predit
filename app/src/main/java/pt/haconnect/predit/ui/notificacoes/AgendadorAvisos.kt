package pt.haconnect.predit.ui.notificacoes

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.prefs.NotificacoesStore
import pt.haconnect.predit.data.repository.TurnoDoDiaRepository
import pt.haconnect.predit.domain.calc.DIAS_DE_AVISOS
import pt.haconnect.predit.domain.calc.TipoAviso
import pt.haconnect.predit.domain.calc.avisosAMarcar
import pt.haconnect.predit.domain.calc.requestCode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Quem marca os avisos de turno, com o [AlarmManager] e não com o WorkManager.
 *
 * O WorkManager não promete horas: com o telemóvel bloqueado o sistema pode adiar o trabalho para
 * a janela de manutenção seguinte, horas depois, e a gestão de bateria de algumas marcas (Honor,
 * Huawei, Xiaomi) chega a não o correr com a app fechada. Um lembrete "1 hora antes" que chega três
 * horas depois não lembra nada. O [AlarmManager] é a ferramenta do Android para uma hora certa:
 * `setExactAndAllowWhileIdle` acorda o telemóvel do Doze à hora pedida.
 *
 * O que se marca é uma janela de [DIAS_DE_AVISOS] dias, um alarme por aviso — não um pedido
 * periódico. Assim cada turno tem o seu alarme, com a hora exata que lhe corresponde, e um turno às
 * 00:30 tem o aviso às 23:30 do dia anterior.
 *
 * A janela anda para a frente sozinha: o `AvisoTurnoReceiver` reagenda depois de cada aviso, e o
 * `ReagendarAvisosReceiver` volta a marcá-la quando o telemóvel reinicia, a app é atualizada ou a
 * hora do sistema muda. Quando a escala muda, quem reagenda é quem a gravou (importação, editor de
 * dia, ausências, rotação, contrato e a ligação dos avisos). Um restauro de backup não reagenda
 * nada: cancela os avisos (os dados que eles anunciavam vão ser substituídos) e o arranque seguinte
 * volta a marcá-los com a escala restaurada.
 */
object AgendadorAvisos {

    private const val TAG = "Predit"

    /**
     * A janela que se cancela antes de marcar de novo: de ontem a nove dias à frente.
     *
     * Ontem porque um alarme do dia anterior ainda pode estar por disparar (a véspera das 20:00, por
     * exemplo), e os três tipos para não deixar nenhum para trás.
     */
    private const val DIAS_ATRAS = 1L
    private const val DIAS_A_FRENTE = 9L

    /** Atraso do botão "Testar daqui a 1 minuto". */
    private const val MINUTOS_DO_TESTE = 1L

    /** O reagendamento disparado da UI, que não pode esperar pela leitura da base de dados. */
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Põe a janela de alarmes a bater com o que está na base de dados.
     *
     * É idempotente: cancela o que marcou antes (os três tipos, de ontem a nove dias) e volta a
     * marcar. Chamar isto duas vezes seguidas deixa o mesmo conjunto de alarmes.
     *
     * Avisos desligados não marcam nada: cancelam tudo, notificações visíveis incluídas.
     */
    suspend fun reagendar(context: Context) {
        val app = context.applicationContext as? PreditApplication ?: return

        if (!NotificacoesStore(app).ligadas()) {
            cancelarTodos(app)
            return
        }

        NotificationHelper.garantirCanal(app)

        val alarmManager = alarmes(app)
        val exato = podeMarcarExatos(app)

        cancelarJanela(app)

        val hoje = LocalDate.now()
        val turnos = TurnoDoDiaRepository(app.database).obterVarios(
            deEpochDay = hoje.toEpochDay(),
            ateEpochDay = hoje.plusDays(DIAS_DE_AVISOS.toLong()).toEpochDay()
        )

        val agora = LocalDateTime.now()
        avisosAMarcar(agora, turnos, DIAS_DE_AVISOS).forEach { aviso ->
            marcar(
                context = app,
                alarmManager = alarmManager,
                codigo = requestCode(aviso.epochDay, aviso.tipo),
                epochDay = aviso.epochDay,
                tipo = aviso.tipo,
                millis = aviso.instante.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                exato = exato
            )
        }
    }

    /**
     * O mesmo que [reagendar], para quem chama de um sítio que não é uma corrotina (o `onClick` de
     * um botão, o fim de uma gravação).
     *
     * Não devolve nada e não atira: um aviso que não se reagendou é um aviso desatualizado, não um
     * erro que possa estragar a gravação que o pediu.
     */
    fun reagendarEmSegundoPlano(context: Context) {
        val app = context.applicationContext
        escopo.launch {
            try {
                reagendar(app)
            } catch (e: Exception) {
                Log.w(TAG, "Não consegui reagendar os avisos de turno", e)
            }
        }
    }

    /** Desliga tudo: os alarmes da janela e as notificações já visíveis. */
    fun cancelarTodos(context: Context) {
        cancelarJanela(context)
        // A app só usa notificações para estes avisos, por isso o cancelAll não apanha mais nada.
        NotificationManagerCompat.from(context).cancelAll()
    }

    /**
     * Marca o aviso de teste para daqui a um minuto, com o turno de amanhã (ou o de hoje, quando
     * amanhã não há).
     *
     * É o teste que interessa ao utilizador: bloquear o telemóvel e ver se o aviso chega. O alarme
     * é exato (ou o mais próximo disso que o sistema permitir) e acorda o aparelho do Doze, tal e
     * qual como os avisos a sério.
     *
     * Devolve `false` quando não há turno nenhum para anunciar.
     */
    suspend fun testarDaqui1Minuto(context: Context): Boolean {
        val app = context.applicationContext as? PreditApplication ?: return false
        val turno = proximoTurno(app) ?: return false

        NotificationHelper.garantirCanal(app)
        marcar(
            context = app,
            alarmManager = alarmes(app),
            codigo = requestCode(turno.epochDay, TipoAviso.TESTE),
            epochDay = turno.epochDay,
            tipo = TipoAviso.TESTE,
            millis = System.currentTimeMillis() + MINUTOS_DO_TESTE * 60_000L,
            exato = podeMarcarExatos(app)
        )
        return true
    }

    /**
     * Mostra já, sem esperar por nenhuma hora, o aviso do próximo turno que houver — amanhã ou, se
     * amanhã não houver turno, hoje. É o botão "Testar aviso" do ecrã Mais.
     *
     * Devolve `false` quando não há turno nenhum para anunciar, para a UI o poder dizer em vez de
     * ficar à espera de uma notificação que nunca sai.
     */
    suspend fun mostrarAvisoDeTeste(context: Context): Boolean {
        val app = context.applicationContext as? PreditApplication ?: return false
        val turno = proximoTurno(app) ?: return false

        NotificationHelper.mostrarNotificacaoTurno(
            context = app,
            id = NotificationHelper.ID_TESTE,
            turno = turno,
            tipo = TipoAviso.TESTE
        )
        return true
    }

    /**
     * O sistema deixa marcar alarmes exatos?
     *
     * Antes do Android 12 não há permissão nenhuma e a resposta é sempre sim. A partir do 12 a app
     * tem de ter "Alarmes e lembretes" (`SCHEDULE_EXACT_ALARM`); sem ela os avisos continuam a ser
     * marcados, mas o sistema pode atrasá-los uns minutos.
     */
    fun podeMarcarExatos(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmes(context).canScheduleExactAlarms()
        } else {
            true
        }

    /** Abre o ecrã "Alarmes e lembretes" desta app, ou `null` antes do Android 12 (não há nada a
     * permitir lá). Quem chama usa um launcher, para reler a permissão à volta. */
    fun intentDeAlarmesExatos(context: Context): Intent? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            null
        } else {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:${context.packageName}"))
        }

    /** O primeiro turno a anunciar: o de amanhã, ou o de hoje quando amanhã não há. */
    private suspend fun proximoTurno(app: PreditApplication) =
        TurnoDoDiaRepository(app.database).let { repositorio ->
            val hoje = LocalDate.now()
            repositorio.obter(hoje.plusDays(1).toEpochDay()) ?: repositorio.obter(hoje.toEpochDay())
        }

    /** Cancela os alarmes da janela anterior: os três tipos, de ontem a nove dias à frente. */
    private fun cancelarJanela(context: Context) {
        val hoje = LocalDate.now().toEpochDay()
        for (dia in (hoje - DIAS_ATRAS)..(hoje + DIAS_A_FRENTE)) {
            TipoAviso.values().forEach { tipo -> cancelar(context, requestCode(dia, tipo)) }
        }
    }

    private fun cancelar(context: Context, codigo: Int) {
        // O mesmo Intent, sem extras: um PendingIntent compara-se pelo requestCode e pelo Intent,
        // não pelos extras que leva dentro.
        val pendente = PendingIntent.getBroadcast(
            context,
            codigo,
            Intent(context, AvisoTurnoReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        alarmes(context).cancel(pendente)
        pendente.cancel()
    }

    /**
     * Marca um alarme.
     *
     * [exato] falso (Android 12+ sem a permissão dos alarmes) cai no `setAndAllowWhileIdle`: o
     * sistema escolhe a hora, e o aviso pode chegar uns minutos atrasado — mas chega.
     */
    private fun marcar(
        context: Context,
        alarmManager: AlarmManager,
        codigo: Int,
        epochDay: Long,
        tipo: TipoAviso,
        millis: Long,
        exato: Boolean
    ) {
        val intent = Intent(context, AvisoTurnoReceiver::class.java)
            .putExtra(AvisoTurnoReceiver.EXTRA_EPOCH_DAY, epochDay)
            .putExtra(AvisoTurnoReceiver.EXTRA_TIPO, tipo.name)

        val pendente = PendingIntent.getBroadcast(
            context,
            codigo,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (exato) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendente)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendente)
            }
        } catch (e: SecurityException) {
            // A permissão dos alarmes exatos pode ser retirada entre a verificação e a marcação.
            Log.w(TAG, "Sem alarmes exatos para o aviso de $tipo de $epochDay", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendente)
        }
    }

    private fun alarmes(context: Context): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
}
