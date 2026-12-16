package app.posato.feature.help

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class FaqScreenPreviewDataProvider : PreviewParameterProvider<HelpContent?> {
    override val values: Sequence<HelpContent?> = sequenceOf(
        HelpContent(
            version = "1.9.0",
            platform = HelpPlatform.MAC,
            urlLanguage = "en",
            topics = listOf(HelpTopic("pauses", "Pauses"), HelpTopic("sync", "Sync")),
            faq = listOf(
                HelpFaqEntry(
                    id = "end-early",
                    topic = "pauses",
                    question = "Can I end a pause early?",
                    guide = "start-a-pause",
                    paragraphs = listOf(
                        listOf(HelpSpan("Yes. Press ", HelpSpanStyle.PLAIN, null), HelpSpan("End session early", HelpSpanStyle.BOLD, null)),
                    ),
                    note = listOf(listOf(HelpSpan("The menu bar icon has it too.", HelpSpanStyle.PLAIN, null))),
                ),
                HelpFaqEntry("sync-speed", "sync", "How fast does a pause reach my other devices?", null, emptyList(), emptyList()),
            ),
            guides = mapOf("start-a-pause" to HelpGuide("start-a-pause", "Start a pause and end it early", listOf("mac"))),
            whatsNew = emptyList(),
        ),
        null,
    )
}
