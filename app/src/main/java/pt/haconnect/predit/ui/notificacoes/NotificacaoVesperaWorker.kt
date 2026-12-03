package pt.haconnect.predit.ui.notificacoes

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.TurnoDoDiaRepository
import pt.haconnect.predit.domain.calc.MENSAGEM_VESPERA
import java.time.LocalDate

/**
 * O aviso da véspera: às 20:00 diz o turno de **amanhã**.
 *
 * Título "CC ES · 13:00-21:00", corpo "Turno de amanhã". Sem turno amanhã (folga, férias, um dia
 * que o PDF não tem) não há aviso — o silêncio é a resposta correta.
 *
 * A data vem de `LocalDate.now()`, não de um `inputData`: o pedido é periódico e o dia muda entre
 * execuções, por isso o worker pergunta sempre pelo dia seguinte ao de agora.
 */
class NotificacaoVesperaWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PreditApplication ?: return Result.success()
        val amanha = LocalDate.now().plusDays(1)

        val turno = try {
            TurnoDoDiaRepository(app.database).obter(amanha.toEpochDay())
        } catch (e: Exception) {
            // Room indisponível (restauro a meio, ficheiro bloqueado): vale a pena tentar mais tarde,
            // mas não para sempre — um aviso de turno não justifica uma fila em retry eterno.
            Log.w(TAG, "Não foi possível ler o turno de amanhã", e)
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        } ?: return Result.success()

        NotificationHelper.mostrarNotificacaoTurno(
            context = applicationContext,
            id = NotificationHelper.ID_VESPERA,
            turno = turno,
            mensagem = MENSAGEM_VESPERA
        )
        return Result.success()
    }

    private companion object {
        const val TAG = "Predit"
    }
}
