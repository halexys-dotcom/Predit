package pt.haconnect.predit.ui.horario

/**
 * O segundo filtro do ecrã de conferência do recibo (v2.6, fase 3): depois de [linhasVisiveis]
 * decidir que rubricas pertencem ao mês, este separa as que têm valor das que estão a 0,00 €.
 *
 * Porque é um filtro novo, e não uma regra a mais em [linhasVisiveis]: as duas decisões são
 * diferentes. [linhasVisiveis] responde a "esta rubrica faz sentido neste mês?" — e é dele que
 * dependem o catálogo do "Guardar" e o modal de mapeamento, com teste próprio
 * (`LinhasVisiveisTest`). [separarRubricas] responde a "esta linha diz alguma coisa *neste*
 * recibo?" — é só de desenho, e por isso pode mudar sem tocar na primeira.
 *
 * Regras:
 *  - uma rubrica está **com valor** se o estimado for diferente de zero, se o real já tiver sido
 *    escrito, ou se o utilizador a tiver pedido nesta visita ([adicionadas]) — é o que lhe permite
 *    escrever um valor numa linha que nasce a 0,00;
 *  - todas as outras ficam em [RubricasDoRecibo.escondidas], que alimenta a lista do
 *    "+ Adicionar rubrica". Não se perdem: continuam no estado e na BD, e o "Guardar" escreve-as
 *    na mesma (é o catálogo inteiro que se grava).
 *
 * As rubricas que [linhasVisiveis] já esconde (o "Outros" a zero, o complemento de baixa, as
 * ausências, os feriados fora do mês...) nunca chegam aqui: continuam escondidas como hoje e não
 * entram na lista das que se podem acrescentar.
 *
 * Função pura (sem Compose e sem estado), para o teste a fixar em JUnit — como [linhasVisiveis] e
 * [DetalheIrsTexto].
 */
internal data class RubricasDoRecibo(
    /** As linhas que o ecrã desenha: as que têm valor ou foram pedidas nesta visita. */
    val comValor: List<LinhaConferencia>,
    /**
     * As linhas que ficaram a 0,00 € nas duas colunas, pela ordem do catálogo. É a lista do
     * "+ Adicionar rubrica"; vazia quando não há nada escondido.
     */
    val escondidas: List<LinhaConferencia>
)

/**
 * Separa as linhas de [linhasVisiveis] em duas listas, pela ordem em que vêm.
 *
 * [adicionadas] são os códigos que o utilizador pediu nesta visita ao ecrã. Não se grava nada:
 * ao sair do ecrã (ou ao mudar de mês) a lista volta ao que o recibo diz.
 */
internal fun separarRubricas(
    linhas: List<LinhaConferencia>,
    adicionadas: Set<String> = emptySet()
): RubricasDoRecibo {
    val comValor = ArrayList<LinhaConferencia>(linhas.size)
    val escondidas = ArrayList<LinhaConferencia>()
    for (linha in linhas) {
        if (linha.temValorOuFoiPedida(adicionadas)) comValor.add(linha) else escondidas.add(linha)
    }
    return RubricasDoRecibo(comValor = comValor, escondidas = escondidas)
}

/**
 * Há algum valor real diferente de zero neste mês?
 *
 * Responde a "existe um real para somar?", não a "o utilizador já conferiu o mês?". Num mês sem
 * recibo gravado o real de cada linha nasce preenchido com o estimado ([linhaConferencia]), por
 * isso esta função é verdadeira sem ninguém ter tocado num campo: é por isso que a decisão do cartão
 * de totais não é dela — é de [mostrarLiquidoReal], que a usa **só** para o mês já gravado (v2.6,
 * fase 3, ronda 3).
 *
 * Olha-se para as linhas todas (e não para os totais) para o sinal ser o mesmo que o utilizador vê:
 * basta um campo preenchido, mesmo que se anule com outro.
 */
internal fun temValorReal(linhas: List<LinhaConferencia>): Boolean =
    linhas.any { it.valorReal != 0L }

/** A regra de uma linha, num sítio só. */
private fun LinhaConferencia.temValorOuFoiPedida(adicionadas: Set<String>): Boolean =
    valorEstimado != 0L || valorReal != 0L || codigo in adicionadas

/**
 * O que o ecrã desenha, com os dois filtros na ordem certa (3.0.1-B).
 *
 * Num mês normal é [separarRubricas] — o catálogo do mês ([linhasVisiveis]) partido em "com valor"
 * e "escondidas a 0,00 €". Num mês **sem tabela salarial** não há segundo filtro: o estimado é
 * 0,00 em todas as rubricas por definição e [separarRubricas] esconderia o catálogo inteiro no
 * "+ Adicionar rubrica" — justamente no mês em que se quer o catálogo à vista para escrever (ou
 * importar do PDF) o real. Fica tudo em [RubricasDoRecibo.comValor] e a lista das escondidas vazia
 * (o botão do "+ Adicionar" desaparece com ela).
 *
 * O primeiro filtro continua a ser de quem chama, com a mesma assinatura de [linhasVisiveis]: o que
 * o mês não justifica (o "Outros" a zero, os feriados fora do mês, as ausências) não aparece.
 *
 * Função pura, para o teste fixar a regra sem Compose — como [separarRubricas].
 */
internal fun rubricasDoEcra(
    linhas: List<LinhaConferencia>,
    semTabelaSalarial: Boolean,
    adicionadas: Set<String> = emptySet()
): RubricasDoRecibo = if (semTabelaSalarial) {
    RubricasDoRecibo(comValor = linhas, escondidas = emptyList())
} else {
    separarRubricas(linhas = linhas, adicionadas = adicionadas)
}
