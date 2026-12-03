package pt.haconnect.predit.ui.notificacoes

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * O planeador do dia: corre às 00:05 e marca o aviso de 1 hora antes do turno de hoje.
 *
 * O agendamento com a hora exata é um pedido único (ver [AgendadorNotificacoes]), e o WorkManager
 * não sabe sozinho que um turno às 16:00 é às 16:00. Alguém tem de ir à base de dados — depois da
 * meia-noite, quando o dia já é o de hoje — e traduzir o turno num atraso em milissegundos. É este
 * worker que faz isso, uma vez por dia.
 *
 * Também é este worker que o [AgendadorNotificacoes.agendar] corre logo ao ligar as notificações:
 * sem isso, quem ligasse a opção às 10:00 de um dia de turno às 16:00 só receberia o aviso no dia
 * seguinte.
 */
class NotificacaoPlaneadorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            AgendadorNotificacoes.agendarHoraAntesDeHoje(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível agendar o aviso de 1 hora antes", e)
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    private companion object {
        const val TAG = "Predit"
    }
}
