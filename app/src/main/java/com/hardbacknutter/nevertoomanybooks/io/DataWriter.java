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
 * The interface for classes that write to file-based archives and/or
 * upload (sync) data to an external server.
 *
 * @param <RESULT> the result of the {@link #write} operation.
 */
@FunctionalInterface
public interface DataWriter<RESULT>
        extends Closeable {

    /**
     * Perform a full write.
     *
     * @param context          Current context
     * @param progressListener Progress and cancellation interface
     *
     * @return results summary
     *
     * @throws DataWriterException  on a decoding/parsing of data issue.
     *                              The embedded Exception has the details,
     *                              should be reported to the user,
     *                              but action is optional.
     * @throws CredentialsException on authentication/login failures.
     *                              The user MUST take action on it NOW.
     * @throws CertificateException on failures related to certificates
     *                              The user MUST take action on it NOW.
     * @throws StorageException     on image storage failures.
     *                              The user MUST take action on it NOW.
     * @throws IOException          on generic/other IO failures.
     */
    @WorkerThread
    @NonNull
    RESULT write(@NonNull Context context,
                 @NonNull ProgressListener progressListener)
            throws DataWriterException,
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
}
