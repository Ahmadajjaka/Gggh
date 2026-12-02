package com.example.voice

import com.example.data.local.MeasureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicNumberAndDialectParserTest {

    @Test
    fun normalizesArabicDigitsDiacriticsAndColloquialWords() {
        val raw = "بِدّي سَجّل مَصرُوف كَهْرَبَاء ٣٥٠٬٠٠٠ لِيرَة"
        val normalized = ArabicNumberAndDialectParser.normalizeArabic(raw)
        assertTrue(normalized.contains("350"))
        assertTrue(normalized.contains("كهرباء"))

        val numbers = ArabicNumberAndDialectParser.extractAllNumbers("سجل مصروف ٢٥٠٠ وقبضت ٥٠٠")
        assertEquals(listOf(2500.0, 500.0), numbers)
    }

    @Test
    fun parsesSpokenStandardAndColloquialArabicNumbersAccurately() {
        assertEquals(listOf(3.0), ArabicNumberAndDialectParser.extractAllNumbers("اعطيني تلاتة مفك"))
        assertEquals(listOf(150.0), ArabicNumberAndDialectParser.extractAllNumbers("بمبلغ مية وخمسين"))
        assertEquals(listOf(2500.0), ArabicNumberAndDialectParser.extractAllNumbers("ألفين ونص"))
        assertEquals(listOf(25000.0), ArabicNumberAndDialectParser.extractAllNumbers("خمسة وعشرين ألف"))
        assertEquals(listOf(500.0), ArabicNumberAndDialectParser.extractAllNumbers("خمسمية"))
        assertEquals(listOf(0.75), ArabicNumberAndDialectParser.extractAllNumbers("تلات أرباع متر"))
        assertEquals(listOf(12.0), ArabicNumberAndDialectParser.extractAllNumbers("دزينة براغي"))
    }

    @Test
    fun detectsHardwareStoreMeasurementUnitsInSpeech() {
        assertEquals(
            MeasureUnit.METER,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("خمسة متر سلك كهرباء"))
        )
        assertEquals(
            MeasureUnit.KILOGRAM,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("ثلاثة كيلو مسامير"))
        )
        assertEquals(
            MeasureUnit.DOZEN,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("دزينة قفل باب"))
        )
        assertEquals(
            MeasureUnit.ROLL,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("لفة شريط لحام"))
        )
        assertEquals(
            MeasureUnit.CARTON,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("كرتون لمبات ليد"))
        )
        assertEquals(
            MeasureUnit.PIECE,
            ArabicNumberAndDialectParser.detectUnit(ArabicNumberAndDialectParser.normalizeArabic("شاكوش حديد"))
        )
    }
}
