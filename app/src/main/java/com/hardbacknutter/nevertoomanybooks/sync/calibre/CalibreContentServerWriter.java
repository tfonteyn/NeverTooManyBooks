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

import android.content.Context;
import android.database.Cursor;
import android.os.LocaleList;

import androidx.annotation.AnyThread;
import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.HttpNotFoundException;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.ISODateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RealNumberParser;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.core.utils.LocaleListUtils;
import com.hardbacknutter.nevertoomanybooks.database.cleaning.Purger;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookRepository;
import com.hardbacknutter.nevertoomanybooks.database.dao.CalibreDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.CalibreLibraryDao;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.io.DataWriter;
import com.hardbacknutter.nevertoomanybooks.io.DataWriterException;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.coders.BookCoder;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.coders.CalibreBookJsonKey;
import com.hardbacknutter.org.json.JSONArray;
import com.hardbacknutter.org.json.JSONException;
import com.hardbacknutter.org.json.JSONObject;
import com.hardbacknutter.util.logger.LoggerFactory;

/**
 * Export <strong>all</strong> libraries currently present on the server.
 * <p>
 * If the user asked for "new and updated books" only,
 * the 'last-sync-date' from the library is used to only fetch books added/modified
 * later than this timestamp FROM THE LOCAL DATABASE.
 * <p>
 * Each local book is compared to the remote book 'last-modified' date to
 * decide to update it or not.
 * <p>
 * We only UPDATE books which exist on the server.
 * We're not pushing new books to the server !
 */
class CalibreContentServerWriter
        implements DataWriter<ResultCounters> {

    /** Log tag. */
    private static final String TAG = "CalibreServerWriter";

    @NonNull
    private final CalibreContentServer server;
    /** Export configuration. */
    private final boolean doCovers;
    /** Export configuration. */
    private final boolean deleteLocalBook;
    @NonNull
    private final CalibreLibrary library;
    private final WhichBooks whichBooks;
    /** Export configuration. */
    private final boolean incremental;

    @NonNull
    private final DateParser<LocalDateTime> dateParser;
    private final BookRepository bookRepository;
    private final BookDao bookDao;
    private final CalibreDao calibreDao;
    private final CalibreLibraryDao calibreLibraryDao;
    private final BookCoder bookCoder;
    private ResultCounters results;

    /**
     * Constructor.
     *
     * @param context         Current context
     * @param library         to sync to
     * @param whichBooks      to push; See {@link CalibreSyncServer#BKEY_WHICH_BOOKS}
     * @param recordTypes     the record types to write
     * @param incremental     flag: if {@link CalibreLibrary#getLastSyncDateAsString()}
     *                        should be used to do an incremental write
     * @param deleteLocalBook flag: delete the local book if it no longer exists
     *                        on the remote
     *
     * @throws CertificateException on failures related to certificates.
     */
    CalibreContentServerWriter(@NonNull final Context context,
                               @NonNull final CalibreLibrary library,
                               @NonNull final WhichBooks whichBooks,
                               @NonNull final Set<RecordType> recordTypes,
                               final boolean incremental,
                               final boolean deleteLocalBook)
            throws CertificateException {

        this.library = library;
        this.whichBooks = whichBooks;

        this.incremental = incremental;
        this.deleteLocalBook = deleteLocalBook;

        this.doCovers = recordTypes.contains(RecordType.Cover);

        final ServiceLocator serviceLocator = ServiceLocator.getInstance();
        bookDao = serviceLocator.getBookDao();
        bookRepository = new BookRepository(context);

        calibreDao = serviceLocator.getCalibreDao();
        calibreLibraryDao = serviceLocator.getCalibreLibraryDao();

        server = new CalibreContentServer.Builder(context).build();

        dateParser = new ISODateParser(serviceLocator.getSystemLocaleList().get(0));

        final LocaleList userLocales = context.getResources().getConfiguration().getLocales();
        final List<Locale> allLocales = LocaleListUtils.asList(userLocales);
        final RealNumberParser realNumberParser = new RealNumberParser(allLocales);
        bookCoder = new BookCoder(dateParser, realNumberParser);
    }

    @Override
    @AnyThread
    public void cancel() {
        server.cancel();
    }

    @IntRange(from = 0)
    private long getMappedBookshelfId() {
        if (whichBooks == WhichBooks.PreviouslySyncedMappedBookshelfOnly
            || whichBooks == WhichBooks.MappedBookshelfIncludingNewBooks) {
            return library.getMappedBookshelfId();
        } else {
            // WhichBooks.PreviouslySyncedAllBookshelves
            return 0;
        }
    }

    private boolean isPushNewBooks() {
        return whichBooks == WhichBooks.MappedBookshelfIncludingNewBooks
               && server.isPluginInstalled(1, 1, 0);
    }

    @WorkerThread
    @Override
    @NonNull
    public ResultCounters write(@NonNull final Context context,
                                @NonNull final ProgressListener progressListener)
            throws DataWriterException,
                   IOException {

        results = new ResultCounters();

        progressListener.setIndeterminate(true);
        progressListener.publishProgress(
                0, context.getString(R.string.progress_msg_connecting));
        // reset; won't take effect until the next publish call.
        progressListener.setIndeterminate(null);

        try {
            server.readMetaData();
            server.verifyLibraryExists(context, library);

            final boolean pushNewBooks = isPushNewBooks();

            @Nullable
            final LocalDateTime dateSince = getDateSince(library);

            // we handle book objects in batches
            final int pageSize = server.getBooksPerPushRequest();
            int offset = 0;

            // Limit the database fetch to the mapped shelf only as required.
            @IntRange(from = 0)
            final long mappedBookshelfId = getMappedBookshelfId();

            try (Cursor cursor = bookDao.fetchBooksForExportToCalibre(mappedBookshelfId,
                                                                      dateSince)) {
                // The total number of books which we'll be processing
                final int totalBooks = cursor.getCount();
                progressListener.setMaxPos(totalBooks);
                // The delta value for updating the progress dialog.
                // It's reset to 0 after a fixed time interval.
                int delta = 0;
                // The currentTimeMillis of the last time we updated the progress dialog.
                long lastUpdate = 0;

                while (offset < totalBooks && !progressListener.isCancelled()) {
                    // The size of the current batch, either a full page, or the last page
                    final int batchSize = Math.min(pageSize, totalBooks - offset);
                    // The last page was empty, we're done
                    if (batchSize == 0) {
                        break;
                    }

                    // The books which already exist on the server.
                    // Pre-alloc the MAXIMUM size.
                    // Key: the remote calibre book id
                    final Map<Integer, Book> existingBooks = new HashMap<>(batchSize);

                    // The books which don't exist on the server.
                    // if {@code pushNewBooks} is not set, this list will stay empty.
                    final List<Book> newBooks = new ArrayList<>();

                    // Read the cursor and populate existingBooks/newBooks
                    // We'll be changing the arrays, so preserve the real count
                    separateExistingAndNewBooks(cursor, batchSize, pushNewBooks,
                                                existingBooks, newBooks);

                    if (!existingBooks.isEmpty()) {
                        // The remote book id's for our existing books.
                        final List<Integer> remoteBookIds = new ArrayList<>(existingBooks.keySet());
                        // Fetch their data from the Calibre server
                        final JSONObject remoteBookData = fetchExistingBooks(remoteBookIds);

                        for (final int remoteBookId : remoteBookIds) {
                            // Use the server fetched id, to get the local existing book.
                            // This way we simply skip local books which
                            // no longer exist on the server.
                            final Book localBook = existingBooks.get(remoteBookId);

                            //noinspection DataFlowIssue
                            if (pushExistingBook(context, localBook, remoteBookData)) {
                                // remove the processed book
                                existingBooks.remove(remoteBookId);
                            }

                            results.booksProcessed++;

                            // Show progress
                            delta++;
                            final long now = System.currentTimeMillis();
                            if ((now - lastUpdate) > progressListener.getUpdateIntervalInMs()) {
                                progressListener.publishProgress(
                                        delta, String.join("\n", results.createReport(context)));
                                lastUpdate = now;
                                delta = 0;
                            }
                        }

                        // Clean up or delete the books left over.
                        // These no longer exist on the server.
                        // No progress shown, we're assuming this will be minimal/fast
                        if (!existingBooks.isEmpty()) {
                            cleanupServerDeletedBooks(existingBooks);
                        }
                    }

                    // Push new books if required
                    if (pushNewBooks && !newBooks.isEmpty()) {
                        for (final Book localBook : newBooks) {
                            // null as we don't have to merge identifiers
                            final JSONObject calibreData = encodeBook(context, library,
                                                                      true,
                                                                      localBook, null);
                            pushNewBook(context, library, calibreData, localBook);
                            results.booksProcessed++;

                            // Show progress
                            delta++;
                            final long now = System.currentTimeMillis();
                            if ((now - lastUpdate) > progressListener.getUpdateIntervalInMs()) {
                                progressListener.publishProgress(
                                        delta, String.join("\n", results.createReport(context)));
                                lastUpdate = now;
                                delta = 0;
                            }
                        }
                    }

                    // Advance the offset for the next batch
                    offset += batchSize;
                }
            }
        } catch (@NonNull final JSONException e) {
            throw new DataWriterException(e);
        }

        // always set the sync date!
        library.setLastSyncDate(LocalDateTime.now(ZoneOffset.UTC));
        calibreLibraryDao.update(library);

        return results;
    }

    /**
     * Read all rows from the cursor, and split the resulting books
     * in an existing-books map, and (if required) a new-books list.
     *
     * @param cursor          to read
     * @param batchSize       how many rows to process
     * @param pushingNewBooks flag; if we're going to push the new books later on
     * @param existingBooks   collection of books with Calibre id
     * @param newBooks        collection of books without calibre id;
     *                        Only added to if {@code pushingNewBooks} is {@code true}
     */
    private void separateExistingAndNewBooks(@NonNull final Cursor cursor,
                                             final int batchSize,
                                             final boolean pushingNewBooks,
                                             @NonNull final Map<Integer, Book> existingBooks,
                                             @NonNull final List<Book> newBooks) {

        for (int i = 0; i < batchSize && cursor.moveToNext(); i++) {
            final Book book = Book.from(cursor);

            final Optional<CalibreBookData> calibreBookData = book.getCalibreBookData();
            if (calibreBookData.isPresent()) {
                // the book was previously synced.
                final int calibreBookId = calibreBookData.get().getCalibreBookId();
                existingBooks.put(calibreBookId, book);

            } else if (pushingNewBooks) {
                // it was never synced before and we want to push it
                newBooks.add(book);
            }
        }
    }

    @Nullable
    private LocalDateTime getDateSince(@NonNull final CalibreLibrary library) {
        if (incremental) {
            return dateParser.parse(library.getLastSyncDateAsString()).orElse(null);
        }
        return null;
    }

    /**
     * Connect to the Calibre server and fetch the Calibre book data for the given ids.
     *
     * @param ids Calibre numerical ids of books to get
     *
     * @return book data
     *
     * @throws IOException on generic/other IO failures
     */
    @NonNull
    private JSONObject fetchExistingBooks(@NonNull final List<Integer> ids)
            throws IOException {

        final String libraryStringId = library.getLibraryStringId();

        // Books deleted on the server will not cause errors here
        // as they simply will be omitted by the server

        if (server.isPluginInstalled()) {
            // minimal set of "last_modified" and "identifiers"
            return server.prepForPushing(libraryStringId, ids);
        } else {
            // full book objects
            return server.getBooksById(libraryStringId, ids);
        }
    }

    /**
     * For each pair of local and remote books,
     * check if the local one is newer, and push those to the server.
     * <p>
     * Dev. note: The endpoint can only handle one book at a time.
     *
     * @param context        Current context
     * @param localBook      to process
     * @param remoteBookData to process
     *
     * @return {@code true} if there was a matching remote book id.
     *         {@code false} if there was <strong>none</strong>.
     *
     * @throws IOException on generic/other IO failures
     */
    private boolean pushExistingBook(@NonNull final Context context,
                                     @NonNull final Book localBook,
                                     @NonNull final JSONObject remoteBookData)
            throws IOException {

        // Don't decode the full calibreBook!
        // We only have/need the last-modified and the identifier fields
        final int calibreBookId = localBook.getCalibreBookData().orElseThrow().getCalibreBookId();
        final JSONObject remoteBook = remoteBookData.optJSONObject(String.valueOf(calibreBookId));
        // If the book was deleted on the server, remoteBook will be null.
        // We handle cleaning those up after all existing books have been processed
        if (remoteBook != null) {
            // If the local data is newer,
            if (isLocalBookNewer(localBook, remoteBook)) {
                // encode the new data we need to push
                final JSONObject changes = encodeBook(context, library, false,
                                                      localBook, remoteBook);
                pushChanges(library, localBook, changes);
            }
            return true;
        } else {
            return false;
        }
    }

    /**
     * Either delete the book, or just remove the books Calibre data.
     *
     * @param existingBooks to process
     */
    private void cleanupServerDeletedBooks(@NonNull final Map<Integer, Book> existingBooks) {
        for (final Book book : existingBooks.values()) {
            if (deleteLocalBook) {
                bookDao.delete(book);
                results.booksDeleted++;
            } else {
                // keep the book but remove the calibre data for it
                calibreDao.delete(book);
                book.setCalibreBookData(null);
            }

            results.booksProcessed++;
        }
        // micro optimization....
        existingBooks.clear();
    }

    /**
     * Encode the changes and return them.
     *
     * @param context         Current context
     * @param library         the library to which the given book belongs
     * @param pushingNewBooks flag; are we CURRENTLY pushing new books.
     *                        Used for accurate result reporting
     * @param book            to potentially push to the server
     * @param remoteBook      (optional) the remote book to get the identifiers from
     *                        (to merge with potential local identifiers)
     *
     * @return encoded changes
     *
     * @throws JSONException upon any parsing error
     * @throws IOException   on generic/other IO failures
     */
    @NonNull
    private JSONObject encodeBook(@NonNull final Context context,
                                  @NonNull final CalibreLibrary library,
                                  final boolean pushingNewBooks,
                                  @NonNull final Book book,
                                  @Nullable final JSONObject remoteBook)
            throws IOException {
        @Nullable
        final JSONObject calibreBookIdentifiers =
                remoteBook != null ? remoteBook.optJSONObject(CalibreBookJsonKey.IDENTIFIERS)
                                   : null;

        final JSONObject changes = bookCoder.encode(library, calibreBookIdentifiers, book);
        if (doCovers && bookCoder.encodeCovers(context, book, changes)) {
            if (remoteBook == null) {
                results.imagesCreated++;
            } else {
                results.imagesUpdated++;
            }
        }

        return changes;
    }

    /**
     * Check if the local book is newer than the remote book.
     *
     * @param book        local
     * @param calibreBook from the server
     *
     * @return flag
     */
    private boolean isLocalBookNewer(@NonNull final Book book,
                                     @NonNull final JSONObject calibreBook) {
        final Optional<LocalDateTime> localDate = book.getLastModified(dateParser);
        final Optional<LocalDateTime> remoteDate = bookCoder
                .decodeDate(calibreBook, CalibreBookJsonKey.LAST_MODIFIED);

        // Both should always be present, but paranoia...
        return localDate.isPresent() && remoteDate.isPresent()
               // is our data newer then the server data ?
               && localDate.get().isAfter(remoteDate.get());
    }

    /**
     * Push the changes for a single book.
     *
     * @param library     the library to update
     * @param book        to send
     * @param calibreData fields to update on the server
     *
     * @throws IOException on generic/other IO failures
     */
    private void pushChanges(@NonNull final CalibreLibrary library,
                             @NonNull final Book book,
                             @NonNull final JSONObject calibreData)
            throws IOException {

        final long bookId = book.getId();
        final int calibreBookId = book.getCalibreBookData().orElseThrow().getCalibreBookId();

        try {
            server.pushChanges(library.getLibraryStringId(), calibreBookId, calibreData);
            results.booksUpdated++;

        } catch (@NonNull final HttpNotFoundException e404) {
            // The book no longer exists on the server.
            if (deleteLocalBook) {
                bookDao.delete(book);
                results.booksDeleted++;
            } else {
                // keep the book but remove the calibre data for it
                calibreDao.delete(book);
                book.setCalibreBookData(null);
                results.booksUpdated++;
            }
        } catch (@NonNull final JSONException e) {
            results.booksFailed++;
            LoggerFactory.getLogger().e(TAG, e, "bookId=" + bookId);
        }
    }

    /**
     * Push a single new book.
     *
     * @param context     Current context
     * @param library     the library to update
     * @param calibreData fields to update on the server
     * @param book        to update after a successful send
     *
     * @throws IOException on generic/other IO failures
     */
    private void pushNewBook(@NonNull final Context context,
                             @NonNull final CalibreLibrary library,
                             @NonNull final JSONObject calibreData,
                             @NonNull final Book book)
            throws IOException {

        final JSONObject response = server.pushNewBook(library.getLibraryStringId(),
                                                       calibreData,
                                                       book.getId());
        final JSONObject err = response.optJSONObject(Endpoints.RESPONSE_ERROR);
        if (err != null) {
            // TODO: parse the err object for details
            results.booksFailed++;
            return;
        }

        final JSONArray added = response.getJSONArray(Endpoints.NtmbAddBook.Response.ADDED);
        // added: we'll have 1 or none if adding failed
        if (added.isEmpty()) {
            results.booksSkipped++;
            return;
        }

        final JSONObject o = added.getJSONObject(0);
        final int calibreBookId = o.getInt(Endpoints.ID);
        final String calibreBookUuid = o.getString(Endpoints.UUID);

        final CalibreBookData calibreBookData = new CalibreBookData(library.getId(),
                                                                    calibreBookId,
                                                                    calibreBookUuid,
                                                                    null);
        book.setCalibreBookData(calibreBookData);

        try {
            bookRepository.update(context, book, Set.of());
        } catch (@NonNull final StorageException e) {
            // we KNOW we're not updating images, so we should never get here.
            LoggerFactory.getLogger().e(TAG, e);
        }

        results.booksCreated++;
    }

    @Override
    public void close() {
        new Purger().purge();
    }
}
