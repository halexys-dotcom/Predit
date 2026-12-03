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
 * WorkManager. É essa separação que permite testar num JVM o que o utilizador vai ler na
 * notificação — o texto, a hora a que toca e o turno que ele anuncia — sem emulador.
 *
 * Quem junta os dados é o [pt.haconnect.predit.data.repository.TurnoDoDiaRepository]; quem os
 * transforma em notificação são os workers de `ui/notificacoes`.
 */

/**
 * O turno que uma notificação anuncia: as horas e o posto do dia.
 *
 * [posto] é `null` quando não se sabe qual é. Não se inventa um nome: o título fica só com as
 * horas, que é informação verdadeira.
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

    /**
     * Os postos do dia prontos a ler: "CC CE / PMR ES / FigoM ES".
     *
     * Os postos de um dia chegam da base de dados unidos por " + " ("CC CE + PMR ES"), porque é
     * assim que a importação os guarda. Na notificação o separador é " / ", com espaços: lê-se
     * como uma lista e não deixa um "+" a fazer lembrar uma soma.
     */
    val postosFormatados: String get() = formatarPostos(posto)

    /**
     * O título da notificação: postos e horas, "CC CE / PMR ES / FigoM ES · 17:00-07:00".
     *
     * Sem posto conhecido fica só o horário ("17:00-07:00") — um aviso sem título não se lê.
     */
    val titulo: String
        get() = if (postosFormatados.isEmpty()) horario else "$postosFormatados · $horario"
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
 * O contexto do aviso da véspera. É o corpo da notificação: o título já diz posto e horas
 * ("CC CE / PMR ES · 17:00-07:00"), por isso aqui não se repete nada disso.
 */
const val MENSAGEM_VESPERA = "Turno de amanhã"

/** O contexto do aviso de 1 hora antes. Ver [MENSAGEM_VESPERA]. */
const val MENSAGEM_HORA_ANTES = "Turno de hoje"

/**
 * O que a notificação mostra quando se arrasta para expandir: o título e, por baixo, o contexto.
 *
 * "CC CE / PMR ES · 17:00-07:00\nTurno de amanhã". O corpo curto não entra aqui: quando há
 * `bigText`, o Android mostra-o em vez do `contentText`.
 */
fun avisoExpandido(turno: TurnoDoDia, mensagem: String): String = "${turno.titulo}\n$mensagem"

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
 * O worker é pedido para exatamente 60 minutos antes, mas o Android pode atrasá-lo (Doze, bateria
 * poupada, telemóvel desligado). A janela é [1, 60] minutos: um aviso que chegue com o turno já a
 * começar (ou já a meio) não avisa nada e só confunde, e por isso não sai.
 *
 * Turnos a começar a menos de 1 hora da meia-noite — um turno das 00:30, por exemplo — ficam sem
 * este aviso: a hora de disparo seria 23:30 do dia anterior, e o planeador só corre às 00:05.
 */
fun deveAnunciarHoraAntes(minutosAteInicio: Long): Boolean = minutosAteInicio in 1..60

/**
 * Milissegundos até à próxima ocorrência de [hora]:[minuto] — hoje, se ainda não passou; amanhã, se
 * já passou. É o atraso inicial dos pedidos periódicos (20:00 e 00:05).
 */
fun atrasoAteHora(
    hora: Int,
    minuto: Int,
    agora: LocalDateTime = LocalDateTime.now()
): Long {
    var alvo = agora.toLocalDate().atTime(hora, minuto)
    if (!alvo.isAfter(agora)) alvo = alvo.plusDays(1)
    return Duration.between(agora, alvo).toMillis()
}
