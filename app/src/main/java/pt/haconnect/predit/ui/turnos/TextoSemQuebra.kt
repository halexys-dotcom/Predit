package pt.haconnect.predit.ui.turnos

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun TextoSemQuebra(
    texto: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    // O centro é o que os chips e os selos querem. As linhas do menu Mais (fase 8A) leem-se da
    // esquerda, por isso pedem `Start` sem ter de reescrever o `Text` à mão.
    textAlign: TextAlign = TextAlign.Center
) {
    Text(
        text = texto,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        style = style.copy(
            textAlign = textAlign,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun BadgeStatus(
    texto: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    shape: Shape = MaterialTheme.shapes.extraSmall,
    fontWeight: FontWeight = FontWeight.Bold
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = shape
    ) {
        TextoSemQuebra(
            texto = texto,
            color = contentColor,
            fontWeight = fontWeight,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
