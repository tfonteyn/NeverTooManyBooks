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

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.security.cert.CertificateException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.io.ArchiveMetaData;
import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderException;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;

/**
 * The glue between the ViewModel and the underlying business logic to perform an import.
 */
public final class ImportHelper
        implements DataReader<ArchiveMetaData, ImportResults> {

    /** <strong>What</strong> is going to be imported. */
    @NonNull
    private final EnumSet<RecordType> recordTypes = EnumSet.noneOf(RecordType.class);

    /** <strong>Where</strong> we read from. */
    @NonNull
    private final Uri uri;

    /** <strong>How</strong> we read from the uri. */
    @NonNull
    private final ArchiveReaderEncoding encoding;

    /**
     * <strong>How</strong> to handle existing books/covers.
     * New Books/Covers are always imported according to {@link #recordTypes}.
     */
    @NonNull
    private Updates updateOption = Updates.Skip;

    @SuppressWarnings("FieldNotUsedInToString")
    @Nullable
    private DataReader<ArchiveMetaData, ImportResults> dataReader;
    @Nullable
    private ArchiveMetaData metadata;


    /**
     * Constructor. The encoding will be determined from the Uri.
     *
     * @param context Current context
     * @param uri     to read from
     *
     * @throws DataReaderException   on failure to recognise a supported archive
     * @throws FileNotFoundException if the uri cannot be resolved
     */
    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public ImportHelper(@NonNull final Context context,
                        @NonNull final Uri uri)
            throws FileNotFoundException, DataReaderException {

        this.uri = uri;

        encoding = ArchiveReaderEncoding.getEncoding(context, uri).orElseThrow(
                () -> new DataReaderException(context.getString(
                        R.string.error_import_file_not_supported)));

        // set the defaults according to the encoding
        switch (encoding) {
            case Csv:
                addRecordType(RecordType.Books);
                setUpdateOption(DataReader.Updates.OnlyNewer);
                break;

            case Zip:
                addRecordType(RecordType.Styles,
                              RecordType.Preferences,
                              RecordType.Certificates,
                              RecordType.Books,
                              RecordType.Cover);
                setUpdateOption(DataReader.Updates.OnlyNewer);
                break;
            case Tar:
                addRecordType(RecordType.Books,
                              RecordType.Cover);
                setUpdateOption(DataReader.Updates.OnlyNewer);
                break;
            case SqLiteDb:
                addRecordType(RecordType.Books);
                setUpdateOption(DataReader.Updates.Skip);
                break;

            case Json:
                addRecordType(RecordType.Styles,
                              RecordType.Preferences,
                              RecordType.Certificates,
                              RecordType.Books);
                setUpdateOption(DataReader.Updates.OnlyNewer);
                break;

            default:
                break;
        }
    }

    /**
     * Add the given {@link RecordType}s.
     *
     * @param recordTypes to add
     *
     * @see #setRecordType(boolean, RecordType...)
     */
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
     * Get the location to read from.
     *
     * @return Uri the {@link Uri} to read from.
     */
    @NonNull
    public Uri getUri() {
        return uri;
    }

    /**
     * Get the type of archive (file) to read from.
     *
     * @return encoding
     */
    @NonNull
    public ArchiveReaderEncoding getEncoding() {
        return encoding;
    }

    /**
     * Check if we have sufficient data to start an import.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public boolean isReadyToGo() {
        return !getRecordTypes().isEmpty() && getMetaData().isPresent();
    }

    @NonNull
    private DataReader<ArchiveMetaData, ImportResults> createReader(
            @NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {
        return encoding.createReader(context, uri,
                                     getUpdateOption(),
                                     getRecordTypes());
    }

    /**
     * Read the {@link ArchiveMetaData} object from the backup.
     *
     * @param context Current context
     *
     * @return Optional with {@link ArchiveMetaData}
     *
     * @throws DataReaderException  on failure to read the metadata
     * @throws CredentialsException on authentication/login failures
     * @throws CertificateException on failures related to certificates.
     * @throws IOException          on generic/other IO failures
     * @see DataReader
     */
    @NonNull
    public Optional<ArchiveMetaData> readMetaData(@NonNull final Context context)
            throws DataReaderException,
                   CredentialsException,
                   CertificateException,
                   IOException {

        try {
            dataReader = createReader(context);
            final Optional<ArchiveMetaData> metaData = dataReader.readMetaData(context);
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
    public Optional<ArchiveMetaData> getMetaData() {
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
    public ImportResults read(@NonNull final Context context,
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
        return "ImportHelper{"
               + "DataReaderHelperBase{"
               + "recordTypes=" + recordTypes
               + ", updateOption=" + getUpdateOption()
               + ", metadata=" + metadata
               + '}'
               + ", encoding=" + encoding
               + ", uri=" + uri
               + '}';
    }
}
