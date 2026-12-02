package com.example.voice

import com.example.data.local.MeasureUnit
import java.util.Locale

object ArabicNumberAndDialectParser {

    private val diacriticsRegex = Regex("[\u064B-\u065F\u0670\u0640]")
    private val whitespaceRegex = Regex("\\s+")

    private val arabicDigitsMap = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    private val unitWords = mapOf(
        "صفر" to 0.0,
        "واحد" to 1.0, "واحدة" to 1.0, "واحده" to 1.0,
        "اثنين" to 2.0, "اتنين" to 2.0, "اثنان" to 2.0, "تنين" to 2.0, "ثنتين" to 2.0, "زوج" to 2.0,
        "ثلاث" to 3.0, "ثلاثة" to 3.0, "ثلاثه" to 3.0, "تلات" to 3.0, "تلاتة" to 3.0, "تلاته" to 3.0,
        "اربع" to 4.0, "اربعة" to 4.0, "اربعه" to 4.0,
        "خمس" to 5.0, "خمسة" to 5.0, "خمسه" to 5.0,
        "ست" to 6.0, "ستة" to 6.0, "سته" to 6.0,
        "سبع" to 7.0, "سبعة" to 7.0, "سبعه" to 7.0,
        "ثمان" to 8.0, "ثمانية" to 8.0, "ثمانيه" to 8.0, "تمن" to 8.0, "تمانية" to 8.0, "تمنيه" to 8.0,
        "تسع" to 9.0, "تسعة" to 9.0, "تسعه" to 9.0,
        "عشر" to 10.0, "عشرة" to 10.0, "عشره" to 10.0
    )

    private val teenAndTensWords = mapOf(
        "احدعش" to 11.0, "احدعشر" to 11.0, "احد عشر" to 11.0, "حداشر" to 11.0,
        "اثنعش" to 12.0, "اثنعشر" to 12.0, "اثنا عشر" to 12.0, "اتناشر" to 12.0, "دزينة" to 12.0, "دزينه" to 12.0, "دستة" to 12.0, "دسته" to 12.0,
        "ثلاثطعش" to 13.0, "تلاتاشر" to 13.0, "ثلاثة عشر" to 13.0,
        "اربعطعش" to 14.0, "اربعتاشر" to 14.0, "اربعة عشر" to 14.0,
        "خمسطعش" to 15.0, "خمستاشر" to 15.0, "خمسة عشر" to 15.0,
        "ستطعش" to 16.0, "ستاشر" to 16.0, "ستة عشر" to 16.0,
        "سبعطعش" to 17.0, "سبعتاشر" to 17.0, "سبعة عشر" to 17.0,
        "ثمانطعش" to 18.0, "تمنتاشر" to 18.0, "ثمانية عشر" to 18.0,
        "تسعطعش" to 19.0, "تسعتاشر" to 19.0, "تسعة عشر" to 19.0,
        "عشرين" to 20.0, "عشرون" to 20.0,
        "ثلاثين" to 30.0, "تلاتين" to 30.0, "ثلاثون" to 30.0,
        "اربعين" to 40.0, "اربعون" to 40.0,
        "خمسين" to 50.0, "خمسون" to 50.0,
        "ستين" to 60.0, "ستون" to 60.0,
        "سبعين" to 70.0, "سبعون" to 70.0,
        "ثمانين" to 80.0, "تمانين" to 80.0, "ثمانون" to 80.0,
        "تسعين" to 90.0, "تسعون" to 90.0
    )

    private val hundredsWords = mapOf(
        "مئة" to 100.0, "مئه" to 100.0, "مية" to 100.0, "ميه" to 100.0, "مائة" to 100.0,
        "مئتين" to 200.0, "ميتين" to 200.0, "مائتين" to 200.0,
        "ثلاثمئة" to 300.0, "ثلاثمية" to 300.0, "تلتمية" to 300.0, "تلتميه" to 300.0,
        "اربعمئة" to 400.0, "اربعمية" to 400.0, "ربعمية" to 400.0,
        "خمسمئة" to 500.0, "خمسمية" to 500.0, "خمسميه" to 500.0,
        "ستمئة" to 600.0, "ستمية" to 600.0, "ستميه" to 600.0,
        "سبعمئة" to 700.0, "سبعمية" to 700.0,
        "ثمانمئة" to 800.0, "تمنمية" to 800.0,
        "تسعمئة" to 900.0, "تسعمية" to 900.0
    )

    private val fractionWords = mapOf(
        "نص" to 0.5, "نصف" to 0.5,
        "ربع" to 0.25,
        "ثلاث ارباع" to 0.75, "ثلاثه ارباع" to 0.75, "تلت ارباع" to 0.75, "تلات ارباع" to 0.75
    )

    private val scaleWords = mapOf(
        "الف" to 1000.0, "الاف" to 1000.0, "الفين" to 2000.0,
        "مليون" to 1_000_000.0, "ملايين" to 1_000_000.0, "مليونين" to 2_000_000.0
    )

    val hardwareVocabularyHints: Map<String, String> = mapOf(
        "لمبه" to "لمبة",
        "لمبات" to "لمبة",
        "سلك" to "سلك",
        "اسلاك" to "سلك",
        "شريط" to "شريط",
        "كابل" to "كابل",
        "كابلات" to "كابل",
        "كيبل" to "كابل",
        "قفل" to "قفل",
        "اقفال" to "قفل",
        "مفتاح" to "مفتاح",
        "مفاتيح" to "مفتاح",
        "بريز" to "بريز",
        "ابريز" to "بريز",
        "فيش" to "فيش",
        "فيشة" to "فيش",
        "حنفيه" to "حنفية",
        "حنفية" to "حنفية",
        "خلاط" to "خلاط",
        "ماسوره" to "ماسورة",
        "مواسير" to "ماسورة",
        "انبوب" to "أنبوب",
        "انابيب" to "أنبوب",
        "بوري" to "أنبوب",
        "برغي" to "برغي",
        "براغي" to "برغي",
        "مسمار" to "مسمار",
        "مسامير" to "مسمار",
        "اسمنت" to "اسمنت",
        "سميت" to "اسمنت",
        "دهان" to "دهان",
        "بويه" to "دهان",
        "شاكوش" to "مطرقة",
        "مطرقه" to "مطرقة",
        "مفك" to "مفك",
        "مفكات" to "مفك",
        "زراديه" to "زرادية",
        "كماشه" to "كماشة",
        "قاطع" to "قاطع",
        "قواطع" to "قاطع",
        "محبس" to "محبس",
        "محابس" to "محبس"
    )

    fun normalizeArabic(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw.lowercase(Locale.ROOT)) {
            val mapped = arabicDigitsMap[ch] ?: when (ch) {
                'أ', 'إ', 'آ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                else -> ch
            }
            sb.append(mapped)
        }
        return diacriticsRegex.replace(sb.toString(), "")
            .replace("،", " ")
            .replace(",", " ")
            .replace("؟", " ")
            .replace("?", " ")
            .replace("!", " ")
            .replace(":", " ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    fun detectUnit(normalizedText: String): String {
        return when {
            normalizedText.contains("متر") || normalizedText.contains("امتار") -> MeasureUnit.METER
            normalizedText.contains("كيلو") || normalizedText.contains("كغ") -> MeasureUnit.KILOGRAM
            normalizedText.contains("دزينه") || normalizedText.contains("دسته") -> MeasureUnit.DOZEN
            normalizedText.contains("علبه") -> MeasureUnit.BOX
            normalizedText.contains("حزمه") || normalizedText.contains("شد") -> MeasureUnit.PACK
            normalizedText.contains("كرتون") || normalizedText.contains("صندوق") -> MeasureUnit.CARTON
            normalizedText.contains("لفه") || normalizedText.contains("بكره") || normalizedText.contains("رول") -> MeasureUnit.ROLL
            normalizedText.contains("لتر") -> "لتر"
            normalizedText.contains("طن") -> "طن"
            else -> MeasureUnit.PIECE
        }
    }

    /**
     * Extracts all numbers (numeric digits or spoken Arabic numbers like "مئتين وخمسين ألف", "خمسة ونص", "ألف وميتين").
     * Also returns a cleaned string with spoken number expressions replaced by numeric literals.
     */
    fun normalizeSpokenNumbers(rawText: String): String {
        val norm = normalizeArabic(rawText)
        if (norm.isBlank()) return ""
        val tokens = norm.split(" ").toMutableList()
        val output = mutableListOf<String>()

        var i = 0
        while (i < tokens.size) {
            val consumed = tryParseNumberSequence(tokens, i)
            if (consumed != null) {
                val (value, nextIndex) = consumed
                val formatted = if (value % 1.0 == 0.0) {
                    value.toLong().toString()
                } else {
                    String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
                }
                output.add(formatted)
                i = nextIndex
            } else {
                output.add(tokens[i])
                i++
            }
        }
        return output.joinToString(" ")
    }

    fun extractAllNumbers(rawText: String): List<Double> {
        val withNumbers = normalizeSpokenNumbers(rawText)
        return Regex("\\d+(?:\\.\\d+)?")
            .findAll(withNumbers)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
    }

    fun extractFirstNumber(rawText: String): Double? = extractAllNumbers(rawText).firstOrNull()

    private fun tryParseNumberSequence(tokens: List<String>, startIndex: Int): Pair<Double, Int>? {
        var i = startIndex
        var currentGroup = 0.0
        var total = 0.0
        var lastScale = 0.0
        var matchedAny = false

        while (i < tokens.size) {
            val rawTok = tokens[i]
            val cleanTok = if (rawTok.startsWith("و") && rawTok.length > 1) rawTok.substring(1) else rawTok

            // Check two-word phrases first ("ثلاث ارباع", "احد عشر", etc.)
            val twoWord = if (i + 1 < tokens.size) {
                val nextClean = tokens[i + 1].let { if (it.startsWith("و") && it.length > 1) it.substring(1) else it }
                "$cleanTok $nextClean"
            } else ""

            val twoWordFrac = fractionWords[twoWord]
            if (twoWordFrac != null) {
                currentGroup += if (lastScale >= 1000.0 && currentGroup == 0.0) twoWordFrac * lastScale else twoWordFrac
                lastScale = 0.0
                matchedAny = true
                i += 2
                continue
            }

            val twoWordTens = teenAndTensWords[twoWord]
            if (twoWordTens != null) {
                currentGroup += twoWordTens
                lastScale = 0.0
                matchedAny = true
                i += 2
                continue
            }

            // Pure numeric token
            val numeric = cleanTok.toDoubleOrNull()
            if (numeric != null) {
                currentGroup += numeric
                lastScale = 0.0
                matchedAny = true
                i++
                continue
            }

            val unitOrTens = unitWords[cleanTok] ?: teenAndTensWords[cleanTok] ?: hundredsWords[cleanTok]
            if (unitOrTens != null) {
                currentGroup += unitOrTens
                lastScale = 0.0
                matchedAny = true
                i++
                continue
            }

            val frac = fractionWords[cleanTok]
            if (frac != null) {
                currentGroup += if (lastScale >= 1000.0 && currentGroup == 0.0) frac * lastScale else frac
                lastScale = 0.0
                matchedAny = true
                i++
                continue
            }

            val scale = scaleWords[cleanTok]
            if (scale != null) {
                val factor = when (cleanTok) {
                    "الفين" -> 2000.0
                    "مليونين" -> 2_000_000.0
                    else -> {
                        val base = if (currentGroup > 0.0) currentGroup else 1.0
                        currentGroup = 0.0
                        base * scale
                    }
                }
                if (cleanTok == "الفين" || cleanTok == "مليونين") {
                    total += factor
                    currentGroup = 0.0
                    lastScale = if (cleanTok == "الفين") 1000.0 else 1_000_000.0
                } else {
                    total += factor
                    lastScale = scale
                }
                matchedAny = true
                i++
                continue
            }

            // Connector "و" between number tokens
            if (rawTok == "و" && matchedAny && i + 1 < tokens.size && looksLikeNumberToken(tokens[i + 1])) {
                i++
                continue
            }

            break
        }

        if (!matchedAny) return null
        return (total + currentGroup) to i
    }

    private fun looksLikeNumberToken(token: String): Boolean {
        val clean = if (token.startsWith("و") && token.length > 1) token.substring(1) else token
        return clean.toDoubleOrNull() != null ||
            clean in unitWords ||
            clean in teenAndTensWords ||
            clean in hundredsWords ||
            clean in fractionWords ||
            clean in scaleWords
    }
}
