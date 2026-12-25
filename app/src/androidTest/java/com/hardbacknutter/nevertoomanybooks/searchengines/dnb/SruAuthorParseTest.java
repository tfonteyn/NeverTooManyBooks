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

package com.hardbacknutter.nevertoomanybooks.searchengines.dnb;

import android.content.Context;
import android.util.Log;

import java.io.IOException;

import com.hardbacknutter.nevertoomanybooks.BaseDBTest;
import com.hardbacknutter.nevertoomanybooks.TestProgressListener;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SruAuthorParseTest
        extends BaseDBTest {

    private static final String TAG = "SruAuthorParseTest";
    private static final String UTF_8 = "UTF-8";

    private DnbAuthorResolver resolver;

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();
        final Context context = createContext();

        EngineId.Dnb.getConfig().setHttpLoggingEnabled(true);
        final DnbSearchEngine searchEngine = EngineId.Dnb.createSearchEngine(context);
        searchEngine.setCaller(new TestProgressListener(TAG));

        resolver = new DnbAuthorResolver(searchEngine);
    }

    @Test
    void parse118646109()
            throws IOException {
        final String locationHeader = "https://services.dnb.de/sru/authorities?version=1.1&operation=searchRetrieve&query=nid%3D118646109&recordSchema=MARC21-xml&maximumRecords=1";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.dnb_sru_author_118646109;

        final Document document = loadXml(resId, UTF_8, locationHeader);

        Author author = resolver.parse(document);
        assertNotNull(author);

        Log.d(TAG, author.toString());

        assertEquals("Asimov", author.getFamilyName());
        assertEquals("Isaac", author.getGivenNames());

        assertEquals("1920-01-02", author.getBirthDate().orElse(null));
        assertEquals("1992-04-06", author.getDeathDate().orElse(null));

        assertEquals("118646109", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        author = author.getRealAuthor();
        assertNull(author);
    }

    @Test
    void parse118678175()
            throws IOException {
        final String locationHeader = "https://services.dnb.de/sru/authorities?version=1.1&operation=searchRetrieve&query=nid%3D118678175&recordSchema=MARC21-xml";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.dnb_sru_author_118678175;

        final Document document = loadXml(resId, UTF_8, locationHeader);

        Author author = resolver.parse(document);
        assertNotNull(author);

        Log.d(TAG, author.toString());

        assertEquals("Dick", author.getFamilyName());
        assertEquals("Philip K.", author.getGivenNames());

        assertEquals("1928-12-16", author.getBirthDate().orElse(null));
        assertEquals("1982-03-02", author.getDeathDate().orElse(null));

        assertEquals("118678175", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        author = author.getRealAuthor();
        assertNull(author);
    }

    @Test
    void parse1300021055()
            throws IOException {
        final String locationHeader = "https://services.dnb.de/sru/authorities?version=1.1&operation=searchRetrieve&query=nid%3D1300021055&recordSchema=MARC21-xml";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.dnb_sru_author_1300021055;

        final Document document = loadXml(resId, UTF_8, locationHeader);

        Author author = resolver.parse(document);
        assertNotNull(author);

        Log.d(TAG, author.toString());

        assertEquals("von Humboldt", author.getFamilyName());
        assertEquals("Dorothee", author.getGivenNames());

        assertEquals("1300021055", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        author = author.getRealAuthor();
        assertNull(author);
    }

    @Test
    void parse128409142()
            throws IOException {

        final String locationHeader = "https://services.dnb.de/sru/authorities?version=1.1&operation=searchRetrieve&query=nid%3D128409142&recordSchema=MARC21-xml";
        final int resId = com.hardbacknutter.nevertoomanybooks.test
                .R.raw.dnb_sru_author_128409142;

        final Document document = loadXml(resId, UTF_8, locationHeader);

        final Author author = resolver.parse(document);
        assertNotNull(author);

        Log.d(TAG, author.toString());

        assertNotNull(author);

        Log.d(TAG, author.toString());

        assertEquals("Flix", author.getFamilyName());
        assertEquals("", author.getGivenNames());

        assertEquals("1976", author.getBirthDate().orElse(null));
        assertNull(author.getDeathDate().orElse(null));

        assertEquals(3, author.getIdentifierValues().size());
        assertEquals("128409142", author.requireIdentifierValue(Identifier.SID_DNB).getSid());
        assertEquals("128409142", author.requireIdentifierValue("de-588").getSid());
        assertEquals("Q114237", author.requireIdentifierValue(Identifier.SID_WIKIDATA).getSid());

        final Author realAuthor = author.getRealAuthor();
        assertNotNull(realAuthor);

        assertEquals("Görmann", realAuthor.getFamilyName());
        assertEquals("Felix", realAuthor.getGivenNames());
        assertEquals("1976", realAuthor.getBirthDate().orElse(null));
        assertNull(realAuthor.getDeathDate().orElse(null));

        assertEquals(2, realAuthor.getIdentifierValues().size());
        assertEquals("1216065012", realAuthor.requireIdentifierValue(Identifier.SID_DNB).getSid());
        assertEquals("1216065012", realAuthor.requireIdentifierValue("de-588").getSid());
    }
}
