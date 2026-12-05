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
package com.hardbacknutter.nevertoomanybooks.backup;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import java.io.FileNotFoundException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.backup.csv.CsvFormat;
import com.hardbacknutter.nevertoomanybooks.core.utils.UriInfo;
import com.hardbacknutter.nevertoomanybooks.io.ArchiveMetaData;
import com.hardbacknutter.nevertoomanybooks.io.BasicMetaData;
import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderException;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderViewModel;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;

public class ImportViewModel
        extends DataReaderViewModel<ArchiveMetaData, ImportResults> {

    private static final String ERROR_IMPORT_HELPER = "importHelper";
    @Nullable
    private ImportHelper importHelper;
    private boolean removeDeletedBooksAfterImport = true;

    /**
     * Store the source uri the user picked and create the {@link ImportHelper}.
     *
     * @param context Current context
     * @param uri     as picked by the user
     *
     * @throws DataReaderException   on failure to recognise a supported archive
     * @throws FileNotFoundException if the uri cannot be resolved
     */
    void setSource(@NonNull final Context context,
                   @NonNull final Uri uri)
            throws DataReaderException, FileNotFoundException {

        importHelper = new ImportHelper(context, uri);
    }

    /**
     * Get a user-displayable name for the picked uri.
     *
     * @param context Current context
     *
     * @return name
     */
    @NonNull
    String getSourceDisplayName(@NonNull final Context context) {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        return new UriInfo(importHelper.getUri()).getDisplayName(context);
    }

    boolean hasSource() {
        // simple check... the uri will always exist if the helper exists.
        return importHelper != null;
    }

    /**
     * Get the type of archive (file) to read from.
     *
     * @return encoding
     */
    @NonNull
    ArchiveReaderEncoding getEncoding() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        return importHelper.getEncoding();
    }

    /**
     * Get the {@link CsvFormat} if the archive encoding is {@link ArchiveReaderEncoding#Csv}.
     * <p>
     * This will only return a valid result after the metadata for the archive was read.
     *
     * @return format
     */
    @NonNull
    Optional<CsvFormat> getCsvFormat() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        if (importHelper.getEncoding() == ArchiveReaderEncoding.Csv) {
            //noinspection deprecation
            return importHelper.getMetaData()
                               .map(md -> md.getData().getParcelable(CsvFormat.BKEY));
        }
        return Optional.empty();
    }

    /**
     * Check if we have sufficient data to start an import.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public boolean isReadyToGo() {
        return importHelper != null && importHelper.isReadyToGo();
    }

    boolean isRemoveDeletedBooksAfterImport() {
        return removeDeletedBooksAfterImport;
    }

    void setRemoveDeletedBooksAfterImport(final boolean removeDeletedBooksAfterImport) {
        this.removeDeletedBooksAfterImport = removeDeletedBooksAfterImport;
    }

    int postProcessDeletedBooks() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);

        // If the user checked the option to import books,
        // we also imported the deleted-book records for future syncs
        // which is independent of the sync option.

        // Here we are effectively deleting the actual books if sync was enabled.
        if (importHelper.getRecordTypes().contains(RecordType.Books)
            && removeDeletedBooksAfterImport) {
            return ServiceLocator.getInstance().getDeletedBooksDao().sync();
        }
        return 0;
    }

    /**
     * Check the meta-data to see if the archive contains the necessary date information
     * to support doing updates using {@code DataReader.Updates#OnlyNewer}.
     * <p>
     * Note that we assume all archives support this unless individual implementations
     * explicitly state they do not!
     *
     * @return {@code true} if it does
     */
    boolean sourceSupportsUpdates() {
        return getMetaData()
                .map(BasicMetaData::getData)
                .map(data -> data.getBoolean(BasicMetaData.SUPPORTS_DATE_LAST_UPDATED, true))
                .orElse(true);
    }

    /**
     * Get the {@link DataReader.Updates} setting.
     *
     * @return setting
     */
    @NonNull
    public DataReader.Updates getUpdateOption() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        return importHelper.getUpdateOption();
    }

    /**
     * Called <strong>after</strong> the radiobutton is changed either by the user or by code.
     *
     * @param updateOption to set
     */
    void setUpdateOption(@NonNull final DataReader.Updates updateOption) {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        importHelper.setUpdateOption(updateOption);
    }

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add         {@code true} to add, {@code false} to remove
     * @param recordTypes to add/remove
     */
    void setRecordType(final boolean add,
                              @NonNull final RecordType... recordTypes) {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        importHelper.setRecordType(add, recordTypes);
    }

    /**
     * Get the Set of {@link RecordType}.
     *
     * @return a new Set
     */
    @NonNull
    Set<RecordType> getRecordTypes() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        return importHelper.getRecordTypes();
    }


    /**
     * Start the metadata reader task.
     */
    @UiThread
    public void readMetaData() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        readMetaData(importHelper);
    }

    /**
     * Get the previously read metadata.
     *
     * @return metadata; will be empty if {@link #readMetaData()} has not been called yet.
     */
    @NonNull
    Optional<ArchiveMetaData> getMetaData() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        return importHelper.getMetaData();
    }

    /**
     * Start the data reader task.
     */
    @UiThread
    void readData() {
        Objects.requireNonNull(importHelper, ERROR_IMPORT_HELPER);
        readData(importHelper);
    }
}
