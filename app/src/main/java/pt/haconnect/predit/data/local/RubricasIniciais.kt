package pt.haconnect.predit.data.local

/**
 * Catálogo de rubricas do recibo semeado numa instalação nova.
 *
 * Idempotente por código: um catálogo que já exista recebe as rubricas que faltarem (as três de
 * desconto, da Fase 8.2b) sem as duplicar — ver `PreditApplication.garantirRubricas`.
 *
 * Vive aqui, e não dentro do `PreditApplication`, para o teste JVM poder fixar o que a semente
 * liga à conferência (`RubricasIniciaisTest`): o `Application` é Android e não corre em JUnit.
 *
 * Argumentos por ordem: id (0 = autoGenerate), codigo, nome, incideSS, incideIRS, incideSindicato,
 * tipoCalculo, ativaConferencia, ordem.
 *
 * 2026-12-05 (3.0.1-B): as quatro rubricas com regra de calendário própria — `FERIAS`, `NATAL`,
 * `OUTROS` e `OUTROS_DESC` — passaram a entrar **ligadas** à conferência. Antes ficavam desligadas
 * e não há ecrã para as ligar (o 8.3 nunca chegou), portanto numa instalação nova o subsídio de
 * férias importado de julho/2026 (827,62 €) aparecia esbatido, com "não conferida" e o campo do
 * real bloqueado — o mesmo com o "Outros" do R118 (0,13 €). Continuam a não aparecer a 0,00: quem
 * as esconde nesse caso é `linhasVisiveis` (regras 2, 4 e 5), não esta flag.
 *
 * `ACR_NOT_FER` e `ACR_NOT_DESC` ficam desligadas: são acréscimos que a app não estima e cuja
 * linha nunca é lida no recibo, portanto não há nada para conferir.
 */
val RUBRICAS_INICIAIS: List<RubricaEntity> = listOf(
    RubricaEntity(0L, "VENC", "Vencimento", true, true, true, TipoCalculo.FIXO, true, 1),
    RubricaEntity(0L, "HNOT", "Horas noturnas", true, true, true, TipoCalculo.HORAS, true, 2),
    RubricaEntity(0L, "HSUP_DN", "Sup. diurno dia normal", true, true, true, TipoCalculo.HORAS, true, 3),
    RubricaEntity(0L, "HSUP_NT", "Sup. noturno dia normal", true, true, true, TipoCalculo.HORAS, true, 4),
    RubricaEntity(0L, "HSUP_DN_FER", "Sup. diurno feriado", true, true, true, TipoCalculo.HORAS, true, 5),
    RubricaEntity(0L, "HSUP_NT_FER", "Sup. noturno feriado", true, true, true, TipoCalculo.HORAS, true, 6),
    RubricaEntity(0L, "HSUP_DN_DESC", "Sup. diurno descanso", true, true, true, TipoCalculo.HORAS, true, 7),
    RubricaEntity(0L, "HSUP_NT_DESC", "Sup. noturno descanso", true, true, true, TipoCalculo.HORAS, true, 8),
    RubricaEntity(0L, "SUP_ALIM", "Sub. alimentação", false, false, false, TipoCalculo.FIXO, true, 9),
    RubricaEntity(0L, "SUP_TRAN", "Sub. transporte", true, true, false, TipoCalculo.FIXO, true, 10),
    RubricaEntity(0L, "DESC_FER", "Dia feriado trabalhado", true, true, true, TipoCalculo.HORAS, true, 11),
    RubricaEntity(0L, "DESC_DESC", "Dia descanso trabalhado", true, true, true, TipoCalculo.HORAS, true, 12),
    RubricaEntity(0L, "ACR_NOT_FER", "Acrésc. noite feriado", true, true, true, TipoCalculo.HORAS, false, 13),
    RubricaEntity(0L, "ACR_NOT_DESC", "Acrésc. noite descanso", true, true, true, TipoCalculo.HORAS, false, 14),
    // 2026-11-21: os dois subsídios incidem SS e IRS. Na semente original o IRS estava a false — por
    // engano: são matéria coletável. O IRS não vai para a base mensal, tem retenção autónoma (ver
    // EstimadorRecibo), mas o flag do catálogo tem de dizer a verdade.
    RubricaEntity(0L, "FERIAS", "Subsídio de férias", true, true, false, TipoCalculo.FIXO, true, 15),
    RubricaEntity(0L, "NATAL", "Subsídio de Natal", true, true, false, TipoCalculo.FIXO, true, 16),
    // Descontos derivados: calculados sobre as bases de incidência (Fase 8.2b.1).
    // Não incidem sobre si mesmas — são descontos, não matéria colectável.
    RubricaEntity(0L, "D01", "Segurança Social (11%)", false, false, false, TipoCalculo.DERIVADO, true, 20),
    RubricaEntity(0L, "D02", "IRS", false, false, false, TipoCalculo.DERIVADO, true, 21),
    RubricaEntity(0L, "D04", "Sindicato (1%)", false, false, false, TipoCalculo.DERIVADO, true, 22),
    // 13a: subsídio de função. Só as categorias que o têm (hoje o Team Leader) o trazem a valores;
    // nas outras o valor é 0. Incide SS e IRS, não incide sindicato.
    RubricaEntity(0L, "SUP_FUNCAO", "Subsídio de função", true, true, false, TipoCalculo.DERIVADO, true, 23),
    // 28i: complemento de baixa (R51 do recibo). Tem rubrica própria — não vai para "Outros", que é
    // o balde do R118 (média de horas noturnas) — porque é uma linha própria do recibo e a app
    // mostra-a e edita-a à parte.
    // 2026-10-21: NÃO é isento. O recibo real de maio/2026 traz D01 = 31,51 € sobre 286,41 € de
    // complemento (286,41 × 11% = 31,505), por isso incide SS e IRS: entra nas duas bases e é a
    // tabela de retenção que decide o IRS (em maio deu 0 por o valor ficar abaixo do 1.º escalão,
    // não por isenção). Sindicato não: o D04 incide só sobre o VENC. Não é estimado: vem do PDF ou
    // à mão.
    RubricaEntity(0L, "COMP_BAIXA", "Complemento de baixa", true, true, false, TipoCalculo.MANUAL, true, 24),
    // 2026-10-21: deduz-se UMA vez, no próprio VENC (proporcional aos dias efetivos e líquido das
    // horas em falta). A linha é informativa — não é desconto, senão o mesmo valor saía duas vezes
    // do líquido — e editável no ecrã do recibo.
    RubricaEntity(0L, "ATRASO", "Ausências", false, false, false, TipoCalculo.DERIVADO, true, 25),
    // 2026-10-21: descontos que o recibo traz e o catálogo não conhece (o D05 da Fundação,
    // "Desconto Subsídio Alimentação") vão para aqui em vez de bloquear a importação. É manual como
    // o "Outros", mas de desconto: entra nos totais a subtrair, nunca a somar.
    // 2026-10-21: o nome passou a ser só "Outros" (era "Outros (Desconto)"): as duas linhas de
    // recurso chamam-se agora "Outros", e o grupo do ecrã (ABONOS/DESCONTOS) é que as distingue.
    // Onde o nome é uma escolha do utilizador, o "(desconto)" volta (ver o modal de mapeamento em
    // ConferenciaReciboScreen).
    RubricaEntity(0L, "OUTROS_DESC", "Outros", false, false, false, TipoCalculo.MANUAL, true, 98),
    RubricaEntity(0L, "OUTROS", "Outros", true, true, true, TipoCalculo.MANUAL, true, 99)
)

/**
 * As rubricas com regra de calendário própria que, desde 2026-12-05 (3.0.1-B), entram ligadas à
 * conferência — e que o seeder liga também nas instalações que já existem, por UPDATE
 * (`RubricaDao.atualizarAtivaConferencia`), porque a semente só insere o código que falta.
 *
 * São as que o recibo traz de vez em quando (o subsídio de férias pago em julho, o "Outros" do
 * R118) e que `linhasVisiveis` esconde a 0,00 quando o mês não as justifica. É essa regra de
 * desenho que impede a flag de fazer aparecer linhas novas a zero — não a flag em si.
 */
val RUBRICAS_COM_CONFERENCIA_LIGADA: List<String> =
    listOf("FERIAS", "NATAL", "OUTROS", "OUTROS_DESC")
