package pt.haconnect.predit.domain.importacao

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
