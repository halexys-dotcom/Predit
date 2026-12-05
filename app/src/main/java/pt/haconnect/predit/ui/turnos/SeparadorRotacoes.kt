package pt.haconnect.predit.ui.turnos

import pt.haconnect.predit.domain.calc.TIPO_ESCALA_ROTACAO

/**
 * Se o separador "Rotações" do ecrã Turnos aparece (v2.6, fase 4).
 *
 * Regra: aparece quando o contrato está no modo [TIPO_ESCALA_ROTACAO] ("Rotação fixa") **ou**
 * quando já existe pelo menos uma rotação gravada. Só o separador se esconde — as rotações, os
 * slots e as aplicações ficam na base de dados, e voltam a aparecer quando o modo mudar ou quando
 * se gravar uma rotação nova. Nada se apaga.
 *
 * Porque a condição tem as duas metades:
 *  - quem tem "PDF mensal" e nunca fez rotações não tem nada lá dentro — um separador vazio que só
 *    oferece um "+" para criar aquilo que o modo de escala já não usa é um convite a sair do modo
 *    certo, e faz duvidar de qual dos dois manda;
 *  - quem já tem rotações continua a vê-las: mudar para "PDF mensal" não apaga o trabalho feito,
 *    nem deve esconder o que está gravado.
 *
 * Um contrato por preencher (`null`) conta como rotação — é o valor por omissão da coluna
 * (`tipoEscala TEXT NOT NULL DEFAULT 'ROTACAO'`, fase 19) —, e esconder o separador de quem ainda
 * não configurou nada seria esconder a funcionalidade principal de um utilizador novo.
 *
 * Função pura (sem Compose), para o teste a fixar em JUnit — como [abreviaturaSugerida].
 */
internal fun mostrarSeparadorRotacoes(tipoEscala: String?, temRotacoes: Boolean): Boolean =
    temRotacoes || (tipoEscala ?: TIPO_ESCALA_ROTACAO) == TIPO_ESCALA_ROTACAO
