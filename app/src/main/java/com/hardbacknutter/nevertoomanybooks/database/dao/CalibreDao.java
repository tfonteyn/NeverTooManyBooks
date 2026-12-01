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
package com.hardbacknutter.nevertoomanybooks.database.dao;

import android.content.Context;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.NoSuchElementException;

import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreBookData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;

public interface CalibreDao {

    /**
     * Delete, update existing or insert the Calibre data for the given {@link Book}.
     *
     * @param context Current context
     * @param book    to process
     *
     * @return {@code true} if any changes were made
     *
     * @throws NoSuchElementException (debug)
     */
    boolean insertOrUpdate(@NonNull Context context,
                           @NonNull Book book);

    /**
     * Store the Calibre data for the given {@link Book}.
     * <p>
     * A new {@link CalibreLibrary} is added, an existing one is NOT updated.
     *
     * @param context Current context
     * @param book    to process
     *
     * @return {@code true} if an insert was done.
     *         {@code false} if no insert was <strong>attempted</strong>
     *
     * @throws NoSuchElementException (debug)
     */
    boolean insert(@NonNull Context context,
                   @NonNull Book book);

    /**
     * Update the Calibre data for the given {@link Book}.
     * <p>
     * A new {@link CalibreLibrary} is added, an existing one is NOT updated.
     *
     * @param context Current context
     * @param book    to process
     *
     * @return {@code true} if any changes were made
     *
     * @throws NoSuchElementException (debug)
     */
    boolean update(@NonNull Context context,
                   @NonNull Book book);

    /**
     * Delete all data related to Calibre for the given book.
     * The Calibre specific fields are left in the {@link Book} object.
     *
     * @param book to process
     */
    void delete(@NonNull Book book);

    /**
     * Check that a book with the passed Calibre UUID exists and return the id of the book, or zero.
     *
     * @param uuid Calibre UUID
     *
     * @return id of the book, or 0 'new' if not found
     */
    @IntRange(from = 0)
    long getBookIdFromCalibreUuid(@NonNull String uuid);

    /**
     * Get the Calibre data for the given local book id.
     *
     * @param bookId the local book id
     *
     * @return data
     */
    @Nullable
    CalibreBookData getByBookId(@IntRange(from = 1) long bookId);
}
