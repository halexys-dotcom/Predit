package pt.haconnect.predit.ui.notificacoes

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.TurnoDoDiaRepository
import pt.haconnect.predit.domain.calc.TipoAviso
import pt.haconnect.predit.domain.calc.deveAnunciarHoraAntes
import pt.haconnect.predit.domain.calc.minutosAteInicio

/**
 * O alarme de um turno a tocar: mostra a notificação e volta a esticar a janela.
 *
 * O alarme leva só o dia e o tipo — nunca o texto. Antes de mostrar, volta a ler o turno na base de
 * dados: um turno que o utilizador mudou (ou apagou) depois de o alarme ter sido marcado é
 * respeitado, e um dia que entretanto ficou de folga não mostra nada.
 *
 * Cada disparo reagenda a janela de avisos. É assim que ela anda para a frente sem depender de
 * nenhum trabalho periódico: o alarme de hoje marca o do último dia da janela.
 *
 * Antes de mostrar, confirma que os avisos continuam ligados nas Definições do Android
 * (`NotificationHelper.avisosAtivos`): quem os desliga por lá não pode receber um aviso que já
 * estava na fila.
 */
class AvisoTurnoReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, Long.MIN_VALUE)
        if (epochDay == Long.MIN_VALUE) return

        val nomeDoTipo = intent.getStringExtra(EXTRA_TIPO) ?: return
        val tipo = TipoAviso.values().firstOrNull { it.name == nomeDoTipo } ?: return

        val app = context.applicationContext
        val pendente = goAsync()

        // A leitura da base de dados não pode acontecer no fio principal, e o goAsync() existe
        // precisamente para o receiver sobreviver até a corrotina acabar.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                mostrar(app, epochDay, tipo)
            } catch (e: Exception) {
                Log.w(TAG, "Não consegui mostrar o aviso de turno de $epochDay", e)
            } finally {
                try {
                    // A janela anda um dia por cada aviso: o de hoje marca o último dos oito dias.
                    AgendadorAvisos.reagendar(app)
                } catch (e: Exception) {
                    Log.w(TAG, "Não consegui reagendar os avisos de turno", e)
                }
                pendente.finish()
            }
        }
    }

    private suspend fun mostrar(context: Context, epochDay: Long, tipo: TipoAviso) {
        val app = context as? PreditApplication ?: return

        // Os avisos podem ter sido desligados nas Definições do Android depois de este alarme ter
        // sido marcado: o ReagendarAvisosReceiver trata de os cancelar, mas um alarme já na fila
        // ainda chega aqui. Um aviso que o utilizador desligou não se mostra.
        if (!NotificationHelper.avisosAtivos(app)) return

        val turno = TurnoDoDiaRepository(app.database).obter(epochDay) ?: return

        val minutos = minutosAteInicio(turno.epochDay, turno.inicioMin)
        val valeAPena = when (tipo) {
            // A véspera só avisa de um turno que ainda não começou.
            TipoAviso.VESPERA -> minutos > 0
            // Uma hora antes com uma margem larga para o sistema poder atrasar o alarme.
            TipoAviso.HORA_ANTES -> deveAnunciarHoraAntes(minutos)
            // O aviso de teste sai sempre: é o utilizador que o pediu.
            TipoAviso.TESTE -> true
        }
        if (!valeAPena) return

        NotificationHelper.mostrarNotificacaoTurno(
            context = context,
            id = idDoAviso(tipo, epochDay),
            turno = turno,
            tipo = tipo
        )
    }

    /**
     * O id da notificação: 1001 na véspera, 1999 no teste e 2000 + dia no aviso de 1 hora antes.
     *
     * O resto da divisão por 1000 (e não o dia inteiro) mantém o id curto e continua a distinguir
     * os dias da janela, que são no máximo nove.
     */
    private fun idDoAviso(tipo: TipoAviso, epochDay: Long): Int = when (tipo) {
        TipoAviso.VESPERA -> NotificationHelper.ID_VESPERA
        TipoAviso.HORA_ANTES -> NotificationHelper.ID_HORA_ANTES_BASE + (epochDay % 1000L).toInt()
        TipoAviso.TESTE -> NotificationHelper.ID_TESTE
    }

    companion object {
        /** O dia do turno que o alarme anuncia, em epochDay. */
        const val EXTRA_EPOCH_DAY = "pt.haconnect.predit.avisos.epochDay"

        /** O [TipoAviso], pelo nome. Ver [EXTRA_EPOCH_DAY]. */
        const val EXTRA_TIPO = "pt.haconnect.predit.avisos.tipo"

        private const val TAG = "Predit"
    }
}
