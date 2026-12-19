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
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderException;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreSyncServer;

final class SyncReaderHelper
        implements DataReader<SyncReaderMetaData, ResultCounters> {

    /** <strong>What</strong> is going to be imported. */
    @NonNull
    private final EnumSet<RecordType> recordTypes = EnumSet.noneOf(RecordType.class);

    /** <strong>Where</strong> we read from. */
    @NonNull
    private final SyncServer syncServer;

    /** <strong>How</strong> to handle individual fields. Can be {@code null} when unused. */
    @NonNull
    private final SyncProcessor.Builder syncProcessorBuilder;

    /** Extra arguments for specific readers. The reader must define them. */
    private final Bundle extraArgs = new Bundle();

    /**
     * <strong>How</strong> to handle existing books/covers.
     * New Books/Covers are always imported according to {@link #recordTypes}.
     */
    @NonNull
    private Updates updateOption = Updates.Skip;

    @Nullable
    private LocalDateTime syncDate;

    @SuppressWarnings("FieldNotUsedInToString")
    @Nullable
    private DataReader<SyncReaderMetaData, ResultCounters> dataReader;
    @Nullable
    private SyncReaderMetaData metadata;


    /**
     * Constructor.
     *
     * @param context      Current Context
     * @param syncServerId to use
     */
    SyncReaderHelper(@NonNull final Context context,
                     @NonNull final SyncServerId syncServerId) {
        this.syncServer = syncServerId.create();
        this.syncProcessorBuilder = syncServer.createSyncProcessorBuilder(context);

        // set the defaults
        addRecordType(RecordType.Books, RecordType.Cover);

        setUpdateOption(this.syncServer.hasLastUpdateDateField()
                        ? DataReader.Updates.OnlyNewer
                        : DataReader.Updates.Skip);
    }

    /**
     * Add the given {@link RecordType}s.
     *
     * @param recordTypes to add
     *
     * @see #setRecordType(boolean, RecordType...)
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
     * Get the Set of {@link RecordType}.
     *
     * @return a new Set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        // sanity check
        recordTypes.remove(RecordType.MetaData);
        return recordTypes;
    }

    /**
     * Get the {@link Updates} option.
     *
     * @return option
     */
    @NonNull
    public Updates getUpdateOption() {
        return updateOption;
    }

    /**
     * Set the {@link Updates} option.
     *
     * @param updateOption option
     */
    public void setUpdateOption(@NonNull final Updates updateOption) {
        this.updateOption = updateOption;
    }

    /**
     * Get the optional sync-date (cut-off) for use with {@link DataReader.Updates#OnlyNewer}.
     *
     * @return date or {@code null}
     */
    @Nullable
    LocalDateTime getSyncDate() {
        return syncDate;
    }

    /**
     * If we want new-books-only {@link DataReader.Updates#Skip}
     * or new-books-and-updates {@link DataReader.Updates#OnlyNewer},
     * we limit the fetch to the sync-date.
     *
     * @param syncDate date
     */
    void setSyncDate(@Nullable final LocalDateTime syncDate) {
        this.syncDate = syncDate;
    }

    /**
     * Get the location to read from.
     *
     * @return the SyncServer to use
     */
    @NonNull
    SyncServer getSyncServer() {
        return syncServer;
    }

    @NonNull
    Bundle getExtraArgs() {
        return extraArgs;
    }


    /**
     * Check if we have sufficient data to start an import.
     *
     * @return {@code true} if the "Go" button should be made available
     *
     * @throws IllegalArgumentException (debug) for an unsupported syncServer
     */
    boolean isReadyToGo() {
        switch (syncServer.getId()) {
            case Calibre: {
                @SuppressWarnings("deprecation")
                @Nullable
                final CalibreLibrary selected = extraArgs
                        .getParcelable(CalibreSyncServer.BKEY_LIBRARY);
                return selected != null && selected.getTotalBooks() > 0;
            }
            case StripInfo:
                return true;

            default:
                throw new IllegalArgumentException(syncServer.toString());
        }
    }

    @NonNull
    private DataReader<SyncReaderMetaData, ResultCounters> createReader(
            @NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {

        if (getRecordTypes().isEmpty()) {
            throw new IllegalArgumentException("no recordTypes set");
        }

        // URGENT: the intention is to allow the user to configure
        //  the fields in the syncProcessorBuilder!

        return syncServer.createReader(context,
                                       getRecordTypes(), syncProcessorBuilder, syncDate,
                                       getUpdateOption(),
                                       extraArgs);
    }


    /**
     * Read the {@link SyncReaderMetaData} object from the backup.
     *
     * @param context Current context
     *
     * @return Optional with {@link SyncReaderMetaData}
     *
     * @throws DataReaderException  on failure to read the metadata
     * @throws CredentialsException on authentication/login failures
     * @throws CertificateException on failures related to certificates.
     * @throws IOException          on generic/other IO failures
     * @see DataReader
     */
    @NonNull
    public Optional<SyncReaderMetaData> readMetaData(@NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {

        try {
            dataReader = createReader(context);
            final Optional<SyncReaderMetaData> metaData = dataReader.readMetaData(context);
            metadata = metaData.orElse(null);
            return metaData;
        } finally {
            synchronized (this) {
                if (dataReader != null) {
                    dataReader.close();
                    dataReader = null;
                }
            }
        }
    }

    @NonNull
    public Optional<SyncReaderMetaData> getMetaData() {
        return Optional.ofNullable(metadata);
    }

    /**
     * Perform a full read.
     *
     * @param context          Current context
     * @param progressListener Progress and cancellation interface
     *
     * @return results summary
     *
     * @throws DataReaderException      on failure to read the data
     * @throws CredentialsException     on authentication/login failures
     * @throws CertificateException     on failures related to certificates.
     * @throws StorageException         on image storage failures
     * @throws IOException              on generic/other IO failures
     * @throws IllegalArgumentException if there are no record-types to read
     * @see DataReader
     */
    @NonNull
    @WorkerThread
    public ResultCounters read(@NonNull final Context context,
                               @NonNull final ProgressListener progressListener)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   StorageException,
                   IOException {

        if (recordTypes.isEmpty()) {
            throw new IllegalArgumentException("recordTypes.isEmpty()");
        }

        try {
            dataReader = createReader(context);
            return dataReader.read(context, progressListener);
        } finally {
            synchronized (this) {
                if (dataReader != null) {
                    dataReader.close();
                    dataReader = null;
                }
            }
        }
    }

    /**
     * Request to cancel the operation.
     */
    @AnyThread
    public void cancel() {
        synchronized (this) {
            if (dataReader != null) {
                dataReader.cancel();
            }
        }
    }

    @Override
    @NonNull
    public String toString() {
        return "SyncReaderHelper{"
               + "DataReaderHelperBase{"
               + "recordTypes=" + recordTypes
               + ", updateOption=" + getUpdateOption()
               + ", metadata=" + metadata
               + '}'
               + ", syncDate=" + syncDate
               + ", extraArgs=" + extraArgs
               + ", syncProcessorBuilder=" + syncProcessorBuilder
               + ", syncServer=" + syncServer
               + '}';
    }
}
