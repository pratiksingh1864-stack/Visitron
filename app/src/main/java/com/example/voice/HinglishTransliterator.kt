package com.example.voice

/**
 * Normalizes Devanagari Hindi scripts, Hinglish phonetic variations,
 * and Indian English STT quirks into clean Roman Hinglish for accurate
 * wake-word spotting, offline utilities, and conversational matching.
 */
object HinglishTransliterator {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    private val exactDevanagariWords = mapOf(
        "विज़िट्रॉन" to "visitron",
        "विजिट्रॉन" to "visitron",
        "विज़िट्रोन" to "visitron",
        "विजिट्रोन" to "visitron",
        "विजिटरॉन" to "visitron",
        "विजिट" to "visit",
        "ट्रॉन" to "tron",
        "क्या" to "kya",
        "कर" to "kar",
        "रही" to "rahi",
        "रहा" to "raha",
        "रहे" to "rahe",
        "हो" to "ho",
        "हूँ" to "hoon",
        "हूं" to "hoon",
        "है" to "hai",
        "हैं" to "hain",
        "तुम्हारा" to "tumhara",
        "तुम्हारी" to "tumhari",
        "तुम्हारे" to "tumhare",
        "तुम" to "tum",
        "तेरा" to "tera",
        "नाम" to "naam",
        "नेम" to "name",
        "कौन" to "kaun",
        "सकती" to "sakti",
        "सकता" to "sakta",
        "हाल" to "haal",
        "कैसे" to "kaise",
        "कैसी" to "kaisi",
        "कैसा" to "kaisa",
        "ठीक" to "theek",
        "बढ़िया" to "badhiya",
        "सुनो" to "suno",
        "सुनाओ" to "sunao",
        "बोलो" to "bolo",
        "बोलिए" to "boliye",
        "बताओ" to "batao",
        "बताइए" to "bataiye",
        "चुप" to "chup",
        "रुको" to "ruko",
        "बंद" to "band",
        "करो" to "karo",
        "दोबारा" to "dobara",
        "फिर" to "phir",
        "से" to "se",
        "कहो" to "kaho",
        "वॉल्यूम" to "volume",
        "आवाज़" to "awaaz",
        "आवाज" to "awaaz",
        "कम" to "kam",
        "धीमी" to "dheemi",
        "शुभ" to "shubh",
        "रात्रि" to "ratri",
        "सुप्रभात" to "suprabhat",
        "नमस्ते" to "namaste",
        "नमस्कार" to "namaskar",
        "हाँ" to "haan",
        "हां" to "haan",
        "जी" to "ji",
        "नहीं" to "nahi",
        "मेरा" to "mera",
        "मेरी" to "meri",
        "मेरे" to "mere",
        "मुझे" to "mujhe",
        "आप" to "aap",
        "टाइम" to "time",
        "समय" to "samay",
        "बजे" to "baje",
        "कितने" to "kitne",
        "कितना" to "kitna",
        "कितनी" to "kitni",
        "आज" to "aaj",
        "तारीख" to "tareekh",
        "तारीख़" to "tareekh",
        "डेट" to "date",
        "दिन" to "din",
        "बैटरी" to "battery",
        "चार्ज" to "charge",
        "चार्जिंग" to "charging",
        "इंटरनेट" to "internet",
        "वाईफाई" to "wifi",
        "जोड़ो" to "jodo",
        "घटाओ" to "ghatao",
        "गुणा" to "guna",
        "भाग" to "bhag",
        "प्रतिशत" to "percent",
        "परसेंट" to "percent",
        "का" to "ka",
        "के" to "ke",
        "की" to "ki",
        "को" to "ko",
        "में" to "me",
        "शायरी" to "shayari",
        "जोक" to "joke",
        "मूड" to "mood",
        "ऑफ" to "off",
        "उदास" to "udaas",
        "खाना" to "khana",
        "खाया" to "khaya",
        "चाय" to "chai",
        "शुक्रिया" to "shukriya",
        "धन्यवाद" to "dhanyavaad",
        "माफ़" to "maaf",
        "माफ" to "maaf",
        "सॉरी" to "sorry",
        "बाय" to "bye",
        "अलविदा" to "alvida",
        "हिम्मत" to "himmat",
        "बढ़ाओ" to "badhao",
        "पढ़ाई" to "padhai",
        "कहाँ" to "kahan",
        "कहां" to "kahan",
        "रहती" to "rehti",
        "होती" to "hoti",
        "प्यार" to "pyaar",
        "याद" to "yaad",
        "यादें" to "yaadein"
    )

    private val independentVowels = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
        'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o"
    )

    private val vowelMatras = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o"
    )

    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ळ' to "l"
    )

    private const val VIRAMA = '्'
    private const val NUKTA = '़'

    fun containsDevanagari(text: String): Boolean {
        return text.any { it in '\u0900'..'\u097F' }
    }

    /**
     * Converts mixed Devanagari + Hinglish + English input into clean lowercase Roman Hinglish.
     */
    fun toHinglish(raw: String): String {
        if (raw.isBlank()) return ""
        val preDigits = buildString {
            for (ch in raw) {
                append(devanagariDigits[ch] ?: ch)
            }
        }

        val tokenRegex = Regex("\\d+:\\d+|[\u0900-\u097F]+|[A-Za-z0-9']+|[+\\-*/%.=?!]+")
        val tokens = tokenRegex.findAll(preDigits).map { it.value }.toList()
        if (tokens.isEmpty()) return preDigits.lowercase().trim()

        val converted = tokens.map { token ->
            if (containsDevanagari(token)) {
                exactDevanagariWords[token] ?: transliterateDevanagariWord(token)
            } else {
                token.lowercase()
            }
        }
        return normalizeHinglishPhonetics(converted.joinToString(" "))
    }

    fun normalizeHinglishPhonetics(input: String): String {
        var text = input.lowercase()
            .replace(Regex("[^a-z0-9+\\-*/%.:\\s]"), " ")
            .replace(Regex("(?<!\\d):|:(?!\\d)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Collapse 3+ repeated characters (e.g. "hiiii" -> "hi", "naaaam" -> "naam")
        text = text.replace(Regex("(.)\\1{2,}"), "$1")

        val replacements = listOf(
            Regex("\\bhii+\\b") to "hi",
            Regex("\\bhelo+\\b") to "hello",
            Regex("\\bnaame\\b") to "naam",
            Regex("\\bnam\\b") to "naam",
            Regex("\\bname\\b") to "naam",
            Regex("\\bkr\\b") to "kar",
            Regex("\\brhi\\b") to "rahi",
            Regex("\\brha\\b") to "raha",
            Regex("\\brhe\\b") to "rahe",
            Regex("\\bskti\\b") to "sakti",
            Regex("\\bskta\\b") to "sakta",
            Regex("\\bbtao\\b") to "batao",
            Regex("\\bthik\\b") to "theek",
            Regex("\\bhal\\b") to "haal",
            Regex("\\bkese\\b") to "kaise",
            Regex("\\bkesi\\b") to "kaisi",
            Regex("\\bkesa\\b") to "kaisa",
            Regex("\\btmhara\\b") to "tumhara",
            Regex("\\btmhri\\b") to "tumhari",
            Regex("\\btumara\\b") to "tumhara",
            Regex("\\bkon\\b") to "kaun",
            Regex("\\bhu\\b") to "hoon",
            Regex("\\bnhi\\b") to "nahi",
            Regex("\\bkyaa+\\b") to "kya",
            Regex("\\bhooo+\\b") to "ho",
            Regex("\\bwijitron\\b") to "visitron",
            Regex("\\bvigitron\\b") to "visitron",
            Regex("\\bwisitron\\b") to "visitron",
            Regex("\\bwizitron\\b") to "visitron",
            Regex("\\bvisit\\s+tron\\b") to "visitron",
            Regex("\\bvisi\\s+tron\\b") to "visitron",
            Regex("\\bvizitron\\b") to "visitron",
            Regex("\\bvisitrone\\b") to "visitron",
            Regex("\\bvisitran\\b") to "visitron",
            Regex("\\bvijitron\\b") to "visitron",
            Regex("\\bfizitron\\b") to "visitron",
            Regex("\\bbesitron\\b") to "visitron",
            Regex("\\bbizitron\\b") to "visitron",
            // Common Google STT English mishearings for Hinglish phrases
            Regex("\\bcare kar rahi\\b") to "kya kar rahi",
            Regex("\\bcar rahi ho\\b") to "kar rahi ho",
            Regex("\\btumhara nem\\b") to "tumhara naam",
            Regex("\\btumhara naam kya h\\b") to "tumhara naam kya hai",
            Regex("\\bkya kar rahi h\\b") to "kya kar rahi ho"
        )
        for ((pattern, repl) in replacements) {
            text = pattern.replace(text, repl)
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Picks the strongest N-best STT hypothesis when Android returns multiple recognition candidates
     * (e.g. Devanagari vs Hinglish vs English phonetics).
     */
    fun pickBestHypothesis(
        candidates: List<String>,
        intentScorer: (String) -> Int
    ): String {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return ""
        return cleaned.maxByOrNull { raw ->
            val hinglish = toHinglish(raw)
            var score = intentScorer(raw) + intentScorer(hinglish)
            if (hinglish.contains("visitron")) score += 40
            if (hinglish.contains("kya kar rahi ho") || hinglish.contains("tumhara naam kya hai")) {
                score += 35
            }
            score
        } ?: cleaned.first()
    }

    private fun transliterateDevanagariWord(word: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < word.length) {
            val ch = word[i]
            val next = if (i + 1 < word.length) word[i + 1] else null

            // Check consonant + nukta combination
            val baseConsonant = if (next == NUKTA) {
                val combo = "$ch$NUKTA"
                when (combo) {
                    "क़" -> "q"
                    "ख़" -> "kh"
                    "ग़" -> "gh"
                    "ज़" -> "z"
                    "ड़" -> "r"
                    "ढ़" -> "rh"
                    "फ़" -> "f"
                    else -> consonants[ch]
                }
            } else {
                consonants[ch]
            }

            if (baseConsonant != null) {
                if (next == NUKTA) i++
                sb.append(baseConsonant)
                val after = if (i + 1 < word.length) word[i + 1] else null
                when {
                    after == VIRAMA -> {
                        i++ // Suppress inherent 'a'
                    }
                    after != null && after in vowelMatras -> {
                        sb.append(vowelMatras[after])
                        i++
                    }
                    else -> {
                        // Inherent schwa 'a' unless at end of multi-char word
                        val isFinal = i == word.lastIndex
                        if (!isFinal || word.length == 1) {
                            sb.append('a')
                        }
                    }
                }
            } else if (ch in independentVowels) {
                sb.append(independentVowels[ch])
            } else if (ch == 'ं' || ch == 'ँ') {
                sb.append('n')
            } else if (ch == 'ः') {
                sb.append('h')
            } else if (ch == 'ॉ' || ch == 'ॅ') {
                sb.append('e')
            }
            i++
        }
        return sb.toString()
    }
}
