package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Os avisos de turno (véspera às 20:00 e 1 hora antes).
 *
 * Tudo o que aqui está é aritmética e formatação: não conhece Android, base de dados nem
 * AlarmManager. É essa separação que permite testar num JVM o que o utilizador vai ler na
 * notificação — o texto, a hora a que toca e o turno que ele anuncia — sem emulador.
 *
 * Quem junta os dados é o [pt.haconnect.predit.data.repository.TurnoDoDiaRepository]; quem marca
 * os alarmes é o `AgendadorAvisos`, e quem os transforma em notificação é o `AvisoTurnoReceiver`
 * (ambos em `ui/notificacoes`).
 */

/**
 * Os dois avisos recorrentes e o aviso pedido à mão no ecrã Acerca (só em builds de debug).
 *
 * A ordem faz parte do contrato: [requestCode] soma o ordinal, por isso um tipo novo entra no
 * fim e nunca à frente dos que já existem.
 */
enum class TipoAviso { VESPERA, HORA_ANTES, TESTE }

/**
 * Um alarme a marcar: o dia que ele anuncia, o tipo e o instante exato.
 *
 * [epochDay] é o dia **do turno** (não o do disparo): é o que o receiver volta a ler na base de
 * dados e o que identifica o aviso na hora de o cancelar.
 */
data class AvisoAgendado(
    val epochDay: Long,
    val tipo: TipoAviso,
    val instante: LocalDateTime
)

/** Hora do aviso da véspera. O pedido do utilizador: 20:00 do dia anterior ao turno. */
const val HORA_VESPERA = 20

/** Quantos minutos antes da entrada toca o segundo aviso. */
const val MINUTOS_ANTES_DO_TURNO = 60L

/** Até quantos dias à frente se marcam avisos. A janela anda um dia por cada aviso disparado. */
const val DIAS_DE_AVISOS = 8

/**
 * O turno que uma notificação anuncia: as horas e o posto do dia.
 *
 * [posto] é `null` quando não se sabe qual é. Não se inventa um nome: o texto fica com a duração
 * ("Turno de 8 h"), que é informação verdadeira.
 */
data class TurnoDoDia(
    val epochDay: Long,
    val inicioMin: Int,
    val fimMin: Int,
    val posto: String?
) {
    /** "16:00-07:00", como o utilizador lê a escala. Turnos da noite atravessam a meia-noite. */
    val horario: String get() = "${formatarHoraMin(inicioMin)}-${formatarHoraMin(fimMin)}"

    /** Duração sem pausa: um aviso é um lembrete, não um recibo. */
    val duracaoMin: Int get() = duracaoMinutos(inicioMin, fimMin, 0)

    /** A duração como o aviso a escreve: "14 h", "8 h", "7 h 30 min". */
    val duracaoCurta: String get() = formatarDuracaoCurta(duracaoMin)

    /**
     * Os postos do dia prontos a ler: "CC CE / PMR ES / FigoM ES".
     *
     * Os postos de um dia chegam da base de dados unidos por " + " ("CC CE + PMR ES"), porque é
     * assim que a importação os guarda. Na notificação o separador é " / ", com espaços: lê-se
     * como uma lista e não deixa um "+" a fazer lembrar uma soma.
     */
    val postosFormatados: String get() = formatarPostos(posto)
}

/**
 * "CC CE + PMR ES + FigoM ES" -> "CC CE / PMR ES / FigoM ES", sem postos repetidos.
 *
 * Divide por "+" e por "/" para valer tanto para o que está gravado como para um texto que já venha
 * separado por barras, e o `distinct` protege de um dia em que o PDF repita o mesmo posto.
 */
private fun formatarPostos(posto: String?): String =
    posto.orEmpty()
        .split('+', '/')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" / ")

/**
 * O turno a anunciar para [epochDay], ou `null` quando não há nada para anunciar.
 *
 * As regras são as da grelha ([tipoDoChip]), pela mesma ordem em que o utilizador vê o dia:
 *
 * 1. **uma ausência efetiva cala o aviso** — férias, baixa ou folga: não se avisa um turno que
 *    não vai acontecer;
 * 2. **as horas do próprio dia mandam**, quando existem: num dia importado do PDF são as do PDF, e
 *    num dia editado pelo utilizador são as que ele registou. Um registo a 00:00-00:00 é uma folga
 *    escrita à mão e não tem turno para anunciar;
 * 3. **sem linha do dia, no modo PDF não há aviso**: a escala é o PDF, e o que ele não tem é um dia
 *    que ninguém sabe se é de trabalho. Inventar um turno a partir do nada seria pior do que o
 *    silêncio;
 * 4. **na rotação o turno é o tipo projetado**, quando é de categoria TRABALHO.
 *
 * [tipoProjetado] é o tipo efetivo do dia já resolvido (projeção da rotação, ou o tipo da ausência
 * quando ela é efetiva). [diaReal] é a linha de `dia_real` do dia, se existir.
 *
 * O posto vem da linha do dia e, quando ela não o tem (rotação, ou dias importados antes de o
 * posto existir), do nome do tipo de turno. Sem nenhum dos dois o post fica desconhecido e o título
 * da notificação mostra só as horas — um aviso sem posto ainda é melhor do que um posto inventado.
 */
fun turnoParaAnuncio(
    epochDay: Long,
    tipoEscala: String,
    diaReal: DiaReal?,
    ausenciaEfetiva: Ausencia?,
    tipoProjetado: TipoTurno?
): TurnoDoDia? {
    if (ausenciaEfetiva != null) return null

    if (diaReal != null) {
        val duracao = duracaoMinutos(diaReal.inicioMin, diaReal.fimMin, diaReal.pausaMin)
        if (duracao <= 0) return null
        return TurnoDoDia(
            epochDay = epochDay,
            inicioMin = diaReal.inicioMin,
            fimMin = diaReal.fimMin,
            posto = postoDoTurno(diaReal.posto, tipoProjetado)
        )
    }

    if (tipoEscala == TIPO_ESCALA_PDF_MENSAL) return null

    val tipo = tipoProjetado ?: return null
    if (tipo.categoria != CategoriaTurno.TRABALHO) return null
    if (duracaoMinutos(tipo.inicioMin, tipo.fimMin, tipo.pausaMin) <= 0) return null

    return TurnoDoDia(
        epochDay = epochDay,
        inicioMin = tipo.inicioMin,
        fimMin = tipo.fimMin,
        posto = postoDoTurno(null, tipo)
    )
}

/** O nome que o aviso mostra, ou `null` quando não se sabe. Ver [turnoParaAnuncio]. */
private fun postoDoTurno(posto: String?, tipoProjetado: TipoTurno?): String? =
    posto?.takeIf { it.isNotBlank() }
        ?: tipoProjetado?.nome?.takeIf { it.isNotBlank() }

/**
 * O título do aviso: uma linha, que cabe sempre, e o contexto à frente das horas.
 *
 * "Amanhã · 17:00-07:00" na véspera, "Daqui a 1 hora · 17:00-07:00" uma hora antes. Os postos
 * saíram daqui de propósito: são o que pode ser comprido ("CC CE / PMR ES / FigoM ES") e o título
 * tem uma linha só. O corpo é que os mostra, inteiros.
 *
 * O aviso de teste anuncia-se como tal: pode apanhar o turno de hoje (amanhã não tem nenhum), e
 * "Amanhã" seria mentira.
 */
fun tituloDoAviso(turno: TurnoDoDia, tipo: TipoAviso): String = when (tipo) {
    TipoAviso.VESPERA -> "Amanhã · ${turno.horario}"
    TipoAviso.HORA_ANTES -> "Daqui a 1 hora · ${turno.horario}"
    TipoAviso.TESTE -> "Aviso de teste · ${turno.horario}"
}

/**
 * O texto da notificação recolhida: os postos do dia, ou a duração quando não se sabe o posto.
 *
 * "CC CE / PMR ES / FigoM ES" — e "Turno de 8 h" num dia sem posto conhecido, que é a única
 * coisa verdadeira que resta para dizer.
 */
fun textoDoAviso(turno: TurnoDoDia): String =
    turno.postosFormatados.ifEmpty { "Turno de ${turno.duracaoCurta}" }

/**
 * O texto da notificação expandida: os postos completos e, por baixo, a duração.
 *
 * "CC CE / PMR ES / FigoM ES\nTurno de 14 h". Nunca inclui o título — o Android mostra-o já por
 * cima do `bigText`, e repeti-lo dava a mesma linha duas vezes no ecrã. Sem posto conhecido é o
 * mesmo texto da notificação recolhida.
 */
fun textoExpandidoDoAviso(turno: TurnoDoDia): String =
    if (turno.postosFormatados.isEmpty()) {
        textoDoAviso(turno)
    } else {
        "${turno.postosFormatados}\nTurno de ${turno.duracaoCurta}"
    }

/**
 * A duração em horas e minutos: 450 -> "7 h 30 min", 840 -> "14 h", 30 -> "30 min".
 *
 * Ao contrário do [formatarHoraMin], que escreve "07:30" para o relógio, aqui lê-se "7 h 30 min":
 * é uma duração, não uma hora do dia.
 */
fun formatarDuracaoCurta(minutos: Int): String {
    val horas = minutos / 60
    val resto = minutos % 60
    return when {
        resto == 0 -> "$horas h"
        horas == 0 -> "$resto min"
        else -> "$horas h $resto min"
    }
}

/** O instante em que o turno começa. Um turno das 23:00 começa no próprio dia. */
fun instanteDeInicio(epochDay: Long, inicioMin: Int): LocalDateTime =
    LocalDate.ofEpochDay(epochDay).atStartOfDay().plusMinutes(inicioMin.toLong())

/**
 * Quantos minutos faltam para o turno começar, vistos de [agora]. Negativo depois de ele começar.
 *
 * Um turno que atravessa a meia-noite (16:00-07:00) tem o início no próprio dia, por isso esta
 * conta serve tal e qual para os dois tipos de turno.
 */
fun minutosAteInicio(
    epochDay: Long,
    inicioMin: Int,
    agora: LocalDateTime = LocalDateTime.now()
): Long = Duration.between(agora, instanteDeInicio(epochDay, inicioMin)).toMinutes()

/**
 * Se ainda vale a pena avisar "daqui a 1 hora".
 *
 * O alarme é pedido para exatamente 60 minutos antes, mas o Android pode atrasá-lo (Doze, bateria
 * poupada, telemóvel bloqueado). A janela é [-5, 75] minutos: os 15 minutos a mais são a margem
 * para esse atraso, e os 5 atrás são o alarme que chega com o turno já a começar por segundos. Um
 * aviso que chegue muito depois disso não avisa nada e só confunde, e por isso não sai.
 *
 * Ao contrário do que acontecia com o planeador das 00:05, um turno às 00:30 tem aviso: o alarme
 * das 23:30 do dia anterior é marcado como qualquer outro.
 */
fun deveAnunciarHoraAntes(minutosAteInicio: Long): Boolean = minutosAteInicio in -5..75

/**
 * Os avisos dos próximos [dias] dias que ainda estão no futuro, por ordem de disparo.
 *
 * - **véspera**: às [HORA_VESPERA] do dia anterior ao turno;
 * - **1 hora antes**: à hora de entrada menos [MINUTOS_ANTES_DO_TURNO]. Um turno às 00:30 fica com
 *   o aviso às 23:30 do dia anterior — é para isto que serve marcar cada aviso pelo instante, em
 *   vez de ter um planeador a correr à meia-noite.
 *
 * [turnos] são os dias que têm turno a anunciar (o que o [pt.haconnect.predit.data.repository.TurnoDoDiaRepository]
 * devolve); um dia que não esteja no mapa é uma folga e não gera nada. Os avisos de hoje que já
 * passaram ficam de fora: marcar um alarme no passado disparava-o de imediato.
 */
fun avisosAMarcar(
    agora: LocalDateTime,
    turnos: Map<Long, TurnoDoDia>,
    dias: Int = DIAS_DE_AVISOS
): List<AvisoAgendado> {
    val hoje = agora.toLocalDate().toEpochDay()
    val avisos = mutableListOf<AvisoAgendado>()

    for (dia in hoje..(hoje + dias)) {
        val turno = turnos[dia] ?: continue

        val vespera = LocalDate.ofEpochDay(dia - 1).atTime(HORA_VESPERA, 0)
        if (vespera.isAfter(agora)) {
            avisos += AvisoAgendado(dia, TipoAviso.VESPERA, vespera)
        }

        val horaAntes = instanteDeInicio(dia, turno.inicioMin).minusMinutes(MINUTOS_ANTES_DO_TURNO)
        if (horaAntes.isAfter(agora)) {
            avisos += AvisoAgendado(dia, TipoAviso.HORA_ANTES, horaAntes)
        }
    }

    return avisos.sortedBy { it.instante }
}

/**
 * O código do alarme de um dia e de um tipo, estável entre arranques.
 *
 * O [android.app.PendingIntent] identifica-se por um `requestCode` inteiro, e dois pedidos com o
 * mesmo código e o mesmo `Intent` são o mesmo pedido — o segundo substitui o primeiro. Daí a
 * conta: `(dia % 100_000) * 3 + tipo`, que dá um código diferente a cada dia dos próximos ~273
 * anos e a cada tipo desse dia. Cancelar é pedir o mesmo código outra vez, por isso a conta não
 * pode depender do instante nem da ordem em que os avisos foram marcados.
 */
fun requestCode(epochDay: Long, tipo: TipoAviso): Int =
    (epochDay % 100_000L).toInt() * 3 + tipo.ordinal

/**
 * Se os avisos de turno estão ativos, do ponto de vista do Android.
 *
 * A app não tem interruptor: quem manda são as Definições do telemóvel. Os avisos estão ativos
 * quando o sistema deixa a app notificar ([notificacoesPermitidas] — o interruptor geral das
 * notificações da app, que no Android 13+ é também a permissão `POST_NOTIFICATIONS`) e o canal dos
 * avisos não está bloqueado ([canalBloqueado] — o interruptor "Avisos de turno" dentro das
 * notificações da app). Basta um dos dois desligado para não haver avisos.
 */
fun avisosAtivos(notificacoesPermitidas: Boolean, canalBloqueado: Boolean): Boolean =
    notificacoesPermitidas && !canalBloqueado

/**
 * Se há que mostrar o pedido de autorização dos avisos.
 *
 * Só na primeira vez ([pedidoInicialFeito] falso) e só se ainda não houver permissão
 * ([jaPermitido] falso). A partir daí quem liga e desliga são as Definições do Android, e a app não
 * volta a perguntar — nem depois de o utilizador recusar.
 */
fun deveMostrarPedido(pedidoInicialFeito: Boolean, jaPermitido: Boolean): Boolean =
    !pedidoInicialFeito && !jaPermitido

/**
 * Onde se autoriza a app a correr com o ecrã bloqueado nos telemóveis Honor e Huawei.
 *
 * Honor (MagicOS) e Huawei (EMUI) partilham o mesmo menu. Sem esta autorização o sistema
 * **congela** a app quando o ecrã bloqueia e o alarme fica na fila: o aviso das 20:00 toca horas
 * depois, ou não toca. Foi o que se viu no telemóvel de teste (Honor): `F_Z ... FREEZE` e o alarme
 * pendente no `dumpsys`.
 */
const val CAMINHO_BATERIA_HONOR_HUAWEI =
    "Definições › Bateria › toca no Predit › Definições de iniciação. Desliga «Gestão automática» " +
        "e liga «Iniciação automática», «Iniciação secundária» e «Execução em segundo plano»"

/**
 * Se este telemóvel precisa do ajuste de bateria para os avisos chegarem à hora certa.
 *
 * [manufacturer] é o `Build.MANUFACTURER` do sistema. A comparação não distingue maiúsculas: uns
 * aparelhos reportam `HONOR`, outros `Huawei`.
 */
fun precisaDeAvisoDeBateria(manufacturer: String?): Boolean {
    val marca = manufacturer?.trim()?.lowercase() ?: return false
    return marca == "honor" || marca == "huawei"
}

/**
 * O parágrafo que explica o ajuste de bateria, ou `null` quando este telemóvel não o precisa.
 *
 * Vive aqui, e não em cada ecrã, para o diálogo do primeiro arranque (Escala) e a secção "Avisos de
 * turno" do Acerca dizerem exatamente a mesma coisa.
 */
fun avisoDeBateria(manufacturer: String?): String? =
    if (precisaDeAvisoDeBateria(manufacturer)) {
        "Neste telemóvel, para os avisos chegarem com a app fechada: $CAMINHO_BATERIA_HONOR_HUAWEI."
    } else {
        null
    }
