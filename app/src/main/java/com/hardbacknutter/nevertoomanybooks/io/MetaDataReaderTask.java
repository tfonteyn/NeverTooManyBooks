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
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.MTask;

class MetaDataReaderTask<METADATA>
        extends MTask<Optional<METADATA>> {

    private static final String TAG = "MetaDataReaderTask";

    @Nullable
    private MetaDataReader<METADATA> metaDataReader;

    MetaDataReaderTask() {
        super(R.id.TASK_ID_READ_META_DATA, TAG);
    }

    /**
     * Start the task.
     *
     * @param metaDataReader configuration
     */
    @UiThread
    void start(@NonNull final MetaDataReader<METADATA> metaDataReader) {
        this.metaDataReader = metaDataReader;
        execute();
    }

    @Override
    @AnyThread
    public void cancel() {
        synchronized (this) {
            super.cancel();
            if (metaDataReader != null) {
                metaDataReader.cancel();
            }
        }
    }

    @Override
    @WorkerThread
    @NonNull
    protected Optional<METADATA> doWork()
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {
        final Context context = ServiceLocator.getInstance().getLocalizedAppContext();


        //noinspection DataFlowIssue
        return metaDataReader.readMetaData(context);
    }
}
