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
package com.hardbacknutter.nevertoomanybooks.menus;

import androidx.annotation.NonNull;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.DataHolder;
import com.hardbacknutter.nevertoomanybooks.entities.DataHolderUtils;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;

/**
 * Collects all {@link Identifier}s present
 * and builds/displays a menu suitable for a given {@link Book}.
 * <p>
 * We hide the entire submenu if there are none.
 * <p>
 * 2026-12-24: fixed the ASIN, but at the same time taking the decision
 * that we don't want to support Amazon here. Hence, commenting the ASIN code out.
 * Leaving it commented until/maybe users complain/ask for it.
 */
public class ViewBookOnSiteMenuHandler
        extends ViewOnSiteMenuHandler<DataHolder> {

    /**
     * Constructor.
     */
    public ViewBookOnSiteMenuHandler() {
        super(EnumSet.of(Identifier.EntityType.Book, Identifier.EntityType.Work),
              R.id.SUBMENU_VIEW_BOOK_ON_SITE, R.id.MENU_GROUP_BOOK);
    }

    @NonNull
    List<Identifier.Value> getIdentifierValues(@NonNull final DataHolder data) {
        final List<Identifier.Value> ivs = DataHolderUtils.getSids(DBKey.FK_BOOK, data);

//        // The goal is to check for, or try to construct an ASIN
//        // and add it as-needed/if-possible to the list of identifier values.
//
//        // If we already have an ASIN, return all Identifiers now.
//        if (ivs.stream().map(Identifier.Value::getKey).anyMatch(Identifier.SID_ASIN::equals)) {
//            return ivs;
//        }
//
//        // If possible, derive the ASIN from the ISBN and add it
//        if (data.contains(DBKey.BOOK.ISBN)) {
//            final ProductCode asin = new ASIN(data.getString(DBKey.BOOK.ISBN));
//            if (asin.isValid()) {
//                ivs.add(new Identifier.Value(Identifier.SID_ASIN, asin.asText()));
//            }
//        }
        return ivs;
    }

    @NonNull
    @Override
    Optional<Identifier.Value> getIdentifierValue(@NonNull final DataHolder data,
                                                  @NonNull Identifier.EntityType entityType,
                                                  @NonNull final String key) {
        final Optional<Identifier.Value> oSid = DataHolderUtils.getSid(DBKey.FK_BOOK, data,
                                                                       entityType, key);
        if (oSid.isPresent()) {
            return oSid;
        }

//        // If a non-present ASIN was requested, generate it.
//        // This will work as it already worked in getSids or we should
//        // not get here with Identifier.SID_ASIN as the key.
//        if (Identifier.SID_ASIN.equals(key) && data.contains(DBKey.BOOK.ISBN)) {
//            final ProductCode asin = new ASIN(data.getString(DBKey.BOOK.ISBN));
//            if (asin.isValid()) {
//                return Optional.of(asin.asText());
//            }
//        }
        return Optional.empty();
    }
}
