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
}
