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

package com.hardbacknutter.nevertoomanybooks.searchengines.wikidata;

import android.content.Context;
import android.util.Log;

import java.io.IOException;
import java.util.List;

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

class AuthorParseTest
        extends BaseDBTest {

    private static final String TAG = "AuthorParseTest";

    private WikidataAuthorResolver resolver;
    private WikidataAuthorParser authorParser;

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();
        final Context context = createContext();

        EngineId.Wikidata.getConfig().setHttpLoggingEnabled(true);
        final WikidataSearchEngine searchEngine = EngineId.Wikidata.createSearchEngine(context);
        searchEngine.setCaller(new TestProgressListener(TAG));

        resolver = new WikidataAuthorResolver(context, searchEngine);
        authorParser = new WikidataAuthorParser(context, searchEngine);
    }

    @Test
    void parse_q42()
            throws IOException {

        final JSONObject document = loadJSONObject(com.hardbacknutter.nevertoomanybooks.test
                                                           .R.raw.wikidata_author_q42);

        final Author author = authorParser.parse("en", document, "Q42");
        assertNotNull(author);
        Log.d(TAG, author.toString());

        assertEquals("Adams", author.getFamilyName());
        assertEquals("Douglas", author.getGivenNames());
        assertEquals("1952-03-11", author.getBirthDate().orElse(null));
        assertEquals("2001-05-11", author.getDeathDate().orElse(null));

        assertNull(author.getImageUuid().orElse(null));
        assertTrue(author.getTmpPictureFileSpec().orElse("").endsWith("_wikidata_Q42_0_.jpg"));

        final List<Identifier.Value> identifiers = author.getIdentifiers();
        assertTrue(identifiers.size() > 15);
        assertEquals("Q42", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());

        assertEquals("B000AQ2A84", author.requireIdentifierValue(Identifier.SID_ASIN).getSid());
        assertEquals("cb11888092r", author.requireIdentifierValue(Identifier.SID_BNF).getSid());
        assertEquals("75", author.requireIdentifierValue(Identifier.SID_DATABAZE_KNIH).getSid());
        assertEquals("119033364", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        assertEquals("25", author.requireIdentifierValue(Identifier.SID_FANTLAB).getSid());
        assertEquals("4", author.requireIdentifierValue(Identifier.SID_GOODREADS).getSid());
        assertEquals("122", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertEquals("0000000080456315",
                     author.requireIdentifierValue(Identifier.SID_ISNI).getSid());
        assertEquals("068744307", author.requireIdentifierValue(Identifier.SID_KBNL).getSid());
        assertEquals("14651562", author.requireIdentifierValue(Identifier.SID_KBR).getSid());
        assertEquals("n80076765", author.requireIdentifierValue(Identifier.SID_LCCN).getSid());
        assertEquals("adamsdouglas-1",
                     author.requireIdentifierValue(Identifier.SID_LIBRARY_THING).getSid());
        assertEquals("10014", author.requireIdentifierValue(Identifier.SID_NILF).getSid());
        assertEquals("143", author.requireIdentifierValue(Identifier.SID_NOOSFERE).getSid());
        assertEquals("E39PBJxhkQGbbdgtx94vJRmrv3",
                     author.requireIdentifierValue(Identifier.SID_OCLC).getSid());
        assertEquals("OL272947A",
                     author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid());
        assertEquals("68537", author.requireIdentifierValue(Identifier.SID_PORBASE).getSid());
        assertEquals("113230702", author.requireIdentifierValue(Identifier.SID_VIAF).getSid());
    }

    @Test
    void asimov()
            throws SearchException, CredentialsException {
        final Context context = createContext();

        final Author author = new Author("Asimov", "Isaac");

        final boolean resolved = resolver.resolve(context, author);
        assertTrue(resolved);
        Log.d(TAG, author.toString());

        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());
        assertEquals("1920-01-02", author.getBirthDate().orElse(null));
        assertEquals("1992-04-06", author.getDeathDate().orElse(null));

        assertNull(author.getImageUuid().orElse(null));
        assertTrue(author.getTmpPictureFileSpec().orElse("").endsWith("_wikidata_Q34981_0_.jpg"));

        final List<Identifier.Value> identifiers = author.getIdentifiers();
        assertTrue(identifiers.size() > 15);
        assertEquals("Q34981", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());

        assertEquals("46170", author.requireIdentifierValue(Identifier.SID_BEDETHEQUE).getSid());
        assertEquals("cb118892827", author.requireIdentifierValue(Identifier.SID_BNF).getSid());
        assertEquals("79", author.requireIdentifierValue(Identifier.SID_DATABAZE_KNIH).getSid());
        assertEquals("118646109", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        assertEquals("4556848", author.requireIdentifierValue(Identifier.SID_DOUBAN).getSid());
        assertEquals("6", author.requireIdentifierValue(Identifier.SID_FANTLAB).getSid());
        assertEquals("16667", author.requireIdentifierValue(Identifier.SID_GOODREADS).getSid());
        assertEquals("5", author.requireIdentifierValue(Identifier.SID_ISFDB).getSid());
        assertEquals("0000000122590564",
                     author.requireIdentifierValue(Identifier.SID_ISNI).getSid());
        assertEquals("068561504", author.requireIdentifierValue(Identifier.SID_KBNL).getSid());
        assertEquals("14589377", author.requireIdentifierValue(Identifier.SID_KBR).getSid());
        assertEquals("n80126289", author.requireIdentifierValue(Identifier.SID_LCCN).getSid());
        assertEquals("asimovisaac",
                     author.requireIdentifierValue(Identifier.SID_LIBRARY_THING).getSid());
        assertEquals("10133", author.requireIdentifierValue(Identifier.SID_NILF).getSid());
        assertEquals("16", author.requireIdentifierValue(Identifier.SID_NOOSFERE).getSid());
        assertEquals("E39PBJbWxdkyxFMBK6D7rM4jG3",
                     author.requireIdentifierValue(Identifier.SID_OCLC).getSid());
        assertEquals("OL34221A",
                     author.requireIdentifierValue(Identifier.SID_OPEN_LIBRARY).getSid());
        assertEquals("7924", author.requireIdentifierValue(Identifier.SID_PORBASE).getSid());
        assertEquals("24597135", author.requireIdentifierValue(Identifier.SID_VIAF).getSid());
    }
}
