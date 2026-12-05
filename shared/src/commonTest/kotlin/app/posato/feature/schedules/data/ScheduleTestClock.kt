package app.posato.feature.schedules.data

import app.posato.feature.session.domain.SessionClock

/** The clock a schedule store records plan changes with in tests that do not read them: every change is at the epoch. */
internal val scheduleTestClock: SessionClock = SessionClock { 0L }
