package pt.haconnect.predit.ui.notificacoes

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Repõe os alarmes quando o sistema os perde.
 *
 * O [AlarmManager] guarda os alarmes na memória do sistema: um reinício do telemóvel deita-os fora,
 * uma atualização da app também (o pacote é substituído e os `PendingIntent` deixam de valer), e
 * uma mudança de hora faz com que os instantes que estavam marcados deixem de corresponder às 20:00
 * e à hora de entrada. Um alarme de um só disparo não se repete sozinho — sem este receiver, os
 * avisos morriam no primeiro reinício.
 *
 * Só reage a ações do sistema. Não tem permissão para ser chamado por outras apps: `exported="true"`
 * é obrigatório para as receber, e o filtro de ações é o que limita o que lhe podem pedir.
 */
class ReagendarAvisosReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val acao = intent.action ?: return
        if (acao !in ACOES) return

        val app = context.applicationContext
        val pendente = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AgendadorAvisos.reagendar(app)
            } catch (e: Exception) {
                Log.w(TAG, "Não consegui repor os avisos de turno depois de $acao", e)
            } finally {
                pendente.finish()
            }
        }
    }

    companion object {
        private const val TAG = "Predit"

        /** As ações do sistema que invalidam (ou podem invalidar) os alarmes marcados. */
        private val ACOES = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            // Mudar a hora do telemóvel: os instantes marcados deixam de ser as 20:00 certas.
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // O utilizador acabou de permitir (ou retirar) os alarmes exatos.
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
