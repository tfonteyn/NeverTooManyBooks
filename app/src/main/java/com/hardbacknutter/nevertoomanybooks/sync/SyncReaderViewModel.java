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

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderViewModel;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;

public class SyncReaderViewModel
        extends DataReaderViewModel<SyncReaderMetaData, ResultCounters> {

    private SyncReaderHelper syncReaderHelper;

    /**
     * Pseudo constructor.
     *
     * @param context Current Context
     * @param args    all arguments
     */
    public void init(@NonNull final Context context,
                     @NonNull final SyncServerInput args) {
        if (syncReaderHelper == null) {
            syncReaderHelper = new SyncReaderHelper(context, args.getSyncServerId());
        }
    }

    /**
     * Get a user-displayable name for the source of the read operation.
     *
     * @param context Current context
     *
     * @return name
     */
    @NonNull
    String getSourceDisplayName(@NonNull final Context context) {
        return syncReaderHelper.getSyncServer().getLabel(context);
    }

    /**
     * Check if we have sufficient data to start an import.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    boolean isReadyToGo() {
        return syncReaderHelper.isReadyToGo();
    }

    /**
     * Get the location to read from.
     *
     * @return the sync-server to use
     */
    @NonNull
    SyncServer getSyncServer() {
        return syncReaderHelper.getSyncServer();
    }

    /**
     * Get the optional sync-date (cut-off) for use with {@link DataReader.Updates#OnlyNewer}.
     *
     * @return date or {@code null}
     */
    @Nullable
    LocalDateTime getSyncDate() {
        return syncReaderHelper.getSyncDate();
    }

    /**
     * If we want new-books-only {@link DataReader.Updates#Skip}
     * or new-books-and-updates {@link DataReader.Updates#OnlyNewer},
     * we limit the fetch to the sync-date.
     *
     * @param syncDate date
     */
    void setSyncDate(@Nullable final LocalDateTime syncDate) {
        syncReaderHelper.setSyncDate(syncDate);
    }

    @NonNull
    Bundle getExtraArgs() {
        return syncReaderHelper.getExtraArgs();
    }

    /**
     * Get the {@link DataReader.Updates} setting.
     *
     * @return setting
     */
    @NonNull
    DataReader.Updates getUpdateOption() {
        return syncReaderHelper.getUpdateOption();
    }

    /**
     * Called <strong>after</strong> the radiobutton is changed either by the user or by code.
     *
     * @param updateOption to set
     */
    void setUpdateOption(@NonNull final DataReader.Updates updateOption) {
        syncReaderHelper.setUpdateOption(updateOption);
    }

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add         {@code true} to add, {@code false} to remove
     * @param recordTypes to add/remove
     */
    void setRecordType(final boolean add,
                       @NonNull final RecordType... recordTypes) {
        syncReaderHelper.setRecordType(add, recordTypes);
    }

    /**
     * Get the Set of {@link RecordType}.
     *
     * @return a new Set
     */
    @NonNull
    Set<RecordType> getRecordTypes() {
        return syncReaderHelper.getRecordTypes();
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
    Optional<SyncReaderMetaData> getMetaData() {
        return syncReaderHelper.getMetaData();
    }

    /**
     * Start the data reader task.
     */
    @UiThread
    void readData() {
        readData(syncReaderHelper);
    }
}
