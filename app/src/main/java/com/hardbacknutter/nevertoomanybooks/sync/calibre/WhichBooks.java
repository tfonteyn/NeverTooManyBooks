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

package com.hardbacknutter.nevertoomanybooks.sync.calibre;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

/**
 * Which books will be including during a push operation.
 */
enum WhichBooks
        implements Parcelable {

    /**
     * All books which were previously synced; across all bookshelves.
     */
    PreviouslySyncedAllBookshelves,
    /**
     * All books which were previously synced; limited to the library mapped bookshelf.
     */
    PreviouslySyncedMappedBookshelfOnly,
    /**
     * All books which were previously synced <strong>and</strong> new books;
     * limited to the library mapped bookshelf.
     */
    MappedBookshelfIncludingNewBooks;

    static final WhichBooks DEFAULT = PreviouslySyncedAllBookshelves;

    /** {@link Parcelable}. */
    public static final Creator<WhichBooks> CREATOR = new Creator<>() {
        @Override
        @NonNull
        public WhichBooks createFromParcel(@NonNull final Parcel in) {
            return values()[in.readInt()];
        }

        @Override
        @NonNull
        public WhichBooks[] newArray(final int size) {
            return new WhichBooks[size];
        }
    };

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(@NonNull final Parcel dest,
                              final int flags) {
        dest.writeInt(ordinal());
    }
}
