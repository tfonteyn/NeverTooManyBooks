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

import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;

public interface MetaDataReader<METADATA> {

    /**
     * Read the meta-data about what we'll attempt to import.
     *
     * @param context Current context
     *
     * @return Optional with {@link METADATA}
     *
     * @throws DataReaderException  on a decoding/parsing of data issue.
     *                              The embedded Exception has the details,
     *                              should be reported to the user,
     *                              but action is optional.
     * @throws CredentialsException on authentication/login failures.
     *                              The user MUST take action on it NOW.
     * @throws CertificateException on failures related to certificates
     *                              The user MUST take action on it NOW.
     * @throws IOException          on generic/other IO failures
     */
    @WorkerThread
    @NonNull
    default Optional<METADATA> readMetaData(@NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {
        return Optional.empty();
    }

    /**
     * Request to cancel the operation.
     * <p>
     * Override if the implementation needs to clean up or cancel something.
     */
    @AnyThread
    default void cancel() {

    }
}
