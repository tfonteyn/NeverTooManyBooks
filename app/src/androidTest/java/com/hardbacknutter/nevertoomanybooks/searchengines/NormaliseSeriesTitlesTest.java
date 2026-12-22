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

package com.hardbacknutter.nevertoomanybooks.searchengines;

import android.content.Context;

import java.util.List;
import java.util.Locale;

import com.hardbacknutter.nevertoomanybooks.BaseDBTest;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Series;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NormaliseSeriesTitlesTest
        extends BaseDBTest {

    private Book book;
    private final Locale dutchLocale = new Locale("nl", "NL");;

    @BeforeEach
    protected void setup()
            throws Exception {
        super.setup();

        book = new Book();
    }

    /** Dutch test data using site locale Dutch. */
    @Test
    void normalise() {
        final Context context = createContext();

        book.add(Series.from("titel, De"));

        SearchEngineUtils.normaliseSeriesTitles(context, dutchLocale, book);

        final List<Series> series = book.getSeries();
        assertEquals(1, series.size());
        assertEquals("De titel", series.get(0).getTitle());
    }

    /** Dutch test data using site locale Dutch. */
    @Test
    void normalise1() {
        final Context context = createContext();

        book.add(Series.from("Dames van de Pillar To Post, De"));

        SearchEngineUtils.normaliseSeriesTitles(context, dutchLocale, book);

        final List<Series> series = book.getSeries();
        assertEquals(1, series.size());
        assertEquals("De Dames van de Pillar To Post", series.get(0).getTitle());
    }

    /** Dutch test data using site locale Dutch. */
    @Test
    void normalise2() {
        final Context context = createContext();

        book.add(Series.from("titel, De"));
        book.add(Series.from("De titel"));

        SearchEngineUtils.normaliseSeriesTitles(context, dutchLocale, book);

        final List<Series> series = book.getSeries();
        assertEquals(1, series.size());
        assertEquals("De titel", series.get(0).getTitle());
    }
}
