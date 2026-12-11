package dev.android.anotheriptvplayer.data

import dev.android.anotheriptvplayer.data.local.CategoryEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamEntity
import dev.android.anotheriptvplayer.data.local.LiveStreamWithCategory
import dev.android.anotheriptvplayer.data.local.M3uChannelEntity
import dev.android.anotheriptvplayer.data.local.SeriesWithCategory
import dev.android.anotheriptvplayer.data.local.VodStreamWithCategory
import dev.android.anotheriptvplayer.model.Playlist
import java.text.Normalizer

/**
 * Pure catalog combiner for Multi-Playlist "Merge" mode.
 *
 * Groups categories across 2–3 playlists according to [CategoryMergeStrategy]:
 *  - [CategoryMergeStrategy.Exact]: strict exact match only (trimmed name,
 *    case-sensitive).
 *  - [CategoryMergeStrategy.Fuzzy]: normalizes separators/punctuation/quality
 *    tags and falls back to token/Levenshtein similarity (while preserving
 *    distinct leading country prefixes like "UK" vs "US").
 *
 * Each item's original `playlistId` and `streamId` / `seriesId` stay intact so
 * playback, detail lookups, favorites, and watch history route to the right
 * provider.
 */
object CatalogMerger {

    data class PlaylistCatalogSlice(
        val playlist: Playlist,
        val liveCategories: List<CategoryEntity> = emptyList(),
        val vodCategories: List<CategoryEntity> = emptyList(),
        val seriesCategories: List<CategoryEntity> = emptyList(),
        val liveStreams: List<LiveStreamWithCategory> = emptyList(),
        val vodStreams: List<VodStreamWithCategory> = emptyList(),
        val seriesItems: List<SeriesWithCategory> = emptyList(),
        val m3uChannels: List<M3uChannelEntity> = emptyList(),
    )

    data class MergedCatalog(
        val liveCategories: List<CategoryEntity>,
        val vodCategories: List<CategoryEntity>,
        val seriesCategories: List<CategoryEntity>,
        val liveStreams: List<LiveStreamWithCategory>,
        val vodStreams: List<VodStreamWithCategory>,
        val seriesItems: List<SeriesWithCategory>,
        val liveByCategoryId: Map<String, List<LiveStreamWithCategory>>,
        val vodByCategoryId: Map<String, List<VodStreamWithCategory>>,
        val seriesByCategoryId: Map<String, List<SeriesWithCategory>>,
        val m3uBySyntheticId: Map<Int, M3uChannelEntity>,
    )

    fun merge(
        slices: List<PlaylistCatalogSlice>,
        ungroupedLabel: String = "Other",
        strategy: CategoryMergeStrategy = CategoryMergeStrategy.Fuzzy,
    ): MergedCatalog {
        val liveAcc = CategoryAccumulator(type = "live", strategy = strategy)
        val vodAcc = CategoryAccumulator(type = "vod", strategy = strategy)
        val seriesAcc = CategoryAccumulator(type = "series", strategy = strategy)

        for (slice in slices) {
            liveAcc.registerCategories(slice.liveCategories)
            vodAcc.registerCategories(slice.vodCategories)
            seriesAcc.registerCategories(slice.seriesCategories)
        }

        val liveStreamsOut = ArrayList<LiveStreamWithCategory>()
        val liveByCat = LinkedHashMap<String, MutableList<LiveStreamWithCategory>>()
        val m3uMap = LinkedHashMap<Int, M3uChannelEntity>()
        var nextM3uSyntheticId = -1

        for (slice in slices) {
            for (row in slice.liveStreams) {
                val mergedCatId = liveAcc.resolveCategoryId(
                    playlistId = row.stream.playlistId,
                    rawCategoryId = row.stream.categoryId,
                    fallbackName = row.categoryName,
                )
                val catName = liveAcc.displayName(mergedCatId) ?: row.categoryName
                val remapped = row.copy(
                    stream = row.stream.copy(categoryId = mergedCatId),
                    categoryName = catName,
                )
                liveStreamsOut.add(remapped)
                liveByCat.getOrPut(mergedCatId) { ArrayList() }.add(remapped)
            }

            for (ch in slice.m3uChannels) {
                val groupName = ch.groupTitle?.takeIf { it.isNotBlank() } ?: ungroupedLabel
                val mergedCatId = liveAcc.ensureCategory(groupName, slice.playlist.id, "m3u:$groupName")
                val syntheticId = nextM3uSyntheticId--
                m3uMap[syntheticId] = ch
                val wrapped = LiveStreamWithCategory(
                    stream = LiveStreamEntity(
                        streamId = syntheticId,
                        name = ch.name,
                        streamIcon = ch.tvgLogo,
                        epgChannelId = ch.tvgId,
                        categoryId = mergedCatId,
                        sortIndex = ch.sortIndex,
                        playlistId = ch.playlistId,
                    ),
                    categoryName = liveAcc.displayName(mergedCatId) ?: groupName,
                )
                liveStreamsOut.add(wrapped)
                liveByCat.getOrPut(mergedCatId) { ArrayList() }.add(wrapped)
            }
        }

        val vodStreamsOut = ArrayList<VodStreamWithCategory>()
        val vodByCat = LinkedHashMap<String, MutableList<VodStreamWithCategory>>()
        for (slice in slices) {
            for (row in slice.vodStreams) {
                val mergedCatId = vodAcc.resolveCategoryId(
                    playlistId = row.stream.playlistId,
                    rawCategoryId = row.stream.categoryId,
                    fallbackName = row.categoryName,
                )
                val catName = vodAcc.displayName(mergedCatId) ?: row.categoryName
                val remapped = row.copy(
                    stream = row.stream.copy(categoryId = mergedCatId),
                    categoryName = catName,
                )
                vodStreamsOut.add(remapped)
                vodByCat.getOrPut(mergedCatId) { ArrayList() }.add(remapped)
            }
        }

        val seriesOut = ArrayList<SeriesWithCategory>()
        val seriesByCat = LinkedHashMap<String, MutableList<SeriesWithCategory>>()
        for (slice in slices) {
            for (row in slice.seriesItems) {
                val mergedCatId = seriesAcc.resolveCategoryId(
                    playlistId = row.series.playlistId,
                    rawCategoryId = row.series.categoryId,
                    fallbackName = row.categoryName,
                )
                val catName = seriesAcc.displayName(mergedCatId) ?: row.categoryName
                val remapped = row.copy(
                    series = row.series.copy(categoryId = mergedCatId),
                    categoryName = catName,
                )
                seriesOut.add(remapped)
                seriesByCat.getOrPut(mergedCatId) { ArrayList() }.add(remapped)
            }
        }

        return MergedCatalog(
            liveCategories = liveAcc.buildCategories(),
            vodCategories = vodAcc.buildCategories(),
            seriesCategories = seriesAcc.buildCategories(),
            liveStreams = liveStreamsOut,
            vodStreams = vodStreamsOut,
            seriesItems = seriesOut,
            liveByCategoryId = liveByCat,
            vodByCategoryId = vodByCat,
            seriesByCategoryId = seriesByCat,
            m3uBySyntheticId = m3uMap,
        )
    }

    /**
     * Merges M3U-only playlists into ordered group buckets keyed by display name
     * using the selected [CategoryMergeStrategy].
     */
    fun mergeM3uChannels(
        channelLists: List<List<M3uChannelEntity>>,
        ungroupedLabel: String = "Other",
        strategy: CategoryMergeStrategy = CategoryMergeStrategy.Fuzzy,
    ): Pair<List<M3uChannelEntity>, Map<String, List<M3uChannelEntity>>> {
        val all = ArrayList<M3uChannelEntity>()
        val acc = CategoryAccumulator(type = "m3u", strategy = strategy)
        val groupedByMergedId = LinkedHashMap<String, MutableList<M3uChannelEntity>>()

        for (list in channelLists) {
            for (ch in list) {
                all.add(ch)
                val rawGroup = ch.groupTitle?.trim()?.takeIf { it.isNotEmpty() } ?: ungroupedLabel
                val mergedId = acc.ensureCategory(rawGroup, ch.playlistId, "m3u:$rawGroup")
                groupedByMergedId.getOrPut(mergedId) { ArrayList() }.add(ch)
            }
        }
        val groupedByDisplay = LinkedHashMap<String, List<M3uChannelEntity>>()
        for ((mergedId, channels) in groupedByMergedId) {
            val display = acc.displayName(mergedId) ?: ungroupedLabel
            groupedByDisplay[display] = channels
        }
        return all to groupedByDisplay
    }

    private class CategoryAccumulator(
        private val type: String,
        private val strategy: CategoryMergeStrategy,
    ) {
        private data class Bucket(
            val mergedId: String,
            val displayName: String,
            val key: String,
            val fuzzySignature: FuzzySignature?,
        )

        private val buckets = ArrayList<Bucket>()
        private val bucketIndexByKey = HashMap<String, Bucket>()
        private val displayByMergedId = HashMap<String, String>()
        private val sourceToMergedId = HashMap<Pair<String, String>, String>()

        fun registerCategories(categories: List<CategoryEntity>) {
            for (cat in categories) {
                val mergedId = ensureCategory(cat.name, cat.playlistId, cat.id)
                sourceToMergedId[cat.playlistId to cat.id] = mergedId
            }
        }

        fun ensureCategory(rawName: String, sourcePlaylistId: String, sourceCatId: String): String {
            val trimmed = rawName.trim()
            if (trimmed.isEmpty()) {
                val fallbackKey = "__unnamed__:$sourcePlaylistId:$sourceCatId"
                bucketIndexByKey[fallbackKey]?.let { return it.mergedId }
                return createBucket(key = fallbackKey, displayName = rawName, signature = null)
            }

            if (strategy == CategoryMergeStrategy.Exact) {
                bucketIndexByKey[trimmed]?.let { return it.mergedId }
                return createBucket(key = trimmed, displayName = trimmed, signature = null)
            }

            val sig = buildFuzzySignature(trimmed)
            // Fast O(1) lookup on canonical normalized key.
            bucketIndexByKey[sig.canonical]?.let { return it.mergedId }

            // Stage 2: fuzzy similarity search against existing buckets.
            val match = findBestFuzzyMatch(sig)
            if (match != null) return match.mergedId

            return createBucket(key = sig.canonical, displayName = trimmed, signature = sig)
        }

        private fun createBucket(
            key: String,
            displayName: String,
            signature: FuzzySignature?,
        ): String {
            val mergedId = "merged:$type:$key"
            val bucket = Bucket(
                mergedId = mergedId,
                displayName = displayName,
                key = key,
                fuzzySignature = signature,
            )
            buckets.add(bucket)
            bucketIndexByKey[key] = bucket
            displayByMergedId[mergedId] = displayName
            return mergedId
        }

        private fun findBestFuzzyMatch(candidate: FuzzySignature): Bucket? {
            if (candidate.canonical.isEmpty()) return null
            var best: Bucket? = null
            var bestScore = 0.0
            for (bucket in buckets) {
                val existing = bucket.fuzzySignature ?: continue
                if (!regionsCompatible(candidate, existing)) continue
                val score = fuzzySimilarity(candidate, existing)
                if (score >= FUZZY_THRESHOLD && score > bestScore) {
                    bestScore = score
                    best = bucket
                }
            }
            return best
        }

        fun resolveCategoryId(
            playlistId: String,
            rawCategoryId: String?,
            fallbackName: String,
        ): String {
            if (!rawCategoryId.isNullOrEmpty()) {
                sourceToMergedId[playlistId to rawCategoryId]?.let { return it }
            }
            return ensureCategory(fallbackName, playlistId, rawCategoryId.orEmpty())
        }

        fun displayName(mergedId: String): String? = displayByMergedId[mergedId]

        fun buildCategories(): List<CategoryEntity> =
            buckets.mapIndexed { index, bucket ->
                CategoryEntity(
                    id = bucket.mergedId,
                    name = bucket.displayName,
                    parentId = null,
                    type = type,
                    sortIndex = index,
                    playlistId = PlaylistModeStore.MERGED_PLAYLIST_ID,
                )
            }
    }

    private data class FuzzySignature(
        val canonical: String,
        val tokens: List<String>,
        val tokenSet: Set<String>,
        val regionPrefix: String?,
    )

    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val QUALITY_NOISE_TOKENS = setOf("hd", "fhd", "uhd", "4k", "sd", "hevc", "h265")
    private val CONNECTOR_TOKENS = setOf("and", "the")
    private val REGION_PREFIXES = setOf(
        "uk", "us", "usa", "ca", "au", "de", "fr", "es", "it", "pt", "nl", "be",
        "tr", "ar", "in", "pk", "br", "mx", "ru", "pl", "se", "no", "dk", "fi",
        "gr", "ro", "bg", "hu", "cz", "sk", "ie", "nz", "za", "jp", "kr", "cn",
    )
    private const val FUZZY_THRESHOLD = 0.80

    private fun buildFuzzySignature(raw: String): FuzzySignature {
        val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        val ascii = DIACRITICS_REGEX.replace(decomposed, "")
            .replace("&", " and ")
            .replace("+", " ")
        val cleaned = NON_ALNUM_REGEX.replace(ascii, " ").trim()
        val rawTokens = cleaned.split(Regex("\\s+")).filter { it.isNotEmpty() }

        val withoutQuality = rawTokens.filterNot { it in QUALITY_NOISE_TOKENS }
            .ifEmpty { rawTokens }
        val withoutConnectors = withoutQuality.filterNot { it in CONNECTOR_TOKENS }
            .ifEmpty { withoutQuality }

        val normalizedTokens = withoutConnectors.map(::singularizeToken)
        val region = normalizedTokens.firstOrNull()?.takeIf { it in REGION_PREFIXES }
        val canonical = normalizedTokens.joinToString(" ")
        return FuzzySignature(
            canonical = canonical,
            tokens = normalizedTokens,
            tokenSet = normalizedTokens.toSet(),
            regionPrefix = region,
        )
    }

    private fun singularizeToken(token: String): String {
        if (token.length <= 4) return token
        if (token.endsWith("ies") && token.length > 5) return token.dropLast(3) + "y"
        if (token.endsWith("s") && !token.endsWith("ss") && token != "news") return token.dropLast(1)
        return token
    }

    private fun regionsCompatible(a: FuzzySignature, b: FuzzySignature): Boolean {
        if (a.regionPrefix != null && b.regionPrefix != null && a.regionPrefix != b.regionPrefix) {
            return false
        }
        return true
    }

    private fun fuzzySimilarity(a: FuzzySignature, b: FuzzySignature): Double {
        if (a.canonical == b.canonical) return 1.0
        if (a.tokenSet == b.tokenSet) return 1.0

        val maxLen = maxOf(a.canonical.length, b.canonical.length)
        if (maxLen == 0) return 0.0
        val editSim = 1.0 - (levenshtein(a.canonical, b.canonical).toDouble() / maxLen.toDouble())

        val unionSize = (a.tokenSet union b.tokenSet).size
        val jaccard = if (unionSize == 0) 0.0 else (a.tokenSet intersect b.tokenSet).size.toDouble() / unionSize

        return maxOf(editSim, jaccard)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
