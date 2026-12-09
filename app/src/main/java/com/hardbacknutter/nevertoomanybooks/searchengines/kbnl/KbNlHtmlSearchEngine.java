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

package com.hardbacknutter.nevertoomanybooks.searchengines.kbnl;

import android.content.Context;

import androidx.annotation.IntRange;
import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.covers.ImageWebSize;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.AuthorRole;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ProductCode;
import com.hardbacknutter.nevertoomanybooks.searchengines.AltEdition;
import com.hardbacknutter.nevertoomanybooks.searchengines.AltEditionProductCode;
import com.hardbacknutter.nevertoomanybooks.searchengines.BookSearchCriteria;
import com.hardbacknutter.nevertoomanybooks.searchengines.CoverFileSpecArray;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngine;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngineBase;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngineConfig;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/**
 * <a href="https://www.kb.nl/">Koninklijke Bibliotheek (KB), Nederland.</a>.
 * <a href="https://www.kb.nl/">Royal Library, The Netherlands.</a>.
 */
public class KbNlHtmlSearchEngine
        extends SearchEngineBase
        implements SearchEngine.ByIsbn,
                   SearchEngine.CoverByEdition {

    /**
     * <strong>Note:</strong> This is not the same site as the search site itself.
     * We have no indication that this site has an image we want, we just try it.
     * <p>
     * param 1: isbn, param 2: size.
     */
    private static final String BASE_URL_COVERS =
            "https://webservices.bibliotheek.be/index.php?func=cover&ISBN=%1$s&coversize=%2$s";

    /** Fallback only, we should always extract it from the url. */
    private static final String DEFAULT_DB_VERSION = "2.37";
    /** Fallback only, we should always extract it from the url. */
    private static final String DEFAULT_SET_NUMBER = "1";

    /**
     * Search by product-code.
     * <p>
     * param 1: db version (part of the site session vars)
     * param 2: the set number (part of the site session vars)
     * param 3: the ISBN or ISSN
     */
    private static final String SEARCH_URL =
            KbNlSearchEngine.HOST_URL + "/cbs/DB=%1$s/SET=%2$s/TTL=1/CMD?"
            // Action is a search
            + "ACT=SRCHA&"
            // by ISBN/ISSN
            + "IKT=1007&"
            // Results sorted by Relevance
            + "SRT=RLV&"
            // search term
            + "TRM=%3$s";

    /**
     * Fetch a book.
     * <p>
     * param 1: db version (part of the site session vars).
     * param 2: the set number (part of the site session params)
     * Param 3: the SHW part of the url as found in a multi-result
     */
    private static final String BOOK_URL = KbNlSearchEngine.HOST_URL
                                           + "/cbs/DB=%1$s/SET=%2$s/TTL=1/%3$s";

    @NonNull
    private String dbVersion = DEFAULT_DB_VERSION;
    @NonNull
    private String setNr = DEFAULT_SET_NUMBER;
    private final BookParser bookParser;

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
    public KbNlHtmlSearchEngine(@NonNull final Context context,
                                @NonNull final SearchEngineConfig config) {
        super(context, config);

        bookParser = new BookParser();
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
        return KbNlSearchEngine.init();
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
        return KbNlSearchEngine.createIdentifiers(context);
    }

    @NonNull
    @Override
    public Document loadHtml(@NonNull final Context context,
                             @NonNull final String url,
                             @Nullable final Map<String, String> headers)
            throws SearchException {

        final Document document = super.loadHtml(context, url, headers);

        final Element base = document.selectFirst("head > base");
        // <base href="https://webggc.oclc.org/cbs/xslt/DB=2.37/SET=1/TTL=1/">
        if (base == null) {
            throw new SearchException(getEngineId(), "no base element?", null);
        }

        for (final String part : base.attr("href").split("/")) {
            if (part.startsWith("DB=")) {
                dbVersion = part.split("=")[1];
            } else if (part.startsWith("SET=")) {
                setNr = part.split("=")[1];
            }
        }

        return document;
    }

    /**
     * Send a HEAD request to prepare a cookie for further calls.
     *
     * @throws SearchException on any error
     */
    private void ensureCookie()
            throws SearchException {
        try {
            httpFutureFactory.head(KbNlSearchEngine.HOST_URL + "/cbs/", null);
        } catch (@NonNull final IOException e) {
            throw new SearchException(getEngineId(), e);
        }
    }

    @NonNull
    @Override
    public Book searchByIsbn(@NonNull final Context context,
                             @NonNull final BookSearchCriteria criteria)
            throws StorageException, SearchException, CredentialsException {

        ensureCookie();

        final ProductCode productCode = criteria.requireProductCode();
        final String codeStr = productCode.getFormatted(getEngineId());
        final String url = String.format(SEARCH_URL, dbVersion, setNr, codeStr);
        final Document document = loadHtml(context, url, null);

        final Book book = new Book();
        if (!isCancelled()) {
            final Element titleList = document.selectFirst("div.titlelist");
            if (titleList != null) {
                multiResult(context, titleList, book);
            } else {
                parse(document, book);
            }
        }

        if (isCancelled()) {
            return book;
        }

        if (criteria.getFetchCovers()[0]) {
            final AltEdition edition = new AltEditionProductCode(productCode);
            searchBestCoverByEdition(context, edition, 0).ifPresent(
                    fileSpec -> CoverFileSpecArray.setFileSpec(book, 0, fileSpec));
        }
        return book;
    }

    /**
     * A multi result page was returned. Try and parse it.
     * The <strong>first book</strong> link will be extracted and retrieved.
     *
     * @param context   Current context
     * @param titleList to parse
     * @param book      to update
     *
     * @throws CredentialsException on authentication/login failures
     * @throws StorageException     on image storage failures
     * @throws SearchException      on generic exceptions (wrapped) during search
     */
    @WorkerThread
    private void multiResult(@NonNull final Context context,
                             @NonNull final Element titleList,
                             @NonNull final Book book)
            throws StorageException, SearchException, CredentialsException {

        final String url = parseMultiResult(titleList);
        if (url == null) {
            return;
        }
        final Document redirected = loadHtml(context, url, null);
        if (!isCancelled()) {
            parse(redirected, book);
        }
    }

    /**
     * A multi result page was returned. Try and parse it.
     * The <strong>first book</strong> link will be extracted and retrieved.
     *
     * @param titleList to parse
     *
     * @return the url to redirect to, or {@code null} if parsing failed.
     */
    @VisibleForTesting
    @Nullable
    String parseMultiResult(@NonNull final Element titleList) {
        final Element a = titleList.selectFirst("td.rec_title a");
        if (a == null) {
            return null;
        }
        final String url = a.attr("href");
        if (url.isBlank()) {
            return null;
        }
        return String.format(BOOK_URL, dbVersion, setNr, url);
    }

    /**
     * Parse the downloaded {@link org.jsoup.nodes.Document} for a single Book.
     *
     * @param document to parse
     * @param book     to update
     *
     * @throws StorageException     on image storage failures
     * @throws SearchException      on generic exceptions (wrapped) during search
     * @throws CredentialsException on authentication/login failures
     *                              This should only occur if the engine calls/relies on
     *                              secondary sites.
     */
    @VisibleForTesting
    @WorkerThread
    public void parse(@NonNull final Document document,
                      @NonNull final Book book)
            throws StorageException, SearchException, CredentialsException {

        final Element permaLink = document.selectFirst("div.footer a");
        if (permaLink != null) {
            bookParser.parsePermalink(permaLink.attr("href"), book);
        }

        final Elements trs = document.select("table[summary='title presentation'] tr");
        for (final Element tr : trs) {
            final Element labelElement = tr.selectFirst("td.rec_lable > div > span");
            if (labelElement != null) {
                final String label = labelElement.text().strip();
                // The "rec_title" is the value element for the label.
                final Element valueElement = tr.selectFirst("td.rec_title");
                if (valueElement != null) {
                    switch (label) {
                        case "Title:":
                        case "Titel:": {
                            parseTitle(valueElement, book);
                            break;
                        }
                        case "Author:":
                        case "Auteur:": {
                            parseAuthor(valueElement, AuthorRole.WRITER, book);
                            break;
                        }
                        case "Collaborator:":
                        case "Medewerker:": {
                            parseAuthor(valueElement, AuthorRole.CONTRIBUTOR, book);
                            break;
                        }
                        case "Artist:":
                        case "Kunstenaar:":
                        case "Illustrator:": {
                            parseAuthor(valueElement, AuthorRole.ARTIST, book);
                            break;
                        }
                        case "Colorist:": {
                            parseAuthor(valueElement, AuthorRole.COLORIST, book);
                            break;
                        }
                        case "Translator:":
                        case "Vertaler:": {
                            parseAuthor(valueElement, AuthorRole.TRANSLATOR, book);
                            break;
                        }
                        case "Series:":
                        case "Reeks:": {
                            parseSeries(valueElement, book);
                            break;
                        }
                        case "Part(s):":
                        case "Deel / delen:": {
                            parseSeriesNumber(valueElement);
                            break;
                        }
                        case "Publisher:":
                        case "Uitgever:": {
                            parsePublisher(valueElement, book);
                            break;
                        }
                        case "Year:":
                        case "Jaar:": {
                            parseDatePublished(valueElement, book);
                            break;
                        }
                        case "Extent:":
                        case "Omvang:": {
                            parsePages(valueElement, book);
                            break;
                        }
                        case "ISBN:":
                        case "ISSN:": {
                            // only one of the two will be present
                            parseProductCode(valueElement, book);
                            break;
                        }
                        case "Illustration:":
                        case "Illustratie:": {
                            // e.g.: gekleurde illustraties
                            parseIllustration(valueElement, book);
                            break;
                        }
                        case "Size:":
                        case "Formaat:": {
                            // seen, but skipped for now; it's one dimension, the height
                            // so librarians know if it will fit on a shelf...
                            // Formaat: 30 cm
                            break;
                        }
                        case "Editie:": {
                            // e.g.: Eerste druk
                            // e.g.: [2e dr.]
                            parseEditionInfo(valueElement, book);
                            break;
                        }
                        case "Contains:":
                        case "Bevat / omvat:":
                        case "Abstract:":
                        case "Samenvatting:": {
                            parseDescription(valueElement, book);
                            break;
                        }
                        case "Noot:":
                        case "Note:":
                        case "Annotatie:":
                        case "Annotatie editie:": {
                            // e.g.: Omslag vermeldt: K2
                            // e.g.: Opl. van 750 genummerde ex
                            // e.g.: Vert. van: Cromwell Stone. - Delcourt, cop. 1993
                            parseAnnotation(valueElement, book);
                            parseDescription(valueElement, book);
                            break;
                        }

                        case "Physical information:":
                        case "Fysieke informatie:": {
                            // "1 file (PDF)"
                            break;
                        }
                        case "Annex:":
                        case "Bĳlage:": {
                            // e.g.: kleurenprent van oorspr. cover
                            break;
                        }
                        case "Numbering:":
                        case "Nummering:": {
                            // unstructured.
                            break;
                        }

                        default:
                            // ignore
                            break;
                    }
                }
            }
        }

        // There is no language field; e.g. French books data is the same as Dutch ones.
        // just add Dutch and hope for the best.
        if (!book.contains(DBKey.BOOK.LANGUAGE)) {
            book.setLanguage("nld");
        }
    }

    private void parseTitle(@NonNull final Element td,
                            @NonNull final Book book) {

        final String[] cleanedData = td.text().split("/");
        bookParser.parseTitle(cleanedData, book);
    }

    private void parseAuthor(@NonNull final Element td,
                             @AuthorRole.Role final int type,
                             @NonNull final Book book) {
        final Elements aas = td.select("a");
        if (aas.isEmpty()) {
            return;
        }
        for (final Element a : aas) {
            final Author author = bookParser.parseAuthor(a.text(), a.attr("href"));
            if (author != null) {
                bookParserHelper.addAuthor(author, type, book, false);
            }
        }
    }

    private void parseSeries(@NonNull final Element td,
                             @NonNull final Book book) {
        final Element span = td.selectFirst("span");
        if (span == null) {
            return;
        }
        // Note how this is different from the psi result
        final String text = span.text();
        bookParser.parseSeries(text, book);
    }

    private void parseSeriesNumber(@NonNull final Element td) {
        final Element span = td.selectFirst("span");
        if (span == null) {
            return;
        }
        final String text = span.text();
        bookParser.parseSeriesNumber(text);
    }

    private void parseProductCode(@NonNull final Element td,
                                  @NonNull final Book book) {
        if (book.hasProductCode()) {
            return;
        }
        final Elements spans = td.select("span");
        if (spans.isEmpty()) {
            return;
        }
        for (final Element span : spans) {
            bookParser.parseProductCodeAndFormat(span.text(), book);
        }
    }

    private void parsePublisher(@NonNull final Element td,
                                @NonNull final Book book) {
        final Elements spans = td.select("span");
        if (spans.isEmpty()) {
            return;
        }
        final String text = spans.text();
        bookParser.parsePublisher(text, book);
    }

    private void parseDatePublished(@NonNull final Element td,
                                    @NonNull final Book book) {
        if (book.contains(DBKey.BOOK.PUBLICATION_DATE)) {
            return;
        }
        final Element span = td.selectFirst("span");
        if (span == null) {
            return;
        }

        final String text = span.text();
        bookParser.parseDatePublished(text, book);
    }

    private void parsePages(@NonNull final Element td,
                            @NonNull final Book book) {
        if (book.contains(DBKey.BOOK.PAGES)) {
            return;
        }
        final Element span = td.selectFirst("span");
        if (span == null) {
            return;
        }
        final String text = span.text().split(" ")[0];
        bookParser.parsePages(text, book);
    }

    private void parseIllustration(@NonNull final Element td,
                                   @NonNull final Book book) {
        bookParser.parseIllustration(td.text(), book);
    }

    private void parseEditionInfo(final Element td,
                                  final Book book) {
        bookParser.parseEditionInfo(td.text(), book);
    }

    private void parseAnnotation(@NonNull final Element td,
                                 @NonNull final Book book) {
        bookParser.parseAnnotation(td.text(), book);
    }

    private void parseDescription(@NonNull final Element td,
                                  @NonNull final Book book) {
        bookParser.parseDescription(td.text(), book);
    }

    /**
     * Wrapper for {@link #searchCoverByEdition(Context, AltEdition, int, ImageWebSize)}.
     * <p>
     * Try to get an image in order of large, medium, small.
     * i.e. the 'best' image being the largest we can find.
     *
     * @param context Current context
     * @param edition to search for
     * @param cIdx    0..n image index
     *
     * @return fileSpec
     *
     * @throws StorageException on image storage failures
     */
    @WorkerThread
    @NonNull
    private Optional<String> searchBestCoverByEdition(@NonNull final Context context,
                                                      @NonNull final AltEdition edition,
                                                      @IntRange(from = 0, to = 0) final int cIdx)
            throws StorageException {

        Optional<String> oFileSpec = searchCoverByEdition(context, edition, cIdx,
                                                          ImageWebSize.Large);
        if (oFileSpec.isEmpty()) {
            oFileSpec = searchCoverByEdition(context, edition, cIdx, ImageWebSize.Medium);
            if (oFileSpec.isEmpty()) {
                oFileSpec = searchCoverByEdition(context, edition, cIdx, ImageWebSize.Small);
            }
        }
        return oFileSpec;
    }

    /**
     * The kb.nl site does not have images, but we try bibliotheek.be.
     * <p>
     * https://webservices.bibliotheek.be/index.php?func=cover&ISBN=9789463731454&coversize=large
     *
     * <br><br>{@inheritDoc}
     *
     * @see #searchBestCoverByEdition(Context, AltEdition, int)
     */
    @NonNull
    @Override
    public Optional<String> searchCoverByEdition(@NonNull final Context context,
                                                 @NonNull final AltEdition altEdition,
                                                 @IntRange(from = 0, to = 0) final int cIdx,
                                                 @Nullable final ImageWebSize size)
            throws StorageException {

        if (altEdition instanceof AltEditionProductCode) {
            final String sizeParam;
            if (size == null) {
                sizeParam = "large";
            } else {
                switch (size) {
                    case Small:
                        sizeParam = "small";
                        break;
                    case Medium:
                        sizeParam = "medium";
                        break;
                    case Large:
                    default:
                        sizeParam = "large";
                        break;
                }
            }

            final AltEditionProductCode edition = (AltEditionProductCode) altEdition;
            final ProductCode productCode = edition.getCode();
            final String codeStr = productCode.getFormatted(getEngineId());

            final String url = String.format(BASE_URL_COVERS, codeStr, sizeParam);
            return httpCallFactory.saveImage(url, null, codeStr, cIdx, size);
        }
        return Optional.empty();
    }
}
