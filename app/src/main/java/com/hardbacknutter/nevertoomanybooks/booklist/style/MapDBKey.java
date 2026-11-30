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

package com.hardbacknutter.nevertoomanybooks.booklist.style;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import java.util.Map;
import java.util.Objects;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.booklist.grouping.BooklistGroup;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;

public final class MapDBKey {

    /**
     * Map some special DBKey's to their actual Domain name (key) as they appear in a Cursor.
     * This is used by the BoB Book row holder.
     * <p>
     * key: the DBKey from configuration/visibility.
     * value: the domain name as it appears in the Cursor/DataHolder
     */
    private static final Map<String, String> DB_KEY_TO_DOMAIN_NAME = Map.ofEntries(
            Map.entry(DBKey.COVER[0], DBKey.BOOK.BOOK_UUID),
            Map.entry(DBKey.COVER[1], DBKey.BOOK.BOOK_UUID),
            Map.entry(DBKey.COVER[2], DBKey.BOOK.BOOK_UUID),
            Map.entry(DBKey.COVER[3], DBKey.BOOK.BOOK_UUID),

            Map.entry(DBKey.FK_AUTHOR, DBKey.AUTHOR.FORMATTED_FULL_NAME),
            Map.entry(DBKey.FK_BOOKSHELF, DBKey.BOOKSHELF.BOOK_BOOKSHELF_NAMES_AS_CSV),
            Map.entry(DBKey.FK_PUBLISHER, DBKey.PUBLISHER.NAME),
            Map.entry(DBKey.FK_SERIES, DBKey.SERIES.TITLE)
    );

    /**
     * Generic mapping of a {@link DBKey} to a label.
     * Mainly used for Style configuration, and for Sync engines.
     * <p>
     * TEST: should Map.entry(DBKey.LOANEE_NAME, R.string.lbl_lending)
     *  be R.string.lbl_lend_out instead?
     *
     * @see BooklistGroup.BlgDBKey
     */
    private static final Map<String, Integer> DB_KEY_TO_LABEL_RES_ID =
            Map.<String, Integer>ofEntries(
                    Map.entry(DBKey.COVER[0], R.string.lbl_cover_front),
                    Map.entry(DBKey.COVER[1], R.string.lbl_cover_back),
                    Map.entry(DBKey.COVER[2], R.string.lbl_image_2),
                    Map.entry(DBKey.COVER[3], R.string.lbl_image_3),

                    Map.entry(DBKey.AUTHOR.BOOK_AUTHOR_ROLE, R.string.lbl_author_role),
                    Map.entry(DBKey.BOOK.COLOR, R.string.lbl_color),
                    Map.entry(DBKey.BOOK.CONDITION_BOOK, R.string.lbl_condition),
                    Map.entry(DBKey.BOOK.CONDITION_COVER, R.string.lbl_dust_cover),
                    Map.entry(DBKey.BOOK.DATE_ACQUIRED, R.string.lbl_date_acquired),
                    Map.entry(DBKey.DATE_ADDED__UTC, R.string.lbl_date_added),
                    Map.entry(DBKey.DATE_LAST_UPDATED__UTC, R.string.lbl_date_last_updated),
                    Map.entry(DBKey.BOOK.DESCRIPTION, R.string.lbl_description),
                    Map.entry(DBKey.BOOK.EDITION_FLAGS, R.string.lbl_edition),
                    Map.entry(DBKey.BOOK.EDITION_INFO, R.string.lbl_edition_info),
                    Map.entry(DBKey.FIRST_PUBLICATION_DATE, R.string.lbl_date_first_publication),
                    Map.entry(DBKey.FK_AUTHOR, R.string.lbl_author),
                    Map.entry(DBKey.FK_AUTHOR_REAL_AUTHOR, R.string.lbl_author_pseudonym),
                    Map.entry(DBKey.FK_BOOKSHELF, R.string.lbl_bookshelf),
                    Map.entry(DBKey.FK_IDENTIFIER, R.string.lbl_identifiers),
                    Map.entry(DBKey.FK_PUBLISHER, R.string.lbl_publisher),
                    Map.entry(DBKey.FK_SERIES, R.string.lbl_series),
                    Map.entry(DBKey.FK_TAG, R.string.lbl_tags),
                    Map.entry(DBKey.FK_TOC_ENTRY, R.string.lbl_table_of_content),
                    Map.entry(DBKey.BOOK.FORMAT, R.string.lbl_format),
                    Map.entry(DBKey.BOOK.ISBN, R.string.lbl_isbn),
                    Map.entry(DBKey.BOOK.LANGUAGE, R.string.lbl_language),
                    Map.entry(DBKey.LOANEE_NAME, R.string.lbl_lending),
                    Map.entry(DBKey.BOOK.LOCATION, R.string.lbl_location),
                    Map.entry(DBKey.BOOK.PAGES, R.string.lbl_pages),
                    Map.entry(DBKey.BOOK.PERSONAL_NOTES, R.string.lbl_personal_notes),
                    Map.entry(DBKey.BOOK.PRICE_LISTED, R.string.lbl_price_listed),
                    Map.entry(DBKey.BOOK.PRICE_PAID, R.string.lbl_price_paid),
                    Map.entry(DBKey.BOOK.PRINT_RUN, R.string.lbl_print_run),
                    Map.entry(DBKey.BOOK.PUBLICATION_DATE, R.string.lbl_date_published),
                    Map.entry(DBKey.BOOK.RATING, R.string.lbl_rating),
                    Map.entry(DBKey.BOOK.READ_END__DATE, R.string.lbl_read_end),
                    Map.entry(DBKey.BOOK.READ_PROGRESS, R.string.lbl_track_progress),
                    Map.entry(DBKey.BOOK.READ_START__DATE, R.string.lbl_read_start),
                    Map.entry(DBKey.BOOK.READ__BOOL, R.string.lbl_read),
                    Map.entry(DBKey.BOOK.SIGNED__BOOL, R.string.lbl_signed),
                    Map.entry(DBKey.TAGS.TAG, R.string.lbl_tags),
                    Map.entry(DBKey.TITLE, R.string.lbl_title),
                    Map.entry(DBKey.BOOK.TRANSLATION_ORIGINAL_LANGUAGE, R.string.lbl_original_language),
                    Map.entry(DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE, R.string.lbl_original_title),

                    // The BooklistGroup specific domains for sorting
                    // NEWTHINGS: BooklistGroup add BlgDBKey.SORT_ as needed
                    Map.entry(BooklistGroup.BlgDBKey.SORT_AUTHOR, R.string.lbl_author),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_BOOKSHELF, R.string.lbl_bookshelf),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_IDENTIFIER, R.string.lbl_identifier),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_LANGUAGE, R.string.lbl_language),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_PUBLISHER, R.string.lbl_publisher),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_SERIES_NUM_FLOAT,
                              R.string.lbl_series_num),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_SERIES_TITLE, R.string.lbl_series),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_TAG, R.string.lbl_tags),
                    Map.entry(BooklistGroup.BlgDBKey.SORT_TRANSLATION_ORIGINAL_LANGUAGE,
                              R.string.lbl_original_language)
            );

    private MapDBKey() {
    }

    /**
     * Map the {@link DBKey} to the actual domain name. These are usually identical,
     * but will be different for e.g. id columns to linked tables an others.
     *
     * @param dbKey to map
     *
     * @return actual domain name
     */
    @NonNull
    public static String getDomainName(@NonNull final String dbKey) {
        final String domainName = DB_KEY_TO_DOMAIN_NAME.get(dbKey);
        return Objects.requireNonNullElse(domainName, dbKey);
    }

    /**
     * Get the matching label for the given key.
     *
     * @param context Current context
     * @param dbKey   to fetch
     *
     * @return human readable label
     *
     * @throws NullPointerException if the key is invalid
     */
    @NonNull
    public static String getLabel(@NonNull final Context context,
                                  @NonNull final String dbKey) {
        @StringRes
        final int resId = Objects.requireNonNull(DB_KEY_TO_LABEL_RES_ID.get(dbKey), dbKey);
        return context.getString(resId);
    }
}
