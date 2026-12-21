package com.focusguard.app.domain.extreme

import android.content.Context
import android.content.Intent
import com.focusguard.app.data.local.entity.StudyNoteEntity

data class StudyQuizQuestion(
    val prompt: String,
    val expectedKeywords: List<String>,
    val hint: String
)

object ExtremeSafetyPolicy {

    const val PLEDGE_SENTENCE =
        "I choose long-term focus and healthy habits over mindless scrolling. My future self depends on what I finish today."

    private val hardWhitelistedPrefixes = listOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.samsung.android.app.clockpack",
        "com.sec.android.app.clockpackage",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui"
    )

    private val settingsPackages = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter"
    )

    fun isAlwaysWhitelisted(
        packageName: String,
        ownPackageName: String,
        userStudyWhitelist: Set<String>
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (packageName in userStudyWhitelist) return true
        return hardWhitelistedPrefixes.any { packageName.startsWith(it) }
    }

    fun isSettingsPackage(packageName: String): Boolean =
        packageName in settingsPackages

    fun discoverEmergencyPackages(context: Context): Set<String> {
        val result = mutableSetOf<String>()
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO).apply {
                data = android.net.Uri.parse("smsto:")
            }
        )
        intents.forEach { intent ->
            runCatching {
                pm.queryIntentActivities(intent, 0).forEach { info ->
                    info.activityInfo?.packageName?.let { result.add(it) }
                }
            }
        }
        return result
    }

    /**
     * Generates up to 3 quick recall questions from the user's real Room Notes & Checklists.
     */
    fun buildQuizFromNotes(notes: List<StudyNoteEntity>): List<StudyQuizQuestion> {
        val questions = mutableListOf<StudyQuizQuestion>()

        notes.forEach { note ->
            if (questions.size >= 3) return@forEach
            val words = note.title.split(" ").map { it.trim().lowercase().filter(Char::isLetterOrDigit) }
                .filter { it.length >= 4 }
            if (words.isNotEmpty() && note.content.isNotBlank()) {
                questions.add(
                    StudyQuizQuestion(
                        prompt = "What is the main topic of your note starting with: \"${note.content.take(50)}...\"?",
                        expectedKeywords = words,
                        hint = "Hint: Note tag is '${note.tag.ifBlank { "Focus" }}'"
                    )
                )
            }
            note.checklist.firstOrNull { it.text.length >= 6 }?.let { item ->
                if (questions.size < 3) {
                    val itemWords = item.text.split(" ").map { it.lowercase().filter(Char::isLetterOrDigit) }
                        .filter { it.length >= 4 }
                    if (itemWords.isNotEmpty()) {
                        questions.add(
                            StudyQuizQuestion(
                                prompt = "Name one key action item from your note \"${note.title}\":",
                                expectedKeywords = itemWords,
                                hint = "Hint: Check your checklist goals (${itemWords.first().take(2)}...)"
                            )
                        )
                    }
                }
            }
        }

        val fallbacks = listOf(
            StudyQuizQuestion(
                prompt = "Type the word \"focus\" to confirm you are intentionally unlocking:",
                expectedKeywords = listOf("focus"),
                hint = "Hint: focus"
            ),
            StudyQuizQuestion(
                prompt = "According to the 20-20-20 eye rule, how many feet away should you look?",
                expectedKeywords = listOf("20", "twenty"),
                hint = "Hint: 20"
            ),
            StudyQuizQuestion(
                prompt = "What is the WHO safe headphone volume ceiling percentage?",
                expectedKeywords = listOf("60", "sixty"),
                hint = "Hint: 60"
            )
        )
        var i = 0
        while (questions.size < 3 && i < fallbacks.size) {
            questions.add(fallbacks[i++])
        }
        return questions.take(3)
    }
}
