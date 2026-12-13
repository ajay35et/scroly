package com.example.utils

import java.util.Locale

/**
 * Multilingual ad / sponsored / paid-partnership label detector for Instagram, YouTube, and Facebook.
 *
 * Designed to avoid false positives on normal captions containing words like "ad" or "add":
 * - Short/ambiguous tokens ("ad", "ads", "reklam", "iklan", etc.) require an exact normalized
 *   match on the entire label or on a delimiter-separated segment ("Sponsored · Brand", "Ad · 0:15").
 * - Multi-word unambiguous partnership/sponsorship phrases ("paid partnership", "sponsored by", etc.)
 *   may also match as a short header prefix (e.g., "Paid partnership with Nike").
 * - "Suggested for you" is intentionally NOT treated as an ad.
 */
object AdLabels {

    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val SEGMENT_SPLIT_REGEX = Regex("""\s*[·•|—–]\s*|\s+-\s+""")
    private val ARABIC_DIACRITICS_REGEX = Regex("""[\u064B-\u065F\u0670\u0640]""")
    private val AD_COUNT_BADGE_REGEX = Regex("""^(?:ad|ads|sponsored)\s*\(\s*\d+\s*(?:of|/)\s*\d+\s*\)$""")
    private val SURROUNDING_PUNCT_CHARS = charArrayOf(
        '.', ',', ':', ';', '!', '?', '(', ')', '[', ']', '{', '}',
        '"', '\'', '“', '”', '‘', '’', '•', '·', '-', '–', '—', '।', '۔'
    )

    /**
     * Exact normalized labels covering all supported UI languages.
     * Note: "suggested for you" is deliberately excluded.
     */
    private val EXACT_AD_LABELS: Set<String> = setOf(
        // English
        "sponsored",
        "ad",
        "ads",
        "advertisement",
        "promoted",
        "paid partnership",

        // Hindi (हिन्दी)
        "प्रायोजित",
        "स्पॉन्सर्ड",
        "विज्ञापन",
        "प्रचारित",
        "सशुल्क साझेदारी",
        "पेड पार्टनरशिप",

        // Bengali (বাংলা)
        "স্পন্সরড",
        "স্পনসরড",
        "প্রচারিত",
        "বিজ্ঞাপন",
        "পেইড পার্টনারশিপ",

        // Tamil (தமிழ்)
        "விளம்பரம்",
        "ஸ்பான்சர் செய்யப்பட்டது",
        "பணம் செலுத்திய கூட்டாண்மை",

        // Telugu (తెలుగు)
        "స్పాన్సర్ చేయబడింది",
        "ప్రకటన",
        "చెల్లింపు భాగస్వామ్యం",

        // Kannada (ಕನ್ನಡ)
        "ಪ್ರಾಯೋಜಿತ",
        "ಜಾಹೀರಾತು",
        "ಪಾವತಿಸಿದ ಪಾಲುದಾರಿಕೆ",

        // Malayalam (മലയാളം)
        "സ്പോൺസർ ചെയ്തത്",
        "പരസ്യം",
        "പണമടച്ചുള്ള പങ്കാളിത്തം",

        // Punjabi (ਪੰਜਾਬੀ)
        "ਸਪਾਂਸਰਡ",
        "ਇਸ਼ਤਿਹਾਰ",
        "ਭੁਗਤਾਨ ਕੀਤੀ ਭਾਈਵਾਲੀ",

        // Gujarati (ગુજરાતી)
        "સ્પોન્સર્ડ",
        "જાહેરાત",
        "પેઇડ પાર્ટનરશિપ",

        // Urdu (اردو)
        "سپانسرڈ",
        "اشتہار",
        "معاوضہ شراکت داری",
        "ادائیگی شدہ شراکت داری",

        // Arabic (العربية) - normalized without harakat/tatweel too
        "ممول",
        "إعلان",
        "اعلان",
        "شراكة مدفوعة",

        // Persian (فارسی)
        "حمایت‌شده",
        "حمایت شده",
        "تبلیغ",
        "تبلیغات",
        "مشارکت پولی",

        // Korean (한국어)
        "광고",
        "스폰서",
        "유료 광고",

        // Japanese (日本語)
        "広告",
        "プロモーション",
        "スポンサー",
        "タイアップ",

        // Chinese Simplified (简体中文)
        "赞助",
        "赞助内容",
        "广告",
        "付费合作",

        // Chinese Traditional (繁體中文)
        "贊助",
        "贊助內容",
        "廣告",
        "付費合作",

        // Thai (ไทย)
        "ได้รับการสนับสนุน",
        "โฆษณา",
        "การร่วมมือแบบมีค่าใช้จ่าย",

        // Vietnamese (Tiếng Việt)
        "được tài trợ",
        "duoc tai tro",
        "quảng cáo",
        "quang cao",
        "hợp tác trả phí",
        "hop tac tra phi",

        // Indonesian / Malay
        "bersponsor",
        "iklan",
        "ditaja",
        "kemitraan berbayar",
        "perkongsian berbayar",

        // Spanish (Español)
        "publicidad",
        "patrocinado",
        "anuncio",
        "contenido promocionado",
        "colaboración pagada",
        "colaboracion pagada",

        // Portuguese (Português)
        "publicidade",
        "anúncio",
        "anuncio",
        "parceria paga",

        // French (Français)
        "sponsorisé",
        "sponsorise",
        "publicité",
        "publicite",
        "annonce",
        "partenariat rémunéré",
        "partenariat remunere",

        // German (Deutsch)
        "gesponsert",
        "anzeige",
        "werbung",
        "bezahlte partnerschaft",

        // Italian (Italiano)
        "sponsorizzato",
        "pubblicità",
        "pubblicita",
        "annuncio",
        "partnership retribuita",

        // Dutch (Nederlands)
        "gesponsord",
        "advertentie",
        "betaald partnerschap",

        // Turkish (Türkçe)
        "sponsorlu",
        "reklam",
        "ücretli ortaklık",
        "ucretli ortaklik",

        // Polish (Polski)
        "sponsorowane",
        "reklama",
        "płatna współpraca",
        "platna wspolpraca",

        // Czech (Čeština)
        "sponzorováno",
        "sponzorovano",
        "placené partnerství",
        "placene partnerstvi",

        // Swedish (Svenska)
        "sponsrad",
        "annons",
        "betalt samarbete",

        // Norwegian (Norsk)
        "sponsret",
        "annonse",
        "betalt partnerskap",

        // Danish (Dansk)
        "sponsoreret",
        "betalt partnerskab",

        // Finnish (Suomi)
        "sponsoroitu",
        "mainos",
        "maksettu kumppanuus",

        // Hungarian (Magyar)
        "szponzorált",
        "szponzoralt",
        "hirdetés",
        "hirdetes",
        "fizetett együttműködés",
        "fizetett egyuttmukodes",

        // Ukrainian (Українська)
        "реклама",
        "спонсоровано",
        "оплачуване партнерство",

        // Russian (Русский)
        "спонсорский контент",
        "платное партнерство",
        "платное партнёрство"
    )

    /**
     * Multi-word / unambiguous header prefixes allowed when followed by a partner/brand name
     * (e.g. "Paid partnership with Acme", "Sponsored by Acme", "सशुल्क साझेदारी: Acme").
     * Short words like "ad", "ads", "reklam", "iklan" are intentionally omitted here.
     */
    private val HEADER_PREFIX_PHRASES: List<String> = listOf(
        "paid partnership with ",
        "paid partnership:",
        "sponsored by ",
        "promoted by ",
        "सशुल्क साझेदारी ",
        "पेड पार्टनरशिप ",
        "colaboración pagada con ",
        "colaboracion pagada con ",
        "parceria paga com ",
        "partenariat rémunéré avec ",
        "partenariat remunere avec ",
        "bezahlte partnerschaft mit ",
        "partnership retribuita con ",
        "betaald partnerschap met ",
        "kemitraan berbayar dengan ",
        "perkongsian berbayar dengan ",
        "ücretli ortaklık:",
        "płatna współpraca z ",
        "betalt samarbete med ",
        "betalt partnerskap med ",
        "betalt partnerskab med ",
        "maksettu kumppanuus:",
        "платное партнерство с ",
        "платное партнёрство с ",
        "оплачуване партнерство з ",
        "유료 광고 포함",
        "شراكة مدفوعة مع "
    )

    private const val MAX_PREFIX_HEADER_LENGTH = 64

    fun matchAdLabel(text: String?, desc: String?): String? {
        if (!text.isNullOrBlank()) {
            matchSingleCandidate(text)?.let { return it }
        }
        if (!desc.isNullOrBlank()) {
            matchSingleCandidate(desc)?.let { return it }
        }
        return null
    }

    private fun matchSingleCandidate(raw: String): String? {
        val normalizedFull = normalizeSegment(raw)
        if (normalizedFull.isEmpty()) return null

        if (normalizedFull in EXACT_AD_LABELS) {
            return normalizedFull
        }
        if (AD_COUNT_BADGE_REGEX.matches(normalizedFull)) {
            return normalizedFull
        }

        if (normalizedFull.length <= MAX_PREFIX_HEADER_LENGTH) {
            for (prefix in HEADER_PREFIX_PHRASES) {
                if (normalizedFull.startsWith(prefix)) {
                    return prefix.trimEnd(' ', ':')
                }
            }
        }

        // Handle delimited metadata lines such as "Sponsored · Brand", "Ad · 0:15", "Brand · Sponsored"
        val segments = raw.split(SEGMENT_SPLIT_REGEX)
        if (segments.size > 1) {
            for (seg in segments) {
                val normalizedSeg = normalizeSegment(seg)
                if (normalizedSeg.isEmpty()) continue
                if (normalizedSeg in EXACT_AD_LABELS) {
                    return normalizedSeg
                }
                if (normalizedSeg.length <= MAX_PREFIX_HEADER_LENGTH) {
                    for (prefix in HEADER_PREFIX_PHRASES) {
                        if (normalizedSeg.startsWith(prefix)) {
                            return prefix.trimEnd(' ', ':')
                        }
                    }
                }
            }
        }

        return null
    }

    private fun normalizeSegment(raw: String): String {
        val trimmed = raw.trim()
            .trim(*SURROUNDING_PUNCT_CHARS)
            .trim()
        if (trimmed.isEmpty()) return ""
        val withoutDiacritics = ARABIC_DIACRITICS_REGEX.replace(trimmed, "")
        return WHITESPACE_REGEX.replace(withoutDiacritics, " ")
            .trim(*SURROUNDING_PUNCT_CHARS)
            .trim()
            .lowercase(Locale.ROOT)
    }
}
