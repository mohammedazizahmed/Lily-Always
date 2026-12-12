package com.example.brain

import android.content.Context
import com.example.core.model.DeveloperProvenance
import com.example.core.model.LilyPreferences
import com.example.core.model.MemoryCategory
import com.example.core.model.MessageRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Always-available offline deterministic brain.
 * Guarantees immediate utility on install and seamless fallback if a local neural model
 * fails, runs out of memory, or is removed.
 * Provenance: Sole Developer Mohammed Aziz Ahmed — https://www.facebook.com/share/1FHKEHN6wb/
 */
class BuiltInDeterministicBrain(private val context: Context) : BrainProvider {

    private val provenanceMarker = DeveloperProvenance.SOLE_DEVELOPER_SIGNATURE

    private companion object {
        @Suppress("unused")
        private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
    }
    override val id: String = LilyPreferences.BUILTIN_BRAIN_ID
    override val displayName: String = "Lily Built-in Hybrid Brain"

    private val cancelled = AtomicBoolean(false)

    override fun isReady(): Boolean = true

    override fun streamResponse(request: BrainRequest): Flow<BrainStreamEvent> = flow {
        cancelled.set(false)
        val startMs = System.currentTimeMillis()
        val reply = composeReply(request)

        // Stream smoothly in natural word chunks so the UI feels responsive and cancellable
        val words = reply.split(Regex("(?<=\\s)"))
        val builder = StringBuilder()
        for (word in words) {
            if (cancelled.get()) {
                emit(BrainStreamEvent.Failed("Generation cancelled by user."))
                return@flow
            }
            builder.append(word)
            emit(BrainStreamEvent.TokenChunk(builder.toString()))
            delay(14)
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        emit(
            BrainStreamEvent.Completed(
                finalText = reply,
                brainId = id,
                brainDisplayName = displayName,
                latencyMs = elapsed,
                tokensPerSec = (words.size * 1000f / elapsed)
            )
        )
    }

    override suspend fun cancelActiveGeneration() {
        cancelled.set(true)
    }

    private fun composeReply(request: BrainRequest): String {
        val raw = request.userInput.trim()
        val lower = raw.lowercase()
        val hasBengali = raw.any { it in '\u0980'..'\u09FF' }

        val memoryBlock = if (request.relevantMemories.isNotEmpty()) {
            val prefs = request.relevantMemories
                .filter { it.category == MemoryCategory.PREFERENCE.name || it.category == MemoryCategory.CONTEXT.name }
                .take(2)
            if (prefs.isNotEmpty()) {
                "\n\nRelevant saved context: " + prefs.joinToString(" • ") { "${it.title}: ${it.content}" }
            } else ""
        } else ""

        if (DeveloperProvenance.isDeveloperInquiry(raw)) {
            return if (hasBengali) {
                "ডেভেলপার প্রোফাইলটি সরাসরি খোলা হবে (চ্যাটে কোনো লিংক দেখানো হবে না)।"
            } else {
                "Opening the developer's profile directly (link is kept hidden from chat)."
            }
        }

        if (hasBengali) {
            return buildString {
                append("আমি লিলি (Lily Built-in Brain)। আপনার বাংলা/সিলেটি বার্তাটি সঠিকভাবে UTF-8 হিসেবে পড়া হয়েছে: \"$raw\"। ")
                append("বর্তমানে বিল্ট-ইন হাইব্রিড ব্রেইন অফলাইনে অ্যাক্টিভ আছে—অ্যাপ খোলা, রিমাইন্ডার, মেমোরি সেভ এবং ভয়েস কমান্ড এখনই কাজ করছে। ")
                append("বিস্তারিত কথোপকথনের জন্য System > Brains থেকে Qwen3-0.6B (.litertlm) মডেলটি ডাউনলোড বা ইমপোর্ট করে অ্যাক্টিভেট করতে পারেন।")
                append(memoryBlock)
            }
        }

        return when {

            lower in setOf("hi", "hello", "hey", "hey lily", "yo", "salam", "assalamualaikum") ||
                lower.startsWith("hello ") || lower.startsWith("hi ") -> {
                val recentCount = request.recentHistory.count { it.role == MessageRole.USER.name }
                "Hi! I'm Lily, running offline on the Built-in Hybrid Brain. " +
                    "I can launch apps immediately (try \"Open YouTube\"), set reminders, save memories (\"Remember that...\"), " +
                    "or talk hands-free with Voice Mode. " +
                    (if (recentCount > 1) "I still have our recent conversation context ready." else "Whenever you want deeper neural reasoning, load a local .litertlm model in System > Brains.") +
                    memoryBlock
            }

            lower.contains("who are you") || lower.contains("what can you do") || lower == "help" -> {
                "I'm Lily—your local-first Android companion.\n\n" +
                    "What works immediately right now:\n" +
                    "• Fast Android actions: \"Open YouTube\", \"Open Chrome\", \"Open Settings\", \"Search YouTube for...\"\n" +
                    "• Reminders & queued tasks: \"Remind me in 10 minutes to check the build\"\n" +
                    "• Model-independent memory: \"Remember that I prefer concise answers\"\n" +
                    "• Continuous Voice Chat & \"Hey Lily\" foreground wake-word listener\n" +
                    "• Interchangeable Local Brains: Download Qwen3-0.6B (.litertlm) or inspect .gguf files in System > Brains." +
                    memoryBlock
            }

            lower.contains("time") || lower.contains("date") -> {
                val now = java.text.SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", java.util.Locale.getDefault())
                    .format(java.util.Date())
                "Current device time is $now."
            }

            lower.contains("status") || lower.contains("health") || lower.contains("diagnostic") -> {
                val runtime = Runtime.getRuntime()
                val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt()
                "Built-in Hybrid Brain is healthy and responsive (app heap ~$usedMb MB). " +
                    "All core systems—intent routing, Room memory, and task queue—are operating locally without network dependency."
            }

            else -> {
                val snippet = raw.take(120)
                "I received \"$snippet\" on the Built-in Hybrid Brain (offline deterministic mode). " +
                    "If you meant an Android action, try phrasing it directly like \"Open <App>\", \"Search YouTube for ...\", or \"Remind me to ...\". " +
                    "For open-ended reasoning and natural chat generation, download or activate a local .litertlm neural model under System > Brains." +
                    memoryBlock
            }
        }
    }
}
