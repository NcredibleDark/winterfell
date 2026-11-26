package de.dayrecall

data class SleepWindow(val start: Long, val end: Long, val source: String = "")
data class WakeDecision(val sleep: SleepWindow, val sameWake: Boolean)

object WakePolicy {
    const val HOUR = 3_600_000L
    fun choose(sessions: List<SleepWindow>, now: Long, lastEnd: Long): WakeDecision? {
        val valid = sessions.filter { it.start > 0 && it.end > it.start && it.end <= now }
        val main = valid.filter { it.end-it.start >= 3*HOUR && now-it.end <= 36*HOUR }
            .maxByOrNull { it.end } ?: return null
        if (lastEnd > 0 && main.end < lastEnd - HOUR) return null
        return WakeDecision(main, lastEnd > 0 && main.end-lastEnd < 8*HOUR)
    }
    fun eligible(created: Long, done: Boolean, deleted: Boolean, cutoff: Long): Boolean =
        !done && !deleted && created <= cutoff
}
