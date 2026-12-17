package com.huangder.lumibooks.util.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking

class TxtParserTest {
    @Test fun customRulesWinInDisplayOrderAndIgnoreDenseMatches() {
        val file = writeText("order.txt", "第一章 开始\n@@ A\n正文\n第二章 继续\n@@ B\n内容", Charsets.UTF_8)
        val parser = TxtParser().apply {
            customTocRules = listOf(
                TxtTocRule(id = "second", name = "second", chapterRegex = "^第.*", order = 3),
                TxtTocRule(id = "dense", name = "dense", chapterRegex = ".+", order = 0),
                TxtTocRule(id = "first", name = "first", chapterRegex = "^@@ .*", order = 1))
        }
        parser.parse(file.absolutePath)
        assertEquals("first", parser.lastTocDiagnostics.single().ruleId)
    }

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun recognizesFirstChapterWhenUtf8BomIsDecodedAsPartOfTheLine() {
        val file = writeText(
            "bom-heading.txt",
            " \uFEFF第一章 开始\n正文一\n\n第二章 继续\n正文二",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("第一章 开始", "第二章 继续"), book.chapters.map { it.title })
    }

    @Test
    fun parsesUtf8ChaptersWithoutStoringContentInMetadata() {
        val file = writeText(
            "utf8.txt",
            "第1章 开始\n这里是开篇正文\n\n第2章 继续\n这里是后续正文",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(2, book.chapters.size)
        assertEquals("", book.chapters.first().content)
        assertTrue(parser.getChapterContent(0).contains("开篇正文"))
        assertTrue(parser.getChapterContent(1).contains("后续正文"))
    }

    @Test
    fun appliesUserRuleWithVolumeHierarchyAndTitleTemplate() {
        val file = writeText(
            "custom-rule.txt",
            "说明文字\n@@ 1 开端\n## 1 第一节\n正文一\n## 2 第二节\n正文二\n@@ 2 终局\n## 3 第三节\n正文三",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply {
            selectedTocRule = TxtTocRule(
                id = "custom",
                name = "hash headings",
                chapterRegex = "^##\\s*(\\d+)\\s*(.*)$",
                volumeRegex = "^@@\\s*(\\d+)\\s*(.*)$",
                chapterTitleTemplate = "第\$1节 \$2",
                volumeTitleTemplate = "卷\$1 \$2"
            )
        }

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("Preface", "卷1 开端", "第1节 第一节", "第2节 第二节", "卷2 终局", "第3节 第三节"), book.chapters.map { it.title })
        assertEquals(listOf(1, 1, 2, 2, 1, 2), book.tocEntries.map { it.level })
        assertTrue(book.tocEntries[1].isGroup)
        assertEquals("说明文字", parser.getChapterContent(0).trim())
    }

    @Test
    fun mapsCharacterOffsetsThroughMultibyteSourceAnchors() {
        val file = writeText("anchors.txt", "第1章\n甲😀乙\n第2章\n丙丁", Charsets.UTF_8)
        val parser = TxtParser().apply { parse(file.absolutePath) }

        val byte = parser.characterOffsetToByte(0, 2, endBias = true)!!
        val position = parser.byteToCharacterPosition(byte)

        assertEquals(0, position?.first)
        assertEquals(2, position?.second)
    }

    @Test
    fun mapsByteAnchorAfterLeadingChapterLineBreaks() {
        val file = writeText(
            "leading-break-anchor.txt",
            "第1章\n正文一\n\n\n第2章\n甲😀乙\n",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply { parse(file.absolutePath) }

        val byte = parser.characterOffsetToByte(1, 2, endBias = true)!!

        assertEquals(1 to 2, parser.byteToCharacterPosition(byte))
    }

    @Test
    fun byteAnchorsRoundTripAcrossSupportedMultibyteEncodings() {
        val encodings = listOf(
            Triple("utf8-anchor.txt", TxtEncoding.UTF_8, Charsets.UTF_8),
            Triple("gb18030-anchor.txt", TxtEncoding.GB18030, Charset.forName("GB18030")),
            Triple("utf16le-anchor.txt", TxtEncoding.UTF_16LE, Charsets.UTF_16LE)
        )

        encodings.forEach { (name, selectedEncoding, charset) ->
            val file = writeText(name, "第1章 开始\n正文甲\n第2章 继续\n甲😀乙丙", charset)
            val parser = TxtParser().apply {
                this.selectedEncoding = selectedEncoding
                parse(file.absolutePath)
            }
            val offset = parser.getChapterContent(1).toString().indexOf('乙')
            val byteAnchor = requireNotNull(parser.characterOffsetToByte(1, offset))

            assertEquals(name, 1 to offset, parser.byteToCharacterPosition(byteAnchor))
            assertEquals(
                name,
                byteAnchor,
                parser.characterOffsetToByte(1, offset)
            )
            parser.close()
        }
    }

    @Test
    fun repeatedOpenKeepsChapterBoundariesAndRestoresSameSourceByte() {
        val file = writeText(
            "stable-reopen.txt",
            buildString {
                repeat(40) { chapter ->
                    append("第${chapter + 1}章 标题$chapter\n")
                    append("这是正文$chapter，包含多字节字符😀。\n\n")
                }
            },
            Charsets.UTF_8
        )
        val first = TxtParser()
        val firstBook = first.parse(file.absolutePath)
        val signatures = (0 until first.getChapterCount()).map { index ->
            Triple(
                firstBook.chapters[index].title,
                first.getChapterByteRange(index)?.first,
                first.getChapterByteRange(index)?.second
            )
        }
        val byteAnchor = first.characterOffsetToByte(17, 9)!!
        val originalHash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        first.close()

        repeat(10) {
            val reopened = TxtParser()
            val reopenedBook = reopened.parse(file.absolutePath)
            val reopenedSignatures = (0 until reopened.getChapterCount()).map { index ->
                Triple(
                    reopenedBook.chapters[index].title,
                    reopened.getChapterByteRange(index)?.first,
                    reopened.getChapterByteRange(index)?.second
                )
            }
            val restored = reopened.byteToCharacterPosition(byteAnchor)!!

            assertTrue(originalHash.contentEquals(MessageDigest.getInstance("SHA-256").digest(file.readBytes())))
            assertEquals(signatures, reopenedSignatures)
            assertEquals(byteAnchor, reopened.characterOffsetToByte(restored.first, restored.second))
            reopened.close()
        }
    }

    @Test
    fun detectsDecoratedHeadingOnlyBooksAutomatically() {
        val file = writeText(
            "decorated-only.txt",
            "<序幕>\n开场\n<第一幕>\n冲突\n<终幕>\n结尾",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("<序幕>", "<第一幕>", "<终幕>"), book.chapters.map { it.title })
    }

    @Test
    fun detectsSymbolPrefixedHeadingsAutomatically() {
        val file = writeText(
            "symbol-prefixed.txt",
            "简介\n\n☆、第一章 误入江湖\n正文一\n\n★、第二章 夜探山门\n正文二\n\n◆：终章\n结尾",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(
            listOf("Preface", "☆、第一章 误入江湖", "★、第二章 夜探山门", "◆：终章"),
            book.chapters.map { it.title }
        )
    }

    @Test
    fun parseWithoutTocOpensBodyWhenConfiguredRuleDoesNotMatch() {
        val file = writeText(
            "unmatched-rule.txt",
            "这是一段没有章节标题的正文，应该仍然可以打开。\n第二段正文。",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply {
            selectedTocRule = TxtTocRule(
                id = "missing",
                name = "missing headings",
                chapterRegex = "^第(\\d+)章\\s*(.*)$"
            )
        }

        val book = parser.parseWithoutToc(file.absolutePath)

        assertTrue(parser.getChapterCount() > 0)
        assertTrue(parser.getChapterContent(0).contains("没有章节标题的正文"))
        assertTrue(book.tocEntries.isEmpty())
        assertFalse(parser.skipTocParsing)
    }

    @Test
    fun fastOpenBuildsBoundedVirtualChunksWithoutSemanticScan() {
        val file = temporaryFolder.newFile("large-fast-open.txt")
        file.outputStream().bufferedWriter(Charsets.UTF_8).use { writer ->
            repeat(1_200_000) { index ->
                writer.append("正文行").append(index.toString()).append('\n')
            }
        }
        assertTrue(file.length() >= TxtParser.LARGE_FILE_THRESHOLD_BYTES)

        val parser = TxtParser()
        val result = parser.parseFastOpen(file.absolutePath)

        assertEquals(TxtIndexState.FAST_PARTIAL, result.state)
        assertTrue(result.content.tocEntries.isEmpty())
        assertTrue(result.content.chapters.size > 100)
        assertTrue(parser.getChapterContent(0).isNotBlank())
        assertTrue(parser.getChapterByteRange(0)!!.second - parser.getChapterByteRange(0)!!.first <= 64 * 1024L)
    }

    @Test
    fun fastOpenKeepsUtf16BoundariesEvenlyAligned() {
        val file = temporaryFolder.newFile("large-fast-open-utf16.txt")
        file.outputStream().use { output ->
            output.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
            repeat(20_000) { output.write("中文内容\n".toByteArray(Charsets.UTF_16LE)) }
        }
        val parser = TxtParser()
        parser.parseFastOpen(file.absolutePath)
        val range = parser.getChapterByteRange(0)!!
        assertEquals(0L, (range.first - 2L) % 2L)
        assertEquals(0L, (range.second - 2L) % 2L)
        assertTrue(parser.getChapterContent(0).contains("中文"))
    }

    @Test
    fun semanticRebuildCanReplaceFastIndexWithoutLosingByteAnchor() {
        val file = writeText(
            "large-rebuild.txt",
            buildString {
                repeat(12_000) { append("正文内容").append(it).append('\n') }
            },
            Charsets.UTF_8
        )
        val parser = TxtParser()
        parser.parseFastOpen(file.absolutePath)
        val fastRange = parser.getChapterByteRange(2)!!
        val anchor = fastRange.first + (fastRange.second - fastRange.first) / 2

        val rebuilt = parser.rebuildSemanticIndex(file.absolutePath)

        assertEquals(TxtIndexState.COMPLETE, parser.indexState)
        assertTrue(rebuilt.chapters.isNotEmpty())
        val target = (0 until parser.getChapterCount()).firstOrNull { index ->
            val range = parser.getChapterByteRange(index)!!
            anchor in range.first until range.second
        }
        assertTrue(target != null)
        assertTrue(parser.getChapterContent(target!!).isNotBlank())
    }

    @Test
    fun semanticSnapshotDoesNotMutateFastIndexUntilInstalled() {
        val file = writeText(
            "snapshot-install.txt",
            buildString {
                repeat(2_000) { chapter ->
                    append("第${chapter + 1}章 标题\n正文😀$chapter。\n")
                }
            },
            Charsets.UTF_8
        )
        val parser = TxtParser()
        parser.parseFastOpen(file.absolutePath)
        val fastRanges = (0 until parser.getChapterCount()).map(parser::getChapterByteRange)

        val snapshot = parser.buildSemanticIndexSnapshot(file.absolutePath)

        assertEquals(TxtIndexState.FAST_PARTIAL, parser.indexState)
        assertEquals(fastRanges, (0 until parser.getChapterCount()).map(parser::getChapterByteRange))
        parser.installIndexSnapshot(snapshot)
        assertEquals(TxtIndexState.COMPLETE, parser.indexState)
        assertEquals(snapshot.chapters.size, parser.getChapterCount())
    }

    @Test
    fun coordinatorSharesOneSemanticBuildForTheSameIndexKey() = runBlocking {
        val file = writeText("coordinated.txt", "第1章 开始\n正文一\n第2章 继续\n正文二", Charsets.UTF_8)
        val parser = TxtParser().apply { parseFastOpen(file.absolutePath) }
        val key = parser.semanticIndexKey(file.absolutePath)
        val builds = AtomicInteger()
        TxtIndexCoordinator.clearForTesting()

        val first = TxtIndexCoordinator.getOrBuild(key) {
            builds.incrementAndGet()
            parser.buildSemanticIndexSnapshot(file.absolutePath)
        }
        val second = TxtIndexCoordinator.getOrBuild(key) {
            builds.incrementAndGet()
            parser.buildSemanticIndexSnapshot(file.absolutePath)
        }

        assertTrue(first === second)
        assertEquals(first.await(), second.await())
        assertEquals(1, builds.get())
        TxtIndexCoordinator.clearForTesting()
    }

    @Test
    fun invalidationPreventsAnOldBuildFromRepopulatingTheCompletedCache() = runBlocking {
        val file = writeText(
            "invalidate-coordinated.txt",
            "第1章 开始\n正文一\n第2章 继续\n正文二",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply { parseFastOpen(file.absolutePath) }
        val key = parser.semanticIndexKey(file.absolutePath)
        val snapshot = parser.buildSemanticIndexSnapshot(file.absolutePath)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        TxtIndexCoordinator.clearForTesting()

        try {
            val stale = TxtIndexCoordinator.getOrBuild(key) {
                started.countDown()
                release.await()
                snapshot
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))

            TxtIndexCoordinator.invalidate(key.sourceIdentity)
            release.countDown()
            runCatching { stale.await() }

            assertNull(TxtIndexCoordinator.completed(key))
            assertEquals(snapshot, TxtIndexCoordinator.getOrBuild(key) { snapshot }.await())
            assertEquals(snapshot, TxtIndexCoordinator.completed(key))
        } finally {
            release.countDown()
            TxtIndexCoordinator.clearForTesting()
            parser.close()
        }
    }

    @Test
    fun fastOpenReusesACompletedProcessIndexWithoutRebuilding() = runBlocking {
        val file = writeText(
            "reuse-completed-index.txt",
            "第1章 开始\n正文一\n第2章 继续\n正文二",
            Charsets.UTF_8
        )
        val first = TxtParser().apply { parseFastOpen(file.absolutePath) }
        val key = first.semanticIndexKey(file.absolutePath)
        val builds = AtomicInteger()
        TxtIndexCoordinator.clearForTesting()

        try {
            TxtIndexCoordinator.getOrBuild(key) {
                builds.incrementAndGet()
                first.buildSemanticIndexSnapshot(file.absolutePath)
            }.await()
            val reopened = TxtParser()
            val result = reopened.parseFastOpen(file.absolutePath)

            assertEquals(TxtIndexState.COMPLETE, result.state)
            assertEquals(1, builds.get())
            assertEquals("第1章 开始", result.content.chapters[0].title)
            assertTrue(reopened.getChapterContent(1).contains("正文二"))
            reopened.close()
        } finally {
            TxtIndexCoordinator.clearForTesting()
            first.close()
        }
    }

    @Test
    fun concurrentChapterReadsRemainValidDuringSemanticRebuild() {
        val file = temporaryFolder.newFile("concurrent-rebuild.txt")
        file.outputStream().bufferedWriter(Charsets.UTF_8).use { writer ->
            repeat(90_000) { index ->
                writer.append("正文行").append(index.toString()).append('\n')
            }
        }
        val parser = TxtParser()
        parser.parseFastOpen(file.absolutePath)

        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(6)
        val futures = buildList {
            repeat(5) {
                add(executor.submit {
                    start.await()
                    repeat(40) {
                        assertTrue(parser.getChapterContent(0).toString().isNotBlank())
                        assertTrue(parser.getChapterContent(1).toString().isNotBlank())
                    }
                })
            }
            add(executor.submit {
                start.await()
                parser.rebuildSemanticIndex(file.absolutePath)
            })
        }

        start.countDown()
        try {
            futures.forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }

        assertTrue(parser.getChapterContent(0).toString().isNotBlank())
        val range = parser.getChapterByteRange(0)!!
        assertTrue(range.second > range.first)
    }

    @Test
    fun skipsEmbeddedTableOfContentsBeforeChapterBodies() {
        val text = "简介文字\n\n目录\n\n第1章 一\n\n第2章 二\n\n第3章 三\n\n" +
            "第1章 一\n\n正文一\n\n第2章 二\n\n正文二\n\n第3章 三\n\n正文三"
        val file = writeText(
            "embedded-toc.txt",
            text,
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("Preface", "第1章 一", "第2章 二", "第3章 三"), book.chapters.map { it.title })
        assertEquals("简介文字", parser.getChapterContent(0).trim())
        assertTrue(parser.getChapterContent(1).contains("正文一"))
        assertTrue(parser.getChapterContent(2).contains("正文二"))
        assertTrue(parser.getChapterContent(3).contains("正文三"))

        val firstChapterRange = parser.getChapterByteRange(1)!!
        val sourceBytes = file.readBytes()
        val firstChapterText = String(
            sourceBytes.copyOfRange(firstChapterRange.first.toInt(), firstChapterRange.second.toInt()),
            Charsets.UTF_8
        )
        assertTrue(firstChapterText.trimStart().startsWith("第1章 一"))
        val secondHeading = text.indexOf("第1章 一", text.indexOf("第1章 一") + 1)
        val expectedStart = text.substring(0, secondHeading)
            .toByteArray(Charsets.UTF_8)
            .size
            .toLong()
        assertEquals(expectedStart, firstChapterRange.first)
    }

    @Test
    fun keepsEmbeddedTocWhenUserConfiguresCustomRule() {
        val file = writeText(
            "custom-rule-with-toc.txt",
            "简介文字\n\n目录\n\n第1章 一\n\n第2章 二\n\n" +
                "第1章 一\n\n正文一\n\n第2章 二\n\n正文二",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply {
            selectedTocRule = TxtTocRule(
                id = "chapters",
                name = "chapter headings",
                chapterRegex = "^第(\\d+)章\\s*(.*)$",
                chapterTitleTemplate = "第\$1章 \$2"
            )
        }

        val book = parser.parse(file.absolutePath)

        assertEquals(5, book.chapters.size)
        assertTrue(parser.getChapterContent(0).contains("目录"))
        assertEquals("第1章 一", book.chapters[1].title)
        assertEquals("第1章 一", book.chapters[3].title)
        assertTrue(parser.getChapterContent(3).contains("正文一"))
    }

    @Test
    fun preservesTitleOnlyChaptersWithoutTocMarker() {
        val file = writeText(
            "empty-chapters.txt",
            "第1章 一\n\n第2章 二\n\n第3章 三\n\n第4章 四\n正文四\n\n第5章 五\n正文五",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(5, book.chapters.size)
        assertEquals("第1章 一", parser.getChapterContent(0))
        assertTrue(parser.getChapterContent(3).contains("正文四"))
    }

    @Test
    fun skipsEmbeddedTableOfContentsInLargeFileFastScan() {
        val text = buildString {
            append("简介文字\n")
            append("说明文字".repeat(1_100_000))
            append("\n\n目录\n\n第1章 一\n\n第2章 二\n\n第3章 三\n\n")
            append("第1章 一\n\n正文一\n\n第2章 二\n\n正文二\n\n第3章 三\n\n正文三")
        }
        val file = writeText("embedded-toc-large.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("Preface", "第1章 一", "第2章 二", "第3章 三"), book.chapters.map { it.title })
        assertTrue(parser.getChapterContent(1).contains("正文一"))
        assertTrue(parser.getChapterContent(2).contains("正文二"))
        assertTrue(parser.getChapterContent(3).contains("正文三"))
    }

    @Test
    fun detectsGbkAndUtf16Bom() {
        val gbk = writeText(
            "gbk.txt",
            "第1章 甲\n中文甲\n第2章 乙\n中文乙",
            Charset.forName("GBK")
        )
        val utf16 = temporaryFolder.newFile("utf16.txt").apply {
            outputStream().use { output ->
                output.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
                output.write("第1章 一\n正文一\n第2章 二\n正文二".toByteArray(Charsets.UTF_16LE))
            }
        }

        val gbkParser = TxtParser().also { it.parse(gbk.absolutePath) }
        val utf16Parser = TxtParser().also { it.parse(utf16.absolutePath) }

        assertTrue(gbkParser.getChapterContent(1).contains("中文乙"))
        assertTrue(utf16Parser.getChapterContent(0).contains("正文一"))
        assertTrue(utf16Parser.getChapterContent(1).contains("正文二"))
    }

    @Test
    fun splitsFallbackTextNearTargetSize() {
        val text = buildString {
            repeat(100) { index -> append("段落$index ").append("内容".repeat(20)).append('\n') }
        }
        val file = writeText("fallback.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        parser.parse(file.absolutePath)

        assertTrue(parser.getChapterCount() >= 2)
        for (index in 0 until parser.getChapterCount()) {
            assertTrue(parser.getChapterContent(index).length <= 32_000)
        }
    }

    @Test
    fun preservesUtf8CharactersWhenSplittingOneLongLine() {
        val text = "大".repeat(70_000)
        val file = writeText("long-line.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        parser.parse(file.absolutePath)

        val restored = buildString {
            for (index in 0 until parser.getChapterCount()) {
                val chapter = parser.getChapterContent(index).toString()
                assertTrue(chapter.length <= 32_000)
                append(chapter)
            }
        }
        assertEquals(text, restored)
    }

    @Test
    fun ignoresNumberedAppendixListsWhenBuildingChapterIndex() {
        val text = buildString {
            append("作品正文开头\n")
            repeat(180) { index ->
                append("这是正文第").append(index + 1).append("段，")
                append("用于确保末尾的编号问答不会被识别成整本书的目录。".repeat(3))
                append('\n')
            }
            append("同居三十题\n")
            for (number in 14..30) {
                append(number).append("、 测试问题").append(number).append('\n')
                append("这是对应问题的简短回答。\n")
            }
        }
        val file = writeText("numbered-appendix.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)
        val restored = buildString {
            for (index in 0 until parser.getChapterCount()) {
                append(parser.getChapterContent(index))
            }
        }

        assertTrue(book.chapters.none { it.title.matches(Regex("^\\d{1,3}[.、\\s]")) })
        assertTrue(restored.contains("作品正文开头"))
        assertTrue(restored.contains("21、 测试问题21"))
        assertTrue(restored.contains("这是对应问题的简短回答"))
    }

    @Test
    fun recognizesStandaloneChineseNumeralsAsChapterHeadings() {
        val file = writeText(
            "chinese-numeral-headings.txt",
            "一\n第一部分正文\n二\n第二部分正文\n三\n第三部分正文",
            Charsets.UTF_8
        )
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(listOf("一", "二", "三"), book.chapters.map { it.title })
        assertTrue(parser.getChapterContent(1).contains("第二部分正文"))
    }

    @Test
    fun combinesDecoratedPreludeWithMixedNumberedChapterFormats() {
        val text = buildString {
            for (chapter in 1..119) {
                append('<').append("前篇").append(chapter).append(">\n")
                append("这里是前篇").append(chapter).append("的正文\n")
                if (chapter == 35) {
                    append("<前篇35>\n")
                    append("ⓒ 作者\n")
                }
            }
            append("第120话 特别诱饵（3）\n这里是第一百二十章的正文\n")
            append("第121话 清洗还是水清洗（1）\n这里是第一百二十一章的正文\n")
            append("第122话：清洗还是水清洗（2）\n这里是第一百二十二章的正文\n")
            append("第123话：清洗还是水清洗（3）\n这里是第一百二十三章的正文\n\n")
            append("海贼王124：清洁的终结\n\n这里是第一百二十四章的正文\n")
            append("第125章 艾琳（1）\n这里是第一百二十五章的正文\n")
            append("第126话 艾琳（2）\n这里是第一百二十六章的正文")
        }
        val file = writeText("mixed-chapter-headings.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(126, book.chapters.size)
        assertEquals("<前篇1>", book.chapters[0].title)
        assertEquals("<前篇119>", book.chapters[118].title)
        assertEquals("第120话 特别诱饵（3）", book.chapters[119].title)
        assertEquals("海贼王124：清洁的终结", book.chapters[123].title)
        assertEquals("第125章 艾琳（1）", book.chapters[124].title)
        assertTrue(parser.getChapterContent(123).contains("第一百二十四章的正文"))
    }

    @Test
    fun recognizesChaptersWithShortSeriesPrefix() {
        val text = buildString {
            repeat(120) { chapter ->
                if (chapter == 0) {
                    append("剑中仙 第一章：谁敢动我妹！\n")
                } else {
                    append("===剑中仙 第${chapter + 1}章：章节标题\n")
                }
                append("这是第${chapter + 1}章正文。\n")
            }
        }
        val file = writeText("prefixed-chapters.txt", text, Charsets.UTF_8)
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(120, book.chapters.size)
        assertEquals("剑中仙 第一章：谁敢动我妹！", book.chapters.first().title)
        assertEquals("===剑中仙 第120章：章节标题", book.chapters.last().title)
        assertTrue(parser.getChapterContent(119).contains("这是第120章正文"))
    }

    @Test
    fun escapesHtmlOnDemand() {
        val file = writeText("escape.txt", "A & B < C > D", Charsets.UTF_8)
        val parser = TxtParser()
        parser.parse(file.absolutePath)

        val html = parser.getChapterHtml(0)

        assertTrue(html.contains("A &amp; B &lt; C &gt; D"))
        assertFalse(html.contains("A & B < C > D"))
    }

    @Test
    fun indexesFourteenMegabyteTxtWithoutReadingWholeBookIntoChapters() {
        val file = temporaryFolder.newFile("large.txt")
        val block = ByteArray(64 * 1024) { 'a'.code.toByte() }
        file.outputStream().buffered().use { output ->
            repeat(14 * 1024 * 1024 / block.size) { output.write(block) }
        }
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertTrue(book.chapters.size > 100)
        assertTrue(book.chapters.all { it.content.isEmpty() && it.htmlContent.isEmpty() })
        assertTrue(parser.getChapterContent(0).isNotEmpty())
        assertTrue(parser.getChapterContent(book.chapters.lastIndex / 2).isNotEmpty())
        assertTrue(parser.getChapterContent(book.chapters.lastIndex).isNotEmpty())
    }

    @Test(timeout = 5_000)
    fun indexesManyLineNovelWithoutOpeningTheFilePerLine() {
        val file = temporaryFolder.newFile("many-lines.txt")
        file.bufferedWriter(Charsets.UTF_8).use { writer ->
            repeat(2_500) { chapter ->
                writer.append("第${chapter + 1}章 测试章节").append('\n')
                repeat(50) { line ->
                    writer.append("这是第${chapter + 1}章第${line + 1}行正文，")
                    writer.append("用于验证大量短行不会触发逐行文件打开。".repeat(4))
                    writer.append('\n')
                }
            }
        }
        val parser = TxtParser()

        val book = parser.parse(file.absolutePath)

        assertEquals(2_500, book.chapters.size)
        assertTrue(parser.getChapterContent(1_250).contains("第1251章"))
    }

    @Test
    fun decodesBig5WhenSelectedManually() {
        val file = writeText(
            "big5.txt",
            "第1章 開始\n這裡是繁體正文\n第2章 繼續\n這裡是後續內容",
            Charset.forName("Big5")
        )
        val parser = TxtParser().apply { selectedEncoding = TxtEncoding.BIG5 }

        val book = parser.parse(file.absolutePath)

        assertEquals("Big5", parser.activeCharsetName)
        assertEquals(2, book.chapters.size)
        assertTrue(parser.getChapterContent(0).contains("繁體正文"))
        assertTrue(parser.getChapterContent(1).contains("後續內容"))
    }

    @Test
    fun decodesShiftJisWhenSelectedManually() {
        val file = writeText(
            "shift-jis.txt",
            "Chapter 1\n日本語の本文です\nChapter 2\n次の章です",
            Charset.forName("Shift_JIS")
        )
        val parser = TxtParser().apply { selectedEncoding = TxtEncoding.SHIFT_JIS }

        val book = parser.parse(file.absolutePath)

        assertEquals("Shift_JIS", parser.activeCharsetName)
        assertEquals(2, book.chapters.size)
        assertTrue(parser.getChapterContent(0).contains("日本語の本文です"))
        assertTrue(parser.getChapterContent(1).contains("次の章です"))
    }

    @Test
    fun detectsUtf16WithoutBom() {
        val text = "第1章 开始\n第一段正文\n第2章 继续\n第二段正文"
        val littleEndian = writeText("utf16le-no-bom.txt", text, Charsets.UTF_16LE)
        val bigEndian = writeText("utf16be-no-bom.txt", text, Charsets.UTF_16BE)

        val littleEndianParser = TxtParser()
        val bigEndianParser = TxtParser()
        val littleEndianBook = littleEndianParser.parse(littleEndian.absolutePath)
        val bigEndianBook = bigEndianParser.parse(bigEndian.absolutePath)

        assertEquals("UTF-16LE", littleEndianParser.activeCharsetName)
        assertEquals("UTF-16BE", bigEndianParser.activeCharsetName)
        assertEquals(2, littleEndianBook.chapters.size)
        assertEquals(2, bigEndianBook.chapters.size)
        assertTrue(littleEndianParser.getChapterContent(1).contains("第二段正文"))
        assertTrue(bigEndianParser.getChapterContent(1).contains("第二段正文"))
    }

    @Test
    fun reparsesChaptersAfterSelectedEncodingChanges() {
        val file = writeText(
            "switch-encoding.txt",
            "第1章 開始\n繁體內容甲\n第2章 繼續\n繁體內容乙",
            Charset.forName("Big5")
        )
        val parser = TxtParser().apply { selectedEncoding = TxtEncoding.UTF_8 }

        parser.parse(file.absolutePath)
        parser.selectedEncoding = TxtEncoding.BIG5
        val reparsed = parser.parse(file.absolutePath)

        assertEquals("Big5", parser.activeCharsetName)
        assertEquals(2, reparsed.chapters.size)
        assertTrue(parser.getChapterContent(0).contains("繁體內容甲"))
        assertTrue(parser.getChapterContent(1).contains("繁體內容乙"))
    }

    @Test
    fun appliesEditorOperationsInOrder() {
        val operations = listOf<TxtEditOperation>(
            TxtSetChapterText(0, "Alpha alpha beta"),
            TxtReplaceText(
                chapterIndex = null,
                query = "alpha",
                replacement = "done",
                ignoreCase = true
            ),
            TxtReplaceText(
                chapterIndex = 1,
                query = "beta",
                replacement = "other",
                ignoreCase = false
            ),
            TxtReplaceRange(0, 0, 4, "X")
        )

        assertEquals("X done beta", applyTxtEditOperations(0, "original", operations))
        assertEquals("original", applyTxtEditOperations(2, "original", operations))
    }

    @Test
    fun rewriteRestoresReadingTextAfterChapterInsertionAndMultipleReplacements() {
        val file = writeText(
            "rewrite-reading-position.txt",
            "第1章 开始\n第一段正文\n\n第2章 继续\n前文甲\n正在阅读的句子\n尾声甲",
            Charsets.UTF_8
        )
        val parser = TxtParser().apply { selectedEncoding = TxtEncoding.UTF_8 }
        parser.parse(file.absolutePath)
        val firstChapter = parser.getChapterContent(0).toString()
        val original = parser.getChapterContent(1).toString()
        val originalOffset = original.indexOf("正在阅读的句子")
        assertTrue(originalOffset > 0)

        val result = parser.rewriteWithOperations(
            listOf(
                TxtSetChapterText(0, "$firstChapter\n\n第3章 插入\n新增正文"),
                TxtReplaceText(1, "甲", "😊新增内容", false)
            ),
            reparseAfterWrite = false,
            readingPosition = 1 to originalOffset
        )

        assertTrue(result.success)
        parser.parse(file.absolutePath)
        val (chapter, offset) = requireNotNull(
            parser.byteToCharacterPosition(requireNotNull(result.readingByteOffset))
        )
        assertEquals(2, chapter)
        assertEquals("正在阅读的句子", parser.getChapterContent(chapter).substring(offset).lineSequence().first())
    }

    @Test
    fun rewritesMultipleChaptersAndPreservesUtf8BomAndLineEndings() {
        val file = temporaryFolder.newFile("rewrite-all.txt")
        file.outputStream().use { output ->
            output.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            output.write(
                "第1章 开始\r\n正文甲\r\n\r\n第2章 继续\r\n正文乙\r\n"
                    .toByteArray(Charsets.UTF_8)
            )
        }
        val parser = TxtParser()
        parser.parse(file.absolutePath)

        val result = parser.rewriteWithOperations(
            listOf(
                TxtSetChapterText(0, "第1章 开始\r\n草稿甲"),
                TxtReplaceText(
                    chapterIndex = null,
                    query = "正文",
                    replacement = "内容",
                    ignoreCase = false
                )
            )
        )

        val bytes = file.readBytes()
        assertTrue(result.success)
        assertTrue(bytes.take(3) == listOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val text = String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        assertTrue(text.contains("草稿甲"))
        assertTrue(text.contains("内容乙"))
        assertTrue(text.contains("\r\n"))
        assertTrue(parser.getChapterContent(1).contains("内容乙"))
    }

    @Test
    fun replacesAllMatchesWithoutChangingGbkEncoding() {
        val charset = Charset.forName("GBK")
        val file = writeText(
            "rewrite-gbk.txt",
            "第1章 开始\n中文目标 保持正常\n第2章 继续\n中文目标 仍然正常",
            charset
        )
        val parser = TxtParser().apply { parse(file.absolutePath) }

        val result = parser.rewriteWithOperations(
            listOf(
                TxtReplaceText(
                    chapterIndex = null,
                    query = "目标",
                    replacement = "完成",
                    ignoreCase = false
                )
            )
        )

        val decoded = String(file.readBytes(), charset)
        assertTrue(result.success)
        assertEquals(2, result.changedChapterCount)
        assertTrue(decoded.contains("中文完成 保持正常"))
        assertTrue(decoded.contains("中文完成 仍然正常"))
        assertFalse(decoded.contains("目标"))
        assertTrue(parser.getChapterContent(0).contains("中文完成 保持正常"))
    }

    @Test
    fun editorRewriteCanCommitWithoutSynchronouslyReparsing() {
        val file = writeText(
            "editor-fast-save.txt",
            "第1章 开始\n正文甲\n第2章 继续\n正文乙",
            Charsets.UTF_8
        )
        val parser = TxtParser()
        parser.parse(file.absolutePath)

        val result = parser.rewriteWithOperations(
            operations = listOf(TxtSetChapterText(0, "第1章 开始\n已经保存")),
            reparseAfterWrite = false
        )

        assertTrue(result.success)
        assertTrue(file.readText(Charsets.UTF_8).contains("已经保存"))
        val reopened = TxtParser().apply { parse(file.absolutePath) }
        assertTrue(reopened.getChapterContent(0).contains("已经保存"))
    }

    @Test
    fun abortsRewriteWhenSelectedEncodingCannotRepresentDraft() {
        val file = writeText(
            "windows-1252.txt",
            "Chapter 1\r\nplain text\r\nChapter 2\r\nmore text",
            Charset.forName("windows-1252")
        )
        val original = file.readBytes()
        val parser = TxtParser().apply { selectedEncoding = TxtEncoding.WINDOWS_1252 }
        parser.parse(file.absolutePath)

        val result = parser.rewriteWithOperations(
            listOf(TxtSetChapterText(0, "Chapter 1\r\n无法编码"))
        )

        assertFalse(result.success)
        assertTrue(original.contentEquals(file.readBytes()))
    }

    private fun writeText(name: String, text: String, charset: Charset): File {
        return temporaryFolder.newFile(name).apply { writeBytes(text.toByteArray(charset)) }
    }
}
