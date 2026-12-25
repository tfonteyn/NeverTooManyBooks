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

package com.hardbacknutter.nevertoomanybooks.searchengines.openlibrary;

import android.content.Context;
import android.util.Log;

import java.io.IOException;

import com.hardbacknutter.nevertoomanybooks.BaseDBTest;
import com.hardbacknutter.nevertoomanybooks.TestProgressListener;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;
import com.hardbacknutter.org.json.JSONObject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("LongLine")
class AuthorParseTest
        extends BaseDBTest {

    private static final String TAG = "AuthorParseTest";

    private OpenLibraryAuthorResolver resolver;
    private AuthorParser authorParser;

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();
        final Context context = createContext();

        EngineId.OpenLibrary.getConfig().setHttpLoggingEnabled(true);
        final OpenLibrarySearchEngine searchEngine =
                EngineId.OpenLibrary.createSearchEngine(context);
        searchEngine.setCaller(new TestProgressListener(TAG));

        resolver = new OpenLibraryAuthorResolver(context, searchEngine);
        authorParser = new AuthorParser(context, searchEngine);
    }

    @Test
    void parse_ol20187a()
            throws IOException {

        final JSONObject document = loadJSONObject(com.hardbacknutter.nevertoomanybooks.test
                                                           .R.raw.openlibrary_author_ol20187a);

        final Author author = authorParser.parse(document);
        assertNotNull(author);
        Log.d(TAG, author.toString());

        assertEquals("Vonnegut", author.getFamilyName());
        assertEquals("Kurt", author.getGivenNames());
        assertEquals("1922-11-11", author.getBirthDate().orElse(null));
        assertEquals("2007-04-11", author.getDeathDate().orElse(null));

        assertEquals(4, author.getIdentifierValues().size());
        assertEquals("OL20187A", author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid());
        assertEquals("0000000121386537", author.requireIdentifierValue(Identifier.SID_ISNI).getSid());
        assertEquals("Q49074", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());
        assertEquals("71398958", author.requireIdentifierValue(Identifier.SID_VIAF).getSid());

        assertNull(author.getRealAuthor());

    }

    @Test
    void parse_ps_ol2677446a()
            throws IOException {

        final JSONObject document = loadJSONObject(com.hardbacknutter.nevertoomanybooks.test
                                                           .R.raw.openlibrary_author_ps_ol2677446a);

        Author author = authorParser.parse(document);
        assertNotNull(author);
        Log.d(TAG, author.toString());

        assertEquals("Tiptree Jr.", author.getFamilyName());
        assertEquals("James", author.getGivenNames());

        assertEquals("1915-08-24", author.getBirthDate().orElse(null));
        assertEquals("1987-05-19", author.getDeathDate().orElse(null));

        assertEquals(4, author.getIdentifierValues().size());
        assertEquals("OL2677446A", author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid());
        assertEquals("0000000081419268", author.requireIdentifierValue(Identifier.SID_ISNI).getSid());
        assertEquals("Q234928", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());
        assertEquals("62099890", author.requireIdentifierValue(Identifier.SID_VIAF).getSid());

        author = author.getRealAuthor();
        assertNotNull(author);
        assertEquals("Sheldon", author.getFamilyName());
        assertEquals("Alice Bradley", author.getGivenNames());

    }

    @Test
    void liveSearchAsimov_with_sid()
            throws SearchException, CredentialsException {
        final Context context = createContext();

        final Author author = new Author("Asimov", "Isaac");
        // force resolving using the sid
        author.setIdentifierValue(Identifier.SID_OPEN_LIBRARY, "OL34221A");

        final boolean resolved = resolver.resolve(context, author);
        assertTrue(resolved);
        Log.d(TAG, author.toString());

        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());
        assertEquals("1920-01-02", author.getBirthDate().orElse(null));
        assertEquals("1992-04-06", author.getDeathDate().orElse(null));

        assertEquals(7, author.getIdentifierValues().size());
        assertEquals("OL34221A", author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid());
        assertEquals("0000000122590564", author.requireIdentifierValue(Identifier.SID_ISNI).getSid());
        assertEquals("Q34981", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());
        assertEquals("24597135", author.requireIdentifierValue(Identifier.SID_VIAF).getSid());
        assertEquals("16667", author.requireIdentifierValue(Identifier.SID_GOODREADS).getSid());
        assertEquals("asimovisaac", author.requireIdentifierValue(Identifier.SID_LIBRARY_THING).getSid());

        final String pic = author.getTmpPictureFileSpec().orElse(null);
        assertNotNull(pic);
        assertTrue(pic.endsWith("_openlibrary_OL34221A_0_.jpg"));
    }


    @Test
    void liveSearchAsimov_without_sid()
            throws SearchException, CredentialsException {
        final Context context = createContext();

        final Author author = new Author("Asimov", "Isaac");
        // no sid: force resolving using a query

        final boolean resolved = resolver.resolve(context, author);
        assertTrue(resolved);
        Log.d(TAG, author.toString());

        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());

        assertEquals(1, author.getIdentifierValues().size(),
                     "2026-02-23: CAN FAIL WITH zero results which is a site problem");
        assertEquals("OL34221A", author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid(),
                     "2026-02-23: CAN FAIL WITH: OL14991429A which is a site problem");

        final String pic = author.getTmpPictureFileSpec().orElse(null);
        assertNotNull(pic);
        assertTrue(pic.endsWith("_openlibrary_OL34221A_0_.jpg"));
    }
}
