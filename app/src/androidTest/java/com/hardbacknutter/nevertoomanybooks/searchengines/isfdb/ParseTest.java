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
package com.hardbacknutter.nevertoomanybooks.searchengines.isfdb;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.BaseDBTest;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.TestProgressListener;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.parsers.MoneyParser;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.AuthorRole;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.TocEntry;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test parsing the Jsoup Document for ISFDB single-book data.
 */
class ParseTest
        extends BaseDBTest {

    private static final String TAG = "ParseTest";

    private IsfdbSearchEngine searchEngine;
    private MoneyParser moneyParser;

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();
        final Context context = createContext();

        EngineId.Isfdb.getConfig().setHttpLoggingEnabled(true);
        searchEngine = EngineId.Isfdb.createSearchEngine(context);
        searchEngine.setCaller(new TestProgressListener(TAG));

        final SharedPreferences preferences = ServiceLocator.getInstance().getSharedPreferences();
        // Override the default 'false'
        preferences.edit().putBoolean(IsfdbSearchEngine.PK_SERIES_FROM_TOC, true).apply();

        final boolean b = preferences.getBoolean(IsfdbSearchEngine.PK_SERIES_FROM_TOC, false);
        assertTrue(b);

        final Locale siteLocale = searchEngine.getLocale(context);
        moneyParser = searchEngine.getParserHelper().createMoneyParser(context, siteLocale);
    }

    @Test
    void parse01()
            throws SearchException, IOException, CredentialsException, StorageException {
        final Context context = createContext();

        final String locationHeader = "http://www.isfdb.org/cgi-bin/pl.cgi?112781";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.isfdb_112781;


        final Document document = loadHtml(resId, IsfdbSearchEngine.CHARSET_DECODE_PAGE,
                                           locationHeader);
        final Book book = new Book();
        searchEngine.parse(context, document, new boolean[]{false, false, false, false}, book);
        Log.d(TAG, book.toString());

        assertEquals("Like Nothing on Earth", book.getString(DBKey.TITLE, null));
        assertEquals("0413600106", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("9780413600103", book.getString(IsfdbSearchEngine.SiteField.ISBN_2, null));
        assertEquals("112781", book.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertEquals("13665857", book.requireIdentifierValue(Identifier.SID_OCLC).getSid());

        assertEquals("1986-10", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertPriceListed(book, "1.95", MoneyParser.GBP, moneyParser);
        assertEquals("159", book.getString(DBKey.BOOK.PAGES, null));
        assertEquals("pb", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("COLLECTION", book.getString(IsfdbSearchEngine.SiteField.BOOK_TYPE, null));
        assertEquals(Book.ContentType.Anthology, book.getContentType());

        assertEquals("First published in Great Britain 1975 by Dobson Books Ltd." +
                     " This edition published 1986 by Methuen London Ltd. Month from Locus1",
                     book.getString(DBKey.BOOK.DESCRIPTION, null));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Methuen", allPublishers.get(0).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(2, authors.size());

        Optional<String> oIv;
        Author author;

        author = authors.get(0);
        assertEquals("Russell", author.getFamilyName());
        assertEquals("Eric Frank", author.getGivenNames());
        assertEquals(AuthorRole.UNKNOWN, author.getRole());
        oIv = author.getIdentifierValue(Identifier.SID_ISFDB);
        assertTrue(oIv.isPresent());
        assertEquals("51", oIv.get());

        author = authors.get(1);
        assertEquals("Oakes", author.getFamilyName());
        assertEquals("Terry", author.getGivenNames());
        assertEquals(AuthorRole.COVER_ARTIST, author.getRole());
        oIv = author.getIdentifierValue(Identifier.SID_ISFDB);
        assertTrue(oIv.isPresent());
        assertEquals("25102", oIv.get());

        // don't do this: we don't take authors from the TOC yet
//        assertEquals("Hugi", authors.get(1).getFamilyName());
//        assertEquals("Maurice G.", authors.get(1).getGivenNames());

        final List<TocEntry> toc = book.getToc();
        assertNotNull(toc);
        //7 • Allamagoosa • (1955) • short story by Eric Frank Russell
        //24 • Hobbyist • (1947) • novelette by Eric Frank Russell
        //65 • The Mechanical Mice • (1941) • novelette by Maurice G. Hugi and Eric Frank Russell
        //95 • Into Your Tent I'll Creep • (1957) • short story by Eric Frank Russell
        //106 • Nothing New • (1955) • short story by Eric Frank Russell
        //119 • Exposure • (1950) • short story by Eric Frank Russell
        //141 • Ultima Thule • (1951) • short story by Eric Frank Russell
        assertEquals(7, toc.size());

        final Optional<Integer> fpd;

        // just check one.
        final TocEntry tocEntry = toc.get(3);
        assertEquals("Into Your Tent I'll Creep", tocEntry.getTitle());
        fpd = tocEntry.getFirstPublicationDate().getYear();
        assertTrue(fpd.isPresent());
        assertEquals(1957, (long) fpd.get());
        assertEquals("Russell", tocEntry.getPrimaryAuthor().getFamilyName());
        assertEquals("Eric Frank", tocEntry.getPrimaryAuthor().getGivenNames());
    }

    @Test
    void parse02()
            throws SearchException, IOException, CredentialsException, StorageException {
        final Context context = createContext();

        final String locationHeader = "http://www.isfdb.org/cgi-bin/pl.cgi?431964";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.isfdb_431964;

        final Document document = loadHtml(resId, IsfdbSearchEngine.CHARSET_DECODE_PAGE,
                                           locationHeader);
        final Book book = new Book();
        searchEngine.parse(context, document, new boolean[]{false, false, false, false}, book);
        Log.d(TAG, book.toString());

        assertEquals("Mort", book.getString(DBKey.TITLE, null));
        assertEquals("9781473200104", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("1473200105", book.getString(IsfdbSearchEngine.SiteField.ISBN_2, null));
        assertEquals("431964", book.requireIdentifierValue(Identifier.SID_ISFDB).getSid());

        assertEquals("2013-11-07", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertPriceListed(book, "9.99", MoneyParser.GBP, moneyParser);
        assertEquals("257", book.getString(DBKey.BOOK.PAGES, null));
        assertEquals("hc", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("NOVEL", book.getString(IsfdbSearchEngine.SiteField.BOOK_TYPE, null));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Gollancz", allPublishers.get(0).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(2, authors.size());
        Author author;
        author = authors.get(0);
        assertEquals("Pratchett", author.getFamilyName());
        assertEquals("Terry", author.getGivenNames());
        assertEquals(AuthorRole.UNKNOWN, author.getRole());
        assertEquals("155", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertNull(author.getRealAuthor());

        author = authors.get(1);
        assertEquals("McLaren", author.getFamilyName());
        assertEquals("Joe", author.getGivenNames());
        assertEquals(AuthorRole.COVER_ARTIST, author.getRole());
        assertEquals("197603", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());

        final List<Series> series = book.getSeries();
        assertNotNull(series);
        assertEquals(2, series.size());
        // Pub. Series
        assertEquals("The Discworld Collector's Library", series.get(0).getTitle());
        // Series + nr from TOC
        assertEquals("Discworld", series.get(1).getTitle());
        assertEquals("4", series.get(1).getNumber());

        final List<TocEntry> toc = book.getToc();
        assertNotNull(toc);
        assertEquals(1, toc.size());

        final Optional<Integer> fpd;

        final TocEntry tocEntry = toc.get(0);
        assertEquals("Mort", tocEntry.getTitle());
        fpd = tocEntry.getFirstPublicationDate().getYear();
        assertTrue(fpd.isPresent());
        assertEquals(1987, (long) fpd.get());
        author = tocEntry.getPrimaryAuthor();
        assertEquals("Pratchett", author.getFamilyName());
        assertEquals("Terry", author.getGivenNames());
        assertEquals("155", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
    }

    @Test
    void parse03()
            throws SearchException, IOException, CredentialsException, StorageException {
        final Context context = createContext();

        final String locationHeader = "http://www.isfdb.org/cgi-bin/pl.cgi?542125";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.isfdb_542125;

        final Document document = loadHtml(resId, IsfdbSearchEngine.CHARSET_DECODE_PAGE,
                                           locationHeader);
        final Book book = new Book();
        searchEngine.parse(context, document, new boolean[]{false, false, false, false}, book);
        Log.d(TAG, book.toString());

        assertEquals("The Shepherd's Crown", book.getString(DBKey.TITLE, null));
        assertEquals("9780062429995", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("006242999X", book.getString(IsfdbSearchEngine.SiteField.ISBN_2, null));
        assertEquals("542125", book.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertEquals("2015943558", book.requireIdentifierValue(Identifier.SID_LCCN).getSid());
        assertEquals("B00W2EBY8O", book.requireIdentifierValue(Identifier.SID_ASIN).getSid());

        assertEquals("2015-09-01", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertPriceListed(book, "11.99", MoneyParser.USD, moneyParser);
        assertEquals("ebook", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("NOVEL", book.getString(IsfdbSearchEngine.SiteField.BOOK_TYPE, null));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Harper", allPublishers.get(0).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(2, authors.size());
        Author author;
        author = authors.get(0);
        assertEquals("Pratchett", author.getFamilyName());
        assertEquals("Terry", author.getGivenNames());
        assertEquals(AuthorRole.UNKNOWN, author.getRole());
        assertEquals("155", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertNull(author.getRealAuthor());

        author = authors.get(1);
        assertEquals("Tierney", author.getFamilyName());
        assertEquals("Jim", author.getGivenNames());
        assertEquals(AuthorRole.COVER_ARTIST, author.getRole());

        final List<Series> series = book.getSeries();
        assertNotNull(series);
        assertEquals(1, series.size());
        assertEquals("Discworld", series.get(0).getTitle());
        assertEquals("41", series.get(0).getNumber());

        final List<TocEntry> toc = book.getToc();
        assertNotNull(toc);
        assertEquals(2, toc.size());

        Optional<Integer> fpd;

        TocEntry tocEntry = toc.get(0);
        assertEquals("The Shepherd's Crown", tocEntry.getTitle());
        fpd = tocEntry.getFirstPublicationDate().getYear();
        assertTrue(fpd.isPresent());
        assertEquals(2015, (long) fpd.get());
        author = tocEntry.getPrimaryAuthor();
        assertEquals("Pratchett", author.getFamilyName());
        assertEquals("Terry", author.getGivenNames());
        assertEquals("155", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());

        tocEntry = toc.get(1);
        assertEquals("Afterword (The Shepherd's Crown)", tocEntry.getTitle());
        fpd = tocEntry.getFirstPublicationDate().getYear();
        assertTrue(fpd.isPresent());
        assertEquals(2015, (long) fpd.get());
        author = tocEntry.getPrimaryAuthor();
        assertEquals("Wilkins", author.getFamilyName());
        assertEquals("Rob", author.getGivenNames());
        assertEquals("219307", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
    }

    @Test
    void parse04()
            throws SearchException, IOException, CredentialsException, StorageException {
        final Context context = createContext();

        final String locationHeader = "https://www.isfdb.org/cgi-bin/pl.cgi?373190";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.isfdb_pr373190;

        final Document document = loadHtml(resId, IsfdbSearchEngine.CHARSET_DECODE_PAGE,
                                           locationHeader);
        final Book book = new Book();
        searchEngine.parse(context, document, new boolean[]{false, false, false, false}, book);
        Log.d(TAG, book.toString());

        assertEquals("Lucky Starr på Merkurius", book.getString(DBKey.TITLE, null));

        assertEquals("1958", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));

        assertEquals("hc", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("180", book.getString(DBKey.BOOK.PAGES, null));
        assertPriceListed(book, "7.5", "SKR", moneyParser);
        assertEquals("NOVEL", book.getString(IsfdbSearchEngine.SiteField.BOOK_TYPE, null));
        assertEquals("340", book.getString(IsfdbSearchEngine.SiteField.CATALOG_ID, null));

        assertEquals("1537432", book.requireIdentifierValue(Identifier.SID_LIBRIS).getSid());
        assertEquals("dwpb8nzq3vmv5h1", book.requireIdentifierValue(Identifier.SID_LIBRIS_XL).getSid());
        assertEquals("58029067", book.requireIdentifierValue(Identifier.SID_OCLC).getSid());
        assertEquals("373190", book.requireIdentifierValue(Identifier.SID_ISFDB).getSid());

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Svensk Läraretidnings", allPublishers.get(0).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(2, authors.size());
        Author author;
        author = authors.get(0);
        assertEquals("French", author.getFamilyName());
        assertEquals("Paul", author.getGivenNames());
        assertEquals(AuthorRole.UNKNOWN, author.getRole());
        assertEquals("3358", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        author = author.getRealAuthor();
        assertNotNull(author);
        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());
        assertEquals(AuthorRole.UNKNOWN, author.getRole());
        assertEquals("5", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());

        author = authors.get(1);
        assertEquals("Andersson", author.getFamilyName());
        assertEquals("Bosse", author.getGivenNames());
        assertEquals(AuthorRole.COVER_ARTIST, author.getRole());
        assertEquals("359246", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());


        final List<Series> series = book.getSeries();
        assertNotNull(series);
        assertEquals(2, series.size());
        assertEquals("Saga", series.get(0).getTitle());
        assertEquals("340", series.get(0).getNumber());
        assertEquals("Lucky Starr", series.get(1).getTitle());
        assertEquals("4", series.get(1).getNumber());

        final List<TocEntry> toc = book.getToc();
        assertNotNull(toc);
        assertEquals(1, toc.size());

        final Optional<Integer> fpd;

        final TocEntry tocEntry = toc.get(0);
        assertEquals("Lucky Starr på Merkurius", tocEntry.getTitle());
        fpd = tocEntry.getFirstPublicationDate().getYear();
        assertTrue(fpd.isEmpty());
        author = tocEntry.getPrimaryAuthor();
        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());
        assertEquals("5", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
    }

    @Test
    void parse10()
            throws SearchException, IOException, CredentialsException, StorageException {
        final Context context = createContext();

        final String locationHeader = "https://www.isfdb.org/cgi-bin/pl.cgi?808391";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.isfdb_808391;

        final Document document = loadHtml(resId, IsfdbSearchEngine.CHARSET_DECODE_PAGE,
                                           locationHeader);
        final Book book = new Book();
        searchEngine.parse(context, document, new boolean[]{false, false, false, false}, book);
        Log.d(TAG, book.toString());

        // We're only interested in the price field to check if the Locale is working as expected.
        assertPriceListed(book, "7.0", "DEM", moneyParser);
    }
}
