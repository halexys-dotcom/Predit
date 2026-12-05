package pt.haconnect.predit.domain.importacao

/**
 * O que é o ficheiro que o utilizador escolheu no seletor único.
 *
 * São dois caminhos de leitura diferentes — o PDF exportado (glifos com camada de texto) e a página
 * guardada no Chrome (`.mht`, HTML dentro de MIME) — e o ecrã tem de saber qual deles abrir antes de
 * ler o ficheiro todo.
 */
enum class TipoFicheiro {
    /** Um PDF: começa pela assinatura `%PDF-`. */
    PDF,

    /** Tudo o resto: candidato a página do portal guardada. Quem valida é o [LeitorMhtml]. */
    PAGINA_PORTAL
}

/**
 * Quantos bytes bastam para decidir o tipo de ficheiro.
 *
 * É o tamanho da assinatura do PDF. Ler mais não acrescenta nada: o `.mht` não tem uma assinatura em
 * que se possa confiar (o Chrome escreve `From:`/`MIME-Version:` e os ficheiros de outros
 * navegadores variam), e é o [LeitorMhtml] que dá a mensagem certa quando o ficheiro não serve.
 */
const val BYTES_DO_TIPO_FICHEIRO = 5

/** A assinatura de um PDF: `%PDF-`. */
private val ASSINATURA_PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D)

/**
 * Decide, pelos primeiros bytes do ficheiro, se é um PDF ou uma página do portal.
 *
 * Só a assinatura do PDF é procurada: um PDF começa sempre por `%PDF-` e uma página guardada nunca
 * começa assim. Tudo o que não seja um PDF segue para o leitor das páginas — inclusive um ficheiro
 * que não serve para nada (uma fotografia, um `.txt`), que é onde a mensagem de erro é dada. Assim o
 * seletor pode aceitar qualquer ficheiro sem esconder o `.mht` de quem o tem.
 *
 * Função pura e sem I/O: recebe os bytes, devolve o tipo. Quem lê o ficheiro é o chamador.
 */
fun detetarTipoFicheiro(primeirosBytes: ByteArray): TipoFicheiro =
    if (primeirosBytes.size >= ASSINATURA_PDF.size &&
        primeirosBytes.copyOf(ASSINATURA_PDF.size).contentEquals(ASSINATURA_PDF)
    ) {
        TipoFicheiro.PDF
    } else {
        TipoFicheiro.PAGINA_PORTAL
    }
