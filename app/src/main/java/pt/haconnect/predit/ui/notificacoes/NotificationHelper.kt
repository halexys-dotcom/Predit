package pt.haconnect.predit.ui.notificacoes

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import pt.haconnect.predit.MainActivity
import pt.haconnect.predit.R
import pt.haconnect.predit.domain.calc.TurnoDoDia
import pt.haconnect.predit.domain.calc.avisoExpandido

/**
 * O canal e a construção das notificações de turno.
 *
 * Um canal só para os avisos de turno (e não o canal `default` do sistema): quem quiser silenciar
 * estes lembretes fá-lo nas Definições sem perder os avisos de atualização da app.
 *
 * O ícone grande é o da app, a cores, à direita da notificação. O ícone pequeno (o da barra de
 * estado) tem de ser uma silhueta: o Android usa o canal alfa e pinta-o de branco. O
 * `ic_launcher.png` é opaco (fundo incluído) e apareceria como um quadrado branco; o
 * `ic_launcher_foreground.png` é o mesmo logo sem fundo, e é esse que serve.
 */
object NotificationHelper {

    /** O id do canal. Tem de continuar a ser este: mudá-lo cria um canal novo no telemóvel. */
    const val CANAL_TURNOS = "shift_reminders"

    /** Id fixo do aviso da véspera: um por dia, e o de hoje substitui o de ontem. */
    const val ID_VESPERA = 1001

    /** Base do id do aviso de 1 hora antes. Soma-se o epochDay para dois dias não colidirem. */
    const val ID_HORA_ANTES_BASE = 2000

    /** Id do aviso pedido pelo botão "Testar aviso" do ecrã Mais. */
    const val ID_TESTE = 1999

    private const val TAG = "Predit"

    /** Cria o canal. Chamar é inofensivo: se já existir, o Android ignora os valores novos. */
    fun garantirCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(
            CANAL_TURNOS,
            "Avisos de turno",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Aviso na véspera (20:00) e 1 hora antes de cada turno"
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
     * Mostra um aviso de turno.
     *
     * O título é só o posto ("CC CE / PMR ES"), o corpo as horas e o contexto ("17:00-07:00 ·
     * Turno de amanhã") e, ao expandir, o `BigTextStyle` repete os postos por cima do corpo — é a
     * única forma de um título comprido poder ser lido por inteiro.
     *
     * Sem permissão não faz nada (e regista-o): um worker não pode pedir permissões, e rebentar por
     * causa disso perderia o agendamento seguinte.
     */
    @SuppressLint("MissingPermission")
    fun mostrarNotificacaoTurno(
        context: Context,
        id: Int,
        turno: TurnoDoDia,
        mensagem: String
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
            .setLargeIcon(iconeDaLancher(context))
            // "CC CE / PMR ES · 17:00-07:00": posto e horas numa linha, sem repetir nada no corpo.
            .setContentTitle(turno.titulo)
            .setContentText(mensagem)
            // Expandida: o mesmo título e, por baixo, o contexto — o corpo curto já não se repete.
            .setStyle(NotificationCompat.BigTextStyle().bigText(avisoExpandido(turno, mensagem)))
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

    /**
     * O ícone da app a cores, para o lado direito da notificação.
     *
     * Não se usa `BitmapFactory.decodeResource`: a partir do Android 8 o `R.mipmap.ic_launcher` é
     * um *adaptive icon* (XML, `mipmap-anydpi-v26`), não um PNG, e o `BitmapFactory` devolve `null`
     * — a notificação ficava sem ícone. Desenhar o drawable num bitmap funciona nos dois casos (XML
     * no 8+, PNG antes disso).
     */
    private fun iconeDaLancher(context: Context): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return null
        val lado = maxOf(drawable.intrinsicWidth, drawable.intrinsicHeight).coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, lado, lado)
        drawable.draw(canvas)
        return bitmap
    }
}
