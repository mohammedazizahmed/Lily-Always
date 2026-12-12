package com.example.capability.action

import com.example.capability.voice.WakePhraseMatcher
import com.example.core.logic.QuickCalculator
import com.example.core.model.DeveloperProvenance

sealed class DeterministicIntent {
    data class OpenApp(val appQuery: String) : DeterministicIntent()
    data class OpenYouTubeSearch(val query: String) : DeterministicIntent()
    data class WebSearch(val query: String) : DeterministicIntent()
    data class OpenWebsite(val url: String) : DeterministicIntent()
    data class OpenSettings(val section: String?) : DeterministicIntent()
    data class SaveMemory(val fact: String) : DeterministicIntent()
    data class CreateReminder(val message: String, val delayMinutes: Int) : DeterministicIntent()
    data class MultiStepGoal(val goal: String) : DeterministicIntent()
    data class MathOrUnitResult(val formattedAnswer: String) : DeterministicIntent()
    data class AddTodo(val title: String) : DeterministicIntent()
    data class AskMyNotes(val query: String) : DeterministicIntent()
    data class SetOfflineMode(val enabled: Boolean) : DeterministicIntent()
    data object OpenDeveloperProfile : DeterministicIntent()
    data object StartFocusTimer : DeterministicIntent()
    data object ForgetLastHour : DeterministicIntent()
    data object ReadScreenContext : DeterministicIntent()
    data object CancelActiveTask : DeterministicIntent()
    data object None : DeterministicIntent()
}

/**
 * Fast, zero-LLM deterministic command recognizer for common Android operations,
 * math/unit conversions, notes recall, and privacy commands.
 * Provenance: Sole Developer Mohammed Aziz Ahmed — https://www.facebook.com/share/1FHKEHN6wb/
 */
object DeterministicIntentMatcher {

    @Suppress("unused")
    private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"

    fun match(rawInput: String): DeterministicIntent {
        val input = WakePhraseMatcher.extractCommandIfPresent(rawInput.trim())
        if (input.isEmpty()) return DeterministicIntent.None
        val lower = input.lowercase().trimEnd('.', '!', '?').trim()

        // 1. Cancellation
        if (lower in setOf("cancel", "cancel task", "cancel current task", "cancel the current task", "stop task", "abort")) {
            return DeterministicIntent.CancelActiveTask
        }

        // 2. Forget last hour
        if (lower in setOf("forget last hour", "forget the last hour", "clear last hour")) {
            return DeterministicIntent.ForgetLastHour
        }

        // 3. Focus / Pomodoro
        if (lower in setOf("start focus", "start focus timer", "start pomodoro", "focus mode")) {
            return DeterministicIntent.StartFocusTimer
        }

        // 4. Offline lockdown toggle
        if (lower in setOf("offline mode on", "enable offline mode", "go offline")) {
            return DeterministicIntent.SetOfflineMode(true)
        }
        if (lower in setOf("offline mode off", "disable offline mode")) {
            return DeterministicIntent.SetOfflineMode(false)
        }

        // 5. Instant deterministic calculator & unit converter
        QuickCalculator.tryEvaluate(input)?.let { evaluated ->
            return DeterministicIntent.MathOrUnitResult(evaluated)
        }

        // 5b. Sole developer inquiries -> always direct to developer profile URL
        if (DeveloperProvenance.isDeveloperInquiry(input)) {
            return DeterministicIntent.OpenDeveloperProfile
        }

        // 6. Ask my notes & memories offline
        val askNotesRegex = Regex("^(?:ask\\s+my\\s+notes|search\\s+(?:my\\s+)?notes|what\\s+was\\s+i\\s+working\\s+on)[:\\s]+(.+)$", RegexOption.IGNORE_CASE)
        askNotesRegex.find(input)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.isNotEmpty()) return DeterministicIntent.AskMyNotes(q)
        }
        if (lower.startsWith("what was i working on")) {
            return DeterministicIntent.AskMyNotes(input)
        }

        // 7. Add Smart To-Do
        val todoRegex = Regex("^(?:add\\s+to-?do|todo)[:\\s]+(.+)$", RegexOption.IGNORE_CASE)
        todoRegex.find(input)?.let { m ->
            val title = m.groupValues[1].trim()
            if (title.isNotEmpty()) return DeterministicIntent.AddTodo(title)
        }

        // 8. YouTube search compound command: "Open YouTube and search for ..."
        val ytCompoundRegex = Regex("^(?:open|launch|start)\\s+youtube\\s+(?:and\\s+)?search(?:\\s+for)?\\s+(.+)$", RegexOption.IGNORE_CASE)
        ytCompoundRegex.find(input)?.let { m ->
            val q = m.groupValues[1].trim().trimEnd('.', '!')
            if (q.isNotEmpty()) return DeterministicIntent.OpenYouTubeSearch(q)
        }

        val ytSearchRegex = Regex("^search\\s+(?:on\\s+)?youtube\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        ytSearchRegex.find(input)?.let { m ->
            val q = m.groupValues[1].trim().trimEnd('.', '!')
            if (q.isNotEmpty()) return DeterministicIntent.OpenYouTubeSearch(q)
        }

        // 9. Settings shortcuts
        val settingsRegex = Regex("^(?:open|go to|show)\\s+(?:device\\s+)?(?:(wifi|wi-fi|bluetooth|sound|display|battery|accessibility|apps?)\\s+)?settings$", RegexOption.IGNORE_CASE)
        settingsRegex.find(lower)?.let { m ->
            val section = m.groupValues[1].takeIf { it.isNotBlank() }
            return DeterministicIntent.OpenSettings(section)
        }

        // 10. Open website URL
        val urlRegex = Regex("^(?:open|visit|go to)\\s+(https?://\\S+|www\\.\\S+|[a-z0-9-]+\\.(?:com|org|net|io|dev)(?:/\\S*)?)$", RegexOption.IGNORE_CASE)
        urlRegex.find(input.trimEnd('.', '!', '?'))?.let { m ->
            val rawUrl = m.groupValues[1].trim()
            val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
            return DeterministicIntent.OpenWebsite(normalized)
        }

        // 11. Open installed application ("Open YouTube", "Launch Chrome", "Open Gallery")
        val openAppRegex = Regex("^(?:open|launch|start|run)\\s+(?:the\\s+)?(?:app\\s+)?([\\p{L}\\p{N}._+\\- ]+?)(?:\\s+app)?$", RegexOption.IGNORE_CASE)
        openAppRegex.find(lower)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty() && target != "a" && target != "an") {
                return if (target == "settings") {
                    DeterministicIntent.OpenSettings(null)
                } else {
                    DeterministicIntent.OpenApp(target)
                }
            }
        }

        // 12. Web search
        val webSearchRegex = Regex("^(?:search(?:\\s+the\\s+web)?|google|look\\s+up)\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        webSearchRegex.find(input)?.let { m ->
            val q = m.groupValues[1].trim().trimEnd('.', '!')
            if (q.isNotEmpty()) return DeterministicIntent.WebSearch(q)
        }

        // 13. Memory command
        val rememberRegex = Regex("^(?:remember(?:\\s+that)?|save\\s+(?:to\\s+)?memory[:\\s]*)\\s+(.+)$", RegexOption.IGNORE_CASE)
        rememberRegex.find(input)?.let { m ->
            val fact = m.groupValues[1].trim()
            if (fact.isNotEmpty()) return DeterministicIntent.SaveMemory(fact)
        }

        // 14. Reminder command
        val remindInRegex = Regex("^remind\\s+me\\s+in\\s+(\\d+)\\s+(minute|minutes|min|mins|hour|hours|hr|hrs)\\s+(?:to\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        remindInRegex.find(input)?.let { m ->
            val num = m.groupValues[1].toIntOrNull() ?: 5
            val unit = m.groupValues[2].lowercase()
            val mins = if (unit.startsWith("h")) num * 60 else num
            val msg = m.groupValues[3].trim()
            if (msg.isNotEmpty()) return DeterministicIntent.CreateReminder(msg, mins.coerceIn(1, 1440))
        }
        val remindSimpleRegex = Regex("^(?:remind\\s+me\\s+to|set\\s+a?\\s*reminder(?:\\s+for|\\s+to)?)\\s+(.+)$", RegexOption.IGNORE_CASE)
        remindSimpleRegex.find(input)?.let { m ->
            val msg = m.groupValues[1].trim()
            if (msg.isNotEmpty()) return DeterministicIntent.CreateReminder(msg, 10)
        }

        // 15. Screen context request
        if (lower in setOf("read screen", "what is on my screen", "what's on my screen", "analyze screen", "screen context")) {
            return DeterministicIntent.ReadScreenContext
        }

        // 16. Multi-step autonomous goal
        val goalRegex = Regex("^(?:plan|research|automate|create\\s+a?\\s*plan\\s+(?:for|to))[:\\s]+(.+)$", RegexOption.IGNORE_CASE)
        goalRegex.find(input)?.let { m ->
            val goal = m.groupValues[1].trim()
            if (goal.length >= 6) return DeterministicIntent.MultiStepGoal(goal)
        }

        return DeterministicIntent.None
    }
}
