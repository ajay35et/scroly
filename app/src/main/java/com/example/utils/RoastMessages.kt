package com.example.utils

import java.util.Calendar
import kotlin.random.Random

enum class RoastTimeBucket {
    MORNING,    // 5..11
    AFTERNOON,  // 12..16
    EVENING,    // 17..21
    NIGHT,      // 22..23
    LATE_NIGHT  // 0..4
}

data class RoastAlert(
    val title: String,
    val message: String
)

object RoastMessages {

    // Optional debug override for testing time buckets (set to 0..23 to test, null uses device clock).
    @Volatile
    var debugHourOverride: Int? = null

    private val morningTitles = listOf(
        "☀️ GOOD MORNING?! REALLY?",
        "☕ SUBAH SUBAH YEH?",
        "🌅 WAKE UP & PUT IT DOWN!"
    )

    private val afternoonTitles = listOf(
        "🌤️ AFTERNOON SCROLL CHECK!",
        "🍛 KAAM PE DHYAAN DO!",
        "⚡ MIDDAY BRAIN ALERT!"
    )

    private val eveningTitles = listOf(
        "🌇 EVENING SCROLL WARNING!",
        "🫖 SHAAM KI CHAI PEE LO!",
        "🚶 GO TOUCH SOME AIR!"
    )

    private val nightTitles = listOf(
        "🌙 RAAT HO GAYI HAI!",
        "🛏️ BEDTIME ALERT!",
        "😴 PUT THE PHONE AWAY!"
    )

    private val lateNightTitles = listOf(
        "🚨 GO TO SLEEP!",
        "🦉 2 AM SCROLL POLICE!",
        "😵‍💫 AADHI RAAT HO GAYI!"
    )

    private val generalTitles = listOf(
        "⚠️ SCROLL WARNING!",
        "🧠 BRAIN CHECK!",
        "🛑 LIMIT CROSSED!"
    )

    private val morningRoasts = listOf(
        "Subah uthte hi Reels?! Brush toh kar lo pehle! 🪥😂",
        "Good morning! The sun is up, your productivity is still asleep. ☀️🛌",
        "Chai thandi ho rahi hai aur tumhara brain garam. Phone rakh do! ☕🔥",
        "Starting the morning with 100 Reels? Breakfast mein bhi dopamine chahiye kya? 🍳📱",
        "Subah ka pehla ghanta Reels ko de diya. Future self is judging hard! 👀⏰",
        "Morning alarm ko snooze karke Reels dekhna cardio nahi hota! 🏃‍♂️🤡",
        "Fresh morning air is waiting outside, and you're stuck in a 9:16 rectangle. 🌿📵",
        "Aaj ka din abhi shuru hua hai aur tum already limit cross kar chuke ho?! 😭🌅",
        "Dhoop nikal aayi hai, thoda aankhon ko bhi asli duniya dikhao! 😎🌞",
        "Morning coffee + infinite scrolling = instant midday regret. Close the app! ☕🛑",
        "Subah subah algorithm ko itna bhav mat do, kaam pe lag jao! 💼⚡",
        "Your pillow misses you less than your thumb misses the screen. Get up! 🛏️🚀"
    )

    private val afternoonRoasts = listOf(
        "Dopahar ke beech mein full-time Reels shift chal rahi hai kya? 🏢🤡",
        "Lunch break khatam ho gaya, par tumhara scroll break abhi tak chal raha hai! 🍱⏳",
        "It's the middle of the day — shouldn't you be pretending to be productive? 💻😅",
        "Dopahar ki neend bhagane ke chakkar mein 50 Reels aur dekh li! ☀️📱",
        "Work, study, ya kuch bhi — literally ANYTHING beats scrolling right now. 📚🛑",
        "Afternoon slump ka ilaaj paani hai, 30-second video nahi! 💧🧠",
        "Bhari dopahar mein thumb workout chal raha hai. Gym mein bhi itni mehnat kar lo! 💪😂",
        "The sun is shining and your battery is dying for no good reason. 🔋🌞",
        "Half the day is gone and the algorithm still hasn't given you a trophy. 🏆🚫",
        "Study table / office desk bula raha hai, aur tum Reels mein kho gaye ho! 🖥️👀",
        "Midday brain check: can you even remember the last 5 videos you watched? 🐠🤔",
        "Dopahar mein itna scroll karoge toh shaam tak dimaag hang ho jayega! 🧠⚠️"
    )

    private val eveningRoasts = listOf(
        "Shaam ho gayi! Chai piyo, walk pe jao, phone ko rest do. 🫖🚶",
        "Golden hour bahar chal raha hai aur tum screen brightness pe jee rahe ho! 🌇📵",
        "Evening chill ka matlab 200 Reels nahi hota! Go talk to a real human. 🗣️✨",
        "Din bhar ka stress kam karne aaye the, aur zyada brainrot le liya! 😵‍💫🌆",
        "Shaam ki hawa free hai, par tumhara time nahi. Close the app! 🌬️⏰",
        "Sunset miss ho raha hai jabki tum kisi random stranger ka dance dekh rahe ho. 🌅🤡",
        "Dinner se pehle kam se kam phone se toh break le lo! 🍽️🛑",
        "Shaam ko thoda bahar ghoom aao, algorithm kahin bhaag nahi raha. 👟🌿",
        "Evening recharge ke liye screen band karni padti hai, scroll nahi! 🔌🧠",
        "Aaj ka quota kab ka khatam ho chuka hai. Shaam ko toh baksh do! 🙏📱",
        "Your friends/family are in the same house and you're hanging out with Reels. 🏠😅",
        "Wrap up the day strong — don't let an endless feed steal your evening! 🌟🚫"
    )

    private val nightRoasts = listOf(
        "Raat ho gayi hai, ab kal ke kaam ke liye thodi energy bacha lo! 🌙🔋",
        "'Bas last 2 Reels' bolke 40 aur dekh li na? Hum sab jaante hain. 🤥📱",
        "Your bed is right there, your pillow is waiting, and you're still swiping! 🛏️😩",
        "Raat ke time dark mode lagane se brainrot healthy nahi ho jaata! 🌑🤡",
        "Tomorrow morning you will blame everything except tonight's scrolling. ⏰😭",
        "Dinner ho gaya, din khatam ho gaya, ab phone bhi rakh do bhai! 🍲🛑",
        "Sleepy eyes + bright screen = terrible sleep loading... 😴⚠️",
        "Raat ko Reels dekhne se neend aati nahi, bhaag jaati hai! 🏃‍♂️💤",
        "Algorithm ko goodnight bolo aur sach mein so jao! 🌌📵",
        "Your thumb is exhausted even if you won't admit it. Lights out! 💡🚫",
        "One more hour of scrolling tonight = zero energy tomorrow morning. 📉😵",
        "Abhi band karoge toh bhi kal subah fresh uthoge. Close it now! 🌙✨"
    )

    private val lateNightRoasts = listOf(
        "Aadhi raat ho gayi! Ullu bhi so gaye hain, tum kab sooge?! 🦉🚨",
        "It's literally past midnight. Nothing good lives on Reels at this hour! 🌑🛑",
        "Subah alarm bajne mein bas kuch ghante bache hain... SO JAO! ⏰😭",
        "Dark circles loading: 99%... please close the app and sleep! 🐼💤",
        "2 AM motivation videos dekhne se life nahi badlegi, neend poori karne se badlegi! 🛌⚡",
        "Puri duniya so rahi hai aur tumhara thumb abhi bhi overtime kar raha hai. 🌃🤡",
        "At this point even the algorithm wants you to go to sleep. 😴📱",
        "Raat ke is waqt sirf regrets aur Reels milte hain. Phone rakh do! 🚨🧠",
        "Your brain is begging for REM sleep, not another 15-second clip! 🧠🙏",
        "Kal subah zombie ban ke ghoomna hai kya? Aankhein band karo ab! 🧟‍♂️🚫",
        "3 AM clarity check: you will remember ZERO of these videos tomorrow. 🕳️💤",
        "Emergency sleep intervention! Put the phone face-down right now. 📵🛏️"
    )

    // Moved existing 11 time-neutral roasts from MotivationalMessages.kt
    private val generalRoasts = listOf(
        "Are you serious? Still scrolling? Your brain is officially soup! 🧠🍲",
        "Oh look, a professional scroll athlete! Too bad there's no Olympic medal for wasting time. 🏅🤡",
        "Your future self is crying in a corner right now. Close the app! 😭📱",
        "Breaking news: The world didn't end because you closed Instagram. Try it! 🌍🛑",
        "You've scrolled past your limit. Your fingers must be more jacked than your brain by now. 💪🤡",
        "Congratulations! You just won the award for 'Most Dopamine-Addicted Thumb'. 🏆🐒",
        "Stop scrolling like your life depends on it. Spoiler: It doesn't. 🤫🛑",
        "Are we waiting for the algorithm to pay your rent? Close it! 💸🙄",
        "Your attention span is now shorter than a goldfish's. Put. The. Phone. Down! 🐠🕒",
        "Just one more scroll, right? Said the person who's been doing this for 3 hours. 🤡🤥",
        "If scrolling burned calories, you'd be a supermodel. Sadly, it just burns your time. 🤷‍♂️🔥"
    )

    @Volatile
    private var lastPickedMessage: String? = null

    fun currentHour(): Int {
        val raw = debugHourOverride ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return ((raw % 24) + 24) % 24
    }

    fun bucketFor(hour: Int): RoastTimeBucket {
        val normalized = ((hour % 24) + 24) % 24
        return when (normalized) {
            in 5..11 -> RoastTimeBucket.MORNING
            in 12..16 -> RoastTimeBucket.AFTERNOON
            in 17..21 -> RoastTimeBucket.EVENING
            in 22..23 -> RoastTimeBucket.NIGHT
            else -> RoastTimeBucket.LATE_NIGHT
        }
    }

    fun pickForNow(): RoastAlert = pickForHour(currentHour())

    @Synchronized
    fun pickForHour(hour: Int): RoastAlert {
        val bucket = bucketFor(hour)
        val useGeneral = generalRoasts.isNotEmpty() && Random.nextInt(4) == 0

        val titles = if (useGeneral) {
            generalTitles
        } else {
            when (bucket) {
                RoastTimeBucket.MORNING -> morningTitles
                RoastTimeBucket.AFTERNOON -> afternoonTitles
                RoastTimeBucket.EVENING -> eveningTitles
                RoastTimeBucket.NIGHT -> nightTitles
                RoastTimeBucket.LATE_NIGHT -> lateNightTitles
            }
        }

        val pool = if (useGeneral) {
            generalRoasts
        } else {
            when (bucket) {
                RoastTimeBucket.MORNING -> morningRoasts
                RoastTimeBucket.AFTERNOON -> afternoonRoasts
                RoastTimeBucket.EVENING -> eveningRoasts
                RoastTimeBucket.NIGHT -> nightRoasts
                RoastTimeBucket.LATE_NIGHT -> lateNightRoasts
            }
        }

        val candidates = if (pool.size > 1 && lastPickedMessage != null) {
            pool.filter { it != lastPickedMessage }.ifEmpty { pool }
        } else {
            pool
        }

        val chosenMessage = candidates[Random.nextInt(candidates.size)]
        lastPickedMessage = chosenMessage
        val chosenTitle = titles[Random.nextInt(titles.size)]
        return RoastAlert(title = chosenTitle, message = chosenMessage)
    }
}
