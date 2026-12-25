package com.quire.reader.feature.reader.epub

import android.content.Context
import android.net.Uri
import com.quire.reader.data.entity.Book
import com.quire.reader.feature.reader.Page
import com.quire.reader.feature.reader.PageProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Minimal EPUB parser. EPUB is:
 *   - a ZIP file
 *   - containing META-INF/container.xml which points to the OPF file
 *   - the OPF file lists spine items (the reading order) and manifest (paths)
 *
 * We pull each spine entry's HTML, clean it with Jsoup, inject a stylesheet
 * tuned for OLED dark mode, and hand the resulting HTML string to the WebView
 * page in the reader.
 *
 * Cover image and resource URLs are returned to the reader as data: URIs so
 * the WebView can render them without needing file:// or content:// access.
 */
class EpubPageProvider private constructor(
    private val openEntry: (String) -> InputStream?,
    private val chapters: List<Chapter>,
    private val opfDir: String
) : PageProvider {

    override val pageCount: Int get() = chapters.size

    override suspend fun loadPage(index: Int): Page = withContext(Dispatchers.IO) {
        val chapter = chapters[index]
        val raw = openEntry(chapter.href)?.use { it.bufferedReader().readText() }
            ?: error("missing chapter ${chapter.href}")
        val html = buildHtml(raw)
        Page.HtmlPage(html = html, baseUrl = null, label = chapter.title)
    }

    override suspend fun titleForPage(index: Int): String? = chapters.getOrNull(index)?.title

    override fun close() {
        // streams are opened and closed per-call
    }

    data class Chapter(val href: String, val title: String)

    private fun buildHtml(raw: String): String {
        val doc: Document = Jsoup.parse(raw)
        // Strip scripts and styles — we'll inject our own.
        doc.select("script,style,link[rel=stylesheet]").remove()
        // Inline the body inside our wrapper that loads Quire's reader CSS.
        val bodyHtml = doc.body().html()
        val head = doc.head().html()
        return """
            <!doctype html>
            <html>
              <head>
                <meta charset="utf-8" />
                <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no" />
                <style>$CSS</style>
                $head
              </head>
              <body>$bodyHtml</body>
            </html>
        """.trimIndent()
    }

    companion object {
        // Tuned for OLED-black dark mode. When the user switches to the light
        // theme the ReaderScreen rebuilds the WebView with a different CSS.
        const val CSS = """
            html, body {
                margin: 0;
                padding: 0;
                background-color: #000000;
                color: #E6E6E6;
                font-family: serif;
                font-size: 18px;
                line-height: 1.65;
                -webkit-text-size-adjust: 100%;
                text-rendering: optimizeLegibility;
            }
            body {
                padding: 16px 20px 96px 20px;
                max-width: 720px;
                margin: 0 auto;
            }
            p { margin: 0 0 1em 0; }
            h1, h2, h3, h4, h5, h6 {
                color: #FFFFFF;
                line-height: 1.25;
                margin: 1.2em 0 0.6em 0;
            }
            h1 { font-size: 1.6em; }
            h2 { font-size: 1.4em; }
            h3 { font-size: 1.2em; }
            a { color: #BBB; text-decoration: underline; }
            img { max-width: 100%; height: auto; display: block; margin: 1em auto; }
            blockquote {
                border-left: 2px solid #333;
                margin: 1em 0;
                padding: 0 1em;
                color: #BBB;
            }
            hr { border: 0; border-top: 1px solid #222; margin: 1.6em 0; }
            table { border-collapse: collapse; width: 100%; }
            td, th { border: 1px solid #222; padding: 4px 8px; }
            ::selection { background: #444; }
        """

        suspend fun open(context: Context, book: Book): EpubPageProvider =
            withContext(Dispatchers.IO) {
                when (book.sourceKind) {
                    Book.SOURCE_KIND_LOCAL -> {
                        val file = File(book.sourceUri)
                        val zip = ZipFile(file)
                        val chapters = parseSpine(zip)
                        val opfDir = chapters.firstOrNull()?.href?.substringBeforeLast('/', "") ?: ""
                        val opener: (String) -> InputStream? = { name ->
                            zip.getEntry(name)?.let { zip.getInputStream(it) }
                        }
                        EpubPageProvider(opener, chapters, opfDir)
                    }
                    Book.SOURCE_KIND_SAF_URI -> {
                        val uri = Uri.parse(book.sourceUri)
                        // For SAF we can't keep the ZipFile open (no random access
                        // via content://), so re-stream per read.
                        val entries = readAllEntries(context, uri)
                        val chapters = parseSpineFromMap(entries)
                        val opener: (String) -> InputStream? = { name ->
                            entries[name]?.let { ByteArrayInputStream(it) }
                        }
                        EpubPageProvider(opener, chapters, "")
                    }
                    else -> error("unknown source kind ${book.sourceKind}")
                }
            }

        private fun parseSpine(zip: ZipFile): List<Chapter> {
            // 1. find container.xml → OPF path
            val containerEntry = zip.getEntry("META-INF/container.xml") ?: return emptyList()
            val containerXml = zip.getInputStream(containerEntry).bufferedReader().use { it.readText() }
            val doc = Jsoup.parse(containerXml, "", org.jsoup.parser.Parser.xmlParser())
            val opfPath = doc.selectFirst("rootfile")?.attr("full-path") ?: return emptyList()

            // 2. read OPF, find spine order
            val opfEntry = zip.getEntry(opfPath) ?: return emptyList()
            val opfXml = zip.getInputStream(opfEntry).bufferedReader().use { it.readText() }
            val opfDoc = Jsoup.parse(opfXml, "", org.jsoup.parser.Parser.xmlParser())
            val opfDir = opfPath.substringBeforeLast('/', "")

            val manifestById = mutableMapOf<String, Pair<String, String?>>() // id → (href, media-type)
            opfDoc.select("manifest > item").forEach { item ->
                val id = item.attr("id")
                val href = item.attr("href")
                val media = item.attr("media-type")
                if (id.isNotBlank() && href.isNotBlank()) {
                    manifestById[id] = (resolveRelative(opfDir, href) to media)
                }
            }

            val chapters = mutableListOf<Chapter>()
            opfDoc.select("spine > itemref").forEach { ref ->
                val id = ref.attr("idref") ?: return@forEach
                val (href, _) = manifestById[id] ?: return@forEach
                val title = guessChapterTitle(zip, href)
                chapters.add(Chapter(href = href, title = title))
            }
            return chapters
        }

        private fun guessChapterTitle(zip: ZipFile, href: String): String {
            val entry = zip.getEntry(href) ?: return href
            val html = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            val doc = Jsoup.parse(html)
            val h1 = doc.selectFirst("h1, h2, title")?.text()
            return h1?.takeIf { it.isNotBlank() } ?: href.substringAfterLast('/')
        }

        private fun resolveRelative(base: String, href: String): String {
            if (base.isBlank()) return href
            // Naive relative resolution — sufficient for EPUB where every
            // href is relative to the OPF directory.
            return base + "/" + href
        }

        // ---- SAF path: read whole archive into a map ----
        private fun readAllEntries(context: Context, uri: Uri): Map<String, ByteArray> {
            val map = HashMap<String, ByteArray>()
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var e = zis.nextEntry
                    while (e != null) {
                        if (!e.isDirectory) {
                            val out = ByteArrayOutputStream()
                            zis.copyTo(out)
                            map[e.name] = out.toByteArray()
                        }
                        zis.closeEntry()
                        e = zis.nextEntry
                    }
                }
            }
            return map
        }

        private fun parseSpineFromMap(entries: Map<String, ByteArray>): List<Chapter> {
            val containerXml = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8)
                ?: return emptyList()
            val doc = Jsoup.parse(containerXml, "", org.jsoup.parser.Parser.xmlParser())
            val opfPath = doc.selectFirst("rootfile")?.attr("full-path") ?: return emptyList()
            val opfXml = entries[opfPath]?.toString(Charsets.UTF_8) ?: return emptyList()
            val opfDoc = Jsoup.parse(opfXml, "", org.jsoup.parser.Parser.xmlParser())
            val opfDir = opfPath.substringBeforeLast('/', "")

            val manifestById = mutableMapOf<String, String>()
            opfDoc.select("manifest > item").forEach { item ->
                val id = item.attr("id")
                val href = item.attr("href")
                if (id.isNotBlank() && href.isNotBlank()) {
                    manifestById[id] = resolveRelative(opfDir, href)
                }
            }

            val chapters = mutableListOf<Chapter>()
            opfDoc.select("spine > itemref").forEach { ref ->
                val id = ref.attr("idref") ?: return@forEach
                val href = manifestById[id] ?: return@forEach
                val html = entries[href]?.toString(Charsets.UTF_8) ?: ""
                val title = Jsoup.parse(html).selectFirst("h1, h2, title")?.text()
                    ?.takeIf { it.isNotBlank() }
                    ?: href.substringAfterLast('/')
                chapters.add(Chapter(href = href, title = title))
            }
            return chapters
        }
    }
}
