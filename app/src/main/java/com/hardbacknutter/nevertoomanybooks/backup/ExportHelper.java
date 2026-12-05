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
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.cert.CertificateException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.ISODateParser;
import com.hardbacknutter.nevertoomanybooks.core.storage.FileUtils;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.tasks.ProgressListener;
import com.hardbacknutter.nevertoomanybooks.io.DataWriter;
import com.hardbacknutter.nevertoomanybooks.io.DataWriterException;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;

/**
 * The glue between the ViewModel and the underlying business logic to perform an export/backup.
 */
public class ExportHelper
        implements DataWriter<ExportResults> {

    /** Number of app startup's between offers to back up. */
    public static final int BACKUP_COUNTDOWN_DEFAULT = 5;
    /** Triggers prompting for a backup when the countdown reaches 0; then gets reset. */
    public static final String PK_BACKUP_COUNTDOWN = "startup.backupCountdown";
    /** Last full backup/export date. */
    private static final String PK_LAST_FULL_BACKUP_DATE = "backup.last.date";
    /** Log tag. */
    private static final String TAG = "ExportHelper";
    private static final String ERROR_NO_URI = "uri";
    @NonNull
    private final DateParser<LocalDateTime> dateParser;
    /** <strong>What</strong> is going to be exported. */
    @NonNull
    private final EnumSet<RecordType> recordTypes = EnumSet.noneOf(RecordType.class);
    @SuppressWarnings("FieldNotUsedInToString")
    @Nullable
    private DataWriter<ExportResults> dataWriter;
    /** <strong>Where</strong> we write to. */
    @Nullable
    private Uri uri;
    /** <strong>How</strong> to write to the Uri. */
    @NonNull
    private ArchiveWriterEncoding encoding;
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
     */
    ExportHelper() {
        this(ArchiveWriterEncoding.Zip,
             EnumSet.of(RecordType.Styles,
                        RecordType.Preferences,
                        RecordType.Certificates,
                        RecordType.Books,
                        RecordType.Cover),
             new ISODateParser(ServiceLocator.getInstance().getSystemLocaleList().get(0)));
    }

    /**
     * Constructor for testing individual options.
     *
     * @param encoding    of the archive we'll be exporting to
     * @param recordTypes to write
     * @param dateParser  to use for ISO date parsing
     */
    @VisibleForTesting
    public ExportHelper(@NonNull final ArchiveWriterEncoding encoding,
                        @NonNull final Set<RecordType> recordTypes,
                        @NonNull final DateParser<LocalDateTime> dateParser) {
        this.encoding = encoding;
        this.dateParser = dateParser;
        getRecordTypes().addAll(recordTypes);
    }

    /**
     * Get the type of archive (file) to write to.
     *
     * @return encoding
     */
    @NonNull
    public ArchiveWriterEncoding getEncoding() {
        return encoding;
    }

    /**
     * Set the type of archive (file) to write to.
     *
     * @param encoding to use
     */
    public void setEncoding(@NonNull final ArchiveWriterEncoding encoding) {
        this.encoding = encoding;
    }

    /**
     * Get the uri to which we'll write.
     *
     * @return uri to write to
     *
     * @throws NullPointerException if the uri was not set previously
     */
    @NonNull
    public Uri getUri() {
        return Objects.requireNonNull(uri, ERROR_NO_URI);
    }

    /**
     * Set the uri to which we'll write.
     *
     * @param uri to write to
     */
    public void setUri(@NonNull final Uri uri) {
        this.uri = uri;
    }

    /**
     * Is this a backup or an export.
     *
     * @return {@code true} when this is considered a backup,
     *         {@code false} when it's considered an export.
     */
    public boolean isBackup() {
        return encoding == ArchiveWriterEncoding.Zip;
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

    @WorkerThread
    @Override
    @NonNull
    public ExportResults write(@NonNull final Context context,
                               @NonNull final ProgressListener progressListener)
            throws DataWriterException,
                   CredentialsException,
                   CertificateException,
                   StorageException,
                   IOException {

        Objects.requireNonNull(uri, ERROR_NO_URI);

        final ExportResults results = new ExportResults();
        boolean isEmpty = false;

        // Get a temporary file to write to.
        final File tmpFile = new File(context.getCacheDir(), TAG + ".tmp");

        try {
            dataWriter = encoding.createWriter(context, getRecordTypes(),
                                               getLastDone().orElse(null),
                                               tmpFile);

            results.add(dataWriter.write(context, progressListener));
            isEmpty = results.isEmpty();
            // If the backup was a full backup remember that.
            setLastDone();

        } catch (@NonNull final IOException e) {
            // The zip archiver (maybe others as well?) can throw an IOException
            // when the user cancels, so only throw when this is not the case
            if (!progressListener.isCancelled()) {
                FileUtils.backgroundDelete(tmpFile);
                throw e;
            }
        } finally {
            // Nasty... if the export finished exporting ZERO items,
            // then trying to close the dataWriter will result
            // in a ZipException.
            // As a ZipException has no 'error-code' to tell us what was really wrong,
            // other than reading the text... we avoid getting the ZipException
            // by skipping the close() altogether.
            // Due to how the JDK zip compression code works, we'll still end up
            // with a zero-bytes file being written to the uri location.
            if (!isEmpty) {
                close();
            }
        }

        if (!progressListener.isCancelled()) {
            // The output file is now properly closed, export it to the user Uri
            try (InputStream is = new FileInputStream(tmpFile);
                 OutputStream os = context.getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    FileUtils.copy(is, os);
                }
            }
        }

        // Whether success, failure or an empty-result, the temp file is always cleaned up.
        FileUtils.backgroundDelete(tmpFile);
        return results;
    }

    /**
     * Get the last time we made a full export in the currently set encoding.
     *
     * @return LocalDateTime(ZoneOffset.UTC), or {@code null} if not set
     */
    @NonNull
    private Optional<LocalDateTime> getLastDone() {
        if (isIncremental()) {
            final String key;
            if (encoding == ArchiveWriterEncoding.Zip) {
                // backwards compatibility
                key = PK_LAST_FULL_BACKUP_DATE;
            } else {
                key = PK_LAST_FULL_BACKUP_DATE + "." + encoding.getFileExt();
            }

            final String lastDone = ServiceLocator.getInstance().getSharedPreferences()
                                                  .getString(key, null);
            if (lastDone != null && !lastDone.isEmpty()) {
                return dateParser.parse(lastDone);
            }
        }
        return Optional.empty();
    }

    /**
     * Store the LocalDateTime(ZoneOffset.UTC) of the last full backup/export
     * in the given encoding.
     */
    private void setLastDone() {
        if (!isIncremental()) {
            final String date = LocalDateTime.now(ZoneOffset.UTC)
                                             .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

            final SharedPreferences.Editor editor = ServiceLocator
                    .getInstance().getSharedPreferences()
                    .edit();
            if (encoding == ArchiveWriterEncoding.Zip) {
                // backwards compatibility
                editor.putString(PK_LAST_FULL_BACKUP_DATE, date)
                      // reset the startup prompt-counter.
                      .putInt(PK_BACKUP_COUNTDOWN, BACKUP_COUNTDOWN_DEFAULT);
            } else {
                editor.putString(PK_LAST_FULL_BACKUP_DATE + "." + encoding.getFileExt(), date);
            }
            editor.apply();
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
        return "ExportHelper{"
               + "DataWriterHelperBase{"
               + "recordTypes=" + recordTypes
               + ", incremental=" + isIncremental()
               + '}'
               + ", uri=" + uri
               + ", encoding=" + encoding
               + ", dateParser=" + dateParser
               + '}';
    }
}
