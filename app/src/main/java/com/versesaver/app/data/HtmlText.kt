package com.versesaver.app.data

/**
 * A small, forgiving reader for the HTML the note editor saves (div, p, br, b, i, u, h1-h6,
 * ul/ol/li, indents as margin-left, fill-in blanks as span.vs-blank). Used for the readable
 * export (Markdown) and for picking lines out of notes (Last Sunday).
 */
object HtmlText {

    class Node(val tag: String, val attrs: String = "", val text: String = "") {
        val children = mutableListOf<Node>()
        fun attr(name: String): String? =
            Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE).find(attrs)
                ?.let { decode(it.groupValues[2].ifEmpty { it.groupValues[3] }) }
        val classes: List<String> get() = attr("class")?.split(Regex("\\s+")).orEmpty()
        val isText get() = tag == "#text"
    }

    private val voidTags = setOf("br", "hr", "img", "input", "meta", "link", "wbr")
    private val blockTags = setOf("div", "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "blockquote", "pre")

    /** Parses [html] into a tree. Unclosed tags are closed at the end; stray closing tags are ignored. */
    fun parse(html: String): Node {
        val root = Node("#root")
        val stack = ArrayDeque<Node>().apply { addLast(root) }
        val tag = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>|<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
        var i = 0
        for (m in tag.findAll(html)) {
            if (m.range.first > i) stack.last().children += Node("#text", text = decode(html.substring(i, m.range.first)))
            i = m.range.last + 1
            if (m.value.startsWith("<!--")) continue
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            if (closing) {
                val at = stack.indexOfLast { it.tag == name }
                if (at > 0) while (stack.size > at) stack.removeLast()
            } else {
                val n = Node(name, m.groupValues[3])
                stack.last().children += n
                if (name !in voidTags && !m.groupValues[3].trimEnd().endsWith("/")) stack.addLast(n)
            }
        }
        if (i < html.length) stack.last().children += Node("#text", text = decode(html.substring(i)))
        return root
    }

    fun decode(s: String): String = s
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.let { c -> String(Character.toChars(c)) } ?: it.value }
        .replace(Regex("&#[xX]([0-9a-fA-F]+);")) { it.groupValues[1].toIntOrNull(16)?.let { c -> String(Character.toChars(c)) } ?: it.value }
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    /** A fill-in blank's answer ("" when it hasn't been filled in). */
    fun blankAnswer(n: Node): String = (n.attr("data-answer") ?: textOf(n)).trim()

    fun isBlank(n: Node) = n.tag == "span" && "vs-blank" in n.classes

    /** Plain text of a node, blanks included as their answers. */
    fun textOf(n: Node): String = buildString {
        fun walk(x: Node) {
            when {
                x.isText -> append(x.text)
                x.tag == "br" -> append('\n')
                else -> x.children.forEach { walk(it) }
            }
        }
        walk(n)
    }

    // ------------------------------------------------------------------
    // Markdown
    // ------------------------------------------------------------------

    /** Converts a note body to Markdown: headings, bold, italic, lists, indents, blanks as ____(answer)____. */
    fun toMarkdown(html: String): String {
        val out = StringBuilder()
        val line = StringBuilder()
        var linePrefix = ""

        fun flush() {
            val t = line.toString().replace(' ', ' ').trimEnd()
            if (t.isNotBlank()) out.append(linePrefix).append(t.trimStart()).append('\n')
            line.setLength(0)
            linePrefix = ""
        }

        fun indentOf(n: Node): String {
            val px = Regex("""margin-left\s*:\s*(\d+)""").find(n.attr("style").orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            return " ".repeat(px / 24)
        }

        fun emit(n: Node) {
            when {
                n.isText -> line.append(n.text.replace("\n", " ").replace(Regex(" {2,}"), " "))
                n.tag == "br" -> { val p = linePrefix; flush(); linePrefix = p.replace(Regex("[-*] |\\d+\\. "), "  ") }
                isBlank(n) -> line.append("____(").append(blankAnswer(n)).append(")____")
                n.tag == "b" || n.tag == "strong" -> wrap(n, "**", line) { inlineChildren(it, ::emit) }
                n.tag == "i" || n.tag == "em" -> wrap(n, "*", line) { inlineChildren(it, ::emit) }
                else -> n.children.forEach { emit(it) }
            }
        }

        fun block(n: Node, depth: Int, listKind: String?, number: IntArray) {
            when {
                n.isText || n.tag !in blockTags && n.tag != "#root" -> emit(n)
                n.tag == "ul" || n.tag == "ol" -> {
                    flush()
                    // A numbered list that carries on from an earlier one starts past 1.
                    val counter = intArrayOf(((n.attr("start")?.toIntOrNull() ?: 1) - 1).coerceAtLeast(0))
                    n.children.forEach { block(it, depth + 1, n.tag, counter) }
                    flush()
                }
                n.tag == "li" -> {
                    flush()
                    number[0]++
                    linePrefix = "  ".repeat((depth - 1).coerceAtLeast(0)) + if (listKind == "ol") "${number[0]}. " else "- "
                    n.children.forEach { block(it, depth, listKind, number) }
                    flush()
                }
                n.tag.matches(Regex("h[1-6]")) -> {
                    flush()
                    linePrefix = "#".repeat(n.tag[1].digitToInt().coerceIn(2, 4)) + " "
                    n.children.forEach { emit(it) }
                    flush()
                    out.append('\n')
                }
                else -> { // div, p, blockquote, root
                    if (n.tag != "#root") flush()
                    val ind = indentOf(n)
                    if (ind.isNotEmpty()) linePrefix = ind
                    n.children.forEach { c ->
                        if (c.tag in blockTags) block(c, depth, listKind, number) else emit(c)
                    }
                    if (n.tag != "#root") flush()
                    if (n.tag == "p") out.append('\n')
                }
            }
        }

        block(parse(html), 0, null, intArrayOf(0))
        flush()
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim() + "\n"
    }

    private fun inlineChildren(n: Node, f: (Node) -> Unit) = n.children.forEach(f)

    private inline fun wrap(n: Node, mark: String, line: StringBuilder, body: (Node) -> Unit) {
        val start = line.length
        body(n)
        val inner = line.substring(start)
        if (inner.isBlank()) return
        line.setLength(start)
        val lead = inner.takeWhile { it == ' ' }
        val trail = inner.takeLastWhile { it == ' ' }
        line.append(lead).append(mark).append(inner.trim()).append(mark).append(trail)
    }

    // ------------------------------------------------------------------
    // Lines (for Last Sunday)
    // ------------------------------------------------------------------

    /** One visible line of a note, with what it holds. */
    data class Line(
        val text: String,                 // plain text, blanks as their answers
        val isHeading: Boolean,
        val isFirstBullet: Boolean,       // first item of a bulleted / numbered list
        val blanks: List<String>          // answers of filled blanks on this line
    )

    fun lines(html: String): List<Line> {
        val result = mutableListOf<Line>()
        val text = StringBuilder()
        val answers = mutableListOf<String>()
        var heading = false
        var firstBullet = false
        var pendingFirst = false // the next line starts a list

        fun flush() {
            val t = text.toString().replace(' ', ' ').replace(Regex("\\s+"), " ").trim()
            if (t.isNotEmpty()) result += Line(t, heading, firstBullet, answers.toList())
            text.setLength(0); answers.clear(); heading = false; firstBullet = false
        }

        fun walk(n: Node) {
            when {
                n.isText -> text.append(n.text)
                n.tag == "br" -> flush()
                isBlank(n) -> { val a = blankAnswer(n); if (a.isNotEmpty()) answers += a; text.append(if (a.isEmpty()) "____" else a) }
                n.tag in blockTags -> {
                    flush()
                    if (pendingFirst && n.tag == "li") { firstBullet = true; pendingFirst = false }
                    if (n.tag.matches(Regex("h[1-6]"))) heading = true
                    if (n.tag == "ul" || n.tag == "ol") {
                        n.children.forEachIndexed { i, c -> flush(); if (i == 0) pendingFirst = true; walk(c); flush() }
                    } else {
                        n.children.forEach { walk(it) }
                    }
                    flush()
                }
                else -> n.children.forEach { walk(it) }
            }
        }
        walk(parse(html))
        flush()
        return result
    }

    /** Turns any run of 3 or more underscores into an empty blank span (older notes and scans). */
    fun underscoresToBlanks(html: String): String =
        html.replace(Regex("_{3,}"), "<span class=\"vs-blank\" data-answer=\"\"></span>")

    /** (filled, total) blanks in a note. */
    fun blankCounts(html: String): Pair<Int, Int> {
        var filled = 0
        var total = 0
        fun walk(n: Node) {
            if (isBlank(n)) { total++; if (blankAnswer(n).isNotEmpty()) filled++ } else n.children.forEach { walk(it) }
        }
        walk(parse(underscoresToBlanks(html)))
        return filled to total
    }
}
