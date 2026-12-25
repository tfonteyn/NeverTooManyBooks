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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.Cancellable;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.merging.IdentifierValuePruner;
import com.hardbacknutter.nevertoomanybooks.searchengines.AuthorResolver;
import com.hardbacknutter.nevertoomanybooks.searchengines.AuthorResolverHelper;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchEngine;
import com.hardbacknutter.nevertoomanybooks.searchengines.SearchException;

import org.jsoup.nodes.Document;

public final class DnbAuthorResolver
        implements AuthorResolver {

    @NonNull
    private final DnbSearchEngine searchEngine;
    /**
     * Param 1: SRU query.
     * <p>
     * Hardcoded to return a single result for now.
     */
    private static final String SRU_URL = "https://services.dnb.de/sru/authorities?"
                                          + "version=1.1"
                                          + "&operation=searchRetrieve"
                                          + "&query=%1$s"
                                          + "&recordSchema=MARC21-xml"
                                          + "&maximumRecords=1";
    private final IdentifierValuePruner identifierValuePruner;

    /**
     * Private Constructor.
     *
     * @param searchEngine the engine
     */
    @VisibleForTesting
    DnbAuthorResolver(@NonNull final DnbSearchEngine searchEngine) {
        this.searchEngine = searchEngine;
        identifierValuePruner = new IdentifierValuePruner();
    }

    /**
     * Private Constructor.
     *
     * @param context Current context
     * @param caller  a {@link Cancellable} which can forward requests
     *                to the (internal) {@link DnbSearchEngine}
     */
    @VisibleForTesting
    private DnbAuthorResolver(@NonNull final Context context,
                              @Nullable final Cancellable caller) {
        this(EngineId.Dnb.createSearchEngine(context));
        searchEngine.setCaller(caller);
    }

    /**
     * Constructor.
     *
     * @param context      Current context
     * @param searchEngine the engine which is requesting this resolver
     *
     * @return new instance
     */
    @NonNull
    public static List<AuthorResolver> create(@NonNull final Context context,
                                              @NonNull final SearchEngine searchEngine) {

        if (AuthorResolverHelper.isEnabled(EngineId.Dnb)) {
            final AuthorResolver ar;
            if (searchEngine instanceof DnbSearchEngine) {
                ar = new DnbAuthorResolver((DnbSearchEngine) searchEngine);
            } else {
                ar = new DnbAuthorResolver(context, searchEngine);
            }
            return List.of(ar);
        }
        return List.of();
    }

    @Override
    @WorkerThread
    public boolean resolve(@NonNull final Context context,
                           @NonNull final Author author)
            throws SearchException, CredentialsException {

        final Optional<String> oIv = author.getIdentifierValue(Identifier.SID_DNB)
                                           .map(Identifier.Value::getSid);
        // no id, give up
        if (oIv.isEmpty()) {
            return false;
        }

        final String query = "nid=" + oIv.get();
        final String url = String.format(SRU_URL, URLEncoder
                .encode(query, StandardCharsets.UTF_8)
                .replace("+", "%20"));

        final Document document = searchEngine.loadXml(context, url, null);

        if (!searchEngine.isCancelled()) {
            final Author found = parse(document);
            if (found != null) {
                boolean modified = author.merge(context, found);
                if (author.isSameName(found) && !author.isExactSameName(found)) {
                    // correct diacritics difference
                    author.setName(found.getFamilyName(), found.getGivenNames());
                    modified = true;
                }
                return modified;
            }
        }

        return false;
    }

    @VisibleForTesting
    @Nullable
    Author parse(@NonNull final Document document) {

        final DnbBookParser.DnbParser parser = new DnbBookParser
                .DnbParser(document, identifierValuePruner);

        // There will only be one or none
        final List<Author> authors = parser.authors("100");
        if (authors.isEmpty()) {
            return null;
        }

        final Author author = authors.get(0);

        final List<Identifier.Value> ivs = parser.identifiers(Identifier.EntityType.Author);

        // add the DNB identifier as the first in the list
        final Identifier.Value value = parser.sid(Identifier.EntityType.Author);
        if (value != null) {
            ivs.add(0, value);
        }

        identifierValuePruner.prune(ivs);
        if (!ivs.isEmpty()) {
            author.setIdentifierValues(ivs);
        }
        return author;
    }
}
