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
import android.content.SharedPreferences;
import android.database.Cursor;

import androidx.annotation.AnyThread;
import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.HttpNotFoundException;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.ISODateParser;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.database.CursorRow;
import com.hardbacknutter.nevertoomanybooks.database.cleaning.Purger;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.StripInfoDao;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.io.DataWriter;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.org.json.JSONException;
import com.hardbacknutter.util.logger.LoggerFactory;

public class StripInfoWriter
        implements DataWriter<ResultCounters> {

    /** Log tag. */
    private static final String TAG = "StripInfoWriter";
    /** Export configuration. */
    private final boolean deleteLocalBook;
    /** Export configuration. */
    private final boolean incremental;

    private final long mappedBookshelfId;

    @NonNull
    private final CollectionFormUploader collectionForm;
    @NonNull
    private final DateParser<LocalDateTime> dateParser;
    @NonNull
    private final BookDao bookDao;
    @NonNull
    private final StripInfoDao stripInfoDao;
    @SuppressWarnings("FieldCanBeLocal")
    private ResultCounters results;

    /**
     * Constructor.
     *
     * @param context         Current context
     * @param bookshelfId   Set the bookshelf from which the books will be collected.
     *                      Set to {@code 0} to fetch all books regardless of shelf.
     * @param incremental     flag: if the last-sync-date setting should
     *                        be used to do an incremental write
     * @param deleteLocalBook flag: delete the local book if it no longer exists on the remote
     */
    StripInfoWriter(@NonNull final Context context,
                    @IntRange(from = 0) final long bookshelfId,
                    final boolean incremental,
                    final boolean deleteLocalBook) {
        this.deleteLocalBook = deleteLocalBook;
        this.incremental = incremental;

        this.mappedBookshelfId = bookshelfId;

        final ServiceLocator serviceLocator = ServiceLocator.getInstance();
        bookDao = serviceLocator.getBookDao();
        stripInfoDao = serviceLocator.getStripInfoDao();

        this.dateParser = new ISODateParser(ServiceLocator
                                                    .getInstance()
                                                    .getSystemLocaleList()
                                                    .get(0));
        collectionForm = new CollectionFormUploader(context);
    }

    @Override
    @AnyThread
    public void cancel() {
        collectionForm.cancel();
    }

    @WorkerThread
    @Override
    @NonNull
    public ResultCounters write(@NonNull final Context context,
                                @NonNull final ProgressListener progressListener)
            throws IOException {

        results = new ResultCounters();

        progressListener.setIndeterminate(true);
        progressListener.publishProgress(
                0, context.getString(R.string.progress_msg_connecting));
        // reset; won't take effect until the next publish call.
        progressListener.setIndeterminate(null);

        final LocalDateTime dateSince = getDateSince();

        try (Cursor cursor = bookDao.fetchBooksForExportToStripInfo(mappedBookshelfId, dateSince)) {
            int delta = 0;
            long lastUpdate = 0;
            progressListener.setMaxPos(cursor.getCount());

            while (cursor.moveToNext() && !progressListener.isCancelled()) {
                final Book book = Book.from(cursor);
                // We linked with the StripInfo data, which might be null
                if (book.getIdentifierValue(Identifier.SID_STRIP_INFO).isPresent()) {
                    // if it isn't then we have all fields available in the cursor.
                    // Construct the data object here instead of doing a second trip
                    // to the database.
                    final StripInfoCollectionData collectionData =
                            new StripInfoCollectionData(new CursorRow(cursor));
                    book.setStripInfoCollectionData(collectionData);
                }
                
                pushChanges(book);

                delta++;
                final long now = System.currentTimeMillis();
                if ((now - lastUpdate) > progressListener.getUpdateIntervalInMs()) {
                    progressListener.publishProgress(delta, book.getTitle());
                    lastUpdate = now;
                    delta = 0;
                }
            }
        }

        // always set the sync date!
        ServiceLocator.getInstance().getSharedPreferences()
                      .edit()
             .putString(StripInfoHandler.PK_LAST_SYNC, LocalDateTime.now(ZoneOffset.UTC).format(
                     DateTimeFormatter.ISO_LOCAL_DATE_TIME))
             .apply();
        return results;
    }

    @Nullable
    private LocalDateTime getDateSince() {
        final SharedPreferences prefs = ServiceLocator.getInstance().getSharedPreferences();
        if (incremental) {
            return dateParser.parse(prefs.getString(StripInfoHandler.PK_LAST_SYNC, null))
                                  .orElse(null);
        }
        return null;
    }

    /**
     * Send the changes.
     *
     * @param book to send
     *
     * @throws IOException on generic/other IO failures
     */
    private void pushChanges(final Book book)
            throws IOException {
        try {
            collectionForm.send(book);
            results.booksUpdated++;
            return;

        } catch (@NonNull final HttpNotFoundException e404) {
            // The book no longer exists on the server.
            if (deleteLocalBook) {
                bookDao.delete(book);
                results.booksDeleted++;
            } else {
                // keep the local book, but remove the stripInfo data for it.
                stripInfoDao.delete(book);
                book.remove(Identifier.SID_STRIP_INFO);
                book.remove(StripInfoCollectionData.BKEY);
                results.booksUpdated++;
            }
        } catch (@NonNull final JSONException e) {
            LoggerFactory.getLogger().e(TAG, e, "bookId=" + book.getId());
        }
    }

    @Override
    public void close() {
        new Purger().purge();
    }
}
