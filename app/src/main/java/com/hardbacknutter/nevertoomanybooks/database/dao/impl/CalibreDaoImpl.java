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
package com.hardbacknutter.nevertoomanybooks.database.dao.impl;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.NoSuchElementException;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.BuildConfig;
import com.hardbacknutter.nevertoomanybooks.core.database.SynchronizedDb;
import com.hardbacknutter.nevertoomanybooks.core.database.SynchronizedStatement;
import com.hardbacknutter.nevertoomanybooks.core.database.TransactionException;
import com.hardbacknutter.nevertoomanybooks.database.CursorRow;
import com.hardbacknutter.nevertoomanybooks.database.DBDefinitions;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.database.dao.CalibreDao;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreBookData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.util.logger.LoggerFactory;

public class CalibreDaoImpl
        extends BaseDaoImpl
        implements CalibreDao {

    private static final String TAG = "CalibreDaoImpl";

    private static final String ERROR_INSERT_FROM = "Insert from\n";
    private static final String ERROR_UPDATE_FROM = "Update from\n";
    private static final String ERROR_NO_CALIBRE_LIBRARY_FOUND_FOR_BOOK =
            "No Calibre Library found for book: ";

    /**
     * Constructor.
     *
     * @param db Database Access
     */
    public CalibreDaoImpl(@NonNull final SynchronizedDb db) {
        super(db, TAG);
    }

    @Nullable
    @Override
    public CalibreBookData getByBookId(@IntRange(from = 1) final long bookId) {
        try (Cursor cursor = db.rawQuery(Sql.FIND_BY_LOCAL_BOOK_ID,
                                         new String[]{String.valueOf(bookId)})) {
            if (cursor.moveToFirst()) {
                final CursorRow rowData = new CursorRow(cursor);
                return new CalibreBookData(rowData);
            }
        }
        return null;
    }

    @Override
    @IntRange(from = 0)
    public long getBookIdFromCalibreUuid(@NonNull final String uuid) {
        try (SynchronizedStatement stmt = db.compileStatement(Sql.FIND_BOOK_ID_BY_CALIBRE_UUID)) {
            stmt.bindString(1, uuid);
            return stmt.simpleQueryForLongOrZero();
        }
    }

    @Override
    public boolean insertOrUpdate(@NonNull final Context context,
                                  @NonNull final Book book)
            throws NoSuchElementException {

        if (BuildConfig.DEBUG /* always */) {
            if (!db.inTransaction()) {
                throw new TransactionException(TransactionException.REQUIRED);
            }
        }

        final CalibreBookData incoming = book.getCalibreBookData().orElseThrow();
        final CalibreBookData existing = getByBookId(book.getId());
        if (existing != null) {
            if (existing.equals(incoming)) {
                return false;
            }

            return update(context, book);

        } else {
            return insert(context, book);
        }
    }

    @Override
    public boolean insert(@NonNull final Context context,
                          @NonNull final Book book)
            throws NoSuchElementException {

        if (BuildConfig.DEBUG /* always */) {
            if (!db.inTransaction()) {
                throw new TransactionException(TransactionException.REQUIRED);
            }
        }

        final CalibreBookData data = book.getCalibreBookData().orElseThrow();

        final Optional<CalibreLibrary> library = data.getCalibreLibrary();
        // In theory the Library will always be present at this point
        // unless the user has duplicated their CCS library and gave it a different name.
        // We're sure they will log an issue if they ever do this and see it fails to sync...
        if (library.isEmpty()) {
            LoggerFactory.getLogger().e(TAG, ERROR_NO_CALIBRE_LIBRARY_FOUND_FOR_BOOK + book);
            return false;
        }

        try (SynchronizedStatement stmt = db.compileStatement(Sql.INSERT)) {
            stmt.bindLong(1, book.getId());
            stmt.bindLong(2, library.get().getId());
            stmt.bindLong(3, data.getCalibreBookId());
            stmt.bindString(4, data.getCalibreBookUuid());
            stmt.bindString(5, data.getFileFormat());

            stmt.executeInsert(() -> ERROR_INSERT_FROM + book);
        }
        return true;
    }

    @Override
    public boolean update(@NonNull final Context context,
                          @NonNull final Book book)
            throws NoSuchElementException {

        if (BuildConfig.DEBUG /* always */) {
            if (!db.inTransaction()) {
                throw new TransactionException(TransactionException.REQUIRED);
            }
        }

        final CalibreBookData data = book.getCalibreBookData().orElseThrow();

        final Optional<CalibreLibrary> library = data.getCalibreLibrary();
        // In theory the Library will always be present at this point
        // unless the user has duplicated their CCS library and gave it a different name.
        // We're sure they will log an issue if they ever do this and see it fails to sync...
        if (library.isEmpty()) {
            LoggerFactory.getLogger().e(TAG, ERROR_NO_CALIBRE_LIBRARY_FOUND_FOR_BOOK + book);
            return false;
        }

        try (SynchronizedStatement stmt = db.compileStatement(Sql.UPDATE)) {
            stmt.bindLong(1, library.get().getId());
            stmt.bindLong(2, data.getCalibreBookId());
            stmt.bindString(3, data.getCalibreBookUuid());
            stmt.bindString(4, data.getFileFormat());

            stmt.bindLong(5, book.getId());

            stmt.executeUpdateDelete(() -> ERROR_UPDATE_FROM + book);
        }
        return true;
    }

    @Override
    public void delete(@NonNull final Book book) {
        try (SynchronizedStatement stmt = db.compileStatement(Sql.DELETE_BY_LOCAL_BOOK_ID)) {
            stmt.bindLong(1, book.getId());
            stmt.executeUpdateDelete(null);
        }
    }

    private static final class Sql {

        static final String INSERT =
                INSERT_INTO_ + DBDefinitions.TBL_CALIBRE_BOOKS.getName()
                + '(' + DBKey.FK_BOOK
                + ',' + DBKey.FK_CALIBRE_LIBRARY
                + ',' + DBKey.CALIBRE.BOOK.ID
                + ',' + DBKey.CALIBRE.BOOK.UUID
                + ',' + DBKey.CALIBRE.BOOK.MAIN_FORMAT
                + ") VALUES (?,?,?,?,?)";

        static final String UPDATE =
                UPDATE_ + DBDefinitions.TBL_CALIBRE_BOOKS.getName()
                + _SET_ + DBKey.FK_CALIBRE_LIBRARY + "=?"
                + ',' + DBKey.CALIBRE.BOOK.ID + "=?"
                + ',' + DBKey.CALIBRE.BOOK.UUID + "=?"
                + ',' + DBKey.CALIBRE.BOOK.MAIN_FORMAT + "=?"
                + _WHERE_ + DBKey.FK_BOOK + "=?";

        /** Get the id of a {@link Book} by its Calibre-book UUID. */
        static final String FIND_BOOK_ID_BY_CALIBRE_UUID =
                SELECT_ + DBKey.FK_BOOK
                + _FROM_ + DBDefinitions.TBL_CALIBRE_BOOKS.getName()
                + _WHERE_ + DBKey.CALIBRE.BOOK.UUID + "=?";

        static final String FIND_BY_LOCAL_BOOK_ID =
                SELECT_ + DBKey.CALIBRE.BOOK.ID
                + ',' + DBKey.CALIBRE.BOOK.UUID
                + ',' + DBKey.CALIBRE.BOOK.MAIN_FORMAT
                + ',' + DBKey.FK_CALIBRE_LIBRARY
                + _FROM_ + DBDefinitions.TBL_CALIBRE_BOOKS.getName()
                + _WHERE_ + DBKey.FK_BOOK + "=?";

        static final String DELETE_BY_LOCAL_BOOK_ID =
                DELETE_FROM_ + DBDefinitions.TBL_CALIBRE_BOOKS.getName()
                + _WHERE_ + DBKey.FK_BOOK + "=?";
    }
}
