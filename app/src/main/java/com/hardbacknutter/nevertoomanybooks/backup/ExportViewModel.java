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
import androidx.core.util.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.core.utils.UriInfo;
import com.hardbacknutter.nevertoomanybooks.io.DataWriterViewModel;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.util.logger.LoggerFactory;

/**
 * Coordinate between the UI and the {@link ExportHelper}.
 * Handle the export related background tasks.
 *
 * DataWriterViewModel: {@code Void} parameter; we're not going to use the metadata reader
 */
public class ExportViewModel
        extends DataWriterViewModel<Void, ExportResults> {

    private static final String TAG = "ExportViewModel";
    private static final String ERROR_GITHUB_128 = "GitHub #128";
    private static final String ERROR_DUP_TASK =
            "GitHub #128: preventing starting a backup task twice";

    /**
     * The encodings we currently (fully or limited) support writing.
     */
    private static final ArchiveWriterEncoding[] ENCODINGS = {
            ArchiveWriterEncoding.Zip,
            ArchiveWriterEncoding.Json,
            ArchiveWriterEncoding.SqLiteDb};

    @Nullable
    private final ExportHelper exportHelper = new ExportHelper();

    /**
     * Is this a backup or an export.
     *
     * @return {@code true} when this is considered a backup,
     *         {@code false} when it's considered an export.
     */
    public boolean isBackup() {
        Objects.requireNonNull(exportHelper);
        return exportHelper.isBackup();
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
        Objects.requireNonNull(exportHelper);
        return exportHelper.getUri();
    }

    @NonNull
    Pair<String, Long> getDestination(@NonNull final Context context) {
        Objects.requireNonNull(exportHelper);
        final UriInfo uriInfo = new UriInfo(exportHelper.getUri());
        return new Pair<>(uriInfo.getDisplayName(context), uriInfo.getSize(context));
    }

    /**
     * Get the {@link ArchiveWriterEncoding} for the given position in the dropdown menu.
     *
     * @param position to get
     *
     * @return encoding
     */
    @NonNull
    ArchiveWriterEncoding getEncoding(final int position) {
        return ENCODINGS[position];
    }

    /**
     * Get the type of archive (file) to write to.
     *
     * @return encoding
     */
    @NonNull
    public ArchiveWriterEncoding getEncoding() {
        Objects.requireNonNull(exportHelper);
        return exportHelper.getEncoding();
    }

    /**
     * Set the type of archive (file) to write to.
     *
     * @param encoding to use
     */
    public void setEncoding(@NonNull final ArchiveWriterEncoding encoding) {
        Objects.requireNonNull(exportHelper);
        exportHelper.setEncoding(encoding);
    }

    /**
     * Get the list of options (and initial position) for the drop-down menu
     * for the archive format.
     *
     * @param context Current context
     *
     * @return initial position + list
     */
    @NonNull
    Pair<Integer, List<String>> getFormatOptions(@NonNull final Context context) {
        Objects.requireNonNull(exportHelper);

        final ArchiveWriterEncoding currentEncoding = exportHelper.getEncoding();
        int initialPos = 0;
        final List<String> list = new ArrayList<>();
        for (int i = 0; i < ENCODINGS.length; i++) {
            final ArchiveWriterEncoding encoding = ENCODINGS[i];
            if (encoding == currentEncoding) {
                initialPos = i;
            }
            list.add(context.getString(encoding.getSelectorResId()));
        }

        return new Pair<>(initialPos, list);
    }

    /**
     * Add or remove the given {@link RecordType}.
     *
     * @param add        {@code true} to add, {@code false} to remove
     * @param recordType to add/remove
     */
    public void setRecordType(final boolean add,
                              @NonNull final RecordType recordType) {
        Objects.requireNonNull(exportHelper);
        exportHelper.setRecordType(add, recordType);
    }

    /**
     * Get the Set of RecordType.
     *
     * @return an immutable Set
     */
    @NonNull
    public Set<RecordType> getRecordTypes() {
        Objects.requireNonNull(exportHelper);
        return exportHelper.getRecordTypes();
    }

    /**
     * Will this write be incremental.
     *
     * @return {@code true} for incremental, {@code false} for full.
     */
    public boolean isIncremental() {
        Objects.requireNonNull(exportHelper);
        return exportHelper.isIncremental();
    }

    /**
     * Will this write be incremental.
     *
     * @param incremental {@code true} for incremental, {@code false} for full.
     */
    public void setIncremental(final boolean incremental) {
        Objects.requireNonNull(exportHelper);
        exportHelper.setIncremental(incremental);
    }

    /**
     * Check if we have sufficient data to start an export.
     *
     * @return {@code true} if the "Go" button should be made available
     */
    public boolean isReadyToGo() {
        // GitHub #128; see also startExport
        if (isRunning()) {
            LoggerFactory.getLogger().e(TAG, new Throwable(ERROR_GITHUB_128), ERROR_DUP_TASK);
            return false;
        }

        Objects.requireNonNull(exportHelper);

        // Prefs/Styles are always included, so we need to specifically check for books/covers
        final Set<RecordType> recordTypes = exportHelper.getRecordTypes();
        return recordTypes.contains(RecordType.Books) || recordTypes.contains(RecordType.Cover);
    }

    /**
     * Start the data writer task.
     *
     * @param uri to write to
     */
    void writeData(@NonNull final Uri uri) {
        // GitHub #128
        if (isRunning()) {
            // this is not a "solution" but we can only get here
            // from registerForActivityResult(new GetContentUriForWritingContract(),...)
            // which makes no sense. There is not enough info to make
            // a real conclusion; this way we at least prevent a crash.
            LoggerFactory.getLogger().e(TAG, new Throwable(ERROR_GITHUB_128), ERROR_DUP_TASK);
            return;
        }

        Objects.requireNonNull(exportHelper);
        exportHelper.setUri(uri);

        writeData(exportHelper);
    }
}
