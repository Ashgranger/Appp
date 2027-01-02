package com.fevro.browser.engine

import com.fevro.browser.data.NewsFeedSourceEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

enum class NewsCategory(
    val label: String,
    val primaryFeedUrl: String,
    val fallbackFeedUrl: String,
    val defaultSourceName: String
) {
    TOP_STORIES(
        label = "Top Stories",
        primaryFeedUrl = "https://feeds.bbci.co.uk/news/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC News"
    ),
    TECH(
        label = "Tech",
        primaryFeedUrl = "https://feeds.bbci.co.uk/news/technology/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss/headlines/section/topic/TECHNOLOGY?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC Tech"
    ),
    WORLD(
        label = "World",
        primaryFeedUrl = "https://feeds.bbci.co.uk/news/world/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss/headlines/section/topic/WORLD?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC World"
    ),
    BUSINESS(
        label = "Business",
        primaryFeedUrl = "https://feeds.bbci.co.uk/news/business/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss/headlines/section/topic/BUSINESS?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC Business"
    ),
    SCIENCE(
        label = "Science",
        primaryFeedUrl = "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss/headlines/section/topic/SCIENCE?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC Science"
    ),
    SPORTS(
        label = "Sports",
        primaryFeedUrl = "https://feeds.bbci.co.uk/sport/rss.xml",
        fallbackFeedUrl = "https://news.google.com/rss/headlines/section/topic/SPORTS?hl=en-US&gl=US&ceid=US:en",
        defaultSourceName = "BBC Sport"
    ),
    CUSTOM(
        label = "My Feeds",
        primaryFeedUrl = "",
        fallbackFeedUrl = "",
        defaultSourceName = "Custom Feed"
    );

    companion object {
        fun fromNameOrDefault(raw: String?): NewsCategory {
            return raw?.let { runCatching { valueOf(it) }.getOrNull() } ?: TOP_STORIES
        }
    }
}

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val url: String,
    val source: String,
    val imageUrl: String?,
    val publishedAtMillis: Long,
    val category: NewsCategory
)

data class ProbedFeedInfo(
    val normalizedUrl: String,
    val detectedTitle: String,
    val articleCount: Int,
    val sampleHeadline: String
)

data class NewsFetchBatchResult(
    val articles: List<NewsArticle>,
    val sourceArticleCounts: Map<String, Int> = emptyMap()
)

data class LocalNewsEdition(
    val countryCode: String,
    val languageCode: String,
    val hl: String,
    val gl: String,
    val ceid: String
) {
    fun feedUrlFor(category: NewsCategory): String {
        val topic = when (category) {
            NewsCategory.TOP_STORIES -> null
            NewsCategory.TECH -> "TECHNOLOGY"
            NewsCategory.WORLD -> "WORLD"
            NewsCategory.BUSINESS -> "BUSINESS"
            NewsCategory.SCIENCE -> "SCIENCE"
            NewsCategory.SPORTS -> "SPORTS"
            NewsCategory.CUSTOM -> return ""
        }
        return if (topic == null) {
            "https://news.google.com/rss?hl=$hl&gl=$gl&ceid=$ceid"
        } else {
            "https://news.google.com/rss/headlines/section/topic/$topic?hl=$hl&gl=$gl&ceid=$ceid"
        }
    }
}

/**
 * Fetches real, live news headlines via public zero-key RSS 2.0 & Atom 1.0 feeds
 * with SSRF-protected HTTPS networking, XXE-hardened XML parsing, per-source caching,
 * and muted source/keyword filtering.
 */
class NewsFeedService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(SecureDnsResolver.PublicOnlyDns)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .cookieJar(CookieJar.NO_COOKIES)
        .connectTimeout(5000, TimeUnit.MILLISECONDS)
        .readTimeout(6000, TimeUnit.MILLISECONDS)
        .callTimeout(9000, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) {
    private data class CachedFeed(
        val fetchedAtMillis: Long,
        val articles: List<NewsArticle>
    )

    private val urlCache = ConcurrentHashMap<String, CachedFeed>()

    fun clearCache() {
        urlCache.clear()
    }

    /**
     * Legacy convenience overload used by existing callers/tests.
     */
    suspend fun fetchArticles(
        category: NewsCategory,
        forceRefresh: Boolean = false,
        maxItems: Int = 18
    ): Result<List<NewsArticle>> {
        return fetchArticlesForSources(
            category = category,
            enabledSources = emptyList(),
            mutedSources = emptySet(),
            mutedKeywords = emptySet(),
            forceRefresh = forceRefresh,
            maxItems = maxItems
        ).map { it.articles }
    }

    suspend fun fetchArticlesForSources(
        category: NewsCategory,
        enabledSources: List<NewsFeedSourceEntity>,
        mutedSources: Set<String> = emptySet(),
        mutedKeywords: Set<String> = emptySet(),
        forceRefresh: Boolean = false,
        maxItems: Int = 24,
        localCountryHint: String? = null
    ): Result<NewsFetchBatchResult> = withContext(Dispatchers.IO) {
        val matchingSources = enabledSources.filter { it.isEnabled && it.categoryName == category.name }
        if (category == NewsCategory.CUSTOM && matchingSources.isEmpty()) {
            return@withContext Result.success(NewsFetchBatchResult(emptyList()))
        }

        val now = System.currentTimeMillis()
        val countsBySourceId = ConcurrentHashMap<String, Int>()
        val isChinaEdition = com.fevro.browser.data.RegionDetector.isChinaMainland
        val useLocalIntlBlend = category != NewsCategory.CUSTOM &&
            !isChinaEdition &&
            (matchingSources.isEmpty() || matchingSources.any { it.isBuiltIn })

        if (useLocalIntlBlend) {
            val edition = resolveLocalEdition(countryHint = localCountryHint)
            val localFeedUrl = edition.feedUrlFor(category)
            val internationalFeedUrl = when (category) {
                NewsCategory.TOP_STORIES -> NewsCategory.WORLD.primaryFeedUrl
                else -> category.primaryFeedUrl
            }
            val internationalSourceName = when (category) {
                NewsCategory.TOP_STORIES -> NewsCategory.WORLD.defaultSourceName
                else -> category.defaultSourceName
            }
            val extraSources = matchingSources
                .filter { source ->
                    source.feedUrl != localFeedUrl && source.feedUrl != internationalFeedUrl
                }
                .take(4)

            val (localItems, internationalItems, extraItems) = coroutineScope {
                val localDeferred = async {
                    if (localFeedUrl.isNotBlank()) {
                        fetchCachedFromUrl(
                            feedUrl = localFeedUrl,
                            category = category,
                            defaultSource = "Local News",
                            maxItems = 18,
                            forceRefresh = forceRefresh,
                            now = now
                        )
                    } else emptyList()
                }
                val intlDeferred = async {
                    if (internationalFeedUrl.isNotBlank()) {
                        fetchCachedFromUrl(
                            feedUrl = internationalFeedUrl,
                            category = category,
                            defaultSource = internationalSourceName,
                            maxItems = 12,
                            forceRefresh = forceRefresh,
                            now = now
                        )
                    } else emptyList()
                }
                val extraDeferred = extraSources.map { source ->
                    async {
                        val items = fetchCachedFromUrl(
                            feedUrl = source.feedUrl,
                            category = category,
                            defaultSource = source.name,
                            maxItems = 8,
                            forceRefresh = forceRefresh,
                            now = now
                        )
                        countsBySourceId[source.id] = items.size
                        items
                    }
                }
                Triple(localDeferred.await(), intlDeferred.await(), extraDeferred.awaitAll().flatten())
            }

            // Record count back to matching built-in sources that share the same URL
            matchingSources.forEach { src ->
                when (src.feedUrl) {
                    localFeedUrl -> countsBySourceId[src.id] = localItems.size
                    internationalFeedUrl -> countsBySourceId[src.id] = internationalItems.size
                }
            }

            val blendedRaw = blendLocalAndInternational(
                localArticles = filterOnly(localItems, mutedSources, mutedKeywords),
                internationalArticles = filterOnly(internationalItems + extraItems, mutedSources, mutedKeywords),
                maxItems = maxItems
            )
            if (blendedRaw.isNotEmpty()) {
                return@withContext Result.success(
                    NewsFetchBatchResult(
                        articles = blendedRaw,
                        sourceArticleCounts = countsBySourceId.toMap()
                    )
                )
            }
        }

        val collected = mutableListOf<NewsArticle>()

        if (matchingSources.isNotEmpty()) {
            val perFeedLimit = (maxItems / matchingSources.size.coerceAtLeast(1)).coerceIn(8, 16)
            val fetchedLists = coroutineScope {
                matchingSources.take(8).map { source ->
                    async {
                        val items = fetchCachedFromUrl(
                            feedUrl = source.feedUrl,
                            category = category,
                            defaultSource = source.name,
                            maxItems = perFeedLimit,
                            forceRefresh = forceRefresh,
                            now = now
                        )
                        countsBySourceId[source.id] = items.size
                        items
                    }
                }.awaitAll()
            }
            fetchedLists.forEach { collected.addAll(it) }
        }

        // Fallback to category's built-in feeds when no configured sources succeeded (for non-CUSTOM categories)
        if (collected.isEmpty() && category != NewsCategory.CUSTOM) {
            if (category.primaryFeedUrl.isNotBlank()) {
                collected.addAll(
                    fetchCachedFromUrl(
                        feedUrl = category.primaryFeedUrl,
                        category = category,
                        defaultSource = category.defaultSourceName,
                        maxItems = maxItems,
                        forceRefresh = forceRefresh,
                        now = now
                    )
                )
            }
            if (collected.isEmpty() && category.fallbackFeedUrl.isNotBlank()) {
                collected.addAll(
                    fetchCachedFromUrl(
                        feedUrl = category.fallbackFeedUrl,
                        category = category,
                        defaultSource = "Google News",
                        maxItems = maxItems,
                        forceRefresh = forceRefresh,
                        now = now
                    )
                )
            }
        }

        if (collected.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException(
                    if (matchingSources.isEmpty() && category != NewsCategory.CUSTOM) {
                        "No active news sources enabled for ${category.label}."
                    } else {
                        "Unable to load news headlines right now."
                    }
                )
            )
        }

        val filtered = filterAndMergeArticles(
            rawArticles = collected,
            mutedSources = mutedSources,
            mutedKeywords = mutedKeywords,
            maxItems = maxItems
        )
        Result.success(
            NewsFetchBatchResult(
                articles = filtered,
                sourceArticleCounts = countsBySourceId.toMap()
            )
        )
    }

    /**
     * Probes a candidate public RSS/Atom URL to verify it is reachable and contains valid feed items.
     */
    suspend fun probeFeed(rawUrl: String): Result<ProbedFeedInfo> = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        val normalized = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.contains("://") -> return@withContext Result.failure(
                IllegalArgumentException("Only public HTTPS RSS or Atom feed URLs are supported.")
            )
            trimmed.isBlank() -> return@withContext Result.failure(
                IllegalArgumentException("Enter an RSS or Atom feed URL.")
            )
            else -> "https://$trimmed"
        }
        if (!SecureDnsResolver.isPublicRemoteHttpsUrl(normalized)) {
            return@withContext Result.failure(
                IllegalArgumentException("Feed URL must be a valid public HTTPS address.")
            )
        }

        val xml = downloadFeedXml(normalized)
            ?: return@withContext Result.failure(
                IllegalStateException("Could not fetch feed from $normalized. Check the URL and internet connection.")
            )
        val detectedTitle = extractFeedTitle(xml)
        val articles = parseRssXml(
            rawXml = xml,
            category = NewsCategory.CUSTOM,
            defaultSource = detectedTitle.ifBlank { SwiftShieldEngine.normalizeHost(normalized).ifBlank { "Custom Feed" } },
            maxItems = 12
        )
        if (articles.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No RSS or Atom articles found at that URL.")
            )
        }
        urlCache[normalized] = CachedFeed(System.currentTimeMillis(), articles)
        Result.success(
            ProbedFeedInfo(
                normalizedUrl = normalized,
                detectedTitle = detectedTitle.ifBlank { SwiftShieldEngine.normalizeHost(normalized) },
                articleCount = articles.size,
                sampleHeadline = articles.first().title
            )
        )
    }

    private fun fetchCachedFromUrl(
        feedUrl: String,
        category: NewsCategory,
        defaultSource: String,
        maxItems: Int,
        forceRefresh: Boolean,
        now: Long
    ): List<NewsArticle> {
        if (!forceRefresh) {
            val cached = urlCache[feedUrl]
            if (cached != null && (now - cached.fetchedAtMillis) < CACHE_TTL_MS && cached.articles.isNotEmpty()) {
                return cached.articles.map {
                    if (it.category == category) it else it.copy(id = "${category.name}_${it.url}", category = category)
                }.take(maxItems)
            }
        }
        val fresh = fetchFromUrl(feedUrl, category, defaultSource, maxItems)
        if (fresh.isNotEmpty()) {
            urlCache[feedUrl] = CachedFeed(now, fresh)
            return fresh
        }
        val stale = urlCache[feedUrl]?.articles
        if (!stale.isNullOrEmpty()) {
            return stale.map {
                if (it.category == category) it else it.copy(id = "${category.name}_${it.url}", category = category)
            }.take(maxItems)
        }
        return emptyList()
    }

    private fun fetchFromUrl(
        feedUrl: String,
        category: NewsCategory,
        defaultSource: String,
        maxItems: Int
    ): List<NewsArticle> {
        val xml = downloadFeedXml(feedUrl) ?: return emptyList()
        return parseRssXml(xml, category, defaultSource, maxItems)
    }

    private fun downloadFeedXml(feedUrl: String): String? {
        var currentUrl = feedUrl
        return runCatching {
            for (hop in 0..MAX_REDIRECT_HOPS) {
                if (!SecureDnsResolver.isPublicRemoteHttpsUrl(currentUrl)) return@runCatching null
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .get()
                    .build()

                val response = client.newCall(request).execute()
                val code = response.code
                val isRedirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308
                if (isRedirect) {
                    val location = response.header("Location")
                    val nextUrl = if (!location.isNullOrBlank()) response.request.url.resolve(location)?.toString() else null
                    response.close()
                    if (nextUrl.isNullOrBlank() || !SecureDnsResolver.isPublicRemoteHttpsUrl(nextUrl)) {
                        return@runCatching null
                    }
                    currentUrl = nextUrl
                    continue
                }
                response.use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    return@runCatching readUtf8Bounded(resp.body, MAX_FEED_BYTES).takeIf { it.isNotBlank() }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        private const val CACHE_TTL_MS = 5L * 60L * 1000L
        private const val MAX_FEED_BYTES = 1024 * 1024 // 1 MB hard cap on RSS/Atom XML responses
        private const val MAX_REDIRECT_HOPS = 5

        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val IMG_SRC_REGEX = Regex("""<img[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
        private val XML_DANGEROUS_DECL_REGEX = Regex("""<!\s*(?:DOCTYPE|ENTITY)\b""", RegexOption.IGNORE_CASE)
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9a-fA-F]+);")

        fun filterAndMergeArticles(
            rawArticles: List<NewsArticle>,
            mutedSources: Set<String>,
            mutedKeywords: Set<String>,
            maxItems: Int = 24
        ): List<NewsArticle> {
            val normalizedMutedSources = mutedSources.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            val normalizedMutedKeywords = mutedKeywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            val seenUrls = HashSet<String>()
            val seenTitles = HashSet<String>()

            return rawArticles
                .asSequence()
                .filter { article ->
                    val srcLower = article.source.trim().lowercase()
                    val mutedBySource = normalizedMutedSources.any { muted ->
                        srcLower == muted || srcLower.contains(muted)
                    }
                    if (mutedBySource) return@filter false

                    if (normalizedMutedKeywords.isNotEmpty()) {
                        val haystack = "${article.title} ${article.summary}".lowercase()
                        if (normalizedMutedKeywords.any { kw -> haystack.contains(kw) }) {
                            return@filter false
                        }
                    }

                    val titleKey = article.title.trim().lowercase()
                    seenUrls.add(article.url) && seenTitles.add(titleKey)
                }
                .sortedByDescending { it.publishedAtMillis }
                .take(maxItems)
                .toList()
        }

        fun resolveLocalEdition(
            countryHint: String? = null,
            locale: Locale = Locale.getDefault()
        ): LocalNewsEdition {
            val cleanHint = countryHint?.trim()?.uppercase(Locale.US)?.takeIf {
                it.length == 2 && it.all { ch -> ch in 'A'..'Z' } && it != "ZZ" && it != "CN"
            }
            val localeCountry = locale.country?.trim()?.uppercase(Locale.US)?.takeIf {
                it.length == 2 && it.all { ch -> ch in 'A'..'Z' } && it != "ZZ" && it != "CN"
            }
            val gl = cleanHint ?: localeCountry ?: "US"
            val rawLang = locale.language?.trim()?.lowercase(Locale.US)?.takeIf {
                it.length == 2 && it.all { ch -> ch in 'a'..'z' }
            } ?: "en"
            val lang = if (rawLang == "zh") "en" else rawLang
            val hl = "$lang-$gl"
            val ceid = "$gl:$lang"
            return LocalNewsEdition(
                countryCode = gl,
                languageCode = lang,
                hl = hl,
                gl = gl,
                ceid = ceid
            )
        }

        private fun filterOnly(
            rawArticles: List<NewsArticle>,
            mutedSources: Set<String>,
            mutedKeywords: Set<String>
        ): List<NewsArticle> {
            val normalizedMutedSources = mutedSources.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            val normalizedMutedKeywords = mutedKeywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            return rawArticles.filter { article ->
                val srcLower = article.source.trim().lowercase()
                val mutedBySource = normalizedMutedSources.any { muted ->
                    srcLower == muted || srcLower.contains(muted)
                }
                if (mutedBySource) return@filter false
                if (normalizedMutedKeywords.isNotEmpty()) {
                    val haystack = "${article.title} ${article.summary}".lowercase()
                    if (normalizedMutedKeywords.any { kw -> haystack.contains(kw) }) return@filter false
                }
                true
            }.sortedByDescending { it.publishedAtMillis }
        }

        /**
         * Interleaves roughly 2/3 local stories with 1/3 international stories, deduplicating by
         * URL and normalized title. Promotes the first story with a thumbnail image to index 0
         * (preferring local first) so the Magazine lead card always renders visually rich.
         */
        fun blendLocalAndInternational(
            localArticles: List<NewsArticle>,
            internationalArticles: List<NewsArticle>,
            maxItems: Int = 24
        ): List<NewsArticle> {
            if (maxItems <= 0) return emptyList()
            val seenUrls = HashSet<String>()
            val seenTitles = HashSet<String>()
            val dedupLocal = localArticles.filter {
                val key = it.title.trim().lowercase()
                seenUrls.add(it.url) && seenTitles.add(key)
            }
            val dedupIntl = internationalArticles.filter {
                val key = it.title.trim().lowercase()
                seenUrls.add(it.url) && seenTitles.add(key)
            }

            val merged = ArrayList<NewsArticle>(maxItems)
            var li = 0
            var ii = 0
            while (merged.size < maxItems && (li < dedupLocal.size || ii < dedupIntl.size)) {
                repeat(2) {
                    if (merged.size < maxItems && li < dedupLocal.size) {
                        merged.add(dedupLocal[li++])
                    }
                }
                if (merged.size < maxItems && ii < dedupIntl.size) {
                    merged.add(dedupIntl[ii++])
                }
            }

            // Ensure Magazine hero lead story has a thumbnail when available (local preferred)
            if (merged.isNotEmpty() && merged[0].imageUrl.isNullOrBlank()) {
                val localWithImg = merged.indexOfFirst { !it.imageUrl.isNullOrBlank() && it in dedupLocal }
                val promoteIdx = if (localWithImg >= 0) localWithImg else merged.indexOfFirst { !it.imageUrl.isNullOrBlank() }
                if (promoteIdx > 0) {
                    val hero = merged.removeAt(promoteIdx)
                    merged.add(0, hero)
                }
            }
            return merged
        }

        private fun readUtf8Bounded(body: ResponseBody?, maxBytes: Int): String {
            val stream = body?.byteStream() ?: return ""
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                val allowed = (maxBytes - total).coerceAtMost(n)
                if (allowed > 0) {
                    out.write(buf, 0, allowed)
                    total += allowed
                }
                if (total >= maxBytes) break
            }
            return out.toString(Charsets.UTF_8.name())
        }

        private fun parseSecureXmlDocument(rawXml: String): Document? {
            val trimmed = rawXml.trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty() || !trimmed.startsWith("<")) return null
            if (XML_DANGEROUS_DECL_REGEX.containsMatchIn(trimmed)) return null
            return runCatching {
                val factory = DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                    runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
                    runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                    runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                    runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                    isExpandEntityReferences = false
                }
                val builder = factory.newDocumentBuilder().apply {
                    setEntityResolver { _, _ -> InputSource(StringReader("")) }
                }
                builder.parse(InputSource(StringReader(trimmed)))
            }.getOrNull()
        }

        fun extractFeedTitle(rawXml: String): String {
            val doc = parseSecureXmlDocument(rawXml) ?: return ""
            val channels = doc.getElementsByTagName("channel")
            if (channels.length > 0) {
                val channelEl = channels.item(0) as? Element
                val title = channelEl?.directChildText("title")?.trim().orEmpty()
                if (title.isNotBlank()) return unescapeBasicHtml(title).take(60)
            }
            val root = doc.documentElement
            val atomTitle = root?.directChildText("title")?.trim().orEmpty()
            return unescapeBasicHtml(atomTitle).take(60)
        }

        fun parseRssXml(
            rawXml: String,
            category: NewsCategory,
            defaultSource: String = category.defaultSourceName,
            maxItems: Int = 18
        ): List<NewsArticle> {
            val doc = parseSecureXmlDocument(rawXml) ?: return emptyList()
            val rssItems = doc.getElementsByTagName("item")
            if (rssItems.length > 0) {
                return parseRssItems(rssItems, category, defaultSource, maxItems)
            }
            val atomEntries = doc.getElementsByTagName("entry")
            if (atomEntries.length > 0) {
                return parseAtomEntries(atomEntries, category, defaultSource, maxItems)
            }
            return emptyList()
        }

        private fun parseRssItems(
            items: org.w3c.dom.NodeList,
            category: NewsCategory,
            defaultSource: String,
            maxItems: Int
        ): List<NewsArticle> {
            val results = mutableListOf<NewsArticle>()
            val seenUrls = HashSet<String>()

            for (i in 0 until items.length) {
                if (results.size >= maxItems) break
                val node = items.item(i) as? Element ?: continue

                val rawTitle = node.firstChildText("title").orEmpty().trim()
                val link = node.firstChildText("link").orEmpty().trim()
                if (rawTitle.isBlank() || (!link.startsWith("http://") && !link.startsWith("https://"))) {
                    continue
                }
                if (!seenUrls.add(link)) continue

                val rawDesc = node.firstChildText("description")
                    ?: node.firstChildText("content:encoded")
                    ?: ""
                val cleanSummary = stripHtml(rawDesc)
                val explicitSource = node.firstChildText("source")?.trim().orEmpty()

                val (cleanTitle, parsedSource) = extractTitleAndSource(rawTitle, explicitSource, defaultSource)
                val imageUrl = extractImageUrl(node, rawDesc)
                val pubDateStr = (node.firstChildText("pubDate") ?: node.firstChildText("dc:date")).orEmpty().trim()
                val pubMillis = parseRssDate(pubDateStr)

                results.add(
                    NewsArticle(
                        id = "${category.name}_$link",
                        title = cleanTitle,
                        summary = if (cleanSummary.equals(cleanTitle, ignoreCase = true)) "" else cleanSummary,
                        url = link,
                        source = parsedSource,
                        imageUrl = imageUrl,
                        publishedAtMillis = pubMillis,
                        category = category
                    )
                )
            }
            return results
        }

        private fun parseAtomEntries(
            entries: org.w3c.dom.NodeList,
            category: NewsCategory,
            defaultSource: String,
            maxItems: Int
        ): List<NewsArticle> {
            val results = mutableListOf<NewsArticle>()
            val seenUrls = HashSet<String>()

            for (i in 0 until entries.length) {
                if (results.size >= maxItems) break
                val node = entries.item(i) as? Element ?: continue

                val rawTitle = node.firstChildText("title").orEmpty().trim()
                val link = extractAtomLink(node)
                if (rawTitle.isBlank() || (!link.startsWith("http://") && !link.startsWith("https://"))) {
                    continue
                }
                if (!seenUrls.add(link)) continue

                val rawBody = node.firstChildText("summary")
                    ?: node.firstChildText("content")
                    ?: ""
                val cleanSummary = stripHtml(rawBody)
                val (cleanTitle, parsedSource) = extractTitleAndSource(rawTitle, "", defaultSource)
                val imageUrl = extractImageUrl(node, rawBody)
                val dateStr = (node.firstChildText("published") ?: node.firstChildText("updated")).orEmpty().trim()
                val pubMillis = parseRssDate(dateStr)

                results.add(
                    NewsArticle(
                        id = "${category.name}_$link",
                        title = cleanTitle,
                        summary = if (cleanSummary.equals(cleanTitle, ignoreCase = true)) "" else cleanSummary,
                        url = link,
                        source = parsedSource,
                        imageUrl = imageUrl,
                        publishedAtMillis = pubMillis,
                        category = category
                    )
                )
            }
            return results
        }

        private fun extractAtomLink(entry: Element): String {
            val links = entry.getElementsByTagName("link")
            var fallback = ""
            for (i in 0 until links.length) {
                val el = links.item(i) as? Element ?: continue
                val href = el.getAttribute("href").trim().ifBlank { el.textContent.orEmpty().trim() }
                if (!href.startsWith("http://") && !href.startsWith("https://")) continue
                val rel = el.getAttribute("rel").lowercase()
                if (rel.isBlank() || rel == "alternate") return href
                if (fallback.isBlank()) fallback = href
            }
            return fallback
        }

        private fun Element.directChildText(tagName: String): String? {
            val children = childNodes
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                if (el.localName.equals(tagName, ignoreCase = true) || el.tagName.equals(tagName, ignoreCase = true)) {
                    return el.textContent
                }
            }
            return null
        }

        private fun Element.firstChildText(tagName: String): String? {
            val list = getElementsByTagName(tagName)
            if (list.length == 0) return null
            return list.item(0)?.textContent
        }

        private fun sanitizePublicHttpsImageUrl(rawUrl: String?): String? {
            val trimmed = rawUrl?.trim().orEmpty()
            if (trimmed.isBlank()) return null
            val upgraded = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
                else -> return null
            }
            return upgraded.takeIf { SecureDnsResolver.isPublicRemoteHttpsUrl(it) }
        }

        private fun extractImageUrl(item: Element, rawDescription: String): String? {
            // 1. <media:thumbnail url="..." /> or <media:content url="..." />
            val mediaTags = listOf("media:thumbnail", "thumbnail", "media:content", "content")
            for (tag in mediaTags) {
                val nodes = item.getElementsByTagName(tag)
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as? Element ?: continue
                    val safeUrl = sanitizePublicHttpsImageUrl(el.getAttribute("url"))
                    if (safeUrl != null) {
                        return safeUrl
                            .replace("/240/", "/800/")
                            .replace("/320/", "/800/")
                    }
                }
            }
            // 2. <enclosure url="..." type="image/..." />
            val enclosures = item.getElementsByTagName("enclosure")
            for (i in 0 until enclosures.length) {
                val el = enclosures.item(i) as? Element ?: continue
                val type = el.getAttribute("type").lowercase()
                if (type.isBlank() || type.startsWith("image/")) {
                    val safeUrl = sanitizePublicHttpsImageUrl(el.getAttribute("url"))
                    if (safeUrl != null) return safeUrl
                }
            }
            // 3. Inline <img src="..."> inside description or content
            val imgMatch = IMG_SRC_REGEX.find(rawDescription)
            return sanitizePublicHttpsImageUrl(imgMatch?.groupValues?.getOrNull(1))
        }

        private fun extractTitleAndSource(
            rawTitle: String,
            explicitSource: String,
            defaultSource: String
        ): Pair<String, String> {
            val unescaped = unescapeBasicHtml(rawTitle).trim()
            if (explicitSource.isNotBlank()) {
                val suffix = " - $explicitSource"
                val cleaned = if (unescaped.endsWith(suffix, ignoreCase = true)) {
                    unescaped.dropLast(suffix.length).trim()
                } else {
                    unescaped
                }
                return cleaned to explicitSource
            }
            return unescaped to defaultSource
        }

        private fun stripHtml(html: String): String {
            if (html.isBlank()) return ""
            val noTags = HTML_TAG_REGEX.replace(html, " ")
            return unescapeBasicHtml(noTags)
                .replace(WHITESPACE_REGEX, " ")
                .trim()
                .take(220)
        }

        private fun unescapeBasicHtml(text: String): String {
            val named = text
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
            return NUMERIC_ENTITY_REGEX.replace(named) { match ->
                val token = match.groupValues[1]
                val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                    token.substring(1).toIntOrNull(16)
                } else {
                    token.toIntOrNull(10)
                }
                if (codePoint != null && Character.isValidCodePoint(codePoint) && codePoint >= 0x20) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
        }

        fun parseRssDate(dateStr: String): Long {
            if (dateStr.isBlank()) return 0L
            val normalized = dateStr.trim()
            // Normalize ISO-8601 timezone offset like +00:00 or -04:00 to +0000 for SimpleDateFormat compatibility
            val isoNormalized = Regex("([+-]\\d{2}):(\\d{2})$").replace(normalized, "$1$2")
            val patterns = listOf(
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "dd MMM yyyy HH:mm:ss Z",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ss.SSSZ"
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    val sdf = SimpleDateFormat(pattern, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("GMT")
                    sdf.parse(isoNormalized)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return 0L
        }

        fun formatRelativeTime(publishedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
            if (publishedAtMillis <= 0L) return "Latest"
            val diffMinutes = ((nowMillis - publishedAtMillis).coerceAtLeast(0L)) / 60_000L
            return when {
                diffMinutes < 2L -> "Just now"
                diffMinutes < 60L -> "${diffMinutes}m ago"
                diffMinutes < 24L * 60L -> "${diffMinutes / 60L}h ago"
                diffMinutes < 48L * 60L -> "Yesterday"
                else -> "${diffMinutes / (24L * 60L)}d ago"
            }
        }
    }
}
