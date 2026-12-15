package app.posato.feature.help

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoSize
import app.posato.core.designsystem.controlId
import app.posato.generated.resources.Res
import app.posato.generated.resources.help_button
import org.jetbrains.compose.resources.stringResource

/**
 * The "?" beside a feature (DESIGN.md, Help and what's new): a quiet icon button that opens the [guide] for this
 * system on posato.app. It is absent while the guide is not bundled.
 */
@Composable
internal fun PosatoHelpButton(
    guide: String,
    modifier: Modifier = Modifier,
) {
    val help = BundledHelp.current() ?: return
    val url = help.guideUrl(guide) ?: return
    val title = help.guides.getValue(guide).title
    val uriHandler = LocalUriHandler.current
    val label = stringResource(Res.string.help_button, title)
    IconButton(
        onClick = { uriHandler.openQuietly(url) },
        // The id comes before the label, so a verification desktop reads the id alone instead of both joined.
        modifier = modifier.size(PosatoSize.Control).controlId(helpControlId(guide)).semantics { contentDescription = label },
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        PosatoIcon(PosatoIcons.Help, contentDescription = null)
    }
}

/** A dialog title with the "?" of its [guide] at its end. */
@Composable
internal fun HelpTitle(
    title: String,
    guide: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        PosatoHelpButton(guide)
    }
}

/** `help_daily_limit` for the guide `daily-limit`. */
internal fun helpControlId(guide: String): String = "help_" + guide.replace('-', '_')

/** A link that opens nothing, such as on a host without a browser, leaves Posato as it was. */
internal fun UriHandler.openQuietly(url: String) {
    try {
        openUri(url)
    } catch (_: Exception) {
        // Nothing to show: the guide stays one tap away on the site.
    }
}

/**
 * One paragraph of a help answer: bold and code runs, `guide:` links to this system's guide, `faq:` links that
 * [onFaqLink] opens in place, and web links. A link to a guide that is not bundled stays plain text.
 */
@Composable
internal fun HelpParagraph(
    spans: List<HelpSpan>,
    help: HelpContent,
    onFaqLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linkStyles = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val uriHandler = LocalUriHandler.current
    val text = buildAnnotatedString {
        spans.forEach { span ->
            val style = when (span.style) {
                HelpSpanStyle.BOLD -> SpanStyle(fontWeight = FontWeight.SemiBold)
                HelpSpanStyle.CODE -> SpanStyle(fontFamily = FontFamily.Monospace)
                HelpSpanStyle.PLAIN -> SpanStyle()
            }
            val link = span.link?.let { target -> helpLink(target, help, linkStyles, onFaqLink) { uriHandler.openQuietly(it) } }
            if (link == null) {
                withStyle(style) { append(span.text) }
            } else {
                withLink(link) { withStyle(style) { append(span.text) } }
            }
        }
    }
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium)
}

private fun helpLink(
    target: String,
    help: HelpContent,
    styles: TextLinkStyles,
    onFaqLink: (String) -> Unit,
    open: (String) -> Unit,
): LinkAnnotation? {
    val (scheme, value) = target.split(':', limit = 2).let { it.first() to it.getOrElse(1) { "" } }
    return when (scheme) {
        "guide" -> help.guideUrl(value.substringBefore('/'), value.substringAfter('/', "").ifEmpty { null })?.let { url ->
            LinkAnnotation.Clickable(target, styles) { open(url) }
        }

        "faq" -> LinkAnnotation.Clickable(target, styles) { onFaqLink(value) }

        "https" -> LinkAnnotation.Clickable(target, styles) { open(target) }

        else -> null
    }
}
