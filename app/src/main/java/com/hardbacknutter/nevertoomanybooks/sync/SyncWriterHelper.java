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
package com.hardbacknutter.nevertoomanybooks.sync;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.io.DataWriter;
import com.hardbacknutter.nevertoomanybooks.io.DataWriterException;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;

public class SyncWriterHelper
        implements DataWriter<ResultCounters> {

    private static final String ERROR_SYNC_SERVER_NULL = "syncServer";

    /** Extra arguments for specific writers. The writer must define them. */
    private final Bundle extraArgs = new Bundle();
    /** <strong>What</strong> is going to be exported. */
    @NonNull
    private final EnumSet<RecordType> recordTypes = EnumSet.noneOf(RecordType.class);
    @SuppressWarnings("FieldNotUsedInToString")
    @Nullable
    private DataWriter<ResultCounters> dataWriter;
    /** <strong>Where</strong> we write to. */
    @Nullable
    private final SyncServer syncServer;
    /** If a book no longer exists on the server, should we delete the local book. */
    private boolean deleteLocalBooks;
    /**
     * Do an incremental export. Definition of incremental depends on the writer.
     * <ul>
     *     <li>{@code false}: all books</li>
     *     <li>{@code true}: books added/updated</li>
     * </ul>
     */
    private boolean incremental;

    /**
     * Constructor.
     *
     * @param syncServerId to write to
     */
    SyncWriterHelper(@NonNull final SyncServerId syncServerId) {
        this.syncServer = syncServerId.create();

        // set the default
        addRecordType(RecordType.Books, RecordType.Cover);
    }

    @NonNull
    SyncServer getSyncServer() {
        return Objects.requireNonNull(syncServer, ERROR_SYNC_SERVER_NULL);
    }

    /**
     * Add the given {@link RecordType}s. Typically used to set the defaults.
     *
     * @param recordTypes to add
     */
    @SuppressWarnings("WeakerAccess")
    public void addRecordType(@NonNull final RecordType... recordTypes) {
        if (recordTypes.length > 0) {
            this.recordTypes.addAll(Arrays.asList(recordTypes));
        }
    }

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add         {@code true} to add, {@code false} to remove
     * @param recordTypes to add/remove
     */
    public void setRecordType(final boolean add,
                              @NonNull final RecordType... recordTypes) {
        if (recordTypes.length > 0) {
            if (add) {
                this.recordTypes.addAll(Arrays.asList(recordTypes));
            } else {
                Arrays.asList(recordTypes).forEach(this.recordTypes::remove);
            }
        }
    }

    /**
     * Get the Set of RecordType.
     *
     * @return the set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        // sanity check
        recordTypes.remove(RecordType.MetaData);
        return recordTypes;
    }

    /**
     * Will this write be incremental.
     *
     * @return {@code true} for incremental, {@code false} for full.
     */
    public boolean isIncremental() {
        return incremental;
    }

    /**
     * Will this write be incremental.
     *
     * @param incremental {@code true} for incremental, {@code false} for full.
     */
    public void setIncremental(final boolean incremental) {
        this.incremental = incremental;
    }

    /**
     * Set the flag to delete locale books or not.
     * <p>
     * Dev. note: There is no 'get' as we ALWAYS want the default to be 'false'
     *
     * @param deleteLocalBooks flag
     */
    void setDeleteLocalBooks(final boolean deleteLocalBooks) {
        this.deleteLocalBooks = deleteLocalBooks;
    }

    @NonNull
    Bundle getExtraArgs() {
        return extraArgs;
    }

    @NonNull
    @WorkerThread
    public ResultCounters write(@NonNull final Context context,
                                @NonNull final ProgressListener progressListener)
            throws DataWriterException,
                   CertificateException,
                   CredentialsException,
                   StorageException,
                   IOException {

        Objects.requireNonNull(syncServer, ERROR_SYNC_SERVER_NULL);
        if (getRecordTypes().isEmpty()) {
            throw new IllegalArgumentException("helper.getRecordTypes().isEmpty()");
        }

        try {
            dataWriter = syncServer.createWriter(context,
                                                 getRecordTypes(),
                                                 isIncremental(),
                                                 deleteLocalBooks,
                                                 extraArgs);
            return dataWriter.write(context, progressListener);
        } finally {
            close();
        }
    }

    public void close()
            throws IOException {
        synchronized (this) {
            if (dataWriter != null) {
                dataWriter.close();
                dataWriter = null;
            }
        }
    }

    /**
     * Request to cancel the operation.
     * <p>
     * Override if the implementation needs to clean up or cancel something.
     */
    @AnyThread
    public void cancel() {
        synchronized (this) {
            if (dataWriter != null) {
                dataWriter.cancel();
            }
        }
    }

    @Override
    @NonNull
    public String toString() {
        return "SyncWriterHelper{"
               + "DataWriterHelperBase{"
               + "recordTypes=" + recordTypes
               + ", incremental=" + isIncremental()
               + '}'
               + ", syncServer=" + syncServer
               + ", deleteLocalBooks=" + deleteLocalBooks
               + ", extraArgs=" + extraArgs
               + '}';
    }
}
