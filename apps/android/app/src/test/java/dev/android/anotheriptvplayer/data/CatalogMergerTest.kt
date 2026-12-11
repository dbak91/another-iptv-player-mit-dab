package dev.android.anotheriptvplayer.data

import dev.android.anotheriptvplayer.data.local.CategoryEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamWithCategory
import dev.android.anotheriptvplayer.data.local.M3uChannelEntity
import dev.android.anotheriptvplayer.data.local.SeriesEntity
import dev.android.anotheriptvplayer.data.local.SeriesWithCategory
import dev.android.anotheriptvplayer.data.local.VodStreamEntity
import dev.android.anotheriptvplayer.data.local.VodStreamWithCategory
import dev.android.anotheriptvplayer.model.Playlist
import dev.android.anotheriptvplayer.model.PlaylistKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogMergerTest {

    private fun xtreamPlaylist(id: String, name: String) =
        Playlist.create(id = id, name = name, serverUrl = "http://example.com", kind = PlaylistKind.XTREAM)

    private fun m3uPlaylist(id: String, name: String) =
        Playlist.create(id = id, name = name, serverUrl = "http://example.com/list.m3u", kind = PlaylistKind.M3U)

    @Test
    fun `merges matching category names across 3 playlists without ID collisions`() {
        val p1 = xtreamPlaylist("p1", "Provider 1")
        val p2 = xtreamPlaylist("p2", "Provider 2")
        val p3 = xtreamPlaylist("p3", "Provider 3")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Sports", type = "live", sortIndex = 0, playlistId = "p1"),
            ),
            vodCategories = listOf(
                CategoryEntity(id = "1", name = "Action", type = "vod", sortIndex = 0, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(
                    LiveStreamEntity(streamId = 10, name = "Channel A", categoryId = "1", playlistId = "p1"),
                    "Sports",
                ),
            ),
            vodStreams = listOf(
                VodStreamWithCategory(
                    VodStreamEntity(streamId = 20, name = "Movie 1", categoryId = "1", playlistId = "p1"),
                    "Action",
                ),
            ),
        )

        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            liveCategories = listOf(
                // Same raw categoryId = "1" and same streamId = 10, different name casing/spaces
                CategoryEntity(id = "1", name = " sports ", type = "live", sortIndex = 0, playlistId = "p2"),
                CategoryEntity(id = "2", name = "News", type = "live", sortIndex = 1, playlistId = "p2"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(
                    LiveStreamEntity(streamId = 10, name = "Channel B", categoryId = "1", playlistId = "p2"),
                    " sports ",
                ),
                LiveStreamWithCategory(
                    LiveStreamEntity(streamId = 11, name = "News 24", categoryId = "2", playlistId = "p2"),
                    "News",
                ),
            ),
        )

        val slice3 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p3,
            seriesCategories = listOf(
                CategoryEntity(id = "1", name = "Drama", type = "series", sortIndex = 0, playlistId = "p3"),
            ),
            seriesItems = listOf(
                SeriesWithCategory(
                    SeriesEntity(seriesId = 99, name = "Show X", categoryId = "1", playlistId = "p3"),
                    "Drama",
                ),
            ),
        )

        val merged = CatalogMerger.merge(listOf(slice1, slice2, slice3))

        // Live categories: "Sports" (merged p1+p2) and "News" (p2)
        assertEquals(listOf("Sports", "News"), merged.liveCategories.map { it.name })
        val sportsCatId = merged.liveCategories[0].id
        val sportsStreams = merged.liveByCategoryId[sportsCatId].orEmpty()
        assertEquals(2, sportsStreams.size)
        assertEquals(setOf("p1", "p2"), sportsStreams.map { it.stream.playlistId }.toSet())
        assertEquals(listOf("Channel A", "Channel B"), sportsStreams.map { it.stream.name })

        // Distinct playlistId + streamId preserved
        assertEquals(10, sportsStreams[0].stream.streamId)
        assertEquals(10, sportsStreams[1].stream.streamId)
        assertEquals("p1", sportsStreams[0].stream.playlistId)
        assertEquals("p2", sportsStreams[1].stream.playlistId)

        // VOD and Series preserved
        assertEquals(1, merged.vodCategories.size)
        assertEquals(1, merged.seriesCategories.size)
        assertEquals("p3", merged.seriesItems.single().series.playlistId)
    }

    @Test
    fun `folds M3U channels into Live categories with negative synthetic IDs`() {
        val p1 = xtreamPlaylist("p1", "Xtream")
        val p2 = m3uPlaylist("p2", "M3U Backup")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "5", name = "Sports", type = "live", sortIndex = 0, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(
                    LiveStreamEntity(streamId = 100, name = "Xtream Sports", categoryId = "5", playlistId = "p1"),
                    "Sports",
                ),
            ),
        )
        val m3uCh1 = M3uChannelEntity(
            id = "hash1",
            playlistId = "p2",
            name = "M3U Sports",
            url = "http://stream.test/sports.m3u8",
            groupTitle = "sports",
        )
        val m3uCh2 = M3uChannelEntity(
            id = "hash2",
            playlistId = "p2",
            name = "Loose Channel",
            url = "http://stream.test/other.m3u8",
            groupTitle = null,
        )
        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            m3uChannels = listOf(m3uCh1, m3uCh2),
        )

        val merged = CatalogMerger.merge(listOf(slice1, slice2), ungroupedLabel = "Other")

        assertEquals(listOf("Sports", "Other"), merged.liveCategories.map { it.name })
        val sportsRows = merged.liveByCategoryId[merged.liveCategories[0].id].orEmpty()
        assertEquals(2, sportsRows.size)
        val m3uSyntheticId = sportsRows[1].stream.streamId
        assertTrue(m3uSyntheticId < 0)
        assertEquals(m3uCh1, merged.m3uBySyntheticId[m3uSyntheticId])

        val otherRows = merged.liveByCategoryId[merged.liveCategories[1].id].orEmpty()
        assertEquals(1, otherRows.size)
        assertEquals(m3uCh2, merged.m3uBySyntheticId[otherRows[0].stream.streamId])
    }

    @Test
    fun `merges M3U-only playlists by normalized group name`() {
        val list1 = listOf(
            M3uChannelEntity(id = "a1", playlistId = "m1", name = "Ch 1", url = "http://a/1", groupTitle = "News"),
            M3uChannelEntity(id = "a2", playlistId = "m1", name = "Ch 2", url = "http://a/2", groupTitle = null),
        )
        val list2 = listOf(
            M3uChannelEntity(id = "b1", playlistId = "m2", name = "Ch 3", url = "http://b/3", groupTitle = " news "),
        )

        val (all, grouped) = CatalogMerger.mergeM3uChannels(listOf(list1, list2), ungroupedLabel = "Other")

        assertEquals(3, all.size)
        assertEquals(listOf("News", "Other"), grouped.keys.toList())
        assertEquals(2, grouped["News"]?.size)
        assertEquals(1, grouped["Other"]?.size)
    }

    @Test
    fun `strict exact match only merges identical trimmed category names`() {
        val p1 = xtreamPlaylist("p1", "Provider 1")
        val p2 = xtreamPlaylist("p2", "Provider 2")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Sports", type = "live", sortIndex = 0, playlistId = "p1"),
                CategoryEntity(id = "2", name = "UK | Movies", type = "live", sortIndex = 1, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "A", categoryId = "1", playlistId = "p1"), "Sports"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 2, name = "B", categoryId = "2", playlistId = "p1"), "UK | Movies"),
            ),
        )
        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Sports", type = "live", sortIndex = 0, playlistId = "p2"),
                CategoryEntity(id = "2", name = "sports", type = "live", sortIndex = 1, playlistId = "p2"),
                CategoryEntity(id = "3", name = "UK Movies HD", type = "live", sortIndex = 2, playlistId = "p2"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 3, name = "C", categoryId = "1", playlistId = "p2"), "Sports"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 4, name = "D", categoryId = "2", playlistId = "p2"), "sports"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 5, name = "E", categoryId = "3", playlistId = "p2"), "UK Movies HD"),
            ),
        )

        val merged = CatalogMerger.merge(listOf(slice1, slice2), strategy = CategoryMergeStrategy.Exact)

        // Round-robin: P1#1 ("Sports"), P2#1 ("Sports" merged), P1#2 ("UK | Movies"), P2#2 ("sports"), P2#3 ("UK Movies HD")
        assertEquals(listOf("Sports", "UK | Movies", "sports", "UK Movies HD"), merged.liveCategories.map { it.name })
        assertEquals(2, merged.liveByCategoryId[merged.liveCategories[0].id]?.size)
        assertEquals(1, merged.liveByCategoryId[merged.liveCategories[2].id]?.size)
        assertEquals(1, merged.liveByCategoryId[merged.liveCategories[3].id]?.size)
    }

    @Test
    fun `fuzzy match merges separators quality tags and plurals while keeping regions separate`() {
        val p1 = xtreamPlaylist("p1", "Provider 1")
        val p2 = xtreamPlaylist("p2", "Provider 2")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "UK | Sports HD", type = "live", sortIndex = 0, playlistId = "p1"),
                CategoryEntity(id = "2", name = "Action & Adventure", type = "live", sortIndex = 1, playlistId = "p1"),
                CategoryEntity(id = "3", name = "Documentaries", type = "live", sortIndex = 2, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "S1", categoryId = "1", playlistId = "p1"), "UK | Sports HD"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 2, name = "A1", categoryId = "2", playlistId = "p1"), "Action & Adventure"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 3, name = "D1", categoryId = "3", playlistId = "p1"), "Documentaries"),
            ),
        )
        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "UK - Sport", type = "live", sortIndex = 0, playlistId = "p2"),
                CategoryEntity(id = "2", name = "US | Sports HD", type = "live", sortIndex = 1, playlistId = "p2"),
                CategoryEntity(id = "3", name = "Action / Adventure", type = "live", sortIndex = 2, playlistId = "p2"),
                CategoryEntity(id = "4", name = "Documentary", type = "live", sortIndex = 3, playlistId = "p2"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 4, name = "S2", categoryId = "1", playlistId = "p2"), "UK - Sport"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 5, name = "US1", categoryId = "2", playlistId = "p2"), "US | Sports HD"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 6, name = "A2", categoryId = "3", playlistId = "p2"), "Action / Adventure"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 7, name = "D2", categoryId = "4", playlistId = "p2"), "Documentary"),
            ),
        )

        val merged = CatalogMerger.merge(listOf(slice1, slice2), strategy = CategoryMergeStrategy.Fuzzy)

        // Round-robin:
        // index 0: P1#1 ("UK | Sports HD"), P2#1 ("UK - Sport" -> merged into P1#1)
        // index 1: P1#2 ("Action & Adventure"), P2#2 ("US | Sports HD")
        // index 2: P1#3 ("Documentaries"), P2#3 ("Action / Adventure" -> merged into P1#2)
        // index 3: P2#4 ("Documentary" -> merged into P1#3)
        assertEquals(
            listOf("UK | Sports HD", "Action & Adventure", "US | Sports HD", "Documentaries"),
            merged.liveCategories.map { it.name },
        )
        assertEquals(2, merged.liveByCategoryId[merged.liveCategories[0].id]?.size)
        assertEquals(2, merged.liveByCategoryId[merged.liveCategories[1].id]?.size)
        assertEquals(1, merged.liveByCategoryId[merged.liveCategories[2].id]?.size)
        assertEquals(2, merged.liveByCategoryId[merged.liveCategories[3].id]?.size)
    }

    @Test
    fun `round-robin interleaves categories and items across 3 playlists`() {
        val p1 = xtreamPlaylist("p1", "P1")
        val p2 = xtreamPlaylist("p2", "P2")
        val p3 = xtreamPlaylist("p3", "P3")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Sports", type = "live", sortIndex = 0, playlistId = "p1"),
                CategoryEntity(id = "2", name = "P1 Movies", type = "live", sortIndex = 1, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "P1-S1", categoryId = "1", playlistId = "p1"), "Sports"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 2, name = "P1-S2", categoryId = "1", playlistId = "p1"), "Sports"),
            ),
        )
        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "P2 Kids", type = "live", sortIndex = 0, playlistId = "p2"),
                CategoryEntity(id = "2", name = "Sports", type = "live", sortIndex = 1, playlistId = "p2"),
                CategoryEntity(id = "3", name = "P2 Music", type = "live", sortIndex = 2, playlistId = "p2"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "P2-S1", categoryId = "2", playlistId = "p2"), "Sports"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 2, name = "P2-S2", categoryId = "2", playlistId = "p2"), "Sports"),
            ),
        )
        val slice3 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p3,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "P3 Docs", type = "live", sortIndex = 0, playlistId = "p3"),
                CategoryEntity(id = "2", name = "P3 Comedy", type = "live", sortIndex = 1, playlistId = "p3"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "P3-C1", categoryId = "2", playlistId = "p3"), "P3 Comedy"),
            ),
        )

        val merged = CatalogMerger.merge(listOf(slice1, slice2, slice3))

        // Categories #1 from P1, P2, P3 ("Sports", "P2 Kids", "P3 Docs") come BEFORE any #2!
        assertEquals(
            listOf("Sports", "P2 Kids", "P3 Docs", "P1 Movies", "P3 Comedy", "P2 Music"),
            merged.liveCategories.map { it.name },
        )

        // Channels inside merged "Sports" are also interleaved: P1-S1, P2-S1, P1-S2, P2-S2
        val sportsStreams = merged.liveByCategoryId[merged.liveCategories[0].id].orEmpty()
        assertEquals(listOf("P1-S1", "P2-S1", "P1-S2", "P2-S2"), sportsStreams.map { it.stream.name })

        // Category tags reflect which playlist slots contributed to each category
        assertEquals("#1 #2", merged.categoryTagsById[merged.liveCategories[0].id]) // Sports (P1 + P2)
        assertEquals("#2", merged.categoryTagsById[merged.liveCategories[1].id]) // P2 Kids
        assertEquals("#3", merged.categoryTagsById[merged.liveCategories[2].id]) // P3 Docs
    }

    @Test
    fun `fuzzy match merges reordered words and typos while keeping different regions separate`() {
        val p1 = xtreamPlaylist("p1", "P1")
        val p2 = xtreamPlaylist("p2", "P2")
        val p3 = xtreamPlaylist("p3", "P3")

        val slice1 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p1,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Entertainment UK", type = "live", sortIndex = 0, playlistId = "p1"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 1, name = "E1", categoryId = "1", playlistId = "p1"), "Entertainment UK"),
            ),
        )
        val slice2 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p2,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "UK Entertainment", type = "live", sortIndex = 0, playlistId = "p2"),
                CategoryEntity(id = "2", name = "Entertainment US", type = "live", sortIndex = 1, playlistId = "p2"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 2, name = "E2", categoryId = "1", playlistId = "p2"), "UK Entertainment"),
                LiveStreamWithCategory(LiveStreamEntity(streamId = 3, name = "E-US", categoryId = "2", playlistId = "p2"), "Entertainment US"),
            ),
        )
        val slice3 = CatalogMerger.PlaylistCatalogSlice(
            playlist = p3,
            liveCategories = listOf(
                CategoryEntity(id = "1", name = "Enterntainment UK", type = "live", sortIndex = 0, playlistId = "p3"),
            ),
            liveStreams = listOf(
                LiveStreamWithCategory(LiveStreamEntity(streamId = 4, name = "E3", categoryId = "1", playlistId = "p3"), "Enterntainment UK"),
            ),
        )

        val fuzzyMerged = CatalogMerger.merge(listOf(slice1, slice2, slice3), strategy = CategoryMergeStrategy.Fuzzy)
        assertEquals(listOf("Entertainment UK", "Entertainment US"), fuzzyMerged.liveCategories.map { it.name })
        assertEquals(
            listOf("E1", "E2", "E3"),
            fuzzyMerged.liveByCategoryId[fuzzyMerged.liveCategories[0].id]?.map { it.stream.name },
        )
        assertEquals("#1 #2 #3", fuzzyMerged.categoryTagsById[fuzzyMerged.liveCategories[0].id])
        assertEquals("#2", fuzzyMerged.categoryTagsById[fuzzyMerged.liveCategories[1].id])

        val exactMerged = CatalogMerger.merge(listOf(slice1, slice2, slice3), strategy = CategoryMergeStrategy.Exact)
        assertEquals(
            listOf("Entertainment UK", "UK Entertainment", "Enterntainment UK", "Entertainment US"),
            exactMerged.liveCategories.map { it.name },
        )
    }

    @Test
    fun `mergeM3uChannelsWithTags tracks group source playlist tags`() {
        val list1 = listOf(
            M3uChannelEntity(id = "a1", playlistId = "m1", name = "Ch 1", url = "http://a/1", groupTitle = "Entertainment UK"),
            M3uChannelEntity(id = "a2", playlistId = "m1", name = "Ch 2", url = "http://a/2", groupTitle = "News"),
        )
        val list2 = listOf(
            M3uChannelEntity(id = "b1", playlistId = "m2", name = "Ch 3", url = "http://b/3", groupTitle = "UK Entertainment"),
        )

        val merged = CatalogMerger.mergeM3uChannelsWithTags(listOf(list1, list2), strategy = CategoryMergeStrategy.Fuzzy)

        assertEquals(listOf("Entertainment UK", "News"), merged.grouped.keys.toList())
        assertEquals("#1 #2", merged.groupTagsByName["Entertainment UK"])
        assertEquals("#1", merged.groupTagsByName["News"])
    }
}
