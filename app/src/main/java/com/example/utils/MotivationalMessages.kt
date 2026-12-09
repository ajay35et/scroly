package com.example.utils

object MotivationalMessages {
    val messages = listOf(
        "You've already spent one hour scrolling. Take a break.",
        "Life won't change by watching another Reel.",
        "Stand up. Stretch your body. Drink water.",
        "Enough scrolling. Go build something.",
        "Your future self is waiting. Close Instagram.",
        "Phone down. Head up.",
        "Go outside for five minutes.",
        "Drink some water.",
        "Protect your attention. It's your most valuable asset.",
        "This hour could have been spent learning something new.",
        "Stop consuming. Start creating.",
        "Real memories happen outside your phone.",
        "Touch some grass 🌿",
        "Call your parents.",
        "Read ten pages of a book instead.",
        "Your eyes need rest.",
        "Don't waste another hour.",
        "Time is your most valuable resource.",
        "Take a deep breath.",
        "You are stronger than your algorithm.",
        "Your attention is the product. Don't sell it cheap.",
        "What could you accomplish if you closed this app right now?",
        "Look around you. The world is full of beauty.",
        "A minute scrolling is a minute stolen from your dreams.",
        "Be the master of your habits, not the slave of your feed.",
        "Social media is a rental. Invest in your own life.",
        "Disconnect to reconnect with what truly matters.",
        "Break the cycle. Close the app and take a walk.",
        "Is this scroll worth your precious time?",
        "Your dreams are not on this screen.",
        "Take a moment to be present in the real world.",
        "Rest your mind. The endless scroll can wait.",
        "Go learn a new skill today.",
        "Your future is shaped by what you do today, not what you watch.",
        "Choose real-world connections over digital noise.",
        "Create more than you consume.",
        "Your potential is limitless. Don't waste it here.",
        "Give your brain a screen-free break.",
        "Step away from the algorithm.",
        "Invest in yourself, not in views.",
        "Clear your mind. Step outside.",
        "Focus on your goals. Close the feed.",
        "Life is short. Make today count.",
        "Be present. Breathe in. Breathe out.",
        "Unplug and find your peace.",
        "The best stories are lived, not scrolled.",
        "Stop watching others live their lives. Live yours.",
        "You are in control. Close the app.",
        "Reclaim your focus. Reclaim your day.",
        "Choose real life over digital illusions.",
        "A healthy mind needs a break from the feed.",
        "Your attention is sacred. Protect it.",
        "What are you avoiding by scrolling right now?",
        "Don't let the scroll control your mood.",
        "Go make some real-world memories.",
        "Your future self will thank you for closing this.",
        "Take a 10-minute tech-free break.",
        "Find joy in the physical world today.",
        "Savor the silence. Put the phone away.",
        "Focus on what truly matters in your life.",
        "You have the power to stop. Do it now.",
        "Cultivate your own life, not your feed.",
        "Step off the digital hamster wheel.",
        "Your mind is a garden. Don't fill it with junk scroll.",
        "Live your life intentionally, not passively.",
        "Do something your future self will be proud of.",
        "One more swipe won't bring you happiness.",
        "Find balance. Close the app.",
        "Unsubscribe from digital distractions.",
        "Seek deep focus, not quick dopamine.",
        "Be the creator of your life, not just a spectator.",
        "The algorithm wants your time. Don't give it up.",
        "A clear space, a clear mind. Put down the phone.",
        "Engage with the real world around you.",
        "Quiet the noise. Boost your focus.",
        "Step away from the virtual crowd.",
        "You deserve a break from the social pressure.",
        "Connect with a friend in real life.",
        "Unplug. Recharge. Regain control.",
        "Put your energy into real goals.",
        "Your time is finite. Spend it wisely.",
        "Your focus is your superpower. Use it.",
        "Don't trade your attention for cheap validation.",
        "A mindful break does wonders. Put down the device.",
        "Embrace the quiet of the physical world.",
        "Your mental health matters. Take a rest.",
        "Disconnect to find your true direction.",
        "The real world is waiting for your attention.",
        "Choose creativity over passive consumption.",
        "Be fully present in this very moment.",
        "Your brain needs quiet time to think.",
        "Limit your scrolling. Expand your mind.",
        "Make space for real peace of mind.",
        "Close the app and take five deep breaths.",
        "Invest your time in physical activities.",
        "Write down three things you are grateful for.",
        "Unload the digital weight. Take a deep break.",
        "Be active in your own life.",
        "Protect your focus, protect your peace.",
        "You've had enough dopamine for now. Close it."
    )

    private var lastIndex = -1

    val roastingMessages = listOf(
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

    private var lastRoastIndex = -1

    fun getRandomMessage(): String {
        var index = (messages.indices).random()
        while (index == lastIndex && messages.size > 1) {
            index = (messages.indices).random()
        }
        lastIndex = index
        return messages[index]
    }

    fun getRandomRoastingMessage(): String {
        var index = (roastingMessages.indices).random()
        while (index == lastRoastIndex && roastingMessages.size > 1) {
            index = (roastingMessages.indices).random()
        }
        lastRoastIndex = index
        return roastingMessages[index]
    }
}
