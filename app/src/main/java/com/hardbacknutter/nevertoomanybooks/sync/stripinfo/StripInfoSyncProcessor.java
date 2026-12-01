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

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.sync.SyncField;
import com.hardbacknutter.nevertoomanybooks.sync.SyncProcessor;

class StripInfoSyncProcessor
        extends SyncProcessor {

    StripInfoSyncProcessor(@NonNull final Context context,
                                  @NonNull final Builder builder) {
        super(context, builder);
    }

    @NonNull
    @Override
    protected FilterResult filter(@NonNull final SyncField field,
                                  @NonNull final Book currentData) {
        // Always add our sync data field
        if (StripInfoCollectionData.BKEY.equals(field.getKey())) {
            return FilterResult.Add;
        }

        return super.filter(field, currentData);
    }

    @Override
    @WorkerThread
    protected boolean process(@NonNull final Context context,
                              @NonNull final Book currentData,
                              @NonNull final Book incomingData,
                              @NonNull final SyncField field) {
        // Enforce {@link SyncAction#Overwrite} for our sync data field
        return StripInfoCollectionData.BKEY.equals(field.getKey());
    }
}
