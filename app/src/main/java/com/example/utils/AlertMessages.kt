package com.example.utils

import kotlin.random.Random

data class ContinuousWatchPrompt(
    val title: String,
    val message: String
)

object ContinuousWatchMessages {

    private data class Template(
        val title: String,
        val body: String
    )

    private val templates = listOf(
        Template(
            title = "Eyes break? 👀",
            body = "{minutes} mins straight on reels! Blink, stretch & sip some water 💧"
        ),
        Template(
            title = "Thumb cooldown 🧊",
            body = "You've been scrolling for {minutes} mins nonstop. Give your thumb a tiny rest!"
        ),
        Template(
            title = "Gentle check-in 🌱",
            body = "{minutes} minutes of continuous reels — look away from the screen for 20 seconds ✨"
        ),
        Template(
            title = "Hydration checkpoint 🥤",
            body = "That's {minutes} mins straight! Pause the feed and grab a glass of water."
        ),
        Template(
            title = "Posture check 🪑",
            body = "{minutes} mins nonstop scrolling! Uncurl your shoulders and take one deep breath 🌬️"
        ),
        Template(
            title = "Brain breather 🧠✨",
            body = "You've watched reels for {minutes} mins in a row. Step back for a moment!"
        ),
        Template(
            title = "Real-world ping 🌍",
            body = "{minutes} mins straight on the feed — anything fun waiting for you offline?"
        ),
        Template(
            title = "Friendly nudge 💛",
            body = "Already {minutes} mins of continuous reels! Quick stretch before the next swipe?"
        ),
        Template(
            title = "Thoda break le lo ☕",
            body = "{minutes} mins lagatar reels ho gaye! Aankhon ko thoda rest de do 👀"
        ),
        Template(
            title = "Screen timeout ⏸️",
            body = "{minutes} continuous minutes in reels! Lock the phone for 2 minutes and reset."
        ),
        Template(
            title = "Focus check-in ⏳",
            body = "{minutes} mins non-stop! Future-you will love a quick 1-minute pause right now."
        )
    )

    @Volatile
    private var lastTemplateIndex = -1

    @Synchronized
    fun pickForMinutes(minutes: Int): ContinuousWatchPrompt {
        val indices = templates.indices.filter { it != lastTemplateIndex || templates.size <= 1 }
        val chosenIndex = indices[Random.nextInt(indices.size)]
        lastTemplateIndex = chosenIndex
        val template = templates[chosenIndex]
        return ContinuousWatchPrompt(
            title = template.title,
            message = template.body.replace("{minutes}", minutes.toString())
        )
    }
}

object FocusModeMessages {
    const val PILL_BLOCK_MESSAGE = "Focus mode enabled - no reels 🔒"
    const val TOGGLE_ON_TOAST = "Focus mode on 🔒"
    const val TOGGLE_OFF_TOAST = "Focus mode off"
}
