package com.foxybook.app.data.api

import android.util.Xml
import com.foxybook.app.core.models.CatalogPresetType
import com.foxybook.app.core.network.OkHttpClientProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser

class OpdsDiscoveryAndGenericTest {

    private val parser = OpdsParser(
        baseUrlProvider = { "https://example.org" },
        fetchFn = { error("no network in unit tests") }
    )

    @Before
    fun setUp() {
        mockkStatic(Xml::class)
        every { Xml.newPullParser() } answers { KXmlParser() }
    }

    @After
    fun tearDown() {
        unmockkStatic(Xml::class)
    }

    @Test
    fun `generic opds parses uuid books calibre links and mime types`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Calibre Library</title>
              <link rel="next" href="page/2?q=test"/>
              <entry>
                <id>urn:uuid:1111-2222-3333</id>
                <title>Dune</title>
                <author><name>Frank Herbert</name></author>
                <summary>Classic sci-fi novel.</summary>
                <category label="Sci-Fi"/>
                <link rel="http://opds-spec.org/image" href="/opds/cover/42.jpg"/>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/opds/download/42/EPUB/"/>
                <link rel="http://opds-spec.org/acquisition/open-access" type="application/fb2+zip" href="/opds/download/42/FB2/"/>
              </entry>
            </feed>
        """.trimIndent()

        val page = parser.parseGenericPage(
            xml = xml,
            feedUrl = "http://192.168.1.10:8080/opds/new",
            catalogId = "cat-1",
            limit = 50
        )

        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertTrue(book.id > 0)
        assertEquals("Dune", book.title)
        assertEquals("Frank Herbert", book.author)
        assertEquals("http://192.168.1.10:8080/opds/cover/42.jpg", book.coverUrl)
        assertEquals("http://192.168.1.10:8080/opds/page/2?q=test", page.nextUrl)
        assertTrue(book.formats.containsAll(listOf("epub", "fb2")))
        assertEquals("http://192.168.1.10:8080/opds/download/42/EPUB/", book.downloadLinks["epub"])
        assertEquals("http://192.168.1.10:8080/opds/download/42/FB2/", book.downloadLinks["fb2"])
    }

    @Test
    fun `resolveUrl handles OpenSearch braces cleanly`() {
        val resolved = parser.resolveUrl(
            href = "/opds/search?q={searchTerms}",
            feedUrl = "http://192.168.1.5:8080/opds/index.xml"
        )
        assertEquals("http://192.168.1.5:8080/opds/search?q={searchTerms}", resolved)
    }

    @Test
    fun `discovery resolves HTML link OpenSearch descriptor and capabilities`() = runBlocking {
        val responses = mapOf(
            "https://books.example/library" to OkHttpClientProvider.ProbeResult(
                statusCode = 200,
                finalUrl = "https://books.example/library",
                contentType = "text/html",
                body = """
                    <html><head>
                      <link rel="related" type="application/atom+xml;profile=opds-catalog" href="/feeds/opds"/>
                    </head><body>Hello</body></html>
                """.trimIndent()
            ),
            "https://books.example/feeds/opds" to OkHttpClientProvider.ProbeResult(
                statusCode = 200,
                finalUrl = "https://books.example/feeds/opds",
                contentType = "application/atom+xml",
                body = """
                    <feed xmlns="http://www.w3.org/2005/Atom">
                      <title>Example Ebooks</title>
                      <link rel="search" type="application/opensearchdescription+xml" href="/opensearch.xml"/>
                      <entry>
                        <title>Новинки</title>
                        <link rel="http://opds-spec.org/sort/new" href="/feeds/opds/new"/>
                      </entry>
                      <entry>
                        <title>По жанрам</title>
                        <link href="/feeds/opds/genres"/>
                      </entry>
                    </feed>
                """.trimIndent()
            ),
            "https://books.example/opensearch.xml" to OkHttpClientProvider.ProbeResult(
                statusCode = 200,
                finalUrl = "https://books.example/opensearch.xml",
                contentType = "application/opensearchdescription+xml",
                body = """
                    <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                      <Url type="application/atom+xml" template="https://books.example/feeds/opds/search?q={searchTerms}"/>
                    </OpenSearchDescription>
                """.trimIndent()
            )
        )

        val service = OpdsDiscoveryService { url, _, _ ->
            responses[url] ?: OkHttpClientProvider.ProbeResult(404, url, "text/plain", "")
        }

        val result = service.discover("books.example/library")
        assertTrue(result is OpdsDiscoveryService.DiscoveryResult.Success)
        val success = result as OpdsDiscoveryService.DiscoveryResult.Success
        assertEquals("Example Ebooks", success.catalog.name)
        assertEquals("https://books.example/feeds/opds", success.catalog.url)
        assertEquals("https://books.example/feeds/opds/new", success.catalog.newBooksUrl)
        assertEquals("https://books.example/feeds/opds/genres", success.catalog.genresUrl)
        assertEquals("https://books.example/feeds/opds/search?q={searchTerms}", success.catalog.searchTemplate)
        assertEquals(CatalogPresetType.GENERIC_OPDS, success.catalog.presetType)
        assertTrue(success.detectedCapabilities.hasSearch)
        assertTrue(success.detectedCapabilities.hasGenres)
        assertFalse(success.detectedCapabilities.isOpds2Json)
    }

    @Test
    fun `discovery reports AuthRequired on 401 and supports local http`() = runBlocking {
        val service = OpdsDiscoveryService { url, user, _ ->
            if (url == "http://192.168.1.50:8080/opds" && user == null) {
                OkHttpClientProvider.ProbeResult(401, url, "text/plain", "Unauthorized")
            } else {
                OkHttpClientProvider.ProbeResult(
                    statusCode = 200,
                    finalUrl = url,
                    contentType = "application/atom+xml",
                    body = """<feed xmlns="http://www.w3.org/2005/Atom"><title>Home Calibre</title></feed>"""
                )
            }
        }

        val authNeeded = service.discover("192.168.1.50:8080/opds")
        assertTrue(authNeeded is OpdsDiscoveryService.DiscoveryResult.AuthRequired)

        val authenticated = service.discover("192.168.1.50:8080/opds", username = "admin", password = "secret")
        assertTrue(authenticated is OpdsDiscoveryService.DiscoveryResult.Success)
        val cat = (authenticated as OpdsDiscoveryService.DiscoveryResult.Success).catalog
        assertEquals("Home Calibre", cat.name)
        assertEquals("http://192.168.1.50:8080/opds", cat.url)
        assertEquals("admin", cat.username)
        assertEquals("secret", cat.password)
    }

    @Test
    fun `opds 2 json feed parses publications navigation and discovery`() = runBlocking {
        val jsonFeed = """
            {
              "metadata": { "title": "Modern JSON Catalog" },
              "links": [
                { "rel": "search", "href": "/search?q={searchTerms}", "type": "application/opds+json" },
                { "rel": "next", "href": "/opds2?page=2" }
              ],
              "navigation": [
                { "title": "New Releases", "href": "/opds2/new", "rel": "http://opds-spec.org/sort/new" },
                { "title": "Genres", "href": "/opds2/genres" }
              ],
              "publications": [
                {
                  "metadata": {
                    "identifier": "urn:isbn:9780000000001",
                    "title": "Sample Book",
                    "author": { "name": "Jane Doe" },
                    "description": "A short summary."
                  },
                  "images": [ { "href": "/covers/1.jpg" } ],
                  "links": [
                    { "rel": "http://opds-spec.org/acquisition", "type": "application/epub+zip", "href": "/dl/1.epub" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val service = OpdsDiscoveryService { url, _, _ ->
            OkHttpClientProvider.ProbeResult(200, url, "application/opds+json", jsonFeed)
        }
        val result = service.discover("https://json.books.test/opds2")
        assertTrue(result is OpdsDiscoveryService.DiscoveryResult.Success)
        val success = result as OpdsDiscoveryService.DiscoveryResult.Success
        assertEquals("Modern JSON Catalog", success.catalog.name)
        assertEquals("https://json.books.test/opds2/new", success.catalog.newBooksUrl)
        assertEquals("https://json.books.test/opds2/genres", success.catalog.genresUrl)
        assertEquals("https://json.books.test/search?q={searchTerms}", success.catalog.searchTemplate)
        assertTrue(success.detectedCapabilities.isOpds2Json)

        val page = Opds2JsonParser(parser).parsePage(jsonFeed, "https://json.books.test/opds2", "cat-2", 50)
        assertEquals(1, page.books.size)
        assertEquals("Sample Book", page.books[0].title)
        assertEquals("Jane Doe", page.books[0].author)
        assertEquals("https://json.books.test/covers/1.jpg", page.books[0].coverUrl)
        assertEquals("https://json.books.test/dl/1.epub", page.books[0].downloadLinks["epub"])
        assertEquals("https://json.books.test/opds2?page=2", page.nextUrl)
        assertEquals(2, page.navEntries.size)
    }

    @Test
    fun `generic api buildSearchUrl cleans optional OpenSearch placeholders`() {
        val network = mockk<OkHttpClientProvider>(relaxed = true)
        val api = GenericOpdsApiImpl(network)
        val url = api.buildSearchUrl(
            "https://example.org/search?q={searchTerms}&count={count?}&page={startPage?}",
            "dune messiah"
        )
        assertEquals("https://example.org/search?q=dune+messiah", url)
    }

    @Test
    fun `gutenberg two-stage feed parses subsection book entries as books not folders`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>All Books</title>
              <link rel="next" type="application/atom+xml;profile=opds-catalog" href="/ebooks/search.opds/?start_index=26"/>
              <entry>
                <id>https://www.gutenberg.org/ebooks/1342.opds</id>
                <title>Pride and Prejudice</title>
                <content type="text">Jane Austen</content>
                <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/ebooks/1342.opds"/>
                <link type="image/png" rel="http://opds-spec.org/image/thumbnail" href="data:image/png;base64,AAAA"/>
              </entry>
              <entry>
                <id>https://www.gutenberg.org/ebooks/authors/search.opds/?query=sherlock</id>
                <title>Authors</title>
                <content type="text">2 author names match your search.</content>
                <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/ebooks/authors/search.opds/?query=sherlock"/>
              </entry>
            </feed>
        """.trimIndent()

        val page = parser.parseGenericPage(
            xml = xml,
            feedUrl = "https://www.gutenberg.org/ebooks/search.opds/",
            catalogId = "gutenberg",
            limit = 50
        )

        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals("Pride and Prejudice", book.title)
        assertEquals("Jane Austen", book.author)
        assertEquals("https://www.gutenberg.org/ebooks/1342.opds", book.detailsUrl)
        assertEquals("", book.coverUrl) // data: placeholder icon skipped
        assertEquals("https://www.gutenberg.org/ebooks/search.opds/?start_index=26", page.nextUrl)
        assertEquals(1, page.navEntries.size)
        assertEquals("Authors", page.navEntries.first().title)
    }

    @Test
    fun `resolveUrl preserves data URIs without prepending baseUrl`() {
        val dataUri = "data:image/png;base64,iVBORw0KGgo="
        assertEquals(dataUri, parser.resolveUrl(dataUri, "https://www.gutenberg.org/ebooks/search.opds/"))
    }

    @Test
    fun `discovery infers search template when OpenSearch descriptor returns 404`() = runBlocking {
        val gutenbergFeed = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>All Books</title>
              <link rel="search" type="application/opensearchdescription+xml" href="https://www.gutenberg.org/catalog/osd-books.xml"/>
              <entry>
                <id>https://www.gutenberg.org/ebooks/1342.opds</id>
                <title>Pride and Prejudice</title>
                <content type="text">Jane Austen</content>
                <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/ebooks/1342.opds"/>
              </entry>
            </feed>
        """.trimIndent()

        val service = OpdsDiscoveryService { url, _, _ ->
            if (url.endsWith("osd-books.xml")) {
                OkHttpClientProvider.ProbeResult(404, url, "text/html", "Not Found")
            } else {
                OkHttpClientProvider.ProbeResult(200, url, "application/atom+xml;profile=opds-catalog", gutenbergFeed)
            }
        }

        val result = service.discover("https://www.gutenberg.org/ebooks/search.opds/")
        assertTrue(result is OpdsDiscoveryService.DiscoveryResult.Success)
        val success = result as OpdsDiscoveryService.DiscoveryResult.Success
        assertTrue(success.detectedCapabilities.hasSearch)
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?query={searchTerms}",
            success.catalog.searchTemplate
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/",
            success.catalog.newBooksUrl
        )
    }

    @Test
    fun `gutenberg detail feed with nested xhtml content parses formats and cover without crash`() {
        val detailXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Pride and Prejudice by Jane Austen</title>
              <entry>
                <id>urn:gutenberg:1342:3</id>
                <title>Pride and Prejudice</title>
                <author><name>Austen, Jane</name></author>
                <content type="xhtml">
                  <div xmlns="http://www.w3.org/1999/xhtml">
                    <p>This edition has images.</p>
                    <p>Summary: Classic novel by <a href="/author">Jane Austen</a>.</p>
                  </div>
                </content>
                <category scheme="http://purl.org/dc/terms/LCSH" term="Love stories"/>
                <link type="application/epub+zip" rel="http://opds-spec.org/acquisition" href="https://www.gutenberg.org/ebooks/1342.epub.images"/>
                <link type="application/x-mobipocket-ebook" rel="http://opds-spec.org/acquisition" href="https://www.gutenberg.org/ebooks/1342.kindle.images"/>
                <link type="image/jpeg" rel="http://opds-spec.org/image" href="https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg"/>
              </entry>
            </feed>
        """.trimIndent()

        val page = parser.parseGenericPage(
            xml = detailXml,
            feedUrl = "https://www.gutenberg.org/ebooks/1342.opds",
            catalogId = "gutenberg",
            limit = 50
        )

        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals("Pride and Prejudice", book.title)
        assertEquals("Austen, Jane", book.author)
        assertTrue(book.description.contains("has images"))
        assertTrue(book.description.contains("Jane Austen"))
        assertEquals("https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg", book.coverUrl)
        assertTrue(book.formats.containsAll(listOf("epub", "mobi")))
        assertEquals("https://www.gutenberg.org/ebooks/1342.epub.images", book.downloadLinks["epub"])
        assertEquals("https://www.gutenberg.org/ebooks/1342.kindle.images", book.downloadLinks["mobi"])
    }

    @Test
    fun `openlibrary opds2 groups, two-step publication, cover preference and RFC 6570 search`() = runBlocking {
        val openLibraryRoot = """
            {
              "metadata": { "title": "Open Library" },
              "links": [
                { "rel": "self", "type": "application/opds+json", "href": "https://openlibrary.org/opds/" },
                { "rel": "search", "type": "application/opds+json", "href": "https://openlibrary.org/opds/search{?query,language,mode,media_type,limit}", "templated": true }
              ],
              "publications": [],
              "navigation": [
                { "title": "Fantasy", "href": "https://openlibrary.org/opds/search?sort=trending&category=fantasy" }
              ],
              "groups": [
                {
                  "metadata": { "title": "Trending Books" },
                  "publications": [
                    {
                      "metadata": {
                        "title": "The Adventures of Sherlock Holmes",
                        "author": [{ "name": "Arthur Conan Doyle" }]
                      },
                      "links": [
                        { "href": "https://openlibrary.org/opds/search?work=OL262421W", "type": "application/opds-publication+json", "rel": "self" },
                        {
                          "href": "https://openlibrary.org/opds/books/OL37044510M",
                          "type": "application/opds-publication+json",
                          "rel": "alternate",
                          "properties": { "edition": { "offer": { "rel": "http://opds-spec.org/acquisition/open-access" } } }
                        }
                      ],
                      "images": [
                        { "href": "https://archive.org/download/l_covers_0012/l_covers_0012_62.zip/0012621757-L.jpg", "type": "image/jpeg", "rel": "cover" },
                        { "href": "https://covers.openlibrary.org/b/id/12621757-L.jpg", "type": "image/jpeg", "rel": "cover" }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val discovery = OpdsDiscoveryService { url, _, _ ->
            OkHttpClientProvider.ProbeResult(200, url, "application/opds+json", openLibraryRoot)
        }.discover("https://openlibrary.org/opds/")

        assertTrue(discovery is OpdsDiscoveryService.DiscoveryResult.Success)
        val success = discovery as OpdsDiscoveryService.DiscoveryResult.Success
        assertEquals("Open Library", success.catalog.name)
        assertTrue(success.detectedCapabilities.isOpds2Json)
        assertTrue(success.detectedCapabilities.hasSearch)
        assertEquals(
            "https://openlibrary.org/opds/search{?query,language,mode,media_type,limit}",
            success.catalog.searchTemplate
        )

        val network = mockk<OkHttpClientProvider>(relaxed = true)
        val api = GenericOpdsApiImpl(network)
        assertEquals(
            "https://openlibrary.org/opds/search?query=sherlock+holmes",
            api.buildSearchUrl(success.catalog.searchTemplate!!, "sherlock holmes")
        )

        val page = Opds2JsonParser(parser).parsePage(openLibraryRoot, "https://openlibrary.org/opds/", "ol", 50)
        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals("The Adventures of Sherlock Holmes", book.title)
        assertEquals("Arthur Conan Doyle", book.author)
        assertEquals("https://covers.openlibrary.org/b/id/12621757-L.jpg", book.coverUrl)
        assertEquals("https://openlibrary.org/opds/books/OL37044510M", book.detailsUrl)
    }

    @Test
    fun `opds2 standalone publication document parses epub download link`() {
        val pubJson = """
            {
              "metadata": {
                "title": "The Adventures of Sherlock Holmes",
                "description": "<p>Twelve classic stories.</p>",
                "author": [{ "name": "Arthur Conan Doyle" }],
                "subject": [{ "name": "Fiction" }]
              },
              "links": [
                { "href": "https://openlibrary.org/opds/books/OL37044510M", "type": "application/opds-publication+json", "rel": "self" },
                { "href": "https://standardebooks.org/ebooks/arthur-conan-doyle/the-adventures-of-sherlock-holmes/downloads/book.epub", "type": "application/epub+zip", "rel": "http://opds-spec.org/acquisition/open-access" }
              ],
              "images": [
                { "href": "https://covers.openlibrary.org/b/id/12621757-L.jpg", "type": "image/jpeg", "rel": "cover" }
              ]
            }
        """.trimIndent()

        val page = Opds2JsonParser(parser).parsePage(pubJson, "https://openlibrary.org/opds/books/OL37044510M", "ol", 50)
        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals(listOf("epub"), book.formats)
        assertEquals(
            "https://standardebooks.org/ebooks/arthur-conan-doyle/the-adventures-of-sherlock-holmes/downloads/book.epub",
            book.downloadLinks["epub"]
        )
        assertEquals("https://covers.openlibrary.org/b/id/12621757-L.jpg", book.coverUrl)
    }

    @Test
    fun `extractMetaRefreshUrl resolves Standard Ebooks download token redirect`() {
        val network = mockk<OkHttpClientProvider>(relaxed = true)
        val api = GenericOpdsApiImpl(network)
        val xhtml = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head>
                <meta http-equiv="refresh" content="0; url=/ebooks/doyle/holmes/downloads/holmes.epub?download-token=abc123&amp;src=opds" />
              </head>
            </html>
        """.trimIndent()
        val resolved = api.extractMetaRefreshUrl(
            html = xhtml,
            baseUrl = "https://standardebooks.org/ebooks/doyle/holmes/downloads/holmes.epub"
        )
        assertEquals(
            "https://standardebooks.org/ebooks/doyle/holmes/downloads/holmes.epub?download-token=abc123&src=opds",
            resolved
        )
    }

    @Test
    fun `opds2 skips borrow-only Internet Archive webpub links`() {
        val json = """
            {
              "metadata": { "title": "Open Library" },
              "publications": [
                {
                  "metadata": { "title": "Borrow Only Book", "author": [{ "name": "Some Author" }] },
                  "links": [
                    {
                      "href": "https://archive.org/services/loans/loan/?action=webpub&identifier=bwb_123&opds=1",
                      "type": "application/opds-publication+json",
                      "rel": "alternate",
                      "properties": { "edition": { "offer": { "rel": "http://opds-spec.org/acquisition/borrow" } } }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val page = Opds2JsonParser(parser).parsePage(json, "https://openlibrary.org/opds/", "ol", 50)
        assertTrue(page.books.isEmpty())
    }
}
