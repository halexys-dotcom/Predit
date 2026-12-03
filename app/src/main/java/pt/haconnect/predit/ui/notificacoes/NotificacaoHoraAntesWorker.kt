package pt.haconnect.predit.ui.notificacoes

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.TurnoDoDiaRepository
import pt.haconnect.predit.domain.calc.MENSAGEM_HORA_ANTES
import pt.haconnect.predit.domain.calc.deveAnunciarHoraAntes
import pt.haconnect.predit.domain.calc.minutosAteInicio
import java.time.LocalDate

/**
 * O aviso de 1 hora antes: título "CC ES · 13:00-21:00", corpo "Turno de hoje".
 *
 * Não é periódico. O [AgendadorNotificacoes] cria um pedido único com o atraso exato (hora de
 * entrada menos 60 minutos) e diz-lhe de que dia se trata em [CHAVE_EPOCH_DAY] — um aviso marcado
 * para as 07:00 de terça não pode ir ler o turno de quarta.
 *
 * O worker volta a confirmar a hora antes de falar. O WorkManager promete "não antes de", mas não
 * "exatamente a esta hora": entre Doze, bateria poupada e o telemóvel desligado, o pedido pode
 * chegar com o turno já a começar. [deveAnunciarHoraAntes] é que decide se ainda vale a pena.
 */
class NotificacaoHoraAntesWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PreditApplication ?: return Result.success()
        val epochDay = inputData.getLong(CHAVE_EPOCH_DAY, LocalDate.now().toEpochDay())

        val turno = try {
            TurnoDoDiaRepository(app.database).obter(epochDay)
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível ler o turno do dia $epochDay", e)
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        } ?: return Result.success()

        val minutos = minutosAteInicio(turno.epochDay, turno.inicioMin)
        if (!deveAnunciarHoraAntes(minutos)) {
            Log.i(TAG, "Aviso de 1 hora antes ignorado: faltam $minutos min para o turno")
            return Result.success()
        }

        NotificationHelper.mostrarNotificacaoTurno(
            context = applicationContext,
            id = NotificationHelper.ID_HORA_ANTES_BASE + (turno.epochDay % 1000).toInt(),
            turno = turno,
            mensagem = MENSAGEM_HORA_ANTES
        )
        return Result.success()
    }

    companion object {
        /** O dia do turno, em epochDay. Ver [AgendadorNotificacoes.agendarHoraAntesDeHoje]. */
        const val CHAVE_EPOCH_DAY = "epochDay"

        private const val TAG = "Predit"
    }
}
