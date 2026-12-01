package pt.haconnect.predit.domain.importacao

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

/**
 * O HTML de uma página guardada pelo Chrome (`.mht` / `.mhtml`) — ou de um `.html` simples.
 *
 * Um `.mht` é um ficheiro MIME `multipart/related`: cabeçalhos de topo, uma `boundary`, e uma pasta
 * de partes dentro de um ficheiro só (a página, as imagens, o CSS), cada uma com os seus cabeçalhos
 * e o seu corpo. Não vale a pena arrastar o Jakarta Mail para dentro da app — são SMTP, IMAP e POP3
 * atrás de uma função de trinta linhas. O que a escala precisa é só isto: achar a `boundary`,
 * separar as partes, descodificar a que interessa.
 *
 * O que sai daqui é o HTML como o Chrome o guardou, sem interpretar nada. Quem lhe dá sentido é o
 * [lerPortalIcts].
 */
object LeitorMhtml {

    private val ISO_LATIN_1: Charset = Charsets.ISO_8859_1

    /**
     * O HTML de [bytes].
     *
     * A parte escolhida é a `text/html` cujo `Content-Location` fala de `planning` (a página da
     * escala); sem nenhuma que se anuncie, a primeira `text/html` do ficheiro.
     *
     * @throws IllegalArgumentException com "o ficheiro não é uma página guardada" quando nem há
     *   cabeçalhos MIME nem um `<html` lá dentro, e com "não encontrei a página da escala" quando é
     *   MHTML mas não traz nenhuma parte `text/html`.
     */
    fun html(bytes: ByteArray): String {
        // A estrutura de um `.mht` (boundaries, cabeçalhos, corpos em quoted-printable ou base64) é
        // toda ASCII, e um corpo `binary` em Latin-1 dá uma string byte a byte: nenhum byte se
        // perde antes de se saber qual é o charset a sério.
        val ficheiro = String(bytes, ISO_LATIN_1)
        val (cabecalhoDoFicheiro, corpo) = separarCabecalhoECorpo(ficheiro)
        val cabecalhos = lerCabecalhos(cabecalhoDoFicheiro)
        val tipo = cabecalhos["content-type"].orEmpty()
        val boundary = parametro(tipo, "boundary")

        // Um `.html` guardado não tem cabeçalhos MIME: lê-se tal e qual, com o charset do `<meta>`.
        if (boundary == null) {
            if (ficheiro.contains("<html", ignoreCase = true)) return descodificar(bytes, null)
            throw IllegalArgumentException("o ficheiro não é uma página guardada")
        }

        val partes = separarPartes(corpo, boundary).mapNotNull { parte ->
            val (cabecalhoDaParte, corpoDaParte) = separarCabecalhoECorpo(parte)
            val cabecalhosDaParte = lerCabecalhos(cabecalhoDaParte)
            val tipoDaParte = cabecalhosDaParte["content-type"]
            if (tipoPrincipal(tipoDaParte) != "text/html") return@mapNotNull null
            ParteHtml(cabecalhosDaParte, corpoDaParte)
        }

        val escolhida = partes.firstOrNull {
            it.cabecalhos["content-location"]?.contains("planning", ignoreCase = true) == true
        } ?: partes.firstOrNull()
        ?: throw IllegalArgumentException("não encontrei a página da escala")

        val tipoDaEscolhida = escolhida.cabecalhos["content-type"].orEmpty()
        val bytesHtml = descodificarTransferencia(
            escolhida.corpo.toByteArray(ISO_LATIN_1),
            escolhida.cabecalhos["content-transfer-encoding"]
        )
        return descodificar(bytesHtml, parametro(tipoDaEscolhida, "charset"))
    }

    /** Uma parte do ficheiro: os cabeçalhos já lidos e o corpo ainda por descodificar. */
    private class ParteHtml(
        val cabecalhos: Map<String, String>,
        val corpo: String
    )

    /**
     * Os cabeçalhos de um bloco e o corpo que vem a seguir.
     *
     * O fim dos cabeçalhos é a primeira linha vazia. O ficheiro pode vir com CRLF (o Chrome) ou com
     * LF (um `.html` editado à mão): procuram-se as duas formas e fica a que vier primeiro.
     */
    private fun separarCabecalhoECorpo(texto: String): Pair<String, String> {
        val porCrLf = texto.indexOf("\r\n\r\n")
        val porLf = texto.indexOf("\n\n")
        return when {
            porCrLf >= 0 && (porLf < 0 || porCrLf < porLf) ->
                texto.substring(0, porCrLf) to texto.substring(porCrLf + 4)

            porLf >= 0 -> texto.substring(0, porLf) to texto.substring(porLf + 2)

            else -> texto to ""
        }
    }

    /**
     * Os cabeçalhos de um bloco, com o nome em minúsculas e as linhas de continuação já coladas.
     *
     * O Chrome parte o `Content-Type` em três linhas
     * (`multipart/related;` / `\ttype="text/html";` / `\tboundary="..."`): uma linha que começa por
     * espaço ou tab pertence ao cabeçalho anterior.
     */
    private fun lerCabecalhos(bloco: String): Map<String, String> {
        val cabecalhos = mutableMapOf<String, String>()
        var nome: String? = null
        val valor = StringBuilder()

        fun guardar() {
            val chave = nome ?: return
            cabecalhos[chave] = valor.toString().trim()
        }

        for (linha in bloco.split(Regex("\r?\n"))) {
            if (linha.isEmpty()) continue
            if ((linha[0] == ' ' || linha[0] == '\t') && nome != null) {
                valor.append(' ').append(linha.trim())
                continue
            }
            guardar()
            val doisPontos = linha.indexOf(':')
            if (doisPontos <= 0) {
                nome = null
                continue
            }
            nome = linha.substring(0, doisPontos).trim().lowercase()
            valor.setLength(0)
            valor.append(linha.substring(doisPontos + 1).trim())
        }
        guardar()

        return cabecalhos
    }

    /** O valor de um parâmetro de cabeçalho: `boundary="----..."`, `charset=UTF-8`. */
    private fun parametro(cabecalho: String, nome: String): String? {
        val encontrado = Regex(
            "(?i)(?:^|;)\\s*${Regex.escape(nome)}\\s*=\\s*(\"[^\"]*\"|[^;\\s]+)"
        ).find(cabecalho) ?: return null

        return encontrado.groupValues[1].trim().trim('"').ifEmpty { null }
    }

    /** `text/html; charset=UTF-8` -> `text/html`. */
    private fun tipoPrincipal(cabecalho: String?): String =
        cabecalho?.substringBefore(';')?.trim()?.lowercase().orEmpty()

    /**
     * As partes do corpo, sem as linhas `--boundary` que as separam.
     *
     * As linhas de cada parte ficam como estão, com os espaços à esquerda: uma linha que começa por
     * espaço ou tab pode ser a continuação de um cabeçalho (ver [lerCabecalhos]).
     */
    private fun separarPartes(corpo: String, boundary: String): List<String> {
        val delimitador = "--$boundary"
        val partes = mutableListOf<StringBuilder>()
        var actual: StringBuilder? = null

        for (linha in corpo.split(Regex("\r?\n"))) {
            when (linha.trimEnd()) {
                delimitador -> {
                    actual = StringBuilder()
                    partes.add(actual!!)
                }

                "$delimitador--" -> actual = null

                else -> actual?.append(linha)?.append("\r\n")
            }
        }

        return partes.map { it.toString() }
    }

    /** O corpo da parte, tal como está (`binary`, `7bit`, `8bit`) ou descodificado. */
    private fun descodificarTransferencia(bytes: ByteArray, codificacao: String?): ByteArray =
        when (codificacao?.trim()?.trim('"')?.lowercase()) {
            "quoted-printable" -> descodificarQuotedPrintable(bytes)
            "base64" -> Base64.getMimeDecoder().decode(bytes)
            else -> bytes
        }

    /**
     * `quoted-printable` byte a byte: `=XX` é um byte, e um `=` no fim da linha é uma quebra que só
     * existe para a linha não passar dos 76 caracteres — não é texto.
     */
    private fun descodificarQuotedPrintable(bytes: ByteArray): ByteArray {
        val saida = ByteArrayOutputStream(bytes.size)
        var i = 0

        while (i < bytes.size) {
            val actual = bytes[i]
            if (actual == IGUAL) {
                val seguinte = if (i + 1 < bytes.size) bytes[i + 1] else 0
                if (seguinte == RETORNO && i + 2 < bytes.size && bytes[i + 2] == NOVA_LINHA) {
                    i += 3
                    continue
                }
                if (seguinte == NOVA_LINHA) {
                    i += 2
                    continue
                }
                if (i + 2 < bytes.size) {
                    val alto = valorHexadecimal(bytes[i + 1])
                    val baixo = valorHexadecimal(bytes[i + 2])
                    if (alto >= 0 && baixo >= 0) {
                        saida.write(alto * 16 + baixo)
                        i += 3
                        continue
                    }
                }
            }
            saida.write(actual.toInt())
            i++
        }

        return saida.toByteArray()
    }

    private fun valorHexadecimal(caractere: Byte): Int = when (val c = caractere.toInt().toChar()) {
        in '0'..'9' -> c - '0'
        in 'A'..'F' -> c - 'A' + 10
        in 'a'..'f' -> c - 'a' + 10
        else -> -1
    }

    /**
     * Os bytes do HTML como texto: o `charset` do cabeçalho manda; sem ele, o do `<meta>` da página;
     * sem nenhum dos dois, UTF-8 (o que o Chrome guarda).
     */
    private fun descodificar(bytes: ByteArray, charsetDoCabecalho: String?): String {
        val charset = charsetDoCabecalho?.let { charsetOuNull(it) }
            ?: charsetDoMeta(bytes)
            ?: Charsets.UTF_8
        return String(bytes, charset)
    }

    private fun charsetOuNull(nome: String): Charset? =
        try {
            Charset.forName(nome.trim().trim('"'))
        } catch (_: Exception) {
            null
        }

    /** O `charset` do `<meta http-equiv="Content-Type" content="... charset=UTF-8">`. */
    private fun charsetDoMeta(bytes: ByteArray): Charset? {
        val inicio = String(bytes, 0, minOf(bytes.size, LIMITE_DO_META), ISO_LATIN_1)
        val encontrado = CHARSET_NO_META.find(inicio) ?: return null
        return charsetOuNull(encontrado.groupValues[1])
    }

    /** O `<meta>` do charset está sempre no princípio da página; 2048 bytes chegam e sobram. */
    private const val LIMITE_DO_META = 2048

    private val CHARSET_NO_META = Regex("(?i)charset\\s*=\\s*[\"']?([\\w.:-]+)")

    private const val IGUAL = '='.code.toByte()
    private const val RETORNO = '\r'.code.toByte()
    private const val NOVA_LINHA = '\n'.code.toByte()
}

