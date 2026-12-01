package pt.haconnect.predit.domain.importacao

import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.model.DiaReal
import java.time.LocalDate
import java.time.YearMonth

enum class AcaoImportacaoDia {
    INSERIR,
    ATUALIZAR,
    MANTER_MANUAL
}

fun decidirImportacaoDia(existente: DiaReal?): AcaoImportacaoDia {
    return when {
        existente == null -> AcaoImportacaoDia.INSERIR
        existente.origem == "PDF" -> AcaoImportacaoDia.ATUALIZAR
        else -> AcaoImportacaoDia.MANTER_MANUAL
    }
}

/**
 * A acção na importação da página do portal.
 *
 * É a mesma regra do PDF, com uma diferença: ali um dia do utilizador é preservado em silêncio;
 * aqui o ecrã de revisão já avisou quais são (e ele confirmou), por isso `substituirManuais` diz
 * que pode ser substituído. Sem essa confirmação, a regra é a do PDF — um registo do utilizador
 * nunca se perde por causa de uma importação.
 */
fun decidirImportacaoPortalDia(existente: DiaReal?, substituirManuais: Boolean): AcaoImportacaoDia {
    if (!substituirManuais) return decidirImportacaoDia(existente)
    return if (existente == null) AcaoImportacaoDia.INSERIR else AcaoImportacaoDia.ATUALIZAR
}

/**
 * Os dias de [dias] que caem no mês [anoMes].
 *
 * Um plano de dezembro abre com os últimos dias de novembro, e o parser devolve-os todos: são
 * trabalho real e vão para a base de dados (no dia deles, não no mês do plano), mas não são turnos
 * deste mês. Os contadores do `PlanejamentoMes` — turnos, folgas e total de horas — têm de os
 * deixar de fora; senão dezembro ficava com mais turnos do que dias, com mais horas do que as que
 * tem e com as folgas a zero.
 */
fun diasNoMes(dias: List<DiaImportado>, anoMes: YearMonth): List<DiaImportado> =
    dias.filter { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) == anoMes }

/**
 * Fase 29: linha a gravar para um dia que só existe no PDF (ou que já era do PDF e vai ser
 * reimportado). As horas do PDF ficam nas colunas reais — é o que o calendário e o editor
 * mostram — e em duplicado nas previstas: é o previsto que sobrevive quando o utilizador editar
 * o dia, e sem ele a edição apagava a escala daquele dia.
 */
fun diaRealDoPdf(diaImportado: DiaImportado, id: Long = 0L): DiaReal = DiaReal(
    id = id,
    data = diaImportado.epochDay,
    tipoTurnoId = null,
    inicioMin = diaImportado.inicioMin,
    fimMin = diaImportado.fimMin,
    pausaMin = diaImportado.pausaMin,
    nota = null,
    origem = "PDF",
    posto = diaImportado.posto,
    previstoInicioMin = diaImportado.inicioMin,
    previstoFimMin = diaImportado.fimMin,
    previstoPausaMin = diaImportado.pausaMin
)

/**
 * O posto que a importação não pode apagar: o do dia já gravado, quando o dia que chega não traz
 * nenhum.
 *
 * A página do Planete Pocket é um calendário de turnos: diz as horas e mais nada. O PDF diz as horas
 * **e** o posto (`CC ES`, `P1 ES`). Importar a página depois do PDF apagava os postos do mês inteiro
 * — os dias ficavam com as mesmas horas, mas voltavam a ser um turno anónimo.
 *
 * A herança é restrita de propósito: só vale quando o dia que chega é um turno **sem** posto e o dia
 * gravado é um turno com o **mesmo início e o mesmo fim** e já tem posto. Aí a página não está a
 * dizer nada de novo sobre o dia — só lhe falta a informação, e ela fica. Em qualquer outro caso o
 * dia é substituído como sempre foi:
 *
 * - horas diferentes → é outro turno, e o posto do antigo não lhe pertence;
 * - o dia que chega traz posto → manda o que chega (é a escala mais recente);
 * - o dia gravado não é um turno (uma folga, um dia a zero horas) → não há posto a herdar.
 *
 * O tipo, a nota e a origem seguem a regra de sempre ([diaRealDoPdf]): a importação continua a não
 * inventar tipos.
 *
 * @return o posto a herdar, ou null quando não se aplica.
 */
fun postoQueSobrevive(diaImportado: DiaImportado, existente: DiaReal?): String? {
    if (diaImportado.posto != null || existente == null) return null
    if (duracaoMinutos(existente.inicioMin, existente.fimMin, existente.pausaMin) <= 0) return null
    if (existente.inicioMin != diaImportado.inicioMin || existente.fimMin != diaImportado.fimMin) {
        return null
    }
    return existente.posto?.takeIf { it.isNotBlank() }
}

/**
 * A linha a gravar para um dia importado que já pode ter um registo: [diaRealDoPdf] mais o posto que
 * o dia gravado tinha e a leitura não traz ([postoQueSobrevive]).
 *
 * Vive numa função só para o ecrã de revisão (a página) e o caminho do PDF não poderem divergir na
 * hora de decidir o que sobrevive ao dia.
 */
fun diaRealDaImportacao(diaImportado: DiaImportado, existente: DiaReal?): DiaReal {
    val linha = diaRealDoPdf(diaImportado, existente?.id ?: 0L)
    val posto = postoQueSobrevive(diaImportado, existente) ?: return linha
    return linha.copy(posto = posto)
}

/**
 * Fase 29: o utilizador já corrigiu este dia, por isso as horas reais, o tipo, a nota e o posto
 * ficam como estão — a reimportação só repõe as horas previstas do PDF. É esta a única forma de
 * preencher o previsto dos dias importados antes da migração 23→24 (que ficaram sem ele).
 */
fun diaManualComPrevistoDoPdf(existente: DiaReal, diaImportado: DiaImportado): DiaReal =
    existente.copy(
        previstoInicioMin = diaImportado.inicioMin,
        previstoFimMin = diaImportado.fimMin,
        previstoPausaMin = diaImportado.pausaMin
    )
