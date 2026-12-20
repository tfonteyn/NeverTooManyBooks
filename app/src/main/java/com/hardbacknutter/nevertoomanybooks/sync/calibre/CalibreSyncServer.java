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

package com.hardbacknutter.nevertoomanybooks.sync.calibre;

import android.content.Context;
import android.os.Bundle;
import android.os.LocaleList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.core.network.CredentialsException;
import com.hardbacknutter.nevertoomanybooks.core.utils.LocaleListUtils;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.Tag;
import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.DataReaderException;
import com.hardbacknutter.nevertoomanybooks.io.DataWriter;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.SyncAction;
import com.hardbacknutter.nevertoomanybooks.sync.SyncField;
import com.hardbacknutter.nevertoomanybooks.sync.SyncFieldDef;
import com.hardbacknutter.nevertoomanybooks.sync.SyncProcessor;
import com.hardbacknutter.nevertoomanybooks.sync.SyncReaderMetaData;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServer;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerId;
import com.hardbacknutter.nevertoomanybooks.utils.MapDBKey;
import com.hardbacknutter.util.logger.LoggerFactory;

public class CalibreSyncServer
        implements SyncServer {

    private static final String TAG = "CalibreSyncServer";

    /**
     * Custom field for the {@code extraArgs} when creating
     * a new {@link CalibreContentServerReader} / {@link CalibreContentServerWriter}.
     */
    public static final String BKEY_LIBRARY = TAG + ":lib";
    /** {@link WhichBooks}. */
    static final String BKEY_WHICH_BOOKS = TAG + ":wb";

    @NonNull
    @Override
    public SyncServerId getId() {
        return SyncServerId.Calibre;
    }

    @NonNull
    @Override
    public String getLabel(@NonNull final Context context) {
        return context.getString(R.string.lbl_calibre_content_server);
    }

    @Override
    public boolean hasLastUpdateDateField() {
        return true;
    }

    @Override
    public boolean isSyncDateUserEditable() {
        return true;
    }

    @NonNull
    @Override
    public DataWriter<ResultCounters> createWriter(@NonNull final Context context,
                                                   @NonNull final Set<RecordType> recordTypes,
                                                   final boolean incremental,
                                                   final boolean deleteLocalBook,
                                                   @NonNull final Bundle extraArgs)
            throws CertificateException {

        @SuppressWarnings("deprecation")
        final CalibreLibrary library = Objects.requireNonNull(
                extraArgs.getParcelable(BKEY_LIBRARY), BKEY_LIBRARY);

        @SuppressWarnings("deprecation")
        WhichBooks whichBooks = extraArgs.getParcelable(BKEY_WHICH_BOOKS);
        if (whichBooks == null) {
            whichBooks = WhichBooks.DEFAULT;
        }

        return new CalibreContentServerWriter(context, library,
                                              whichBooks,
                                              recordTypes, incremental,
                                              deleteLocalBook);
    }

    @NonNull
    @Override
    public DataReader<SyncReaderMetaData, ResultCounters> createReader(
            @NonNull final Context context,
            @NonNull final Set<RecordType> recordTypes,
            @Nullable final SyncProcessor.Builder syncProcessorBuilder,
            @Nullable final LocalDateTime syncDate,
            @NonNull final DataReader.Updates updateOption,
            @NonNull final Bundle extraArgs)
            throws DataReaderException, CertificateException, CredentialsException, IOException {

        // Use either the custom passed-in, or the built-in default.
        final SyncProcessor syncProcessor =
                Objects.requireNonNullElseGet(
                               syncProcessorBuilder,
                               () -> createSyncProcessorBuilder(context))
                       .build(builder -> new CalibreSyncProcessor(context, builder));

        // A null value for the library is allowed.
        // It will in fact always be null when we have not read the metadata yet.
        // In contrast, it will never be null afterwards.
        @SuppressWarnings("deprecation")
        @Nullable
        final CalibreLibrary library = extraArgs.getParcelable(BKEY_LIBRARY);

        final DataReader<SyncReaderMetaData, ResultCounters> reader =
                new CalibreContentServerReader(context, library,
                                               recordTypes,
                                               syncProcessor, syncDate,
                                               updateOption);
        reader.validate(context);
        return reader;
    }

    private String getSyncPreferencePrefix() {
        return CalibreContentServer.PREFERENCE_KEY + SyncServerId.FIELDS_UPDATE;
    }

    @Override
    @NonNull
    public SyncProcessor.Builder createSyncProcessorBuilder(@NonNull final Context context) {
        final LocaleList userLocales = context.getResources().getConfiguration().getLocales();
        final List<Locale> allLocales = LocaleListUtils.asList(userLocales);
        final SyncProcessor.Builder builder =
                new SyncProcessor.Builder(getSyncPreferencePrefix(), allLocales);

        // NEWTHINGS: Calibre adding a field, or a custom field

        // Cover fields will be at the top of the list.
        // There is only 1 image supported by Calibre
        builder.add(context.getString(R.string.lbl_cover_front),
                    new SyncFieldDef(SyncField.Type.OTHER, DBKey.COVER[0]));

        // These fields will be locally sorted and come next on the list
        final SortedMap<String, SyncFieldDef> map = new TreeMap<>();

        map.put(context.getString(R.string.lbl_description),
                new SyncFieldDef(SyncField.Type.APPENDABLE_STRING, DBKey.BOOK.DESCRIPTION));
        map.put(context.getString(R.string.lbl_format),
                new SyncFieldDef(SyncField.Type.OTHER, DBKey.BOOK.FORMAT));
        map.put(context.getString(R.string.lbl_language),
                new SyncFieldDef(SyncField.Type.OTHER, DBKey.BOOK.LANGUAGE));
        map.put(context.getString(R.string.lbl_pages),
                new SyncFieldDef(SyncField.Type.OTHER, DBKey.BOOK.PAGES));
        map.put(context.getString(R.string.lbl_date_published),
                new SyncFieldDef(SyncField.Type.OTHER, DBKey.BOOK.PUBLICATION_DATE));
        map.put(context.getString(R.string.lbl_title),
                new SyncFieldDef(SyncField.Type.OTHER, DBKey.TITLE));

        // Reminder: the isbn is taken from the list of Identifiers
        map.put(context.getString(R.string.lbl_identifiers),
                new SyncFieldDef(SyncField.Type.LIST, Identifier.Value.BKEY_LIST,
                                 DBKey.FK_IDENTIFIER));
        map.put(context.getString(R.string.lbl_authors),
                new SyncFieldDef(SyncField.Type.LIST, Author.BKEY_LIST,
                                 DBKey.FK_AUTHOR));
        map.put(context.getString(R.string.lbl_publishers),
                new SyncFieldDef(SyncField.Type.LIST, Publisher.BKEY_LIST,
                                 DBKey.FK_PUBLISHER));
        map.put(context.getString(R.string.lbl_series_multiple),
                new SyncFieldDef(SyncField.Type.LIST, Series.BKEY_LIST,
                                 DBKey.FK_SERIES));
        map.put(context.getString(R.string.lbl_tags),
                new SyncFieldDef(SyncField.Type.LIST, Tag.BKEY_LIST,
                                 DBKey.FK_TAG));

        // The site specific fields

        // see CalibreSyncProcessor
        map.put(context.getString(R.string.site_calibre),
                new SyncFieldDef(SyncField.Type.OTHER, CalibreBookData.BKEY));

        // The site specific CustomFields
        ServiceLocator.getInstance()
                      .getCalibreCustomFieldDao()
                      .getCustomFields()
                      .stream()
                      .map(CalibreCustomField::getDbKey)
                      .forEach(dbKey -> {
                          try {
                              // and add the DBKey for the custom field.
                              map.put(MapDBKey.getLabel(context, dbKey),
                                      new SyncFieldDef(SyncField.Type.OTHER, dbKey));
                          } catch (@NonNull final IllegalArgumentException ignore) {
                              // will currently never fail, as all custom fields are hardcoded.
                              LoggerFactory.getLogger().w(
                                      TAG, "No MapDBKey for: " + dbKey);
                          }
                      });

        map.forEach(builder::add);

        builder.addRelatedField(DBKey.COVER[0], Book.BKEY_TMP_FILE_SPEC[0]);

        // Set the defaults best suited for Calibre.

        builder.setSyncAction(DBKey.BOOK.DESCRIPTION,
                              SyncAction.Overwrite);

        builder.setSyncAction(DBKey.BOOK.FORMAT,
                              SyncAction.Overwrite);
        builder.setSyncAction(DBKey.BOOK.LANGUAGE,
                              SyncAction.Overwrite);
        builder.setSyncAction(DBKey.BOOK.PAGES,
                              SyncAction.Overwrite);
        builder.setSyncAction(DBKey.BOOK.PUBLICATION_DATE,
                              SyncAction.Overwrite);
        builder.setSyncAction(DBKey.TITLE,
                              SyncAction.Overwrite);

        // list fields use the default SyncAction.Append

        return builder;
    }
}
