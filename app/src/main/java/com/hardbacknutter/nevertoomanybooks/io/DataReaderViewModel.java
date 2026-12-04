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
import androidx.annotation.RestrictTo;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.MTask;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public abstract class DataReaderViewModel<METADATA, RESULTS>
        extends ViewModel {

    private final MetaDataReaderTask<METADATA, RESULTS> metaDataTask =
            new MetaDataReaderTask<>();
    private final DataReaderTask<METADATA, RESULTS> readerTask =
            new DataReaderTask<>();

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
    public LiveData<LiveDataEvent<RESULTS>> onReadDataCancelled() {
        return readerTask.onCancelled();
    }

    /**
     * Observable to receive success.
     *
     * @return the result
     */
    @NonNull
    public LiveData<LiveDataEvent<RESULTS>> onReadDataFinished() {
        return readerTask.onFinished();
    }

    /**
     * Get the underlying helper/worker.
     *
     * @return helper
     */
    @RestrictTo(RestrictTo.Scope.SUBCLASSES)
    @NonNull
    protected abstract DataReaderHelperBase<METADATA, RESULTS> getDataReaderHelper();

    /**
     * Get a user-displayable name for the source of the read operation.
     *
     * @param context Current context
     *
     * @return name
     */
    @NonNull
    public abstract String getSourceDisplayName(@NonNull Context context);

    /**
     * Check if we have sufficient data to start an import.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public abstract boolean isReadyToGo();

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add         {@code true} to add, {@code false} to remove
     * @param recordTypes to add/remove
     */
    public void setRecordType(final boolean add,
                              @NonNull final RecordType... recordTypes) {
        getDataReaderHelper().setRecordType(add, recordTypes);
    }

    /**
     * Get the Set of {@link RecordType}.
     *
     * @return a new Set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        return getDataReaderHelper().getRecordTypes();
    }

    /**
     * Get the {@link DataReader.Updates} setting.
     *
     * @return setting
     */
    @NonNull
    public DataReader.Updates getUpdateOption() {
        return getDataReaderHelper().getUpdateOption();
    }

    /**
     * Called <strong>after</strong> the radiobutton is changed either by the user or by code.
     *
     * @param updateOption to set
     */
    public void setUpdateOption(@NonNull final DataReader.Updates updateOption) {
        getDataReaderHelper().setUpdateOption(updateOption);
    }

    /**
     * Get the previously read metadata.
     *
     * @return metadata; will be empty if {@link #readMetaData()} has not been called yet.
     */
    @NonNull
    public Optional<METADATA> getMetaData() {
        return getDataReaderHelper().getMetaData();
    }

    /**
     * Start the metadata reader task.
     */
    @UiThread
    public void readMetaData() {
        metaDataTask.start(getDataReaderHelper());
    }

    /**
     * Start the data reader task.
     */
    @UiThread
    public void readData() {
        readerTask.start(getDataReaderHelper());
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

    private static class MetaDataReaderTask<METADATA, RESULTS>
            extends MTask<Optional<METADATA>> {

        private static final String TAG = "MetaDataReaderTask";

        @Nullable
        private DataReaderHelperBase<METADATA, RESULTS> helper;

        MetaDataReaderTask() {
            super(R.id.TASK_ID_READ_META_DATA, TAG);
        }

        /**
         * Start the task.
         *
         * @param helper configuration
         */
        @UiThread
        void start(@NonNull final DataReaderHelperBase<METADATA, RESULTS> helper) {
            this.helper = helper;
            execute();
        }

        @Override
        @AnyThread
        public void cancel() {
            synchronized (this) {
                super.cancel();
                if (helper != null) {
                    helper.cancel();
                }
            }
        }

        @Override
        @WorkerThread
        @NonNull
        protected Optional<METADATA> doWork()
                throws DataReaderException,
                       CertificateException,
                       CredentialsException,
                       StorageException,
                       IOException {
            final Context context = ServiceLocator.getInstance().getLocalizedAppContext();


            //noinspection DataFlowIssue
            return helper.readMetaData(context);
        }
    }

    private static class DataReaderTask<METADATA, RESULTS>
            extends MTask<RESULTS> {

        private static final String TAG = "DataReaderTask";

        @Nullable
        private DataReaderHelperBase<METADATA, RESULTS> helper;

        DataReaderTask() {
            super(R.id.TASK_ID_IMPORT, TAG);
        }

        /**
         * Start the task.
         *
         * @param helper configuration
         */
        @UiThread
        void start(@NonNull final DataReaderHelperBase<METADATA, RESULTS> helper) {
            this.helper = helper;
            execute();
        }

        @Override
        @AnyThread
        public void cancel() {
            synchronized (this) {
                super.cancel();
                if (helper != null) {
                    helper.cancel();
                }
            }
        }

        @Override
        @WorkerThread
        @NonNull
        protected RESULTS doWork()
                throws CertificateException,
                       CredentialsException,
                       DataReaderException,
                       StorageException,
                       IOException {
            final Context context = ServiceLocator.getInstance().getLocalizedAppContext();


            //noinspection DataFlowIssue
            return helper.read(context, this);
        }
    }
}
