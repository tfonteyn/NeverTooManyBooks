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

package com.hardbacknutter.nevertoomanybooks.searchengines;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import java.util.List;
import java.util.Locale;

import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.database.SynchronizedDb;
import com.hardbacknutter.nevertoomanybooks.core.database.Synchronizer;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.network.HttpNotFoundException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.database.dao.AuthorDao;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.util.logger.LoggerFactory;

public final class AuthorResolverHelper {

    private static final String TAG = "AuthorResolverHelper";

    /**
     * Pref key.
     * "[engine].resolve.authors.[resolver]"
     */
    private static final String PK_RESOLVE_AUTHORS = ".resolve.authors.";


    private final AuthorDao authorDao;
    private final SynchronizedDb db;
    private List<AuthorResolver> cachedResolvers;

    /**
     * Constructor.
     */
    public AuthorResolverHelper() {
        db = ServiceLocator.getInstance().getDb();
        authorDao = ServiceLocator.getInstance().getAuthorDao();
    }

    /**
     * An engine using its own resolver.
     *
     * @param engineId both requester and resolver
     *
     * @return flag
     */
    public static boolean isEnabled(@NonNull final EngineId engineId) {
        return isEnabled(engineId, engineId, true);
    }

    /**
     * An engine using a given resolver.
     *
     * @param engine   the requester
     * @param resolver the resolver
     * @param defValue default
     *
     * @return flag
     */
    public static boolean isEnabled(@NonNull final EngineId engine,
                                    @NonNull final EngineId resolver,
                                    final boolean defValue) {

        return engine.isEnabled()
               && ServiceLocator.getInstance().getSharedPreferences()
                                .getBoolean(getPreferenceKey(engine, resolver), defValue);
    }

    /**
     * Construct the full preference key for the given engine.
     *
     * @param engine both requester and resolver
     *
     * @return key
     *
     * @see #getPreferenceKey(EngineId, EngineId)
     */
    @NonNull
    public static String getPreferenceKey(@NonNull final EngineId engine) {
        return getPreferenceKey(engine, engine);
    }

    /**
     * Construct the full preference key for the given engine.
     *
     * @param engine   the requester
     * @param resolver the resolver
     *
     * @return key
     *
     * @see #getPreferenceKey(EngineId)
     */
    @NonNull
    public static String getPreferenceKey(@NonNull final EngineId engine,
                                          @NonNull final EngineId resolver) {
        return engine.getPreferenceKey() + PK_RESOLVE_AUTHORS + resolver.getPreferenceKey();
    }

    /**
     * Get a list of the supported resolvers for the given engine.
     * The list is cached locally.
     *
     * @param context      Current context
     * @param searchEngine to use
     *
     * @return list
     */
    @NonNull
    private List<AuthorResolver> getResolvers(@NonNull final Context context,
                                              @NonNull final SearchEngine searchEngine) {
        if (cachedResolvers == null) {
            cachedResolvers = searchEngine.getEngineId()
                                          .getAuthorResolver(context, searchEngine);
        }
        return cachedResolvers;
    }

    /**
     * Run the resolvers for the given engine, for all authors of the given book.
     * Uses the Book, or when not available, the site {@link Locale}.
     * <p>
     * The authors are modified as needed, but <strong>NOT written</strong> to the database.
     * <p>
     * Any {@link SearchException} will cause an abort but is deemed NOT critical.
     * This may result in some authors having been processed, while others have not.
     *
     * @param context      Current context
     * @param searchEngine requesting the resolve action
     * @param book         with authors
     *
     * @throws CredentialsException on authentication/login failures
     */
    @WorkerThread
    public void resolve(@NonNull final Context context,
                        @NonNull final SearchEngine searchEngine,
                        @NonNull final Book book)
            throws CredentialsException {

        final Locale userLocale = context.getResources().getConfiguration().getLocales().get(0);
        final Locale locale = book.getLocale(userLocale)
                                  .orElseGet(() -> searchEngine.getLocale(context));

        try {
            resolve(context, searchEngine, locale, book.getAuthors(), false, false);
        } catch (@NonNull final StorageException na) {
            // not applicable as we pass in "doStore=false"
        } catch (@NonNull final SearchException e) {
            // Avoid cluttering the logfile.
            if (e.getCause() instanceof HttpNotFoundException) {
                // Simple warn msg for a 404
                final String isbn = book.getRawProductCode();
                final String info = isbn.isEmpty() ? book.getTitle() : isbn;
                LoggerFactory.getLogger().w(TAG, "404|Failed to resolve authors for book=" + info);
            } else {
                // unknown/other error
                LoggerFactory.getLogger().e(TAG, e);
            }
        }
    }

    /**
     * Run the resolvers.
     * <p>
     * Note that the resolvers will access the network, hence this method must
     * only be called from a WorkerThread.
     * <p>
     * Any {@link SearchException} or {@code StorageException} will cause an abort.
     * When {@code doStore} is {@code true} all database writes happen in a transaction
     * which will be aborted, but the authors in the list authors may have been modified!
     * <strong>ALL results should be discarded in this case</strong>
     *
     * @param context      Current context
     * @param searchEngine to use
     * @param locale       for author updates
     * @param authors      list to process
     * @param doMerge      flag;
     *                     {@code true} to force a lookup/merge with the database BEFORE
     *                     resolving an author. {@code false} to skip.
     * @param doStore      flag;
     *                     {@code true} to write all modifications directly to the database,
     *                     {@code false} not to.
     *
     * @return {@code true} if any {@link Author}s were modified; {@code false} otherwise
     *
     * @throws CredentialsException on authentication/login failures
     * @throws SearchException      on generic exceptions (wrapped) during search
     * @throws StorageException     on image storage failures
     */
    @WorkerThread
    boolean resolve(@NonNull final Context context,
                    @NonNull final SearchEngine searchEngine,
                    @NonNull final Locale locale,
                    @NonNull final List<Author> authors,
                    final boolean doMerge,
                    final boolean doStore)
            throws CredentialsException, SearchException, StorageException {

        final List<AuthorResolver> resolvers = getResolvers(context, searchEngine);
        boolean result = false;
        Synchronizer.SyncLock txLock = null;
        try {
            if (doStore) {
                txLock = db.beginTransaction(true);
            }
            for (final Author author : authors) {
                if (doMerge) {
                    // Check if we already know this author, and merge its data if possible
                    authorDao.fixId(context, author, locale);
                    if (author.getId() > 0) {
                        // do NOT merge the book-fields!
                        authorDao.findById(author.getId())
                                 .ifPresent(found -> author.merge(context, found, false));
                    }
                }

                for (final AuthorResolver resolver : resolvers) {
                    final boolean modified = resolver.resolve(context, author);
                    if (modified && doStore) {
                        authorDao.update(context, author, locale);
                    }
                    result = modified || result;
                }
            }
            if (doStore) {
                db.setTransactionSuccessful();
            }
        } finally {
            if (doStore) {
                db.endTransaction(txLock);
            }
        }
        return result;
    }
}
