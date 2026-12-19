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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.io.DataWriterViewModel;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;

@SuppressWarnings("WeakerAccess")
public class SyncWriterViewModel
        extends DataWriterViewModel<SyncReaderMetaData, ResultCounters> {

    /** Only used to read the metadata. */
    private SyncReaderHelper syncReaderHelper;
    private SyncWriterHelper syncWriterHelper;

    /**
     * Pseudo constructor.
     *
     * @param context Current Context
     * @param args    all arguments
     */
    public void init(@NonNull final Context context,
                     @NonNull final SyncServerInput args) {
        if (syncWriterHelper == null) {
            final SyncServer syncServer = args.getSyncServerId().create();
            syncReaderHelper = new SyncReaderHelper(context, syncServer);
            syncWriterHelper = new SyncWriterHelper(syncServer);
        }
    }

    /**
     * Get a user-displayable name for the destination of the write operation.
     *
     * @param context Current context
     *
     * @return name
     */
    @NonNull
    public String getDestinationDisplayName(@NonNull final Context context) {
        Objects.requireNonNull(syncWriterHelper, ERROR_SYNC_WRITER_HELPER);
        return syncWriterHelper.getSyncServer().getLabel(context);
    }

    void setDeleteLocalBooks(final boolean deleteLocalBooks) {
        Objects.requireNonNull(syncWriterHelper, ERROR_SYNC_WRITER_HELPER);
        syncWriterHelper.setDeleteLocalBooks(deleteLocalBooks);
    }

    @NonNull
    Bundle getExtraArgs() {
        Objects.requireNonNull(syncWriterHelper, ERROR_SYNC_WRITER_HELPER);
        return syncWriterHelper.getExtraArgs();
    }

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add        {@code true} to add, {@code false} to remove
     * @param recordType to add/remove
     */
    public void setRecordType(final boolean add,
                              @NonNull final RecordType recordType) {
        syncWriterHelper.setRecordType(add, recordType);
    }

    /**
     * Get the Set of RecordType.
     *
     * @return an immutable Set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        return syncWriterHelper.getRecordTypes();
    }

    /**
     * Will this write be incremental.
     *
     * @return {@code true} for incremental, {@code false} for full.
     */
    public boolean isIncremental() {
        return syncWriterHelper.isIncremental();
    }

    /**
     * Will this write be incremental.
     *
     * @param incremental {@code true} for incremental, {@code false} for full.
     */
    public void setIncremental(final boolean incremental) {
        syncWriterHelper.setIncremental(incremental);
    }

    /**
     * Check if we have sufficient data to start an export.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public boolean isReadyToGo() {
        return !syncWriterHelper.getRecordTypes().isEmpty();
    }

    /**
     * Start the metadata reader task.
     */
    @UiThread
    public void readMetaData() {
        readMetaData(syncReaderHelper);
    }

    /**
     * Get the previously read metadata.
     *
     * @return metadata; will be empty if {@link #readMetaData()} has not been called yet.
     */
    @NonNull
    public Optional<SyncReaderMetaData> getMetaData() {
        return syncReaderHelper.getMetaData();
    }

    /**
     * Start the data writer task.
     *
     */
    @UiThread
    public void writeData() {
        writeData(syncWriterHelper);
    }
}
