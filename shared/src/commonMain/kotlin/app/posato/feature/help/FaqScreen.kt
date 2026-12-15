package app.posato.feature.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import app.posato.core.designsystem.PosatoBarContentTop
import app.posato.core.designsystem.PosatoBarInset
import app.posato.core.designsystem.PosatoBody
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoDisclosureRow
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoNavigationBar
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoTheme
import app.posato.core.designsystem.barColumn
import app.posato.generated.resources.Res
import app.posato.generated.resources.faq_hide_answer
import app.posato.generated.resources.faq_open_failed
import app.posato.generated.resources.faq_read_guide
import app.posato.generated.resources.faq_show_answer
import app.posato.generated.resources.faq_title
import app.posato.generated.resources.license_back_about
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The FAQ under About Posato (DESIGN.md, Help and what's new): the bundled entries under their topic headings, each
 * a disclosure row whose answer opens in place with this system's note and, where it links one, **Read the guide**.
 */
@Composable
internal fun FaqScreen(
    help: HelpContent?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    barBackLabel: String? = null,
) {
    val title = stringResource(Res.string.faq_title)
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rows = remember(help) { help?.let(::faqRows).orEmpty() }
    val openEntry: (String) -> Unit = { id ->
        expanded = expanded + id
        val index = rows.indexOfFirst { it is FaqRow.Entry && it.entry.id == id }
        if (index >= 0) scope.launch { list.animateScrollToItem(index) }
    }
    Column(modifier.fillMaxSize()) {
        if (barBackLabel != null) {
            PosatoNavigationBar(title = title, backLabel = barBackLabel, onBack = onBack)
        }
        val inset = if (barBackLabel != null) {
            Modifier.barColumn().padding(start = PosatoBarInset, end = PosatoBarInset, top = PosatoBarContentTop)
        } else {
            Modifier
        }
        Column(modifier = Modifier.weight(1f).then(inset), verticalArrangement = Arrangement.spacedBy(PosatoSpace.Section)) {
            if (barBackLabel == null) {
                PosatoButton(onClick = onBack, style = PosatoButtonStyle.Quiet, controlId = "license_back_about") {
                    Text(stringResource(Res.string.license_back_about))
                }
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                if (help == null) {
                    item { PosatoBody(stringResource(Res.string.faq_open_failed)) }
                } else {
                    faqItems(rows, help, expanded, onToggle = { id -> expanded = if (id in expanded) expanded - id else expanded + id }, openEntry)
                }
            }
        }
    }
}

private sealed interface FaqRow {
    data class Topic(
        val topic: HelpTopic,
    ) : FaqRow

    data class Entry(
        val entry: HelpFaqEntry,
    ) : FaqRow
}

/** Topic headings and their entries, in the order of `help.yaml`; a topic without entries is left out. */
private fun faqRows(help: HelpContent): List<FaqRow> = help.topics.flatMap { topic ->
    val entries = help.faq.filter { it.topic == topic.id }
    if (entries.isEmpty()) emptyList() else listOf(FaqRow.Topic(topic)) + entries.map(FaqRow::Entry)
}

private fun LazyListScope.faqItems(
    rows: List<FaqRow>,
    help: HelpContent,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
    onFaqLink: (String) -> Unit,
) {
    rows.forEach { row ->
        when (row) {
            is FaqRow.Topic -> item(key = "topic-${row.topic.id}") {
                Text(
                    row.topic.name,
                    Modifier.padding(top = PosatoSpace.Section, bottom = PosatoSpace.Small).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            is FaqRow.Entry -> item(key = "entry-${row.entry.id}") {
                FaqEntry(row.entry, help, open = row.entry.id in expanded, onToggle = { onToggle(row.entry.id) }, onFaqLink)
            }
        }
    }
}

@Composable
private fun FaqEntry(
    entry: HelpFaqEntry,
    help: HelpContent,
    open: Boolean,
    onToggle: () -> Unit,
    onFaqLink: (String) -> Unit,
) {
    Column {
        PosatoDisclosureRow(
            onClick = onToggle,
            onClickLabel = stringResource(if (open) Res.string.faq_hide_answer else Res.string.faq_show_answer),
            headlineContent = { Text(entry.question, style = MaterialTheme.typography.bodyLarge) },
            trailingContent = { PosatoIcon(if (open) PosatoIcons.ChevronUp else PosatoIcons.ChevronDown, null) },
            controlId = "faq_entry_" + entry.id.replace('-', '_'),
        )
        if (open) {
            Column(Modifier.padding(bottom = PosatoSpace.Medium), verticalArrangement = Arrangement.spacedBy(PosatoSpace.Small)) {
                (entry.paragraphs + entry.note).forEach { paragraph -> HelpParagraph(paragraph, help, onFaqLink) }
                val url = entry.guide?.let(help::guideUrl)
                if (url != null) {
                    val uriHandler = LocalUriHandler.current
                    PosatoButton(onClick = { uriHandler.openQuietly(url) }, style = PosatoButtonStyle.Quiet, controlId = "faq_read_guide") {
                        Text(stringResource(Res.string.faq_read_guide))
                    }
                }
            }
        }
    }
}

@Preview(name = "FAQ · iPhone", widthDp = 390, heightDp = 780)
@Composable
private fun FaqPhonePreview(
    @PreviewParameter(FaqScreenPreviewDataProvider::class) help: HelpContent?
) {
    PosatoTheme { FaqScreen(help, {}, Modifier.padding(PosatoSpace.Section)) }
}

@Preview(name = "FAQ · Mac", widthDp = 820, heightDp = 780, uiMode = 0x20)
@Composable
private fun FaqMacPreview(
    @PreviewParameter(FaqScreenPreviewDataProvider::class) help: HelpContent?
) {
    PosatoTheme { FaqScreen(help, {}, Modifier.padding(PosatoSpace.Canvas)) }
}
