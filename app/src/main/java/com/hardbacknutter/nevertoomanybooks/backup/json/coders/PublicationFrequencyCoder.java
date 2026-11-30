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

package com.hardbacknutter.nevertoomanybooks.backup.json.coders;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.PublicationFrequency;
import com.hardbacknutter.org.json.JSONException;
import com.hardbacknutter.org.json.JSONObject;

public class PublicationFrequencyCoder
        implements JsonCoder<PublicationFrequency> {

    @NonNull
    @Override
    public JSONObject encode(@NonNull final PublicationFrequency publicationFrequency)
            throws JSONException {
        final JSONObject out = new JSONObject();

        out.put(DBKey.PUBLICATION_FREQUENCY.TYPE, publicationFrequency.getType().getId());
        out.put(DBKey.PUBLICATION_FREQUENCY.CADENCE, publicationFrequency.getCadence());
        out.put(DBKey.PUBLICATION_FREQUENCY.IS_ORDINAL, publicationFrequency.isOrdinal());

        return out;
    }

    @Nullable
    @Override
    public PublicationFrequency decode(@NonNull final JSONObject data)
            throws JSONException {

        final PublicationFrequency.Type type = PublicationFrequency.Type.byId(
                data.getInt(DBKey.PUBLICATION_FREQUENCY.TYPE));
        final int cadence = data.getInt(DBKey.PUBLICATION_FREQUENCY.CADENCE);
        final boolean isOrdinal = data.getBoolean(DBKey.PUBLICATION_FREQUENCY.IS_ORDINAL);

        return new PublicationFrequency(type, cadence, isOrdinal);
    }
}
