package pt.haconnect.predit.ui.horario

/**
 * O cartão de totais mostra o "Líquido real" ou "—" com "por conferir"? (v2.6, fase 3, ronda 3)
 *
 * Porque é uma função e não uma condição no Compose: é a regra que decidiu o cartão de Dezembro de
 * 2026, um mês **sem recibo gravado** que mostrava "Líquido real 1 823,23 €", igual ao estimado. A
 * causa não era um erro de conta: num mês sem recibo o real de cada linha nasce preenchido com o
 * estimado ([linhaConferencia]) — é a proposta da app — e o cartão lia esse preenchimento por
 * omissão como conferência feita.
 *
 * Regras:
 *  - **mês por conferir** (sem recibo gravado e sem nenhum real introduzido): "—" e "por conferir",
 *    em âmbar. Um líquido real igual ao estimado não é informação nenhuma: é a proposta da app a
 *    fazer-se passar por recibo;
 *  - **basta um real introduzido** — escrito à mão ou vindo do PDF ([realIntroduzido]) — para o
 *    valor aparecer: é o sinal de que a conferência começou;
 *  - **mês já gravado** fica como sempre esteve: mostra o líquido real desde que haja algum real
 *    diferente de zero ([temValorReal]). Gravar é a prova de que o mês foi conferido — e ao gravar
 *    a app escreve o real de todas as linhas, por isso o caso normal é haver valores.
 *
 * O cabeçalho (nota, data de fecho, IRS retido no ano) não entra nesta conta de propósito:
 * escrever uma nota não é conferir um valor real, e [ReciboUiState.temAlteracoes] já seria
 * verdadeiro nesse caso — mas para o "Guardar" acender, que é outra pergunta.
 *
 * Função pura (sem Compose e sem estado), para o teste a fixar em JUnit — como [linhasVisiveis],
 * [separarRubricas] e [tituloRubricaIrs].
 */
internal fun mostrarLiquidoReal(
    linhas: List<LinhaConferencia>,
    guardado: Boolean,
    realIntroduzido: Boolean
): Boolean = realIntroduzido || (guardado && temValorReal(linhas))
