/*
 * @Copyright 2018-2026 HardBackNutter
 * @License GNU General Public License
 *
 * This file is part of NeverTooManyBooks.
 *
 * NeverTooManyBooks is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NeverTooManyBooks is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NeverTooManyBooks. If not, see <http://www.gnu.org/licenses/>.
 */
package com.hardbacknutter.nevertoomanybooks.searchengines.stripinfo;

import android.content.Context;

import androidx.annotation.AnyThread;
import androidx.annotation.IntRange;
import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hardbacknutter.nevertoomanybooks.BuildConfig;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.PartialDateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RatingParser;
import com.hardbacknutter.nevertoomanybooks.core.storage.FileUtils;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.utils.PartialDate;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.AuthorRole;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.TocEntry;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ISBN;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ProductCode;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ProductCodeType;
import com.hardbacknutter.nevertoomanybooks.searchengines.AuthorResolverHelper;
import com.hardbacknutter.nevertoomanybooks.searchengines.BookSearchCriteria;
import com.hardbacknutter.nevertoomanybooks.searchengines.CoverFileSpecArray;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngine;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngineBase;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngineConfig;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngineUtils;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;
import com.hardbacknutter.nevertoomanybooks.searchengines.SiteAuthModule;
import com.hardbacknutter.nevertoomanybooks.sync.stripinfo.BookshelfMapper;
import com.hardbacknutter.nevertoomanybooks.sync.stripinfo.CollectionFormParser;
import com.hardbacknutter.util.logger.LoggerFactory;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/**
 * <a href="https://stripinfo.be/">https://stripinfo.be/</a>
 * <p>
 * Dutch language (and to an extent French and a minimal amount of other languages) comics website.
 * <p>
 * Implementing {@link ByText} is problematic due to the site search-field
 * not being a true "search-terms" field. Instead, it expects a single search-term
 * which it will then use to search in distinct columns and list the results in a table
 * with the results in different areas.
 * (try the site to see what the above means...)
 * <p>
 * {@link ByBarcode}: for barcodes (explicitly supported by the site
 * and invalid ISBNs (which the site stores as-is on purpose)
 * <p>
 * ENHANCE: check if we can implement {@link AlternativeEditions}
 * and consequently {@link CoverByEdition}
 * Comics re-published by a different publisher do have different ISBN's.
 * We need to check if there is a way of finding those alternative ISBN numbers.
 * Same remark for LastDodo
 */
public class StripInfoSearchEngine
        extends SearchEngineBase
        implements SearchEngine.ByExternalId,
                   SearchEngine.ByBarcode,
                   SearchEngine.Login {

    /** {@link SearchEngineConfig#getHostUrl()}. */
    private static final String HOST_URL = "https://stripinfo.be";

    /** {@link EngineId#getDefaultLocale()}. */
    @SuppressWarnings("deprecation")
    private static final Locale HOST_LOCALE = new Locale("nl", "BE");

    /** {@link EngineId#getPreferenceKey()}. */
    private static final String HOST_PREF_KEY = "stripinfo";

    /** Preference key - Type: {@code boolean}, whether to login to the site before searches. */
    static final String PK_LOGIN_TO_SEARCH =
            HOST_PREF_KEY + SiteAuthModule.PK_SUFFIX_LOGIN_TO_SEARCH;

    /** Log tag. */
    private static final String TAG = "StripInfoSearchEngine";

    /** Param 1: external book ID; really a 'long'. */
    private static final String BY_SID = HOST_URL + "/reeks/strip/%1$s";
    /** Param 1: ISBN. */
    private static final String BY_ISBN = HOST_URL + "/nl/zoeken?q=%1$s";

    private static final Pattern BOOK_NR_AND_TITLE_PATTERN =
            Pattern.compile("^((?:INT\\s+)?(?:[A-Z]+\\d+|\\d+))\\s+(.*\\S.*)$");

    /** Specific edition. */
    private static final Pattern SID_PATTERN =
            Pattern.compile("uitgave-(\\d+)");
    /** The title/work "{series}/{work}" string. */
    private static final Pattern WORK_PATTERN =
            Pattern.compile("^https?://stripinfo\\.be/nl/strips/(\\d+/\\d+)(?:\\?[^#]*)?(?:#.*)?$");

    private static final Pattern TOC_ENTRY_PATTERN =
            Pattern.compile("^([^–]*?)(?:\\s+–\\s+(.*?))?(?:\\s*\\((\\d+)\\))?$");
    private static final Pattern TOC_ENTRY_SERIES_NUM_PATTERN =
            Pattern.compile("^(.*?)\\s+(\\d+)$");

    private static final Pattern AUTHOR_ID = Pattern.compile(".*/auteurs/(\\d+)");
    private static final Pattern SERIES_ID = Pattern.compile(".*/strips/(\\d+)");
    private static final Pattern COLLECTION_ID = Pattern.compile(".*/collecties/(\\d+)");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /**
     * When a multi-result page is returned, its title will start with this text.
     * (Dutch for: Searching - ...)
     */
    private static final String MULTI_RESULT_PAGE_TITLE = "Zoeken - Stripinfo";

    /** Fixed field text when there is no ISBN or barcode.. */
    private static final String NONE = "geen";

    private static final String ATTR_HREF = "href";

    /** Concatenate multiple sections into the description. */
    private static final String DESC_SEPARATOR = "\n<br>\n<br>";

    /**
     * The site specific 'no cover' image. Correct 2019-12-19.
     * This might no longer be needed on the new site 2026-12-24.
     * Keep it for now in case they bring it back.
     */
    private static final int NO_COVER_FILE_LEN = 15779;
    /** The site specific 'no cover' image. Correct 2019-12-19. */
    private static final byte[] NO_COVER_MD5 = {
            (byte) 0xa1, (byte) 0x30, (byte) 0x43, (byte) 0x10,
            (byte) 0x09, (byte) 0x16, (byte) 0xd8, (byte) 0x93,
            (byte) 0xe4, (byte) 0xb5, (byte) 0x32, (byte) 0xcf,
            (byte) 0x3d, (byte) 0x7d, (byte) 0xa9, (byte) 0x37};

    /** The site specific 'mature' image. Correct 2019-12-19. */
    private static final int MATURE_FILE_LEN = 21578;
    /** The site specific 'mature' image. Correct 2019-12-19. */
    private static final byte[] MATURE_COVER_MD5 = {
            (byte) 0x22, (byte) 0x78, (byte) 0x58, (byte) 0x89,
            (byte) 0x8b, (byte) 0xba, (byte) 0x3e, (byte) 0xee,
            (byte) 0x4a, (byte) 0x65, (byte) 0x68, (byte) 0xc9,
            (byte) 0x46, (byte) 0x54, (byte) 0x59, (byte) 0x4b};

    private final DateParser<PartialDate> dateParser = new PartialDateParser();

    @NonNull
    private final RatingParser ratingParser;
    private final AuthorResolverHelper authorResolverHelper;
    @Nullable
    private SiteAuthModule siteAuthModule;
    @Nullable
    private CollectionFormParser collectionFormParser;

    /**
     * Constructor.
     * <p>
     * Called by reflection; <strong>MUST</strong> be {@code public}
     * and annotated with {@code @Keep}
     *
     * @param context Current context. NOT stored.
     * @param config  the search engine configuration
     *
     * @see EngineId#createSearchEngine(Context)
     */
    @Keep
    public StripInfoSearchEngine(@NonNull final Context context,
                                 @NonNull final SearchEngineConfig config) {
        super(context, config);

        authorResolverHelper = new AuthorResolverHelper();
        ratingParser = new RatingParser(10);
    }

    /**
     * Called during startup to initialise the immutable/default engine configuration.
     * <p>
     * Called by reflection; <strong>MUST</strong> be {@code public}
     * and annotated with {@code @Keep}
     *
     * @return {@link EngineId.Builder}
     */
    @Keep
    @NonNull
    public static EngineId.Builder init() {
        return new EngineId.Builder(HOST_PREF_KEY,
                                    R.string.site_stripinfo_be,
                                    List.of(R.string.site_description_dutch_and_more,
                                            R.string.site_description_catalog,
                                            R.string.site_description_eu_comics),
                                    HOST_URL,
                                    HOST_LOCALE)
                .setPreferenceFragmentClazz(StripInfoBePreferencesFragment.class)
                .setIdentifierKey(Identifier.EntityType.Book, Identifier.SID_STRIP_INFO)
                .setIdentifierKey(Identifier.EntityType.Author, Identifier.SID_STRIP_INFO)
                .setAuthorResolverSupplier(StripInfoAuthorResolver::create)
                .configure(cb -> cb
                        // default timeouts based on limited testing
                        .setConnectTimeoutMs(7_000)
                        .setReadTimeoutMs(60_000)
                        .build(SearchEngineConfig::new));
    }

    /**
     * Called at <strong>installation/upgrade</strong> time to create the initial set
     * in the database.
     * <p>
     * Called by reflection; <strong>MUST</strong> be {@code public}
     * and annotated with {@code @Keep}
     *
     * @param context Current context
     *
     * @return list
     */
    @Keep
    @NonNull
    public static Collection<Identifier> createIdentifiers(@NonNull final Context context) {
        final String name = context.getString(R.string.identifier_stripinfo_be);
        final String site = "https://stripinfo.be";
        return Set.of(
                new Identifier(Identifier.EntityType.Book,
                               Identifier.Type.Number,
                               Identifier.SID_STRIP_INFO,
                               name, site,
                               // This url is from the old website.
                               // It is used for books without a saved 'work' Identifier
                               // When books do have a 'work', then SID_STRIP_INFO_WORK
                               // wil automatically be used instead.
                               "https://stripinfo.be/reeks/strip/%s",
                               null),
                new Identifier(Identifier.EntityType.Author,
                               Identifier.Type.Number,
                               Identifier.SID_STRIP_INFO,
                               name, site,
                               "https://stripinfo.be/nl/auteurs/%s",
                               null),
                new Identifier(Identifier.EntityType.Series,
                               Identifier.Type.Number,
                               Identifier.SID_STRIP_INFO,
                               name, site,
                               "https://stripinfo.be/nl/strips/%s",
                               null),
                new Identifier(Identifier.EntityType.Series,
                               Identifier.Type.Number,
                               Identifier.SID_STRIP_INFO_COLLECTION,
                               name, site,
                               "https://stripinfo.be/nl/collecties/%s",
                               null),
                new Identifier(Identifier.EntityType.Work,
                               Identifier.Type.Text,
                               Identifier.SID_STRIP_INFO_WORK,
                               name, site,
                               // %s :  "{series}/{work}"
                               "https://stripinfo.be/nl/strips/%s",
                               null)
        );
    }

    @Override
    public boolean isLoginToSearch(@NonNull final Context context) {
        if (BuildConfig.ENABLE_STRIP_INFO_LOGIN) {
            return ServiceLocator.getInstance().getSharedPreferences()
                                 .getBoolean(PK_LOGIN_TO_SEARCH, false);
        } else {
            return false;
        }
    }

    @Override
    public void setAuthModule(@NonNull final SiteAuthModule authModule) {
        if (BuildConfig.DEBUG /* always */) {
            authModule.getUserId().orElseThrow();
        }
        this.siteAuthModule = authModule;
    }

    @Override
    public void login(@NonNull final Context context)
            throws CredentialsException, SearchException {
        // Depending on if we get here from a search or from a sync,
        // the module MIGHT already exist so don't login twice!
        if (siteAuthModule == null) {
            siteAuthModule = new StripInfoAuth(httpFutureFactory);
            try {
                siteAuthModule.login(context);
            } catch (@NonNull final IOException e) {
                siteAuthModule = null;
                throw new SearchException(getEngineId(), e);
            }
        }

        // Recreate every time we load a doc; the user could have changed the preferences.
        collectionFormParser = new CollectionFormParser(context, httpCallFactory,
                                                        new BookshelfMapper());
    }

    @Override
    @AnyThread
    public void cancel() {
        synchronized (this) {
            super.cancel();
            if (collectionFormParser != null) {
                collectionFormParser.cancel();
            }
            if (siteAuthModule != null) {
                siteAuthModule.cancel();
            }
        }
    }

    @NonNull
    @Override
    public Book searchByExternalId(@NonNull final Context context,
                                   @NonNull final BookSearchCriteria criteria)
            throws StorageException, SearchException, CredentialsException {

        final String externalId = criteria.requireSid(getEngineId());
        final String url = String.format(BY_SID, externalId);
        final Document document = loadHtml(context, url, null);

        final Book book = new Book();
        if (!isCancelled()) {
            parse(context, null, externalId,
                  document, criteria.getFetchCovers(), book);
        }
        return book;
    }

    /**
     * Also handles {@link ByBarcode}.
     *
     * <br><br>{@inheritDoc}
     */
    @NonNull
    @Override
    public Book searchByIsbn(@NonNull final Context context,
                             @NonNull final BookSearchCriteria criteria)
            throws StorageException, SearchException, CredentialsException {

        final ProductCode productCode = criteria.requireProductCode();
        final String codeStr = productCode.getFormatted(getEngineId());
        final String url = String.format(BY_ISBN, codeStr);
        final Document document = loadHtml(context, url, null);

        final Book book = new Book();
        if (!isCancelled()) {
            parseRootDocument(context, productCode, document,
                              criteria.getFetchCovers(), book);
        }
        return book;
    }

    @VisibleForTesting
    public void parseRootDocument(@NonNull final Context context,
                                  @NonNull final ProductCode searchedCode,
                                  @NonNull final Document document,
                                  @NonNull final boolean[] fetchCovers,
                                  @NonNull final Book book)
            throws StorageException, SearchException, CredentialsException {
        if (isMultiResult(document)) {
            multiResult(context, searchedCode, document, fetchCovers, book);
        } else {
            parse(context, searchedCode, null, document, fetchCovers, book);
        }

        // Finally, replace potential invalid ISBN numbers.
        // See method docs for details
        processBarcode(searchedCode, book);
    }

    private boolean isMultiResult(@NonNull final Document document) {
        return document.title().startsWith(MULTI_RESULT_PAGE_TITLE);
    }

    /**
     * A multi result page was returned. Try and parse it.
     * The <strong>first book</strong> link will be extracted and retrieved.
     *
     * @param context      Current context
     * @param searchedCode (optional) which the user searched for
     * @param document     to parse
     * @param fetchCovers  Set array indexes to {@code true} to fetch a cover for that index.
     *                     Array length is {@link DBKey#NR_OF_BOOK_COVERS}.
     * @param book         to update
     *
     * @throws CredentialsException on authentication/login failures
     * @throws SearchException      on generic exceptions (wrapped) during search
     * @throws StorageException     on image storage failures
     */
    @WorkerThread
    private void multiResult(@NonNull final Context context,
                             @NonNull final ProductCode searchedCode,
                             @NonNull final Document document,
                             @NonNull final boolean[] fetchCovers,
                             @NonNull final Book book)
            throws StorageException, SearchException, CredentialsException {

        final String url = parseMultiResult(document);
        if (url == null) {
            return;
        }

        final Document redirected = loadHtml(context, url, null);
        if (!isCancelled()) {
            // prevent looping.
            if (!isMultiResult(redirected)) {
                parse(context, searchedCode, null, redirected, fetchCovers, book);
            }
        }
    }

    /**
     * A multi result page was returned. Try and parse it.
     * The <strong>first book</strong> link will be extracted and retrieved.
     *
     * @param document to parse
     *
     * @return the url to redirect to, or {@code null} if parsing failed.
     */
    @VisibleForTesting
    @Nullable
    String parseMultiResult(@NonNull final Document document) {
        // https://stripinfo.be/nl/strips/4919/309144?alletalen=1#uitgave-485203
        final Element urlElement = document.selectFirst(
                "a[href~=^https://stripinfo\\.be/nl/strips/\\d+/\\d+"
                // Keep the query part optional
                + "(?:\\?[^#]*)?(?:#.*)?$]");

        if (urlElement != null) {
            final String url = urlElement.attr(ATTR_HREF);
            if (!url.isBlank()) {
                return url;
            }
        }
        return null;
    }

    /**
     * Parse the downloaded {@link Document} for a single Book.
     * <p>
     * {@code searchedCode} or {@code searchedExternalId} will be used
     * to try find the exact edition we're searching for.
     * If neither is set, the first edition found is used.
     *
     * @param context            Current context
     * @param searchedCode       (optional) which the user searched for
     * @param searchedExternalId (optional) which the user searched for
     * @param document           to parse
     * @param fetchCovers        Set array indexes to {@code true} to fetch a cover for that index.
     *                           Array length is {@link DBKey#NR_OF_BOOK_COVERS}.
     * @param book               to update
     *
     * @throws StorageException     on image storage failures
     * @throws SearchException      on generic exceptions (wrapped) during search
     * @throws CredentialsException on authentication/login failures
     *                              This should only occur if the engine calls/relies on
     *                              secondary sites.
     */
    @VisibleForTesting
    @WorkerThread
    public void parse(@NonNull final Context context,
                      @Nullable final ProductCode searchedCode,
                      @Nullable final String searchedExternalId,
                      @NonNull final Document document,
                      @NonNull final boolean[] fetchCovers,
                      @NonNull final Book book)
            throws StorageException, SearchException, CredentialsException {

        // Title is extracted from the page header.
        // Number will be extracted from the book title section.
        @Nullable
        final Series primarySeries = parsePrimarySeries(document, book);

        // use the searchedCode/searchedExternalId to find the entry we want.
        final Elements all = document.select("div.strip_detailview");
        final Element detail = findEdition(all, searchedCode, searchedExternalId);
        if (detail == null) {
            return;
        }

        parseWorkId(document, book);

        final long sid = parseSid(detail.id(), book);

        final Element titleHeader = detail.selectFirst("div.title");
        if (titleHeader == null) {
            return;
        }

        parseTitleAndNumber(titleHeader.text().strip(), book, primarySeries);

        for (final Element row : detail.select(".col_mid .rowitem")) {
            final Element labelElement = row.selectFirst(".l");
            final Element dataElement = row.selectFirst(".r");
            if (labelElement == null || dataElement == null) {
                continue;
            }
            final String label = labelElement.text();

            //noinspection CheckStyle,OverlyBroadCatchBlock
            try {
                switch (label) {
                    case "Scenario":
                    case "Bewerking": {
                        parseAuthor(dataElement, AuthorRole.WRITER, book);
                        break;
                    }
                    case "Naar": {
                        parseAuthor(dataElement, AuthorRole.BIBLIOGRAPHIC_ANTECEDENT, book);
                        break;
                    }
                    case "Tekeningen": {
                        parseAuthor(dataElement, AuthorRole.ARTIST, book);
                        break;
                    }
                    case "Kleuren": {
                        parseAuthor(dataElement, AuthorRole.COLORIST, book);
                        break;
                    }
                    case "Inkting": {
                        parseAuthor(dataElement, AuthorRole.INKING, book);
                        break;
                    }
                    case "Cover": {
                        parseAuthor(dataElement, AuthorRole.COVER_ARTIST, book);
                        break;
                    }
                    case "Inkting cover": {
                        parseAuthor(dataElement, AuthorRole.COVER_INKING, book);
                        break;
                    }
                    case "Vertaling": {
                        parseAuthor(dataElement, AuthorRole.TRANSLATOR, book);
                        break;
                    }
                    case "Storyboard": {
                        parseAuthor(dataElement, AuthorRole.STORYBOARD, book);
                        break;
                    }
                    case "Lettering": {
                        parseAuthor(dataElement, AuthorRole.LETTERING, book);
                        break;
                    }
                    case "Uitgevers": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        if (!text.isEmpty()) {
                            book.add(Publisher.from(text));
                        }
                        break;
                    }
                    case "Collectie": {
                        parseSeriesOrCollection(dataElement, book);
                        break;
                    }
                    case "Jaar": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        if (!text.isEmpty()) {
                            dateParser.parse(text).ifPresent(book::setPublicationDate);
                        }
                        break;
                    }
                    case "Pagina's": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        book.setPages(text);
                        break;
                    }
                    case "ISBN": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        if (!NONE.equals(text)) {
                            book.setRawProductCode(text);
                        }
                        break;
                    }
                    case "Barcode": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        if (!NONE.equals(text)) {
                            book.putString(SiteField.BARCODE, text);
                        }
                        break;
                    }
                    case "Kaft": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        book.setFormat(text);
                        break;
                    }
                    case "Kleur": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        book.setColor(text);
                        break;
                    }
                    case "Taal": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        book.setLanguage(text);
                        break;
                    }
                    case "Oplage": {
                        final String text = SearchEngineUtils.cleanText(dataElement);
                        book.setPrintRun(text);
                        break;
                    }
                    // The "Opmerking inhoud" sometimes contains a TOC (solely,
                    // or in addition to the page TOC) but it's not in a standard
                    // format so we cannot parse it specifically
                    case "Opmerking uitgave":
                    case "Opmerking inhoud":
                    case "Beschrijving":
                    case "Covertekst": {
                        String text = SearchEngineUtils.cleanText(dataElement);
                        text = context.getString(R.string.name_colon_value, label, text);
                        final String description = book.getDescription();
                        if (description.isBlank()) {
                            book.setDescription(text);
                        } else {
                            book.setDescription(description + DESC_SEPARATOR + text);
                        }
                        break;
                    }
                    case "Cycli": {
                        // not currently parsed. Example: Cyclus 2 nr. 1
                        // This is subseries 2, book 1, inside a series.
                        // (also known as 'story-arc')
                        break;
                    }
                    case "Redactie":
                    case "Vormgeving": {
                        // type: list of Authors
                        // not currently parsed. Defined by multi-author "concept" series.
                        // Example: https://www.stripinfo.be/reeks/strip/
                        // 62234_XIII_Mystery_1_De_Mangoest
                        break;
                    }
                    default: {
                        if (BuildConfig.DEBUG /* always */) {
                            LoggerFactory.getLogger()
                                         .d(TAG, "parseDoc", "unknown label=" + label);
                        }
                        break;
                    }
                }
            } catch (@NonNull final Exception e) {
                LoggerFactory.getLogger().e(TAG, e, "row=" + row);
            }
        }

        // find and process the rating
        final Element ratingElement = document.selectFirst("p.album_score strong");
        if (ratingElement != null) {
            ratingParser.parse(ratingElement.text()).ifPresent(book::setRating);
        }

        // Are we logged in ? Then look for any user data.
        // The only time the externalId might be 0 is if the site was changed
        // and parsing (partially) failed. i.e. ... we're paranoid
        if (siteAuthModule != null && sid > 0) {
            parseUserdata(detail, book, sid);
        }

        // post-process all found data.

        // We DON'T store a toc with a single entry (i.e. the book title itself).
        final List<TocEntry> toc = parseToc(context, document, book);
        if (!toc.isEmpty()) {
            book.setToc(toc);
            if (TocEntry.hasMultipleAuthors(toc)) {
                book.setContentType(Book.ContentType.Anthology);
            } else {
                book.setContentType(Book.ContentType.Collection);
            }
        }

        authorResolverHelper.resolve(context, this, book);

        if (isCancelled()) {
            return;
        }

        if (fetchCovers[0]) {
            final Element element = detail.selectFirst("div.col_left");
            if (element != null) {
                parseCover(element, book.getRawProductCode(), 0).ifPresent(
                        fileSpec -> CoverFileSpecArray.setFileSpec(book, 0, fileSpec));

                if (fetchCovers[1]) {
                    parseCover(element, book.getRawProductCode(), 1).ifPresent(
                            fileSpec -> CoverFileSpecArray.setFileSpec(book, 1, fileSpec));
                }
            }
        }
    }

    private void parseWorkId(@NonNull final Document document,
                             @NonNull final Book book) {
        final Matcher m = WORK_PATTERN.matcher(document.location());
        if (m.matches()) {
            book.setIdentifierValue(Identifier.EntityType.Work,
                                    Identifier.SID_STRIP_INFO_WORK,
                                    m.group(1));
        }
    }

    @Nullable
    private Element findEdition(@NonNull final Collection<Element> all,
                                @Nullable final ProductCode searchedCode,
                                @Nullable final String searchedExternalId) {
        for (final Element tmpDetail : all) {
            if (searchedExternalId != null) {
                // grab the exact edition
                if (tmpDetail.id().equals("uitgave-" + searchedExternalId)) {
                    return tmpDetail;
                }
            } else if (searchedCode == null) {
                // grab the first one
                return tmpDetail;
            } else {
                // need to search for the ISBN
                final Element row = tmpDetail
                        .selectFirst("div.col_mid .rowitem:has(.l:containsOwn(ISBN))");
                final Element isbnElement = row != null ? row.selectFirst(".r") : null;
                if (isbnElement != null) {
                    final String s = isbnElement.text();
                    if (searchedCode.isIsbn10Compat()
                        && s.equals(searchedCode.asText(ProductCodeType.Isbn10))) {
                        return tmpDetail;
                    } else if (s.equals(searchedCode.asText(ProductCodeType.Isbn13))) {
                        return tmpDetail;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Parse several variations of numer+title.
     * <ul>
     *     <li>text</li>
     *     <li>1 text</li>
     *     <li>G1 text</li>
     *     <li>INT 1 text</li>
     *     <li>INT G1 text</li>
     * </ul>
     * <p>
     * where {@code text} becomes the title,
     * and the prefix the series {@code number}.
     *
     * @param s             to parse
     * @param book          to update
     * @param primarySeries to update
     */
    @VisibleForTesting
    public void parseTitleAndNumber(@NonNull final String s,
                                    @NonNull final Book book,
                                    @Nullable final Series primarySeries) {
        // Number and title are just a plain string
        // There can be prefixes which becomes part of the number
        final Matcher m = BOOK_NR_AND_TITLE_PATTERN.matcher(s);
        final String number;
        final String title;
        if (m.matches()) {
            // Normalize internal whitespace
            //noinspection DataFlowIssue
            number = WHITESPACE.matcher(m.group(1)).replaceAll(" ");
            //noinspection DataFlowIssue
            title = m.group(2).strip();
        } else {
            number = "";
            title = s;
        }

        book.setTitle(SearchEngineUtils.cleanText(title));

        if (primarySeries != null) {
            primarySeries.setNumber(number.strip());
        }
    }

    /**
     * Try and replace potential invalid ISBNs
     * with the barcode as found on the site.
     * We do this because the site will ON PURPOSE list invalid ISBNs
     * as present of the physical book,
     * while the barcode field will (usually) contain the correct ISBN.
     *
     * @param searchedCode which the user searched for
     * @param book         to update
     */
    @VisibleForTesting
    public void processBarcode(@NonNull final ProductCode searchedCode,
                               @NonNull final Book book) {

        final String barcode = book.getString(SiteField.BARCODE, null);
        if (barcode != null && !barcode.isEmpty()) {
            final ProductCode productCode = ISBN.parse(barcode);
            // If we found a pure ISBN
            if (productCode.isIsbn()
                // or, if it was a different code, or even an invalid code,
                // but *IS* the one we were searching for
                || productCode.equals(searchedCode)) {

                // then the barcode always replaces the ISBN from the site!
                book.setRawProductCode(productCode.asText());
                book.remove(SiteField.BARCODE);
            }
        }
    }

    /**
     * Parses the given {@link Document} for the cover and fetches it when present.
     *
     * @param element to parse
     * @param bookId  (optional) isbn or native id of the book,
     *                will only be used for the temporary cover filename
     * @param cIdx    0..n image index
     *
     * @return fileSpec
     *
     * @throws StorageException on image storage failures
     */
    @WorkerThread
    @NonNull
    private Optional<String> parseCover(@NonNull final Element element,
                                        @Nullable final String bookId,
                                        @SuppressWarnings("SameParameterValue")
                                        @IntRange(from = 0, to = 1) final int cIdx)
            throws StorageException {

        final Elements aas = element.select("a");
        if (aas.isEmpty()) {
            return Optional.empty();
        }
        String url = null;
        if (cIdx == 0) {
            url = aas.get(0).attr(ATTR_HREF);

        } else if (aas.size() > 1 && cIdx == 1) {
            url = aas.get(1).attr(ATTR_HREF);
        }
        if (url == null || url.isEmpty()) {
            return Optional.empty();
        }
        return saveCover(url, bookId, cIdx);

    }

    /**
     * Download the given cover index.
     *
     * @param url    location
     * @param bookId (optional) isbn or native id of the book,
     *               will only be used for the temporary cover filename
     * @param cIdx   0..n image index
     *
     * @return fileSpec
     *
     * @throws StorageException on image storage failures
     */
    @WorkerThread
    @NonNull
    private Optional<String> saveCover(@NonNull final String url,
                                       @Nullable final String bookId,
                                       @IntRange(from = 0, to = 1) final int cIdx)
            throws StorageException {

        // if the site has no image: https://www.stripinfo.be/image.php?i=0
        // if the cover is an 18+ image: https://www.stripinfo.be/images/mature.png
        // 2020-08-11: parsing was modified to bypass the 18+ image block but leaving the tests
        // in place to guard against website changes.
        if (!url.isEmpty() && !url.endsWith("i=0") && !url.endsWith("mature.png")) {

            final Optional<String> oFileSpec = httpCallFactory
                    .saveImage(url, null, bookId, cIdx, null);
            if (oFileSpec.isPresent()) {
                // Some back covers will return the "no cover available" image regardless.
                // Sadly, we need to check explicitly after the download.
                // But we need to check on "mature content" as well anyhow.
                final File file = new File(oFileSpec.get());
                final long fileLen = file.length();
                // check the length as a quick check first
                if (fileLen == NO_COVER_FILE_LEN
                    || fileLen == MATURE_FILE_LEN) {
                    // do the thorough check with md5 calculation as a second defence
                    final byte[] digest = md5(file);
                    if (Arrays.equals(digest, NO_COVER_MD5)
                        || Arrays.equals(digest, MATURE_COVER_MD5)) {
                        FileUtils.backgroundDelete(file);
                        return Optional.empty();
                    }
                }

                return oFileSpec;
            }
        }

        return Optional.empty();
    }

    /**
     * Extract the (optional) table of content from the header.
     * <p>
     * <strong>Note:</strong> should only be called <strong>AFTER</strong> we have processed
     * the authors as we use the first Author of the book for all TOCEntries.
     * <p>
     * This is likely not correct, but the alternative is to store each entry in a TOC
     * as an individual book, and declare a Book TOC as a list of books.
     * i.o.w. the database structure would need to become
     * table: titles (book and toc-entry titles) each entry referencing 1..n authors.
     * table: books, with a primary title, and a list of secondary titles (i.e. the toc).
     * (All of which referencing the 'titles' table)
     * <p>
     * This is not practical in the scope of this application.
     *
     * @param context  Current context
     * @param document to parse
     * @param book     to update
     *
     * @return the toc list with either {@code 0} or {@code 2} or more entries
     */
    @NonNull
    private List<TocEntry> parseToc(@NonNull final Context context,
                                    @NonNull final Document document,
                                    @NonNull final Book book) {
        final Elements aas = document.select("ol.bundel_lijst li a");
        final List<TocEntry> toc = new ArrayList<>();
        for (final Element a : aas) {
            parseTocEntry(context, a, toc, book);
        }

        return toc;
    }

    private void parseTocEntry(@NonNull final Context context,
                               @NonNull final Element a,
                               @NonNull final List<TocEntry> toc,
                               @NonNull final Book book) {

        final String fullText = a.text().strip();

        String title;
        final String year;

        final Matcher m = TOC_ENTRY_PATTERN.matcher(fullText);
        if (m.matches()) {
            @SuppressWarnings("DataFlowIssue")
            final String first = m.group(1).strip();
            @SuppressWarnings("DataFlowIssue")
            final String second = m.group(2) != null ? m.group(2).strip() : null;

            if (second == null || second.isEmpty()) {
                title = first;
            } else {
                title = second;

                final Matcher numMatcher = TOC_ENTRY_SERIES_NUM_PATTERN.matcher(first);
                if (numMatcher.matches()) {
                    final String seriesNumber = numMatcher.group(2);
                    // the number is not used in the TOC as we don't support
                    // linking a TOC entry to another book.
                    // Instead, prepend it to the title as a reference.
                    title = context.getString(R.string.a_space_b, seriesNumber, title);
                }
            }
            year = m.group(3) != null ? m.group(3) : "";
        } else {
            title = fullText;
            year = "";
        }

        if (!title.isEmpty()) {
            // always use the first author only for TOC entries.
            Author tocAuthor = book.getPrimaryAuthor();
            if (tocAuthor == null) {
                tocAuthor = Author.createUnknownAuthor(context);
            }

            final TocEntry tocEntry = new TocEntry(tocAuthor, title);
            dateParser.parse(year).ifPresent(tocEntry::setFirstPublicationDate);
            toc.add(tocEntry);
        }
    }

    /**
     * Extract the site book id.
     *
     * @param s    to parse
     * @param book to update
     *
     * @return the website book id, or {@code 0} if not found.
     *         The latter should never happen unless the website structure was changed.
     */
    private long parseSid(@NonNull final CharSequence s,
                          @NonNull final Book book) {

        final Matcher m = SID_PATTERN.matcher(s);
        if (!m.find()) {
            return 0;
        }

        final String idString = m.group(1);
        if (idString == null) {
            return 0;
        }

        long sid = 0;
        try {
            sid = Long.parseLong(idString);
            if (sid > 0) {
                book.setIdentifierValue(Identifier.SID_STRIP_INFO, sid);
            }
        } catch (@NonNull final NumberFormatException ignore) {
            // ignore
        }

        return sid;
    }

    /**
     * Found an Author.
     *
     * @param element to parse
     * @param type    of this Author entry
     * @param book    to update
     */
    private void parseAuthor(@NonNull final Element element,
                             @AuthorRole.Role final int type,
                             @NonNull final Book book) {

        for (final Element a : element.select("a")) {
            final String name = SearchEngineUtils.cleanName(a);
            final Author author = Author.from(name);

            final String url = a.attr(ATTR_HREF);
            final Matcher matcher = AUTHOR_ID.matcher(url);
            if (matcher.find()) {
                final String siId = matcher.group(1);
                if (siId != null) {
                    author.setIdentifierValue(Identifier.SID_STRIP_INFO, siId);
                }
            }
            bookParserHelper.addAuthor(author, type, book, false);
        }
    }

    /**
     * Extract the series from the header.
     *
     * @param document to parse
     * @param book     to update
     *
     * @return series, or {@code null} for none
     */
    @Nullable
    private Series parsePrimarySeries(@NonNull final Element document,
                                      @NonNull final Book book) {
        final Element a = document.selectFirst("h1.title a");

        if (a == null) {
            return null;
        }

        final String title = SearchEngineUtils.cleanText(a.text());
        if (title.isEmpty()) {
            return null;
        }

        String sid = null;
        final String url = a.attr(ATTR_HREF);
        final Matcher matcher = SERIES_ID.matcher(url);
        if (matcher.find()) {
            sid = matcher.group(1);
        }

        final Series series = Series.from3(title);
        if (sid != null) {
            series.setIdentifierValue(Identifier.SID_STRIP_INFO, sid);
        }

        book.add(series);
        return series;
    }

    /**
     * Found a Series/Collection. The latter being a publisher-named collection.
     *
     * @param element to parse
     * @param book    to update
     */
    private void parseSeriesOrCollection(@NonNull final Element element,
                                         @NonNull final Book book) {

        // Use the combined text to parse from
        final String text = SearchEngineUtils.cleanText(element.text());
        final Series currentSeries = Series.from3(text);

        final Element a = element.selectFirst("a");
        if (a != null) {
            final String url = a.attr(ATTR_HREF);
            final Matcher matcher = COLLECTION_ID.matcher(url);
            if (matcher.find()) {
                final String sid = matcher.group(1);
                if (sid != null) {
                    currentSeries.setIdentifierValue(Identifier.SID_STRIP_INFO_COLLECTION, sid);
                }
            }
        }
        // check if already present
        if (book.getSeries().stream()
                .anyMatch(series -> series.equals(currentSeries))) {
            return;
        }
        // just add
        book.add(currentSeries);

    }

    /**
     * Parse the userdata.
     *
     * @param detail     root element
     * @param book       to update
     * @param externalId StripInfo id for the book
     */
    private void parseUserdata(@NonNull final Element detail,
                               @NonNull final Book book,
                               @IntRange(from = 1) final long externalId) {

        final Element optionFrame = detail.selectFirst("div.col_right optionframe");
        if (optionFrame == null) {
            return;
        }

        try {
            //noinspection DataFlowIssue
            collectionFormParser.parse(optionFrame, externalId, book);

        } catch (@NonNull final IOException e) {
            if (BuildConfig.DEBUG  /* always */) {
                LoggerFactory.getLogger().e(TAG, e, "externalId=" + externalId);
            }
        }
    }

    /**
     * Calculate the MD5 sum.
     *
     * @param file to check
     *
     * @return md5, or {@code null} on failure
     */
    @Nullable
    private byte[] md5(@NonNull final File file) {
        byte[] digest = null;
        try {
            final MessageDigest md = MessageDigest.getInstance("MD5");
            try (InputStream is = new FileInputStream(file);
                 DigestInputStream dis = new DigestInputStream(is, md)) {
                // read and discard. The images are small enough to always read in one go.
                //noinspection ResultOfMethodCallIgnored
                dis.read(new byte[(int) file.length() + 1]);
            }
            digest = md.digest();

        } catch (@NonNull final NoSuchAlgorithmException | IOException ignore) {
            // ignore
        }
        return digest;
    }

    /**
     * StripInfo specific field names we add to the bundle based on parsed XML data.
     */
    public static final class SiteField {

        /** String - The barcode (e.g. the EAN code) is not always an ISBN. */
        public static final String BARCODE = "__barcode";

        private SiteField() {
        }
    }
}
