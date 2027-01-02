package com.wtmt.voicechanger

import com.wtmt.voicechanger.network.WtLiveCategory
import com.wtmt.voicechanger.network.WtLiveClient
import com.wtmt.voicechanger.network.WtLiveSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WtLiveClientTest {

    @Test
    fun `normalizeSearchQuery prefixes hashtags and collapses whitespace`() {
        assertEquals("", WtLiveClient.normalizeSearchQuery("   "))
        assertEquals("#anime", WtLiveClient.normalizeSearchQuery("anime"))
        assertEquals("#anime #tank", WtLiveClient.normalizeSearchQuery("  anime   #tank  "))
        assertEquals("#rwr #chinese", WtLiveClient.normalizeSearchQuery("#rwr chinese"))
    }

    @Test
    fun `buildFormBody includes searchString only when query is non-empty`() {
        val noSearch = WtLiveClient.buildFormBody(page = 0, sort = WtLiveSort.DOWNLOADS, rawQuery = "  ")
        assertEquals("content=sound&page=0&sort=downloads", noSearch)

        val withSearch = WtLiveClient.buildFormBody(page = 2, sort = WtLiveSort.CREATED, rawQuery = "anime tank")
        assertTrue(withSearch.contains("content=sound"))
        assertTrue(withSearch.contains("page=2"))
        assertTrue(withSearch.contains("sort=created"))
        assertTrue(withSearch.contains("searchString=%23anime+%23tank"))
    }

    @Test
    fun `cleanHtmlSummary strips tags and decodes common entities`() {
        val raw = "<p>Hello &amp; welcome!<br/><b>WT</b> &quot;mod&quot; &#39;v2&#39; &lt;test&gt;</p>"
        assertEquals("Hello & welcome! WT \"mod\" 'v2' <test>", WtLiveClient.cleanHtmlSummary(raw))
    }

    @Test
    fun `detectCategories infers ground air rwr naval crew and empty when unknown`() {
        assertEquals(
            setOf(WtLiveCategory.GROUND, WtLiveCategory.CREW),
            WtLiveClient.detectCategories("tank_crew_zh.zip", "Chinese voice mod")
        )
        assertEquals(
            setOf(WtLiveCategory.AIR, WtLiveCategory.RWR),
            WtLiveClient.detectCategories("f16_rwr_pack.zip", "Radar warning sounds")
        )
        assertEquals(
            setOf(WtLiveCategory.NAVAL),
            WtLiveClient.detectCategories("battleship_sfx.zip", "Naval overhaul")
        )
        assertEquals(
            emptySet<WtLiveCategory>(),
            WtLiveClient.detectCategories("misc_pack_01.zip", "Just a remix pack")
        )
    }

    @Test
    fun `parseFeedResponse parses valid items skips missing link and computes hasMore`() {
        val sampleJson = """
            {
              "status": "ok",
              "data": {
                "list": [
                  {
                    "id": 12345,
                    "author": { "nickname": "TestAuthor" },
                    "file": {
                      "name": "crew_dialogs_ground_zh.zip",
                      "link": "https://live.warthunder.com/dl/abc123/",
                      "size": 1048576
                    },
                    "downloads": 420,
                    "likes": 88,
                    "created": 1700000000,
                    "description": "<p>Tank &amp; crew voice mod</p>",
                    "images": [
                      { "src": "https://wt-live-cdn.warthunder.com/img/1.jpg" }
                    ]
                  },
                  {
                    "id": 12346,
                    "author": { "nickname": "NoImgAuthor" },
                    "file": {
                      "name": "mystery.zip",
                      "link": "https://live.warthunder.com/dl/def456/",
                      "size": 2048
                    },
                    "downloads": 5,
                    "likes": 1,
                    "created": 1700000100,
                    "description": "",
                    "images": []
                  },
                  {
                    "id": 12347,
                    "file": {
                      "name": "broken.zip",
                      "link": ""
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val page = WtLiveClient.parseFeedResponse(sampleJson, page = 0)
        assertEquals(2, page.items.size)
        assertFalse(page.hasMore)

        val first = page.items[0]
        assertEquals(12345L, first.id)
        assertEquals("https://live.warthunder.com/post/12345/", first.postUrl)
        assertEquals("TestAuthor", first.authorName)
        assertEquals(1048576L, first.fileSizeBytes)
        assertEquals(420, first.downloads)
        assertEquals(88, first.likes)
        assertEquals("Tank & crew voice mod", first.summary)
        assertEquals("https://wt-live-cdn.warthunder.com/img/1.jpg", first.thumbnailUrl)
        assertTrue(first.categories.contains(WtLiveCategory.GROUND))
        assertTrue(first.categories.contains(WtLiveCategory.CREW))

        val second = page.items[1]
        assertNull(second.thumbnailUrl)
        assertTrue(second.categories.isEmpty())
    }

    @Test
    fun `parseFeedResponse sets hasMore true when list has 25 entries`() {
        val entries = (1..25).joinToString(",") { idx ->
            """
            {
              "id": $idx,
              "file": {
                "name": "pack_$idx.zip",
                "link": "https://live.warthunder.com/dl/hash_$idx/",
                "size": 100
              }
            }
            """.trimIndent()
        }
        val json = """{ "status": "ok", "data": { "list": [$entries] } }"""
        val page = WtLiveClient.parseFeedResponse(json, page = 1)
        assertEquals(25, page.items.size)
        assertEquals(1, page.page)
        assertTrue(page.hasMore)
    }

    @Test
    fun `parseContentRangeTotal parses valid header and rejects invalid values`() {
        assertEquals(579546726L, WtLiveClient.parseContentRangeTotal("bytes 0-0/579546726"))
        assertEquals(1024L, WtLiveClient.parseContentRangeTotal("BYTES 100-199/1024"))
        assertNull(WtLiveClient.parseContentRangeTotal("bytes 0-0/*"))
        assertNull(WtLiveClient.parseContentRangeTotal("bytes 0-0/0"))
        assertNull(WtLiveClient.parseContentRangeTotal(""))
        assertNull(WtLiveClient.parseContentRangeTotal(null))
    }

    @Test
    fun `splitDownloadRanges covers full file without gaps or overlaps`() {
        val even = WtLiveClient.splitDownloadRanges(totalBytes = 100L, threadCount = 4)
        assertEquals(listOf(0L..24L, 25L..49L, 50L..74L, 75L..99L), even)

        val odd = WtLiveClient.splitDownloadRanges(totalBytes = 10L, threadCount = 4)
        assertEquals(listOf(0L..2L, 3L..5L, 6L..7L, 8L..9L), odd)

        val tiny = WtLiveClient.splitDownloadRanges(totalBytes = 2L, threadCount = 4)
        assertEquals(listOf(0L..1L), tiny)

        assertTrue(WtLiveClient.splitDownloadRanges(totalBytes = 0L, threadCount = 4).isEmpty())
    }

    @Test
    fun `cleanHtmlDescription preserves paragraph breaks and decodes entities`() {
        val raw = "<p>First line &amp; info</p><p>Line 2<br/>Line 3</p><br/><br/><br/><div>Tail</div>"
        val cleaned = WtLiveClient.cleanHtmlDescription(raw)
        assertEquals("First line & info\nLine 2\nLine 3\n\nTail", cleaned)
    }

    @Test
    fun `extractHashtags deduplicates preserves order and caps count`() {
        val raw = "Mod for #tank #anime #Tank #tank #rwr_2026 #中文标签"
        assertEquals(
            listOf("#tank", "#anime", "#Tank", "#rwr_2026", "#中文标签"),
            WtLiveClient.extractHashtags(raw)
        )
        assertTrue(WtLiveClient.extractHashtags(null).isEmpty())
    }

    @Test
    fun `parseFeedResponse extracts views fullDescription imageUrls and tags`() {
        val sampleJson = """
            {
              "status": "ok",
              "data": {
                "list": [
                  {
                    "id": 99901,
                    "author": { "nickname": "DetailAuthor" },
                    "file": {
                      "name": "crew_pack.zip",
                      "link": "https://live.warthunder.com/dl/xyz/",
                      "size": 8388608
                    },
                    "views": 12345,
                    "downloads": 500,
                    "likes": 90,
                    "created": 1700000000,
                    "description": "<p>Line one #tank</p><p>Line two #rwr #tank</p>",
                    "images": [
                      { "src": "https://cdn-live.warthunder.com/a.jpg" },
                      { "preview": "https://cdn-live.warthunder.com/b.jpg" },
                      { "src": "https://cdn-live.warthunder.com/a.jpg" },
                      { "src": "http://insecure.example.com/c.jpg" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val item = WtLiveClient.parseFeedResponse(sampleJson, page = 0).items.single()
        assertEquals(12345, item.views)
        assertEquals("Line one #tank\nLine two #rwr #tank", item.fullDescription)
        assertEquals(
            listOf(
                "https://cdn-live.warthunder.com/a.jpg",
                "https://cdn-live.warthunder.com/b.jpg"
            ),
            item.imageUrls
        )
        assertEquals("https://cdn-live.warthunder.com/a.jpg", item.thumbnailUrl)
        assertEquals(listOf("#tank", "#rwr"), item.tags)
        assertTrue(item.categories.contains(WtLiveCategory.CREW))
        assertTrue(item.categories.contains(WtLiveCategory.RWR))
        assertTrue(item.categories.contains(WtLiveCategory.AIR))
    }

    @Test
    fun `parseFeedResponse prefers preview for thumbnailUrl and keeps src in imageUrls`() {
        val sampleJson = """
            {
              "status": "ok",
              "data": {
                "list": [
                  {
                    "id": 20001,
                    "file": {
                      "name": "with_preview.zip",
                      "link": "https://live.warthunder.com/dl/p1/",
                      "size": 1000
                    },
                    "images": [
                      {
                        "preview": "https://cdn-live.warthunder.com/p1_preview.jpg",
                        "src": "https://cdn-live.warthunder.com/p1_src.jpg"
                      }
                    ]
                  },
                  {
                    "id": 20002,
                    "file": {
                      "name": "src_only.zip",
                      "link": "https://live.warthunder.com/dl/p2/",
                      "size": 1000
                    },
                    "images": [
                      {
                        "src": "https://cdn-live.warthunder.com/p2_src.jpg"
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val items = WtLiveClient.parseFeedResponse(sampleJson, page = 0).items
        assertEquals(2, items.size)

        val withPreview = items[0]
        assertEquals("https://cdn-live.warthunder.com/p1_preview.jpg", withPreview.thumbnailUrl)
        assertEquals(listOf("https://cdn-live.warthunder.com/p1_src.jpg"), withPreview.imageUrls)

        val srcOnly = items[1]
        assertEquals("https://cdn-live.warthunder.com/p2_src.jpg", srcOnly.thumbnailUrl)
        assertEquals(listOf("https://cdn-live.warthunder.com/p2_src.jpg"), srcOnly.imageUrls)
    }

    @Test
    fun `parseFeedResponse filters out http download links`() {
        val sampleJson = """
            {
              "status": "ok",
              "data": {
                "list": [
                  {
                    "id": 30001,
                    "file": {
                      "name": "insecure.zip",
                      "link": "http://live.warthunder.com/dl/insecure/",
                      "size": 1024
                    }
                  },
                  {
                    "id": 30002,
                    "file": {
                      "name": "secure.zip",
                      "link": "https://live.warthunder.com/dl/secure/",
                      "size": 1024
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val items = WtLiveClient.parseFeedResponse(sampleJson, page = 0).items
        assertEquals(1, items.size)
        assertEquals(30002L, items.single().id)
    }

    @Test
    fun `validateSafeHttpsUrl allows https and fake-ip while blocking http and local addresses`() {
        assertEquals(
            "https://live.warthunder.com/dl/abc/",
            WtLiveClient.validateSafeHttpsUrl("https://live.warthunder.com/dl/abc/")
        )
        assertEquals(
            "https://198.18.0.1/dl/proxy.zip",
            WtLiveClient.validateSafeHttpsUrl("https://198.18.0.1/dl/proxy.zip")
        )

        val rejected = listOf(
            "http://live.warthunder.com/dl/abc/",
            "https://127.0.0.1/a.zip",
            "https://192.168.1.1/a.zip",
            "https://localhost/a.zip",
            "https://live.warthunder.com@evil.example.com/a.zip"
        )
        for (url in rejected) {
            val res = runCatching { WtLiveClient.validateSafeHttpsUrl(url) }
            assertTrue("Expected failure for $url", res.isFailure)
        }
    }

    @Test
    fun `validateWtLiveEntryUrl allows official domains and rejects third-party hosts and userinfo`() {
        assertEquals(
            "https://live.warthunder.com/dl/abc/",
            WtLiveClient.validateWtLiveEntryUrl("https://live.warthunder.com/dl/abc/")
        )
        assertEquals(
            "https://cdn.gaijin.net/wt/pack.zip",
            WtLiveClient.validateWtLiveEntryUrl("https://cdn.gaijin.net/wt/pack.zip")
        )

        val rejected = listOf(
            "https://evil.example.com/a.zip",
            "https://live.warthunder.com@evil.example.com/a.zip"
        )
        for (url in rejected) {
            val res = runCatching { WtLiveClient.validateWtLiveEntryUrl(url) }
            assertTrue("Expected failure for $url", res.isFailure)
        }

        val sampleJson = """
            {
              "status": "ok",
              "data": {
                "list": [
                  {
                    "id": 40001,
                    "file": {
                      "name": "evil.zip",
                      "link": "https://evil.example.com/evil.zip",
                      "size": 1024
                    }
                  },
                  {
                    "id": 40002,
                    "file": {
                      "name": "official.zip",
                      "link": "https://live.warthunder.com/dl/official/",
                      "size": 1024
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val items = WtLiveClient.parseFeedResponse(sampleJson, page = 0).items
        assertEquals(1, items.size)
        assertEquals(40002L, items.single().id)
    }
}
