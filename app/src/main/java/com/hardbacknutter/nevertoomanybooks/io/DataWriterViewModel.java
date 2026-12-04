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
import java.util.Set;
import javax.net.ssl.SSLException;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.MTask;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public abstract class DataWriterViewModel<RESULTS>
        extends ViewModel {

    @NonNull
    private final DataWriterTask<RESULTS> writerTask = new DataWriterTask<>();

    @Override
    protected void onCleared() {
        writerTask.cancel();
    }

    /**
     * Observable to receive progress.
     *
     * @return a {@link TaskProgress} with the progress counter, a text message, ...
     */
    @NonNull
    public LiveData<LiveDataEvent<TaskProgress>> onProgress() {
        return writerTask.onProgress();
    }

    /**
     * Observable to receive failure.
     *
     * @return the result is the Exception
     */
    @NonNull
    public LiveData<LiveDataEvent<Throwable>> onWriteDataFailure() {
        return writerTask.onFailure();
    }

    /**
     * Observable to receive cancellations.
     *
     * @return the result which may be partial
     */
    @NonNull
    public LiveData<LiveDataEvent<RESULTS>> onWriteDataCancelled() {
        return writerTask.onCancelled();
    }

    /**
     * Observable to receive success.
     *
     * @return the result
     */
    @NonNull
    public LiveData<LiveDataEvent<RESULTS>> onWriteDataFinished() {
        return writerTask.onFinished();
    }

    /**
     * Get the underlying helper/worker.
     *
     * @return helper
     */
    @RestrictTo(RestrictTo.Scope.SUBCLASSES)
    @NonNull
    protected abstract DataWriterHelperBase<RESULTS> getDataWriterHelper();

    /**
     * Get a user-displayable name for the destination of the write operation.
     *
     * @param context Current context
     *
     * @return name
     */
    @NonNull
    public abstract String getDestinationDisplayName(@NonNull Context context);

    /**
     * Check if we have sufficient data to start an export.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public abstract boolean isReadyToGo();

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add        {@code true} to add, {@code false} to remove
     * @param recordType to add/remove
     */
    public void setRecordType(final boolean add,
                              @NonNull final RecordType recordType) {
        getDataWriterHelper().setRecordType(add, recordType);
    }

    /**
     * Get the Set of RecordType.
     *
     * @return an immutable Set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        return getDataWriterHelper().getRecordTypes();
    }

    /**
     * Will this write be incremental.
     *
     * @return {@code true} for incremental, {@code false} for full.
     */
    public boolean isIncremental() {
        return getDataWriterHelper().isIncremental();
    }

    /**
     * Will this write be incremental.
     *
     * @param incremental {@code true} for incremental, {@code false} for full.
     */
    public void setIncremental(final boolean incremental) {
        getDataWriterHelper().setIncremental(incremental);
    }

    /**
     * Start the data writer task.
     *
     */
    @UiThread
    public void writeData() {
        writerTask.start(getDataWriterHelper());
    }

    /**
     * Is a task currently running.
     *
     * @return flag
     */
    public boolean isRunning() {
        return writerTask.isActive();
    }

    /**
     * Cancel the given task.
     *
     * @param taskId to cancel
     *
     * @throws IllegalArgumentException (debug) if the taskId does not match
     */
    public void cancelTask(@IdRes final int taskId) {
        if (taskId == writerTask.getTaskId()) {
            writerTask.cancel();
        } else {
            throw new IllegalArgumentException("taskId=" + taskId);
        }
    }

    private static class DataWriterTask<RESULTS>
            extends MTask<RESULTS> {

        private static final String TAG = "DataWriterTask";

        @Nullable
        private DataWriterHelperBase<RESULTS> helper;

        DataWriterTask() {
            super(R.id.TASK_ID_EXPORT, TAG);
        }

        /**
         * Start the task.
         *
         * @param exportHelper configuration
         */
        @UiThread
        void start(@NonNull final DataWriterHelperBase<RESULTS> exportHelper) {
            helper = exportHelper;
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
                throws DataWriterException,
                       CertificateException,
                       CredentialsException,
                       SSLException,
                       StorageException,
                       IOException {
            final Context context = ServiceLocator.getInstance().getLocalizedAppContext();


            //noinspection DataFlowIssue
            return helper.write(context, this);
        }
    }
}
