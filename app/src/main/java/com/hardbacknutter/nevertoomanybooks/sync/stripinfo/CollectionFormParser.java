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
package com.hardbacknutter.nevertoomanybooks.sync.stripinfo;

import android.content.Context;

import androidx.annotation.AnyThread;
import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import com.hardbacknutter.nevertoomanybooks.core.network.HttpCall;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.network.HttpCallFactory;
import com.hardbacknutter.nevertoomanybooks.searchengines.stripinfo.StripInfoSearchEngine;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import okhttp3.Request;

/**
 * <strong>Used by the {@link StripInfoSearchEngine} </strong>
 * <p>
 * Handles the userdata FORM from the <strong>individual book</strong>.
 */
public class CollectionFormParser {

    private static final Pattern STYLE_DISPLAY_NONE_PATTERN =
            Pattern.compile(".*\\bdisplay\\s*:\\s*none\\b.*");

    @NonNull
    private final HttpCallFactory httpCallFactory;

    @NonNull
    private final CollectionParser formParser;
    @Nullable
    private HttpCall httpCall;

    /**
     * Constructor.
     *
     * @param context         Current context
     * @param httpCallFactory to use
     * @param bookshelfMapper mapper for the wishlist/owned flags
     */
    @AnyThread
    public CollectionFormParser(@NonNull final Context context,
                                @NonNull final HttpCallFactory httpCallFactory,
                                @NonNull final BookshelfMapper bookshelfMapper) {

        this.httpCallFactory = httpCallFactory;

        formParser = new CollectionParser(context, bookshelfMapper);
    }

    /**
     * Parse the form ('root') and put the results into the Book.
     *
     * @param optionFrame Element to parse
     * @param externalId  website book id
     * @param book        to store the results in
     *
     * @throws IOException on generic/other IO failures
     */
    @WorkerThread
    public void parse(@NonNull final Element optionFrame,
                      @IntRange(from = 1) final long externalId,
                      @NonNull final Book book)
            throws IOException {

        final Element editCollectionFormLink = optionFrame
                .selectFirst(" p#cf_bewerk_" + externalId);
        if (editCollectionFormLink == null) {
            return;
        }

        final String style = editCollectionFormLink.attr("style").toLowerCase(Locale.ROOT);
        if (STYLE_DISPLAY_NONE_PATTERN.matcher(style).matches()) {
            // there is no userdata
            return;
        }

        final Element a = editCollectionFormLink.selectFirst("a");
        if (a == null) {
            return;
        }
        final String editCollectionUrl = a.attr("href");
        if (editCollectionUrl.isEmpty()) {
            return;
        }

        final StripInfoCollectionData collectionData =
                book.getStripInfoCollectionData().orElseGet(StripInfoCollectionData::new);
        collectionData.setSid(externalId);
        // No longer used
        collectionData.setCollectionId(0);

        // These come from the main page
        final Elements fields = optionFrame.select("input.formfields");
        for (final Element checkbox : fields) {
            final String s = checkbox.attr("onchange");
            if (s.contains(CollectionForm.FLAG_BEZIT)) {
                formParser.parseOwnedFlag(checkbox, book, collectionData);
            } else if (s.contains(CollectionForm.FLAG_GELEZEN)) {
                formParser.parseReadFlag(checkbox, book);
            } else if (s.contains(CollectionForm.FLAG_WISHLIST)) {
                formParser.parseWishListFlag(checkbox, book, collectionData);
            }
        }

        // depending on the 3 flags, one or more links are made visible.
        // "bezit" - I own the book
        // -> a link to load the full collection form, all fields.
        // "gelezen" - I've read it
        // -> an in-place mini form to add the users rating.
        // "wishlist" - add to wishlist
        // -> a link to set a comment; NOT shown if "bezit" is true.
        // The last two are combined if both are set, and "bezit" is not set.

        // We're taking a gamble here... we're always going to call the
        // the full collection form even if "bezit" is not set.
        // This could lead to the site noticing this...

        // Run a fake request to mimic call flow...
        callMarketplace(externalId);

        httpCall = httpCallFactory.createCall();
        // Host, Connection, Accept-Encoding are added by OkHttp
        final Request request = new Request.Builder()
                .get()
                .url(editCollectionUrl)
                .build();

        final Document document = Objects.requireNonNull(
                httpCall.get(request, (response, bis)
                        -> Jsoup.parse(bis, null, editCollectionUrl)));
        httpCall = null;

        final Element form = document.selectFirst(CollectionForm.FORM_COLLECTIE + externalId);
        if (form == null) {
            return;
        }

        formParser.parseRating(form, CollectionForm.CF_SCORE, book);
        formParser.parseDateAcquired(form, CollectionForm.CF_AANKOOPDATUM, book);
        formParser.parsePricePaid(form, CollectionForm.CF_AANKOOPPRIJS, book);
        formParser.parseEdition(form, CollectionForm.CF_DRUK, book);
        formParser.parseAmount(form, CollectionForm.CF_AANTAL, collectionData);
        formParser.parseLocation(form, CollectionForm.CF_LOCATIE, book);

        formParser.parseDigitalFlag(form, CollectionForm.CF_DIGITAAL, book, collectionData);

        formParser.parseNotes(form, CollectionForm.CF_OPMERKING, book);

        book.setStripInfoCollectionData(collectionData);
    }

    private void callMarketplace(final long externalId)
            throws IOException {

        // https://stripinfo.be/marktplaats/te-koop/186609
        httpCall = httpCallFactory.createCall();
        // Host, Connection, Accept-Encoding are added by OkHttp
        final Request request = new Request.Builder()
                .get()
                .url("https://stripinfo.be/marktplaats/te-koop/" + externalId)
                .build();
        // run and ignore the response
        //noinspection ReturnOfNull
        httpCall.get(request, (response, bis) -> null);
        httpCall = null;
    }

    /**
     * Request to cancel the operation.
     */
    @AnyThread
    public void cancel() {
        synchronized (this) {
            if (httpCall != null) {
                httpCall.cancel();
            }
        }
    }
}
