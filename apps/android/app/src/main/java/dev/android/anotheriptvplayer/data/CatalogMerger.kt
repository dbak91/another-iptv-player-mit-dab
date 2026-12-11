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
 * Categories are registered in round-robin position order (`#1` from each
 * playlist, then `#2` from each playlist, etc.) so no single provider pushes
 * the others' top categories to the bottom. Matching categories collapse into
 * the earliest matching bucket according to [CategoryMergeStrategy]:
 *  - [CategoryMergeStrategy.Exact]: strict exact match only (trimmed name,
 *    case-sensitive).
 *  - [CategoryMergeStrategy.Fuzzy]: normalizes separators/punctuation/quality
 *    tags and falls back to token/Levenshtein similarity (while preserving
 *    distinct leading country prefixes like "UK" vs "US").
 *
 * Items inside each merged category are also round-robin interleaved across
 * playlists (`P1#1, P2#1, P3#1, P1#2, ...`) while keeping each item's original
 * `playlistId` and `streamId` / `seriesId` intact for playback and detail lookup.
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
        val categoryTagsById: Map<String, String> = emptyMap(),
    )

    fun merge(
        slices: List<PlaylistCatalogSlice>,
        ungroupedLabel: String = "Other",
        strategy: CategoryMergeStrategy = CategoryMergeStrategy.Fuzzy,
    ): MergedCatalog {
        val liveAcc = CategoryAccumulator(type = "live", strategy = strategy)
        val vodAcc = CategoryAccumulator(type = "vod", strategy = strategy)
        val seriesAcc = CategoryAccumulator(type = "series", strategy = strategy)

        // Register categories round-robin by position (#1 of each playlist, then #2, etc.),
        // including distinct M3U group buckets in Live TV order.
        val liveCatsPerSlice = slices.map { slice ->
            if (slice.m3uChannels.isEmpty()) {
                slice.liveCategories
            } else {
                val m3uGroups = distinctM3uGroupCategories(slice.playlist.id, slice.m3uChannels, ungroupedLabel)
                slice.liveCategories + m3uGroups
            }
        }
        registerRoundRobin(liveAcc, liveCatsPerSlice)
        registerRoundRobin(vodAcc, slices.map { it.vodCategories })
        registerRoundRobin(seriesAcc, slices.map { it.seriesCategories })

        // Bucket Live streams (Xtream + M3U) per (mergedCategoryId, sliceIndex) so we can
        // round-robin interleave items inside each merged category.
        val livePerCatPerSlice = LinkedHashMap<String, Array<MutableList<LiveStreamWithCategory>>>()
        val m3uMap = LinkedHashMap<Int, M3uChannelEntity>()
        var nextM3uSyntheticId = -1

        slices.forEachIndexed { sliceIdx, slice ->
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
                val buckets = livePerCatPerSlice.getOrPut(mergedCatId) {
                    Array(slices.size) { ArrayList() }
                }
                buckets[sliceIdx].add(remapped)
            }

            for (ch in slice.m3uChannels) {
                val groupName = ch.groupTitle?.trim()?.takeIf { it.isNotBlank() } ?: ungroupedLabel
                val mergedCatId = liveAcc.resolveCategoryId(
                    playlistId = slice.playlist.id,
                    rawCategoryId = "m3u:$groupName",
                    fallbackName = groupName,
                )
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
                val buckets = livePerCatPerSlice.getOrPut(mergedCatId) {
                    Array(slices.size) { ArrayList() }
                }
                buckets[sliceIdx].add(wrapped)
            }
        }

        val liveCategories = liveAcc.buildCategories()
        val liveByCat = LinkedHashMap<String, List<LiveStreamWithCategory>>()
        val liveStreamsOut = ArrayList<LiveStreamWithCategory>()
        for (cat in liveCategories) {
            val perSlice = livePerCatPerSlice[cat.id] ?: continue
            val interleaved = interleaveBySlice(perSlice)
            liveByCat[cat.id] = interleaved
            liveStreamsOut.addAll(interleaved)
        }

        val vodPerCatPerSlice = LinkedHashMap<String, Array<MutableList<VodStreamWithCategory>>>()
        slices.forEachIndexed { sliceIdx, slice ->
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
                val buckets = vodPerCatPerSlice.getOrPut(mergedCatId) {
                    Array(slices.size) { ArrayList() }
                }
                buckets[sliceIdx].add(remapped)
            }
        }

        val vodCategories = vodAcc.buildCategories()
        val vodByCat = LinkedHashMap<String, List<VodStreamWithCategory>>()
        val vodStreamsOut = ArrayList<VodStreamWithCategory>()
        for (cat in vodCategories) {
            val perSlice = vodPerCatPerSlice[cat.id] ?: continue
            val interleaved = interleaveBySlice(perSlice)
            vodByCat[cat.id] = interleaved
            vodStreamsOut.addAll(interleaved)
        }

        val seriesPerCatPerSlice = LinkedHashMap<String, Array<MutableList<SeriesWithCategory>>>()
        slices.forEachIndexed { sliceIdx, slice ->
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
                val buckets = seriesPerCatPerSlice.getOrPut(mergedCatId) {
                    Array(slices.size) { ArrayList() }
                }
                buckets[sliceIdx].add(remapped)
            }
        }

        val seriesCategories = seriesAcc.buildCategories()
        val seriesByCat = LinkedHashMap<String, List<SeriesWithCategory>>()
        val seriesOut = ArrayList<SeriesWithCategory>()
        for (cat in seriesCategories) {
            val perSlice = seriesPerCatPerSlice[cat.id] ?: continue
            val interleaved = interleaveBySlice(perSlice)
            seriesByCat[cat.id] = interleaved
            seriesOut.addAll(interleaved)
        }

        val categoryTags = LinkedHashMap<String, String>().apply {
            putAll(liveAcc.buildCategoryTags())
            putAll(vodAcc.buildCategoryTags())
            putAll(seriesAcc.buildCategoryTags())
        }

        return MergedCatalog(
            liveCategories = liveCategories,
            vodCategories = vodCategories,
            seriesCategories = seriesCategories,
            liveStreams = liveStreamsOut,
            vodStreams = vodStreamsOut,
            seriesItems = seriesOut,
            liveByCategoryId = liveByCat,
            vodByCategoryId = vodByCat,
            seriesByCategoryId = seriesByCat,
            m3uBySyntheticId = m3uMap,
            categoryTagsById = categoryTags,
        )
    }

    data class MergedM3uCatalog(
        val channels: List<M3uChannelEntity>,
        val grouped: Map<String, List<M3uChannelEntity>>,
        val groupTagsByName: Map<String, String> = emptyMap(),
    )

    /**
     * Merges M3U-only playlists into round-robin interleaved group buckets
     * keyed by display name using the selected [CategoryMergeStrategy].
     */
    fun mergeM3uChannels(
        channelLists: List<List<M3uChannelEntity>>,
        ungroupedLabel: String = "Other",
        strategy: CategoryMergeStrategy = CategoryMergeStrategy.Fuzzy,
    ): Pair<List<M3uChannelEntity>, Map<String, List<M3uChannelEntity>>> =
        mergeM3uChannelsWithTags(channelLists, ungroupedLabel, strategy).let {
            it.channels to it.grouped
        }

    fun mergeM3uChannelsWithTags(
        channelLists: List<List<M3uChannelEntity>>,
        ungroupedLabel: String = "Other",
        strategy: CategoryMergeStrategy = CategoryMergeStrategy.Fuzzy,
    ): MergedM3uCatalog {
        if (channelLists.isEmpty()) {
            return MergedM3uCatalog(emptyList(), emptyMap(), emptyMap())
        }

        val acc = CategoryAccumulator(type = "m3u", strategy = strategy)
        val groupCatsPerList = channelLists.mapIndexed { idx, list ->
            val pid = list.firstOrNull()?.playlistId ?: "m3u_$idx"
            distinctM3uGroupCategories(pid, list, ungroupedLabel)
        }
        registerRoundRobin(acc, groupCatsPerList)

        val perGroupPerList = LinkedHashMap<String, Array<MutableList<M3uChannelEntity>>>()
        channelLists.forEachIndexed { listIdx, list ->
            for (ch in list) {
                val rawGroup = ch.groupTitle?.trim()?.takeIf { it.isNotEmpty() } ?: ungroupedLabel
                val mergedId = acc.resolveCategoryId(
                    playlistId = ch.playlistId,
                    rawCategoryId = "m3u:$rawGroup",
                    fallbackName = rawGroup,
                )
                val buckets = perGroupPerList.getOrPut(mergedId) {
                    Array(channelLists.size) { ArrayList() }
                }
                buckets[listIdx].add(ch)
            }
        }

        val allOut = ArrayList<M3uChannelEntity>()
        val groupedByDisplay = LinkedHashMap<String, List<M3uChannelEntity>>()
        val tagsById = acc.buildCategoryTags()
        val groupTagsByName = LinkedHashMap<String, String>()
        for (cat in acc.buildCategories()) {
            val perList = perGroupPerList[cat.id] ?: continue
            val interleaved = interleaveBySlice(perList)
            groupedByDisplay[cat.name] = interleaved
            tagsById[cat.id]?.let { groupTagsByName[cat.name] = it }
            allOut.addAll(interleaved)
        }
        return MergedM3uCatalog(
            channels = allOut,
            grouped = groupedByDisplay,
            groupTagsByName = groupTagsByName,
        )
    }

    private fun distinctM3uGroupCategories(
        playlistId: String,
        channels: List<M3uChannelEntity>,
        ungroupedLabel: String,
    ): List<CategoryEntity> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<CategoryEntity>()
        for (ch in channels) {
            val group = ch.groupTitle?.trim()?.takeIf { it.isNotEmpty() } ?: ungroupedLabel
            if (seen.add(group)) {
                out.add(
                    CategoryEntity(
                        id = "m3u:$group",
                        name = group,
                        type = "live",
                        sortIndex = out.size,
                        playlistId = playlistId,
                    ),
                )
            }
        }
        return out
    }

    private fun registerRoundRobin(
        acc: CategoryAccumulator,
        perSlice: List<List<CategoryEntity>>,
    ) {
        val maxCats = perSlice.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxCats) {
            perSlice.forEachIndexed { sliceIdx, cats ->
                if (i < cats.size) {
                    acc.registerCategory(cats[i], sliceIdx)
                }
            }
        }
    }

    private fun <T> interleaveBySlice(perSlice: Array<MutableList<T>>): List<T> {
        if (perSlice.size == 1) return perSlice[0]
        val total = perSlice.sumOf { it.size }
        val out = ArrayList<T>(total)
        val maxLen = perSlice.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perSlice) {
                if (i < list.size) out.add(list[i])
            }
        }
        return out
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
            val sliceIndices: MutableSet<Int> = LinkedHashSet(),
        )

        private val buckets = ArrayList<Bucket>()
        private val bucketIndexByKey = HashMap<String, Bucket>()
        private val bucketByMergedId = HashMap<String, Bucket>()
        private val displayByMergedId = HashMap<String, String>()
        private val sourceToMergedId = HashMap<Pair<String, String>, String>()

        fun registerCategory(cat: CategoryEntity, sliceIdx: Int = 0) {
            val mergedId = ensureCategory(cat.name, cat.playlistId, cat.id, sliceIdx)
            sourceToMergedId[cat.playlistId to cat.id] = mergedId
        }

        fun ensureCategory(
            rawName: String,
            sourcePlaylistId: String,
            sourceCatId: String,
            sliceIdx: Int = 0,
        ): String {
            val trimmed = rawName.trim()
            if (trimmed.isEmpty()) {
                val fallbackKey = "__unnamed__:$sourcePlaylistId:$sourceCatId"
                bucketIndexByKey[fallbackKey]?.let {
                    it.sliceIndices.add(sliceIdx)
                    return it.mergedId
                }
                return createBucket(key = fallbackKey, displayName = rawName, signature = null, sliceIdx = sliceIdx)
            }

            if (strategy == CategoryMergeStrategy.Exact) {
                bucketIndexByKey[trimmed]?.let {
                    it.sliceIndices.add(sliceIdx)
                    return it.mergedId
                }
                return createBucket(key = trimmed, displayName = trimmed, signature = null, sliceIdx = sliceIdx)
            }

            val sig = buildFuzzySignature(trimmed)
            // Fast O(1) lookup on sorted canonical normalized key
            // (so "Entertainment UK" and "UK Entertainment" hit the same bucket immediately).
            bucketIndexByKey[sig.sortedCanonical]?.let {
                it.sliceIndices.add(sliceIdx)
                return it.mergedId
            }

            // Stage 2: fuzzy similarity search against existing buckets.
            val match = findBestFuzzyMatch(sig)
            if (match != null) {
                match.sliceIndices.add(sliceIdx)
                return match.mergedId
            }

            return createBucket(key = sig.sortedCanonical, displayName = trimmed, signature = sig, sliceIdx = sliceIdx)
        }

        private fun createBucket(
            key: String,
            displayName: String,
            signature: FuzzySignature?,
            sliceIdx: Int,
        ): String {
            val mergedId = "merged:$type:$key"
            val bucket = Bucket(
                mergedId = mergedId,
                displayName = displayName,
                key = key,
                fuzzySignature = signature,
            ).apply { sliceIndices.add(sliceIdx) }
            buckets.add(bucket)
            bucketIndexByKey[key] = bucket
            bucketByMergedId[mergedId] = bucket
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

        fun buildCategoryTags(): Map<String, String> =
            buckets.associate { bucket ->
                bucket.mergedId to bucket.sliceIndices.sorted().joinToString(" ") { "#${it + 1}" }
            }
    }

    private data class FuzzySignature(
        val canonical: String,
        val sortedCanonical: String,
        val tokens: List<String>,
        val tokenSet: Set<String>,
        val regionTokens: Set<String>,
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
        val regions = normalizedTokens.filter { it in REGION_PREFIXES }.toSet()
        val canonical = normalizedTokens.joinToString(" ")
        val sortedCanonical = normalizedTokens.sorted().joinToString(" ")
        return FuzzySignature(
            canonical = canonical,
            sortedCanonical = sortedCanonical,
            tokens = normalizedTokens,
            tokenSet = normalizedTokens.toSet(),
            regionTokens = regions,
        )
    }

    private fun singularizeToken(token: String): String {
        if (token.length <= 4) return token
        if (token.endsWith("ies") && token.length > 5) return token.dropLast(3) + "y"
        if (token.endsWith("s") && !token.endsWith("ss") && token != "news") return token.dropLast(1)
        return token
    }

    private fun regionsCompatible(a: FuzzySignature, b: FuzzySignature): Boolean {
        if (a.regionTokens.isNotEmpty() && b.regionTokens.isNotEmpty() && a.regionTokens != b.regionTokens) {
            return false
        }
        return true
    }

    private fun fuzzySimilarity(a: FuzzySignature, b: FuzzySignature): Double {
        if (a.sortedCanonical == b.sortedCanonical) return 1.0
        if (a.tokenSet == b.tokenSet) return 1.0

        val maxLen = maxOf(a.canonical.length, b.canonical.length)
        if (maxLen == 0) return 0.0
        val directEditSim = 1.0 - (levenshtein(a.canonical, b.canonical).toDouble() / maxLen.toDouble())
        val sortedMaxLen = maxOf(a.sortedCanonical.length, b.sortedCanonical.length)
        val sortedEditSim = 1.0 - (levenshtein(a.sortedCanonical, b.sortedCanonical).toDouble() / sortedMaxLen.toDouble())

        val unionSize = (a.tokenSet union b.tokenSet).size
        val jaccard = if (unionSize == 0) 0.0 else (a.tokenSet intersect b.tokenSet).size.toDouble() / unionSize

        return maxOf(directEditSim, sortedEditSim, jaccard)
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
