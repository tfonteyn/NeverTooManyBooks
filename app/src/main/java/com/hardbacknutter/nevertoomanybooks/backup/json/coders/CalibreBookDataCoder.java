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

import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreBookData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.org.json.JSONException;
import com.hardbacknutter.org.json.JSONObject;

class CalibreBookDataCoder
        implements JsonCoder<CalibreBookData> {

    private final JsonCoder<CalibreLibrary> calibreLibraryCoder;

    /**
     * Constructor.
     *
     * @param calibreLibraryCoder parent coder
     */
    CalibreBookDataCoder(@NonNull final JsonCoder<CalibreLibrary> calibreLibraryCoder) {
        this.calibreLibraryCoder = calibreLibraryCoder;
    }

    @NonNull
    @Override
    public JSONObject encode(@NonNull final CalibreBookData calibreBookData)
            throws JSONException {

        final JSONObject data = new JSONObject();

        final Optional<CalibreLibrary> oLibrary = calibreBookData.getCalibreLibrary();
        if (oLibrary.isPresent()) {
            data.put(DBKey.FK_CALIBRE_LIBRARY, calibreLibraryCoder.encodeReference(oLibrary.get()));
            data.put(DBKey.CALIBRE.BOOK.ID, calibreBookData.getCalibreBookId());
            data.put(DBKey.CALIBRE.BOOK.UUID, calibreBookData.getCalibreBookUuid());

            final String fileFormat = calibreBookData.getFileFormat();
            if (!fileFormat.isEmpty()) {
                data.put(DBKey.CALIBRE.BOOK.MAIN_FORMAT, fileFormat);
            }
        }
        return data;
    }

    @Nullable
    @Override
    public CalibreBookData decode(@NonNull final JSONObject data)
            throws JSONException {

        return calibreLibraryCoder
                .decodeReference(data)
                .map(library -> decode(library, data))
                .orElse(null);
    }

    /**
     * Decode the data using the pre-decoded library.
     *
     * @param library to use
     * @param data    to decode
     *
     * @return a new CalibreBookData instance, or {@code null} if decoding failed
     */
    @SuppressWarnings("TypeMayBeWeakened")
    @Nullable
    CalibreBookData decode(@NonNull final CalibreLibrary library,
                           @NonNull final JSONObject data) {

        final int id = data.optInt(DBKey.CALIBRE.BOOK.ID);
        if (id == 0) {
            return null;
        }

        final String uuid = data.optString(DBKey.CALIBRE.BOOK.UUID);
        final String format = data.optString(DBKey.CALIBRE.BOOK.MAIN_FORMAT, null);

        return new CalibreBookData(library.getId(), id, uuid, format);
    }
}
