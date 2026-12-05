package app.posato.feature.schedules.domain

/** What a final day recorded: its scheduled pauses ran as planned, or one of them was ended early. */
internal enum class HistoryOutcome {
    KEPT,
    ENDED,
}
