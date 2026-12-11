package pt.haconnect.predit.data.local

import pt.haconnect.predit.domain.model.CategoriaTurno

/**
 * Uma abreviatura que uma versão anterior gravou sem o acento e a que a substitui no arranque.
 *
 * A [categoria] faz parte da chave: a correção nunca apanha um tipo de trabalho que o utilizador
 * tenha chamado "Ferias" de propósito, só a ausência.
 */
data class AbreviaturaACorrigir(
    val categoria: CategoriaTurno,
    val antiga: String,
    val nova: String
)

/**
 * Abreviaturas gravadas sem acento que o arranque corrige (pendente 4, saída na 3.0.2).
 *
 * O chip do calendário desenha a **abreviatura** do tipo, não o nome: a célula lê
 * `tipoChip.abreviatura` (EscalaScreen), e o editor de turnos mostra o nome. Por isso o dia 30 de
 * dezembro dizia "Ferias" enquanto o editor dizia "Férias".
 *
 * A semente não é a origem: `PreditApplication.preencherDadosIniciais` grava o nome "Férias" (que
 * sempre esteve certo) com a abreviatura "FER". Numa base de dados antiga a abreviatura ficou
 * "Ferias" — sem acento —, e como a semente só insere o que falta, quem actualiza nunca a recebia
 * corrigida. É o mesmo caso do `OUTROS_DESC` (3.0.1-B): o UPDATE vai por `TipoTurnoDao` no
 * arranque, sem migração, porque o schema não muda.
 *
 * Vive aqui, e não dentro do `PreditApplication`, para o teste JVM a poder ler
 * (`AbreviaturasCorrigidasTest`): o `Application` é Android e não corre em JUnit — a mesma razão
 * que levou a `RUBRICAS_COM_CONFERENCIA_LIGADA` para `RubricasIniciais.kt`.
 */
val ABREVIATURAS_A_CORRIGIR: List<AbreviaturaACorrigir> = listOf(
    AbreviaturaACorrigir(
        categoria = CategoriaTurno.FERIAS,
        antiga = "Ferias",
        nova = "Férias"
    )
)
