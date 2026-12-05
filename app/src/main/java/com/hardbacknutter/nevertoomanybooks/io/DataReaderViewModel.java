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
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.MTask;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

/**
 * Encapsulates the tasks for reading metadata and data.
 * Provide observers, start/cancel and status methods.
 *
 * @param <METADATA> the result object from a {@link DataReader#readMetaData(Context)}
 * @param <RESULT>  the result object from a {@link DataReader#read(Context, ProgressListener)}
 */
public abstract class DataReaderViewModel<METADATA, RESULT>
        extends ViewModel {

    private final MetaDataReaderTask<METADATA> metaDataTask = new MetaDataReaderTask<>();
    private final DataReaderTask<METADATA, RESULT> readerTask = new DataReaderTask<>();

    @Override
    protected void onCleared() {
        metaDataTask.cancel();
        readerTask.cancel();
    }

    /**
     * Observable to receive progress.
     *
     * @return a {@link TaskProgress} with the progress counter, a text message, ...
     */
    @NonNull
    public LiveData<LiveDataEvent<TaskProgress>> onProgress() {
        return readerTask.onProgress();
    }

    /**
     * Observable to receive failure.
     *
     * @return the result is the Exception
     */
    @NonNull
    public LiveData<LiveDataEvent<Throwable>> onReadMetaDataFailure() {
        return metaDataTask.onFailure();
    }

    /**
     * Observable to receive cancellations.
     *
     * @return the result which may be partial
     */
    @NonNull
    public LiveData<LiveDataEvent<Optional<METADATA>>> onReadMetaDataCancelled() {
        return metaDataTask.onCancelled();
    }

    /**
     * Observable to receive success.
     *
     * @return the result
     */
    @NonNull
    public LiveData<LiveDataEvent<Optional<METADATA>>> onReadMetaDataFinished() {
        return metaDataTask.onFinished();
    }

    /**
     * Observable to receive failure.
     *
     * @return the result is the Exception
     */
    @NonNull
    public LiveData<LiveDataEvent<Throwable>> onReadDataFailure() {
        return readerTask.onFailure();
    }

    /**
     * Observable to receive cancellations.
     *
     * @return the result which may be partial
     */
    @NonNull
    public LiveData<LiveDataEvent<RESULT>> onReadDataCancelled() {
        return readerTask.onCancelled();
    }

    /**
     * Observable to receive success.
     *
     * @return the result
     */
    @NonNull
    public LiveData<LiveDataEvent<RESULT>> onReadDataFinished() {
        return readerTask.onFinished();
    }

    /**
     * Start the metadata reader task.
     *
     * @param metaDataReader to use
     */
    @UiThread
    protected void readMetaData(@NonNull final MetaDataReader<METADATA> metaDataReader) {
        metaDataTask.start(metaDataReader);
    }

    /**
     * Start the data reader task.
     *
     * @param dataReader to use
     */
    @UiThread
    protected void readData(@NonNull final DataReader<METADATA, RESULT> dataReader) {
        readerTask.start(dataReader);
    }

    /**
     * Is a task currently running.
     *
     * @return flag
     */
    public boolean isRunning() {
        return metaDataTask.isActive() || readerTask.isActive();
    }

    /**
     * Cancel the given task.
     *
     * @param taskId to cancel
     *
     * @throws IllegalArgumentException (debug) if the taskId does not match
     */
    public void cancelTask(@IdRes final int taskId) {
        if (taskId == metaDataTask.getTaskId()) {
            metaDataTask.cancel();

        } else if (taskId == readerTask.getTaskId()) {
            readerTask.cancel();
        } else {
            throw new IllegalArgumentException("taskId=" + taskId);
        }
    }

    private static class DataReaderTask<METADATA, RESULTS>
            extends MTask<RESULTS> {

        private static final String TAG = "DataReaderTask";

        @Nullable
        private DataReader<METADATA, RESULTS> dataReader;

        DataReaderTask() {
            super(R.id.TASK_ID_IMPORT, TAG);
        }

        /**
         * Start the task.
         *
         * @param dataReader configuration
         */
        @UiThread
        void start(@NonNull final DataReader<METADATA, RESULTS> dataReader) {
            this.dataReader = dataReader;
            execute();
        }

        @Override
        @AnyThread
        public void cancel() {
            synchronized (this) {
                super.cancel();
                if (dataReader != null) {
                    dataReader.cancel();
                }
            }
        }

        @Override
        @WorkerThread
        @NonNull
        protected RESULTS doWork()
                throws DataReaderException,
                       CredentialsException,
                       CertificateException,
                       StorageException,
                       IOException {

            final Context context = ServiceLocator.getInstance().getLocalizedAppContext();

            //noinspection DataFlowIssue
            return dataReader.read(context, this);
        }
    }
}
