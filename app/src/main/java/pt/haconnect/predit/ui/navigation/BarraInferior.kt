package pt.haconnect.predit.ui.navigation

/**
 * Se a barra inferior (Escala · Horário · Turnos · Mais) aparece.
 *
 * Regra: aparece nas rotas que têm separador na barra — e sai toda enquanto o modo de seleção de
 * dias da Escala está ligado (maqueta «Ausencias», ecrã DEPOIS). Sem a barra o painel da seleção
 * fica encostado ao fundo do ecrã, que é como a maqueta o desenha; com ela ficava uma faixa escura
 * entre o painel e o rebordo.
 *
 * A barra sai assim que o modo começa (o primeiro dia escolhido, por toque longo) e volta quando
 * ele acaba: o X do painel, o voltar do sistema, a marcação, ou o último dia tirado — o modo não
 * sobrevive sem dias, por isso não há «barra escondida com zero dias».
 *
 * Fora da Escala nunca se esconde: o estado é do ecrã, e um ecrã que não é o dele não manda na
 * barra (o EscalaScreen repõe-no a falso ao sair da composição).
 *
 * Função pura (sem Compose), para o teste a fixar em JUnit — como `mostrarSeparadorRotacoes`.
 */
internal fun barraInferiorVisivel(
    rotaAtual: String?,
    rotasDaBarra: Collection<String>,
    modoSelecaoAtivo: Boolean
): Boolean = !modoSelecaoAtivo && rotaAtual != null && rotaAtual in rotasDaBarra
