package pt.haconnect.predit.ui.notificacoes

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import pt.haconnect.predit.MainActivity
import pt.haconnect.predit.R
import pt.haconnect.predit.domain.calc.TipoAviso
import pt.haconnect.predit.domain.calc.TurnoDoDia
import pt.haconnect.predit.domain.calc.avisosAtivos
import pt.haconnect.predit.domain.calc.textoDoAviso
import pt.haconnect.predit.domain.calc.textoExpandidoDoAviso
import pt.haconnect.predit.domain.calc.tituloDoAviso

/**
 * O canal e a construção das notificações de turno.
 *
 * Um canal só para os avisos de turno (e não o canal `default` do sistema): quem quiser silenciar
 * estes lembretes fá-lo nas Definições sem perder os avisos de atualização da app.
 *
 * O ícone pequeno (o da barra de estado) tem de ser uma silhueta: o Android usa o canal alfa e
 * pinta-o de branco. O `ic_launcher.png` é opaco (fundo incluído) e apareceria como um quadrado
 * branco; o `ic_launcher_foreground.png` é o mesmo logo sem fundo, e é esse que serve.
 *
 * **Não há ícone grande.** Havia, e era o mesmo logo: num Honor o sistema desenha-o também do lado
 * esquerdo, e a notificação mostrava o ícone duas vezes. O ícone pequeno já identifica a app.
 */
object NotificationHelper {

    /** O id do canal. Tem de continuar a ser este: mudá-lo cria um canal novo no telemóvel. */
    const val CANAL_TURNOS = "shift_reminders"

    /** Id fixo do aviso da véspera: um por dia, e o de hoje substitui o de ontem. */
    const val ID_VESPERA = 1001

    /** Base do id do aviso de 1 hora antes. Soma-se o epochDay para dois dias não colidirem. */
    const val ID_HORA_ANTES_BASE = 2000

    /** Id do aviso pedido à mão no botão de teste do ecrã Acerca (só em builds de debug). */
    const val ID_TESTE = 1999

    private const val TAG = "Predit"

    /**
     * Cria o canal. Chamar é inofensivo: se já existir, o Android ignora os valores novos.
     *
     * O nome e a descrição são o que o utilizador lê em Definições › Apps › Predit › Notificações:
     * "Avisos de turno" e "Aviso na véspera às 20:00 e 1 hora antes de cada turno". É lá — e não
     * dentro da app — que se ligam e desligam os avisos.
     */
    fun garantirCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(
            CANAL_TURNOS,
            "Avisos de turno",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Aviso na véspera às 20:00 e 1 hora antes de cada turno"
            enableVibration(true)
        }
        NotificationManagerCompat.from(context).createNotificationChannel(canal)
    }

    /**
     * O sistema deixa a app notificar?
     *
     * Antes do Android 13 não há permissão de notificações: quem manda é o interruptor geral das
     * Definições, e o `notify` respeita-o sozinho. A partir do 13 é preciso POST_NOTIFICATIONS.
     */
    fun podeNotificar(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * O canal dos avisos está bloqueado nas Definições?
     *
     * É o interruptor "Avisos de turno" dentro das notificações da app: desligá-lo deixa a app
     * notificar mas cala este canal. Um canal que ainda não existe (primeira abertura) não está
     * bloqueado.
     */
    fun canalBloqueado(context: Context): Boolean {
        val canal = NotificationManagerCompat.from(context).getNotificationChannel(CANAL_TURNOS)
            ?: return false
        return canal.importance == NotificationManager.IMPORTANCE_NONE
    }

    /**
     * Os avisos de turno estão ativos?
     *
     * A app não tem interruptor próprio: quem manda é o Android. Ativos quando o sistema deixa a
     * app notificar ([podeNotificar] — o interruptor das notificações da app, que no Android 13+ é
     * também a permissão `POST_NOTIFICATIONS`) e o canal não está bloqueado ([canalBloqueado]).
     *
     * É esta a resposta que o `AgendadorAvisos` usa para marcar ou cancelar os alarmes, e a que o
     * `AvisoTurnoReceiver` volta a confirmar antes de mostrar um aviso.
     */
    fun avisosAtivos(context: Context): Boolean =
        avisosAtivos(podeNotificar(context), canalBloqueado(context))

    /**
     * Mostra um aviso de turno.
     *
     * O título é o contexto e as horas ("Amanhã · 17:00-07:00"), o texto os postos ("CC CE / PMR ES
     * / FigoM ES") e, ao expandir, o `BigTextStyle` mostra-os inteiros com a duração por baixo
     * ("… \nTurno de 14 h"). O título nunca se repete no `bigText`.
     *
     * [tipo] decide o título: o aviso da véspera diz "Amanhã", o de 1 hora antes "Daqui a 1 hora".
     *
     * Sem permissão não faz nada (e regista-o): um alarme não pode pedir permissões, e rebentar por
     * causa disso perderia o aviso seguinte.
     */
    @SuppressLint("MissingPermission")
    fun mostrarNotificacaoTurno(
        context: Context,
        id: Int,
        turno: TurnoDoDia,
        tipo: TipoAviso
    ) {
        if (!podeNotificar(context)) {
            Log.i(TAG, "Aviso de turno não mostrado: sem permissão de notificações")
            return
        }
        garantirCanal(context)

        val abrirApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificacao = NotificationCompat.Builder(context, CANAL_TURNOS)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            // "Amanhã · 17:00-07:00": uma linha, que cabe sempre.
            .setContentTitle(tituloDoAviso(turno, tipo))
            // "CC CE / PMR ES / FigoM ES" — os postos, ou a duração quando não há posto.
            .setContentText(textoDoAviso(turno))
            // Expandida: os postos inteiros e a duração, sem o título por cima outra vez.
            .setStyle(NotificationCompat.BigTextStyle().bigText(textoExpandidoDoAviso(turno)))
            // O Android trata-o como um lembrete: prioridade e agrupamento certos, e o modo
            // silencioso do sistema pode adiá-lo em vez de o deitar fora.
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(abrirApp)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notificacao)
        } catch (e: SecurityException) {
            // A permissão pode ser retirada entre a verificação e o notify.
            Log.w(TAG, "Aviso de turno não mostrado", e)
        }
    }
}
