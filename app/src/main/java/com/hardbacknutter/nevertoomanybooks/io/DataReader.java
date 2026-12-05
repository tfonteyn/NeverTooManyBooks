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
package com.hardbacknutter.nevertoomanybooks.io;

import android.content.Context;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import java.io.Closeable;
import java.io.IOException;
import java.security.cert.CertificateException;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;

/**
 * The interface for classes that read from file-based archives and/or
 * download (sync) data from an external server.
 *
 * @param <METADATA> the result object from a {@link DataReader#readMetaData(Context)}
 * @param <RESULT>   the result object from a {@link DataReader#read(Context, ProgressListener)}
 */
@FunctionalInterface
public interface DataReader<METADATA, RESULT>
        extends MetaDataReader<METADATA>, Closeable {

    /**
     * Checks if the current archive looks valid.
     * This should usually be limited to looking at the meta-data.
     * <p>
     * The default implementation does nothing.
     *
     * @param context Current context
     *
     * @throws DataReaderException  on a decoding/parsing of data issue.
     *                              The embedded Exception has the details,
     *                              should be reported to the user,
     *                              but action is optional.
     * @throws CredentialsException on authentication/login failures
     *                              The user MUST take action on it NOW.
     * @throws CertificateException on failures related to certificates.
     *                              The user MUST take action on it NOW.
     * @throws IOException          on generic/other IO failures
     */
    @WorkerThread
    default void validate(@NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {
        // do nothing
    }

    /**
     * Perform a full read.
     *
     * @param context          Current context
     * @param progressListener Progress and cancellation interface
     *
     * @return results summary
     *
     * @throws DataReaderException  on a decoding/parsing of data issue.
     *                              The embedded Exception has the details,
     *                              should be reported to the user,
     *                              but action is optional.
     * @throws CredentialsException on authentication/login failures
     *                              The user MUST take action on it NOW.
     * @throws CertificateException on failures related to certificates.
     *                              The user MUST take action on it NOW.
     * @throws StorageException     on image storage failures
     *                              The user MUST take action on it NOW.
     * @throws IOException          on generic/other IO failures
     */
    @WorkerThread
    @NonNull
    RESULT read(@NonNull Context context,
                @NonNull ProgressListener progressListener)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   StorageException,
                   IOException;

    /**
     * Request to cancel the operation.
     * <p>
     * Override if the implementation needs to clean up or cancel something.
     */
    @AnyThread
    default void cancel() {
        // do nothing
    }

    /**
     * Called when the operation is finished.
     * <p>
     * Override if the implementation needs to close something.
     *
     * @throws IOException on generic/other IO failures
     */
    @Override
    default void close()
            throws IOException {
        // do nothing
    }

    /**
     * How to handle already existing data.
     */
    enum Updates {
        /** skip updates entirely. Current data is untouched. */
        Skip,
        /** Overwrite current data with incoming data. */
        Overwrite,
        /** check the "update_date" field and only import newer data. */
        OnlyNewer
    }
}
