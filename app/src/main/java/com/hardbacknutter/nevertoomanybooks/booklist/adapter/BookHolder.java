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

package com.hardbacknutter.nevertoomanybooks.booklist.adapter;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.hardbacknutter.nevertoomanybooks.BuildConfig;
import com.hardbacknutter.nevertoomanybooks.DEBUG_SWITCHES;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.booklist.grouping.BooklistGroup;
import com.hardbacknutter.nevertoomanybooks.booklist.style.FieldVisibility;
import com.hardbacknutter.nevertoomanybooks.booklist.style.MapDBKey;
import com.hardbacknutter.nevertoomanybooks.booklist.style.Style;
import com.hardbacknutter.nevertoomanybooks.bookreadstatus.ReadingProgress;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RealNumberParser;
import com.hardbacknutter.nevertoomanybooks.core.utils.PartialDate;
import com.hardbacknutter.nevertoomanybooks.covers.ImageViewSize;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.databinding.BooksonbookshelfRowBookBinding;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.DataHolder;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.ClickableListFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.FieldFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.PagesFormatter;
import com.hardbacknutter.nevertoomanybooks.widgets.adapters.OnRowClickListener;
import com.hardbacknutter.nevertoomanybooks.widgets.adapters.RowViewHolder;

/**
 * ViewHolder for a {@link BooklistGroup#BOOK} row.
 * <p>
 * TODO: adapt {@link Formatter} to support the BookHolder class.
 */
public class BookHolder
        extends RowViewHolder
        implements BindableViewHolder<DataHolder> {

    /**
     * The length of a series number is considered short if it's 4 character or less.
     * E.g. "1.12" is considered short and "1|omnibus" is long.
     */
    private static final int SHORT_SERIES_NUMBER = 4;
    /** CSV: Split on single comma. */
    private static final Pattern CSV_SPLIT = Pattern.compile(",");
    /** CSV: Rejoin using comma + space. */
    private static final String CSV_JOINER = ", ";

    /** Format string. */
    @NonNull
    private final String a_bracket_b_bracket;
    /** Format string. */
    @NonNull
    private final String a_space_b;

    @NonNull
    private final BooksonbookshelfRowBookBinding vb;

    /** caching the book condition strings. */
    @NonNull
    private final String[] conditionDescriptions;
    @NonNull
    private final RealNumberParser ratingNumberParser;
    @NonNull
    private final DateParser<PartialDate> partialDateParser;

    @NonNull
    private final Style style;
    @NonNull
    private final CoverHelper coverHelper;
    @NonNull
    private final Locale locale;
    /** Only active when running in debug mode; displays the "position/rowId" for a book. */
    @Nullable
    private BookDebugRowIdView dbgRowIdView;
    @Nullable
    private Set<String> use;

    /** Formatter for showing the page-number field. */
    @Nullable
    private FieldFormatter<String> pagesFormatter;
    @Nullable
    private ClickableListFormatter<DataHolder> authorFormatter;

    /**
     * Constructor.
     *
     * @param itemView           the view specific for this holder
     * @param style              to use
     * @param imageViewSize      to use
     * @param coverHelper        to shared helper
     * @param ratingNumberParser the shared parser
     * @param partialDateParser  the shared parser
     */
    BookHolder(@NonNull final View itemView,
               @NonNull final Style style,
               @NonNull final ImageViewSize imageViewSize,
               @NonNull final CoverHelper coverHelper,
               @NonNull final RealNumberParser ratingNumberParser,
               @NonNull final DateParser<PartialDate> partialDateParser) {
        super(itemView);
        vb = BooksonbookshelfRowBookBinding.bind(itemView);

        final Context context = itemView.getContext();

        this.style = style;
        this.coverHelper = coverHelper;
        this.ratingNumberParser = ratingNumberParser;
        this.partialDateParser = partialDateParser;

        final Resources res = context.getResources();
        conditionDescriptions = res.getStringArray(R.array.lbl_book_condition);
        a_bracket_b_bracket = res.getString(R.string.a_bracket_b_bracket);
        a_space_b = res.getString(R.string.a_space_b);

        locale = res.getConfiguration().getLocales().get(0);

        if (style.isShowField(FieldVisibility.Screen.List, DBKey.COVER[0])) {
            // Enforce the width/height of the image itself.
            final ViewGroup.LayoutParams lp = vb.coverImage0.getLayoutParams();
            lp.width = imageViewSize.width;
            lp.height = imageViewSize.height;
        } else {
            vb.coverImage0.setVisibility(View.GONE);
        }

        if (BuildConfig.DEBUG && DEBUG_SWITCHES.BOB_NODE_POSITIONS) {
            dbgRowIdView = new BookDebugRowIdView(vb.cardFrame);
        }
    }

    @Override
    public void setOnRowClickListener(@Nullable final OnRowClickListener listener) {
        super.setOnRowClickListener(listener);

        if (listener != null) {
            if (style.isShowField(FieldVisibility.Screen.List, DBKey.COVER[0])) {
                // Tapping the cover image will open the book-details page
                if (style.getCoverClickAction() == Style.CoverClickAction.OpenBookDetails) {
                    vb.coverImage0.setOnClickListener(v -> listener
                            .onClick(v, getBindingAdapterPosition()));
                } else {
                    // Tapping the cover image will zoom the image
                    // Do not go overkill here by adding a full ImageHandler.
                    vb.coverImage0.setOnClickListener(coverView -> {
                        // Rely on the fact that the BoB *is* an Activity.
                        final FragmentManager fm = ((FragmentActivity) coverView.getContext())
                                .getSupportFragmentManager();
                        coverHelper.onZoomCover(coverView, fm);
                    });
                }
            }
            if (style.isShowField(FieldVisibility.Screen.List, DBKey.FK_AUTHOR)) {
                vb.author.setOnClickListener(v -> listener
                        .onClick(v, getBindingAdapterPosition()));
            }
        }
    }

    @Override
    public void onFastScroll(final boolean isDragging) {
        vb.content.setVisibility(isDragging ? View.INVISIBLE : View.VISIBLE);
    }

    /**
     * NEWTHINGS: BookLevelField: add an if (use.contains(DBKey....)) {...
     * <p>
     * {@inheritDoc}
     */
    @Override
    public void onBind(@NonNull final DataHolder rowData) {
        vb.content.setVisibility(View.VISIBLE);

        final Context context = itemView.getContext();
        if (use == null) {
            // Init once. We do this here because we want to check the rowData (once)
            use = style.getFieldVisibilityKeys(FieldVisibility.Screen.List, false)
                       .stream()
                       // Sanity check making sure the domain is present
                       .filter(key -> rowData.contains(MapDBKey.getDomainName(key)))
                       .collect(Collectors.toSet());

            if (use.contains(DBKey.FK_AUTHOR)) {
                // private rd, not the methods 'rowData' !
                authorFormatter = new ClickableListFormatter<>(context, (c, holder) ->
                        holder.getString(DBKey.AUTHOR.FORMATTED_FULL_NAME));
            }
            if (use.contains(DBKey.BOOK.PAGES)) {
                pagesFormatter = new PagesFormatter();
            }
        }

        // Titles (book/series) are NOT reordered here.
        // It does not make much sense in this particular view/holder,
        // and slows down scrolling too much.
        vb.title.setText(rowData.getString(DBKey.TITLE));

        if (use.contains(DBKey.BOOK.READ__BOOL)) {
            showOrHide(vb.iconRead, rowData.getBoolean(DBKey.BOOK.READ__BOOL));
        }
        if (use.contains(DBKey.BOOK.READ_PROGRESS)) {
            showOrHideReadingProgress(rowData);
        }

        if (use.contains(DBKey.COVER[0])) {
            final boolean hasImage = coverHelper
                    .setImageView(vb.coverImage0, rowData.getString(DBKey.BOOK.BOOK_UUID), 0);
            if (!hasImage) {
                vb.coverImage0.setVisibility(View.GONE);
            }
        }

        if (use.contains(DBKey.FK_AUTHOR)) {
            //noinspection DataFlowIssue
            showOrHide(vb.author, authorFormatter.format(context, List.of(rowData)));
        }

        if (use.contains(DBKey.FK_SERIES)) {
            if (style.hasGroup(BooklistGroup.SERIES)) {
                vb.seriesTitle.setVisibility(View.GONE);
                showOrHideSeriesNumber(rowData);
            } else {
                vb.seriesNum.setVisibility(View.GONE);
                vb.seriesNumLong.setVisibility(View.GONE);
                showOrHideSeriesText(rowData);
            }
        }

        final boolean usePub = use.contains(DBKey.FK_PUBLISHER);
        final boolean usePubDate = use.contains(DBKey.BOOK.PUBLICATION_DATE);
        if (usePub || usePubDate) {
            showOrHidePublisher(rowData, usePub, usePubDate);
        }

        if (use.contains(DBKey.FIRST_PUBLICATION_DATE)) {
            showOrHideDate(vb.dateFirstPublication,
                           rowData.getString(DBKey.FIRST_PUBLICATION_DATE, null),
                           R.string.lbl_date_first_publication_as_single_char);
        }

        final boolean useDateAdded = use.contains(DBKey.DATE_ADDED__UTC);
        final boolean useDateUpdated = use.contains(DBKey.DATE_LAST_UPDATED__UTC);
        if (useDateAdded || useDateUpdated) {
            showOrHideDateAddedAndLastUpdated(rowData, useDateAdded, useDateUpdated);
        }

        if (use.contains(DBKey.BOOK.DATE_ACQUIRED)) {
            showOrHideDate(vb.dateAcquired, rowData.getString(DBKey.BOOK.DATE_ACQUIRED, null),
                           R.string.lbl_date_acquired_as_single_char);
        }

        if (use.contains(DBKey.FK_BOOKSHELF)) {
            showOrHide(vb.shelves, getSortedCsv(
                    rowData.getString(DBKey.BOOKSHELF.BOOK_BOOKSHELF_NAMES_AS_CSV, null)));
        }

        if (use.contains(DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE)) {
            showOrHide(vb.originalTitle, rowData.getString(DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE));
        }

        if (use.contains(DBKey.BOOK.TRANSLATION_ORIGINAL_LANGUAGE)) {
            showOrHideLanguage(vb.originalLanguage,
                               rowData.getString(DBKey.BOOK.TRANSLATION_ORIGINAL_LANGUAGE));
        }

        if (use.contains(DBKey.BOOK.CONDITION_BOOK)) {
            final int condition = rowData.getInt(DBKey.BOOK.CONDITION_BOOK);
            if (condition > 0) {
                vb.condition.setText(conditionDescriptions[condition]);
                vb.condition.setVisibility(View.VISIBLE);
            } else {
                // Hide "Unknown" condition
                vb.condition.setVisibility(View.GONE);
            }
        }

        if (use.contains(DBKey.BOOK.ISBN)) {
            showOrHide(vb.isbn, rowData.getString(DBKey.BOOK.ISBN));
        }

        if (use.contains(DBKey.BOOK.FORMAT)) {
            showOrHide(vb.format, rowData.getString(DBKey.BOOK.FORMAT));
        }

        if (use.contains(DBKey.BOOK.LANGUAGE)) {
            showOrHideLanguage(vb.language, rowData.getString(DBKey.BOOK.LANGUAGE));
        }

        if (use.contains(DBKey.BOOK.LOCATION)) {
            showOrHideLocation(vb.location, rowData.getString(DBKey.BOOK.LOCATION));
        }

        if (use.contains(DBKey.BOOK.RATING)) {
            final float rating = rowData.getFloat(DBKey.BOOK.RATING, ratingNumberParser);
            if (rating > 0) {
                vb.rating.setRating(rating);
                vb.rating.setVisibility(View.VISIBLE);
            } else {
                vb.rating.setVisibility(View.GONE);
            }
        }

        if (use.contains(DBKey.BOOK.PAGES)) {
            showOrHidePages(vb.pages, rowData.getString(DBKey.BOOK.PAGES, null));
        }

        if (use.contains(DBKey.BOOK.SIGNED__BOOL)) {
            showOrHide(vb.iconSigned, rowData.getBoolean(DBKey.BOOK.SIGNED__BOOL));
        }

        if (use.contains(DBKey.BOOK.EDITION_FLAGS)) {
            showOrHide(vb.iconFirstEdition, (rowData.getLong(DBKey.BOOK.EDITION_FLAGS)
                                             & Book.Edition.FIRST) != 0);
        }

        if (use.contains(DBKey.LOANEE_NAME)) {
            showOrHide(vb.iconLendOut, !rowData.getString(DBKey.LOANEE_NAME).isEmpty());
        }

        if (BuildConfig.DEBUG && DEBUG_SWITCHES.BOB_NODE_POSITIONS) {
            if (dbgRowIdView != null) {
                dbgRowIdView.onBind(getBindingAdapterPosition(),
                                    rowData.getLong(DBKey.BL_NODE.ROW_ID));
            }
        }
    }

    @Nullable
    private String getSortedCsv(@Nullable final String rawCsv) {
        final String sortedCsv;
        if (rawCsv != null && rawCsv.contains(",")) {
            final List<String> items = Arrays.asList(CSV_SPLIT.split(rawCsv));
            items.sort(String.CASE_INSENSITIVE_ORDER);
            sortedCsv = String.join(CSV_JOINER, items);
        } else {
            sortedCsv = rawCsv;
        }
        return sortedCsv;
    }

    /**
     * Conditionally display 'text'.
     *
     * @param view to populate
     * @param text to set
     */
    private void showOrHide(@NonNull final TextView view,
                            @Nullable final CharSequence text) {
        if (text != null && text.length() != 0) {
            view.setText(text);
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }

    /**
     * Conditionally show an icon (Image).
     *
     * @param view to process
     * @param show flag
     */
    private void showOrHide(@NonNull final ImageView view,
                            final boolean show) {
        view.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /**
     * Conditionally display a language.
     *
     * @param view to populate
     * @param iso3 language code
     */
    private void showOrHideLanguage(@NonNull final TextView view,
                                    @Nullable final String iso3) {
        // We could use the LanguageFormatter but there is really no point here
        if (iso3 != null && !iso3.isEmpty()) {
            final String language = ServiceLocator
                    .getInstance().getLanguages().getDisplayLanguageFromISO3(iso3, locale);
            view.setText(language);
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }

    /**
     * Conditionally display the page count/description.
     *
     * @param view  to populate
     * @param pages to display
     */
    private void showOrHidePages(@NonNull final TextView view,
                                 @Nullable final String pages) {
        if (pages != null && !pages.isBlank()) {
            //noinspection DataFlowIssue
            view.setText(pagesFormatter.format(itemView.getContext(), pages));
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }

    /**
     * Conditionally display a date.
     *
     * @param view   to populate
     * @param text   to set
     * @param symbol to combine/display
     */
    private void showOrHideDate(@NonNull final TextView view,
                                @Nullable final String text,
                                @StringRes final int symbol) {
        if (text != null && !text.isEmpty()) {
            view.setText(formatDate(view.getContext(), symbol, text));
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }

    private void showOrHideLocation(@NonNull final TextView view,
                                    @Nullable final String text) {
        if (text != null && !text.isEmpty()) {
            view.setText(String.format(locale, a_space_b,
                                       view.getContext().getString(R.string.lbl_location_symbol),
                                       text));
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }

    /**
     * Conditionally show the detailed reading-progress information.
     *
     * @param rowData with the data
     */
    private void showOrHideReadingProgress(@NonNull final DataHolder rowData) {
        final String text = rowData.getString(DBKey.BOOK.READ_PROGRESS);
        if (text.isEmpty()) {
            // no details available
            vb.readProgress.setVisibility(View.GONE);
            vb.readProgressBar.setVisibility(View.GONE);
        } else {
            final ReadingProgress readingProgress = ReadingProgress.fromJson(text);
            final int percentage = readingProgress.getPercentage();
            if (percentage == 0 || percentage == 100) {
                // The Read/Unread status is already indicated by vb.iconRead
                vb.readProgress.setVisibility(View.GONE);
                vb.readProgressBar.setVisibility(View.GONE);
            } else {
                vb.readProgress.setVisibility(View.VISIBLE);
                vb.readProgress.setText(readingProgress.format(itemView.getContext()));

                vb.readProgressBar.setVisibility(View.VISIBLE);
                vb.readProgressBar.setProgress(percentage);
            }
        }
    }

    /**
     * The combined (primary) Series title + number.
     * Shown if we're NOT grouping by title AND the user enabled this.
     * <p>
     * The views {@code vb.seriesNum} and {@code vb.seriesNumLong} will are hidden.
     *
     * @param rowData with the data
     */
    private void showOrHideSeriesText(@NonNull final DataHolder rowData) {
        if (rowData.contains(DBKey.SERIES.TITLE)) {
            String seriesTitle = rowData.getString(DBKey.SERIES.TITLE);
            if (!seriesTitle.isBlank()) {
                if (rowData.contains(DBKey.SERIES.BOOK_SERIES_NUMBER)) {
                    final String number = rowData.getString(DBKey.SERIES.BOOK_SERIES_NUMBER);
                    if (!number.isBlank()) {
                        seriesTitle = String.format(locale, a_bracket_b_bracket,
                                                    seriesTitle, number);
                    }
                }
                vb.seriesTitle.setVisibility(View.VISIBLE);
                vb.seriesTitle.setText(seriesTitle);
                return;
            }
        }
        vb.seriesTitle.setVisibility(View.GONE);
    }

    /**
     * Show the Series number if we're grouping by Series AND the user enabled this.
     * The view {@code vb.seriesTitle} is hidden.
     * <p>
     * If the Series number is a short piece of text (len <= 4 characters).
     * we show it in {@code vb.seriesNum}.
     * If it is a long piece of text (len > 4 characters)
     * we show it in {@code vb.seriesNumLong}.
     *
     * @param rowData with the data
     */
    private void showOrHideSeriesNumber(@NonNull final DataHolder rowData) {
        if (rowData.contains(DBKey.SERIES.BOOK_SERIES_NUMBER)) {
            final String number = rowData.getString(DBKey.SERIES.BOOK_SERIES_NUMBER);
            if (!number.isBlank()) {
                // Display it in one of the views, based on the size of the text.
                if (number.length() > SHORT_SERIES_NUMBER) {
                    vb.seriesNum.setVisibility(View.GONE);
                    vb.seriesNumLong.setText(number);
                    vb.seriesNumLong.setVisibility(View.VISIBLE);
                } else {
                    vb.seriesNum.setText(number);
                    vb.seriesNum.setVisibility(View.VISIBLE);
                    vb.seriesNumLong.setVisibility(View.GONE);
                }
                return;
            }
        }
        vb.seriesNum.setVisibility(View.GONE);
        vb.seriesNumLong.setVisibility(View.GONE);
    }

    /**
     * Show a suitable combination of the publisher name and book publication date.
     *
     * @param rowData    with the data
     * @param usePub     flag
     * @param usePubDate flag
     */
    private void showOrHidePublisher(@NonNull final DataHolder rowData,
                                     final boolean usePub,
                                     final boolean usePubDate) {

        boolean showName = false;
        boolean showDate = false;

        String name = null;
        if (usePub) {
            name = rowData.getString(DBKey.PUBLISHER.NAME);
            showName = !name.isBlank();
        }

        String date = null;
        if (usePubDate) {
            date = formatDate(rowData.getString(DBKey.BOOK.PUBLICATION_DATE));
            showDate = !date.isBlank();
        }

        if (showName && showDate) {
            final String text = String.format(locale, a_bracket_b_bracket, name, date);
            vb.publisher.setText(text);
            vb.publisher.setVisibility(View.VISIBLE);
        } else if (showName) {
            vb.publisher.setText(name);
            vb.publisher.setVisibility(View.VISIBLE);
        } else if (showDate) {
            vb.publisher.setText(date);
            vb.publisher.setVisibility(View.VISIBLE);
        } else {
            vb.publisher.setVisibility(View.GONE);
        }
    }

    /**
     * Show a suitable combination of the date-added and date-updated.
     *
     * @param rowData        with the data
     * @param useDateAdded   flag
     * @param useDateUpdated flag
     */
    private void showOrHideDateAddedAndLastUpdated(@NonNull final DataHolder rowData,
                                                   final boolean useDateAdded,
                                                   final boolean useDateUpdated) {
        final Context context = vb.dateAddedAndLastUpdated.getContext();

        boolean showAdded = false;
        boolean showUpdated = false;

        String dateAdded = null;
        if (useDateAdded) {
            dateAdded = rowData.getString(DBKey.DATE_ADDED__UTC, null);
            if (dateAdded != null) {
                dateAdded = formatDate(context,
                                       R.string.lbl_date_added_as_single_char,
                                       dateAdded);
                showAdded = true;
            }
        }

        String dateLastUpdated = null;
        if (useDateUpdated) {
            dateLastUpdated = rowData.getString(DBKey.DATE_LAST_UPDATED__UTC, null);
            if (dateLastUpdated != null) {
                dateLastUpdated = formatDate(context,
                                             R.string.lbl_date_last_updated_as_single_char,
                                             dateLastUpdated);
                showUpdated = true;
            }
        }

        if (showAdded && showUpdated) {
            vb.dateAddedAndLastUpdated.setText(context.getString(
                    R.string.a_space_b, dateAdded, dateLastUpdated));
            vb.dateAddedAndLastUpdated.setVisibility(View.VISIBLE);
        } else if (showAdded) {
            vb.dateAddedAndLastUpdated.setText(dateAdded);
            vb.dateAddedAndLastUpdated.setVisibility(View.VISIBLE);
        } else if (showUpdated) {
            vb.dateAddedAndLastUpdated.setText(dateLastUpdated);
            vb.dateAddedAndLastUpdated.setVisibility(View.VISIBLE);
        } else {
            vb.dateAddedAndLastUpdated.setVisibility(View.GONE);
        }
    }

    /**
     * Parse an ISO (partial) date and return a formatted version combined with the given symbol.
     *
     * @param context    Current context
     * @param symbol     to add
     * @param isoDateStr to parse
     *
     * @return formatted date
     */
    @NonNull
    private String formatDate(@NonNull final Context context,
                              @StringRes final int symbol,
                              @NonNull final String isoDateStr) {
        return String.format(locale, a_space_b, context.getString(symbol), formatDate(isoDateStr));
    }

    /**
     * Parse an ISO (partial) date and return a formatted version.
     *
     * @param isoDateStr to parse
     *
     * @return formatted date
     */
    @NonNull
    private String formatDate(@NonNull final String isoDateStr) {
        return partialDateParser
                .parse(isoDateStr)
                .map(d -> d.toDisplay(locale, isoDateStr))
                .orElse("");
    }
}
