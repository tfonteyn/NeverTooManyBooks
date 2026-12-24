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
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import javax.xml.parsers.SAXParser;

import com.hardbacknutter.nevertoomanybooks.BaseDBTest;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.TestProgressListener;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.AuthorRole;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.searchengines.BookSearchCriteria;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xml.sax.SAXException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParseTest
        extends BaseDBTest {

    private static final String TAG = "ParseTest";
    private static final String UTF_8 = "UTF-8";
    private KbNlHtmlSearchEngine searchEngine;
    private SAXParser saxParser;

    private static void verify9020612476(@NonNull final Book book) {
        assertEquals("De Discus valt aan", book.getString(DBKey.TITLE, null));
        assertEquals("9020612476", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("428377971", book.requireIdentifierValue(Identifier.SID_KBNL).getSid());

        assertEquals("[2e dr.]", book.getString(DBKey.BOOK.EDITION_INFO, null));
        assertEquals("1973", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertEquals("157", book.getString(DBKey.BOOK.PAGES, null));
        assertEquals("nld", book.getString(DBKey.BOOK.LANGUAGE, null));
        assertEquals("zw. ill", book.getString(DBKey.BOOK.COLOR, null));

        assertEquals("1e dr.: 1970", book.getString(DBKey.BOOK.DESCRIPTION, null));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(2, allPublishers.size());

        assertEquals("Kluitman", allPublishers.get(0).getName());
        assertEquals("Koninklijke Bibliotheek", allPublishers.get(1).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(2, authors.size());

        Optional<String> oIv;
        Author author;

        author = authors.get(0);
        assertEquals("Feenstra", author.getFamilyName());
        assertEquals("Ruurd", author.getGivenNames());
        assertEquals(AuthorRole.WRITER, author.getRole());
        assertEquals("1904", author.getBirthDate().orElse(null));
        assertEquals("1974", author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("068852002", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000021733650", oIv.get());

        author = authors.get(1);
        assertEquals("van Straaten", author.getFamilyName());
        assertEquals("Gerard", author.getGivenNames());
        assertEquals(AuthorRole.ARTIST, author.getRole());
        assertEquals("1924", author.getBirthDate().orElse(null));
        assertEquals("2011", author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("068862334", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000368889806", oIv.get());

        final List<Series> series = book.getSeries();
        assertNotNull(series);
        assertEquals(1, series.size());
        assertEquals("Discus-serie", series.get(0).getTitle());
    }

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();
        final Context context = createContext();

        EngineId.KbNl.getConfig().setHttpLoggingEnabled(true);
        searchEngine = EngineId.KbNl.createSearchEngine(context);
        searchEngine.setCaller(new TestProgressListener(TAG));

        saxParser = ServiceLocator.getInstance().newSAXParser();
    }

    @NonNull
    private Book getFromXml(final int resId)
            throws IOException, SAXException {
        final Book book = new Book();
        final KbNlBookHandler bookHandler =
                new KbNlBookHandler(searchEngine.getParserHelper(), book);
        // getContext(): we want the "androidTest" context which is where our test resources live
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext()
                                                     .getResources().openRawResource(resId)) {
            saxParser.parse(in, bookHandler);
        }

        Log.d(TAG, book.toString());
        return book;
    }

    @Test
    void parseList01()
            throws IOException, SAXException {

        final Book book = getFromXml(com.hardbacknutter.nevertoomanybooks.test.
                                          R.raw.kbnl_list_1_xml);

        assertEquals("SHW?FRST=1", book.getString(KbNlHandlerBase.BKEY_SHOW_URL, null));
    }

    @Test
    void parseBook01xml()
            throws IOException, SAXException {

        final Book book = getFromXml(com.hardbacknutter.nevertoomanybooks.test.
                                          R.raw.kbnl_book_1_xml);

        assertEquals("De Foundation", book.getString(DBKey.TITLE, null));

        assertEquals("1983", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertEquals("9022953351", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("833191217", book.requireIdentifierValue(Identifier.SID_KBNL).getSid());

        assertEquals("Foundation. - Cop. 1951",
                     book.getString(DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE, null));
        assertEquals("[3e dr.]", book.getString(DBKey.BOOK.EDITION_INFO, null));
        assertEquals("geb.", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("156", book.getString(DBKey.BOOK.PAGES, null));
        assertEquals("nld", book.getString(DBKey.BOOK.LANGUAGE, null));

        assertTrue(book.getString(DBKey.BOOK.DESCRIPTION).startsWith("Vert. van: Foundation"));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Bruna", allPublishers.get(0).getName());


        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertFalse(authors.isEmpty());
        Optional<String> oIv;
        Author author;

        author = authors.get(0);
        assertEquals("Ozimov", author.getFamilyName());
        assertEquals("Isaak Judovič", author.getGivenNames());
        assertEquals("1920", author.getBirthDate().orElse(null));
        assertEquals("1992", author.getDeathDate().orElse(null));
        assertEquals(AuthorRole.WRITER, author.getRole());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("068561504", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000122590564", oIv.get());

        author = authors.get(1);
        assertEquals("Kröner", author.getFamilyName());
        assertEquals("Jack", author.getGivenNames());
        assertEquals("1920", author.getBirthDate().orElse(null));
        assertEquals("1997", author.getDeathDate().orElse(null));
        assertEquals(AuthorRole.CONTRIBUTOR, author.getRole());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("072822333", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000047024908", oIv.get());

        final List<Series> series = book.getSeries();
        assertNotNull(series);
        assertFalse(series.isEmpty());
        final Series expectedSeries;
        expectedSeries = new Series("Foundation-trilogie");
        assertEquals(expectedSeries, series.get(0));
    }

    @Test
    void parseComic()
            throws IOException, SAXException {

        final Book book = getFromXml(com.hardbacknutter.nevertoomanybooks.test.
                                          R.raw.kbnl_comic_1_xml);

        assertEquals("De buitengewone reis", book.getString(DBKey.TITLE, null));
        assertEquals("9789463731454", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("422449148", book.requireIdentifierValue(Identifier.SID_KBNL).getSid());

        assertEquals("2019", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));
        assertEquals("paperback", book.getString(DBKey.BOOK.FORMAT, null));
        assertEquals("48", book.getString(DBKey.BOOK.PAGES, null));
        assertEquals("nld", book.getString(DBKey.BOOK.LANGUAGE, null));
        assertEquals("gekleurde illustraties", book.getString(DBKey.BOOK.COLOR, null));

        assertEquals("Le voyage extraordinaire. - Editions Glénat/Vents d'Ouest, 2012",
                     book.getString(DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE, null));

        assertTrue(book.getString(DBKey.BOOK.DESCRIPTION)
                       .startsWith("Beeldverhaal Vertaling van: Le voyage extraordinaire"));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Dark Dragon Books", allPublishers.get(0).getName());

        final List<Author> authors = book.getAuthors();
        assertNotNull(authors);
        assertEquals(4, authors.size());

        Optional<String> oIv;
        Author author;

        author = authors.get(0);
        assertEquals("Camboni", author.getFamilyName());
        assertEquals("Silvio", author.getGivenNames());
        assertEquals(AuthorRole.ARTIST, author.getRole());
        assertEquals("1967", author.getBirthDate().orElse(null));
        assertNull(author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("299374009", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000000958826", oIv.get());

        author = authors.get(1);
        assertEquals("Filippi", author.getFamilyName());
        assertEquals("Denis-Pierre", author.getGivenNames());
        assertEquals(AuthorRole.WRITER, author.getRole());
        assertEquals("1972", author.getBirthDate().orElse(null));
        assertNull(author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("296443417", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000117583538", oIv.get());

        author = authors.get(2);
        assertEquals("Yvan", author.getFamilyName());
        assertEquals("Gaspard", author.getGivenNames());
        assertEquals(AuthorRole.COLORIST, author.getRole());
        assertEquals("1988", author.getBirthDate().orElse(null));
        assertNull(author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("418237638", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000465172890", oIv.get());

        author = authors.get(3);
        assertEquals("Manfré", author.getFamilyName());
        assertEquals("Mariella", author.getGivenNames());
        assertEquals(AuthorRole.TRANSLATOR, author.getRole());
        assertNull(author.getBirthDate().orElse(null));
        assertNull(author.getDeathDate().orElse(null));
        assertNull(author.getRealAuthor());
        oIv = author.getIdentifierValue(Identifier.SID_KBNL);
        assertTrue(oIv.isPresent());
        assertEquals("377277630", oIv.get());
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000443816392", oIv.get());

        final List<Series> allSeries = book.getSeries();
        assertNotNull(allSeries);
        assertEquals(1, allSeries.size());

        final Series series;

        series = allSeries.get(0);
        assertEquals("De buitengewone reis", series.getTitle());
        assertEquals("1", series.getNumber());
    }

    @Test
    void multiResult()
            throws SearchException, CredentialsException, StorageException {
        final Context context = createContext();

        final BookSearchCriteria criteria = new BookSearchCriteria();
        criteria.setRawProductCode("9020612476");
        // this will first hit a multi-result page, take the first book, and fetch that.
        final Book book = searchEngine.searchByIsbn(context, criteria);
        Log.d(TAG, book.toString());

        verify9020612476(book);
    }

    // Test an "old" book where the data is rather unstructured.
    // The parser will do a best-effort.
    @Test
    void parseOldBookXml()
            throws IOException, SAXException {
        final Book book = getFromXml(com.hardbacknutter.nevertoomanybooks.test.
                                          R.raw.kbnl_old_book_xml);

        verify9020612476(book);
    }

    // Test an "old" book where the data is rather unstructured.
    // The parser will do a best-effort.
    @Test
    void parseOldBookHtml()
            throws IOException, SearchException, CredentialsException, StorageException {

        final String locationHeader = "https://webggc.oclc.org/cbs/xslt/DB=2.37/SET=9/TTL=1/SHW?FRST=1";
        final int resId = com.hardbacknutter.nevertoomanybooks.test.R.raw.kbnl_old_book_html;

        final Document document = loadHtml(resId, UTF_8, locationHeader);
        final Book book = new Book();
        searchEngine.parse(document, book);
        Log.d(TAG, book.toString());

        verify9020612476(book);
    }

    @Test
    void parseAuthor01() {
        final String s = "Isaak Judovič Ozimov (1920-1992) (ISNI 0000 0001 2259 0564)";
        final Book book = new Book();
        final KbNlBookHandler kbNlBookHandler =
                new KbNlBookHandler(searchEngine.getParserHelper(), book);

        final List<CurrentData> currentData = List.of(new CurrentData(s, null));
        kbNlBookHandler.parseAuthor(currentData, 0);

        final List<Author> authors = book.getAuthors();
        assertEquals(1, authors.size());

        final Optional<String> oIv;
        final Author author = authors.get(0);

        assertEquals("Ozimov", author.getFamilyName());
        assertEquals("Isaak Judovič", author.getGivenNames());
        assertEquals("1920", author.getBirthDate().orElse(null));
        assertEquals("1992", author.getDeathDate().orElse(null));
        oIv = author.getIdentifierValue(Identifier.SID_ISNI);
        assertTrue(oIv.isPresent());
        assertEquals("0000000122590564", oIv.get());
    }

    @Test
    void parseMagazine()
            throws IOException, SAXException {
        final Book book = getFromXml(com.hardbacknutter.nevertoomanybooks.test.R.raw.kbnl_eos_xml);

        assertEquals("Eos magazine : technologie voor de mens Eos Eos wetenschap",
                     book.getString(DBKey.TITLE, null));
        assertEquals("07720084", book.getString(DBKey.BOOK.ISBN, null));
        assertEquals("851212786", book.requireIdentifierValue(Identifier.SID_KBNL).getSid());

        assertEquals("nld", book.getString(DBKey.BOOK.LANGUAGE, null));
        assertEquals("1983", book.getString(DBKey.BOOK.PUBLICATION_DATE, null));

        assertTrue(book.getString(DBKey.BOOK.DESCRIPTION).startsWith("Ondertitel varieert"));

        final List<Publisher> allPublishers = book.getPublishers();
        assertNotNull(allPublishers);
        assertEquals(1, allPublishers.size());

        assertEquals("Cabus", allPublishers.get(0).getName());

    }
}
