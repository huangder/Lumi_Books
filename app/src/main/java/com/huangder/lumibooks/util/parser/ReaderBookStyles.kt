package com.huangder.lumibooks.util.parser

import com.huangder.lumibooks.util.epub.EpubCssDeclaration
import com.huangder.lumibooks.util.epub.EpubCssIndex
import com.huangder.lumibooks.util.epub.EpubCssRule
import org.jsoup.nodes.Element
import org.jsoup.select.QueryParser
import java.util.IdentityHashMap

/** The small presentation subset that influences reflow. Original colours, fonts and
 * absolute positions must never override the user's paper and typography settings. */
internal class ReaderBookStyles(index: EpubCssIndex, private val chapterPath: String) {
    private data class Value(val text: String, val path: String, val priority: Int)
    private val byElement = IdentityHashMap<Element, Map<String, Value>>()
    private val sheet = index.readerSelectors
    private val simpleResults = HashMap<String, Map<String, Value>>()

    private fun resolve(element: Element): Map<String, Value> {
        val inline = element.attr("style")
        val key = if (inline.isEmpty() && !element.hasAttr("id") && sheet.canShare(element)) {
            element.normalName() + ":" + element.className()
        } else null
        if (key != null) simpleResults[key]?.let { return it }
        var result: MutableMap<String, Value>? = null
        fun apply(declarations: List<EpubCssDeclaration>, path: String, specificity: Int) {
            declarations.forEach { d ->
                if (d.name !in properties) return@forEach
                val name = if (d.name == "background-image") "background" else d.name
                val priority = specificity + if (d.important) 1_000_000 else 0
                if ((result?.get(name)?.priority ?: -1) <= priority) {
                    val values = result ?: hashMapOf<String, Value>().also { result = it }
                    values[name] = Value(d.value, path, priority)
                }
            }
        }
        sheet.matching(element) { rule, specificity -> apply(rule.declarations, rule.sourcePath, specificity) }
        if (inline.isNotBlank()) apply(EpubCssIndex.parseDeclarations(inline), chapterPath, 100_000)
        val values = result ?: emptyMap()
        if (key != null) simpleResults[key] = values
        return values
    }

    operator fun get(element: Element, name: String): String? =
        byElement.getOrPut(element) { resolve(element) }[name]?.text?.trim()?.lowercase()

    fun background(element: Element): Pair<String, String>? {
        val value = byElement.getOrPut(element) { resolve(element) }["background"] ?: return null
        return EpubCssIndex.firstUrl(value.text)?.let { value.path to it }
    }

    /** Compile once per shared set of linked sheets. Only contextual selectors need
     * matching against ancestors; a book's thousands of identical p tags share a result. */
    class Selectors(rules: List<EpubCssRule>) {
        private val byTag = mutableMapOf<String, MutableList<Rule>>()
        private val other = mutableListOf<Rule>()
        private val contextualTags = mutableSetOf<String>()

        private class Rule(val css: EpubCssRule, val order: Int) {
            private val selector = css.selector.trim()
            val simple = SIMPLE.matches(selector)
            val last = selector.substringAfterLast(' ').substringAfterLast('>')
            val tag = TAG.find(last)?.value?.lowercase().orEmpty()
            val id = ID.find(selector)?.groupValues?.get(1)
            val classes = CLASS.findAll(selector).map { it.groupValues[1] }.toList()
            val weight = (if (id != null) 10000 else 0) + classes.size * 100 +
                (if (tag.isEmpty()) 0 else 1)
            private val evaluator = if (simple) null else runCatching { QueryParser.parse(selector) }.getOrNull()
            fun matches(e: Element): Boolean {
                if (simple) return (id == null || e.id() == id) && classes.all(e::hasClass)
                val compiled = evaluator ?: return false
                return runCatching { e.`is`(compiled) }.getOrDefault(false)
            }
        }

        init {
            rules.forEachIndexed { index, rule ->
                if (rule.declarations.none { it.name in properties }) return@forEachIndexed
                val r = Rule(rule, index)
                if (!r.simple) contextualTags += r.tag
                if (r.tag.isEmpty()) other.add(r)
                else byTag.getOrPut(r.tag) { mutableListOf() }.add(r)
            }
        }

        fun canShare(e: Element) = "" !in contextualTags && e.normalName() !in contextualTags

        fun matching(element: Element, apply: (EpubCssRule, Int) -> Unit) {
            val tagged = byTag[element.normalName()].orEmpty()
            var a = 0
            var b = 0
            while (a < tagged.size || b < other.size) {
                val rule = if (b == other.size || a < tagged.size && tagged[a].order < other[b].order)
                    tagged[a++] else other[b++]
                if (rule.matches(element)) apply(rule.css, rule.weight)
            }
        }
    }

    companion object {
        private val properties = setOf("width", "max-width", "height", "display", "visibility",
            "float", "clear", "text-align", "font-size", "font-style", "font-weight", "text-decoration",
            "background-image", "background", "background-size", "border-top", "border-top-style")
        private val SIMPLE = Regex("""(?:[a-zA-Z][\w-]*|\*)?(?:[.#][\w-]+)*""")
        private val TAG = Regex("""^[a-zA-Z][\w-]*""")
        private val ID = Regex("""#([\w-]+)""")
        private val CLASS = Regex("""\.([\w-]+)""")
    }
}
