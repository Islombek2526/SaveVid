package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Uch tildagi matnlar (o'zbek, rus, ingliz) bir-biriga mosligini tekshiradi:
 * kalitlar bir xil, %1$s kabi o'rinbosarlar bir xil va formatlash xatosiz ishlaydi.
 */
class StringResourcesTest {

    private data class Str(val text: String, val formatted: Boolean)

    private fun load(folder: String): Map<String, Str> {
        // Gradle unit testlari modul papkasida (app/) ishga tushadi
        val file = listOf(File("src/main/res/$folder/strings.xml"), File("app/src/main/res/$folder/strings.xml"))
            .first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val out = LinkedHashMap<String, Str>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as Element
            if (e.getAttribute("translatable") == "false") continue
            out[e.getAttribute("name")] = Str(unescape(e.textContent), e.getAttribute("formatted") != "false")
        }
        return out
    }

    /** Android satr qochirishlari: \' \" \\ \n */
    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    else -> sb.append(n)
                }
                i += 2
            } else {
                sb.append(c); i++
            }
        }
        return sb.toString()
    }

    private val placeholder = Regex("""%(\d+)\$([-#+ 0,(]*\d*(?:\.\d+)?)([sdfxX])""")

    private fun placeholders(s: String) = placeholder.findAll(s).map { it.groupValues[1] + it.groupValues[3] }.toSortedSet()

    private val uz = load("values")
    private val ru = load("values-ru")
    private val en = load("values-en")

    @Test fun sameKeysInAllLanguages() {
        assertEquals("ru", uz.keys, ru.keys)
        assertEquals("en", uz.keys, en.keys)
    }

    @Test fun samePlaceholdersInAllLanguages() {
        val bad = uz.keys.filter { k ->
            val p = placeholders(uz.getValue(k).text)
            p != placeholders(ru.getValue(k).text) || p != placeholders(en.getValue(k).text)
        }
        assertTrue("Turli o'rinbosarlar: $bad", bad.isEmpty())
    }

    @Test fun formattingWorks() {
        val errors = mutableListOf<String>()
        for ((lang, map) in listOf("uz" to uz, "ru" to ru, "en" to en)) {
            for ((k, v) in map) {
                if (!v.formatted) {
                    // formatted="false" — matn String.format'ga berilmaydi, o'rinbosar ham bo'lmasligi kerak
                    if (placeholder.containsMatchIn(v.text)) errors += "$lang/$k: formatted=false, lekin o'rinbosar bor"
                    continue
                }
                val args = placeholder.findAll(v.text).sortedBy { it.groupValues[1].toInt() }
                    .distinctBy { it.groupValues[1] }
                    .map<MatchResult, Any> { m -> when (m.groupValues[3]) { "d", "x", "X" -> 1; "f" -> 1.5; else -> "x" } }
                    .toList().toTypedArray()
                // O'rinbosarsiz matnda ham "%" yolg'iz kelmasligi kerak (aks holda formatlashda xato)
                runCatching { String.format(Locale.US, v.text, *args) }
                    .onFailure { errors += "$lang/$k: ${it.javaClass.simpleName} ${it.message}" }
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test fun noEmptyStrings() {
        val empty = listOf(uz, ru, en).flatMap { m -> m.filterValues { it.text.isBlank() }.keys }
        assertTrue("Bo'sh matnlar: $empty", empty.isEmpty())
    }

    @Test fun uzbekUsesProperApostrophes() {
        // o'/g' → oʻ/gʻ (U+02BB), tutuq belgisi → ʼ (U+02BC); oddiy ' qolmasligi kerak
        val bad = uz.filterValues { '\'' in it.text || '‘' in it.text }.keys
        assertTrue("O'zbekcha matnda oddiy apostrof: $bad", bad.isEmpty())
    }
}
