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
package com.hardbacknutter.nevertoomanybooks.bookdetails;

import android.content.Context;
import android.os.LocaleList;
import android.view.View;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.booklist.style.Style;
import com.hardbacknutter.nevertoomanybooks.bookreadstatus.BookReadStatusViewModel;
import com.hardbacknutter.nevertoomanybooks.bookreadstatus.ReadingProgress;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RealNumberParser;
import com.hardbacknutter.nevertoomanybooks.core.utils.LocaleListUtils;
import com.hardbacknutter.nevertoomanybooks.core.utils.Money;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.LoaneeDao;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.DataHolder;
import com.hardbacknutter.nevertoomanybooks.entities.Details;
import com.hardbacknutter.nevertoomanybooks.entities.Entity;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.Tag;
import com.hardbacknutter.nevertoomanybooks.fields.BooleanIndicatorField;
import com.hardbacknutter.nevertoomanybooks.fields.Field;
import com.hardbacknutter.nevertoomanybooks.fields.RatingBarField;
import com.hardbacknutter.nevertoomanybooks.fields.TextViewField;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.BitmaskFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.ClickableListFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.DateFieldFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.FieldFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.HtmlFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.LanguageFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.ListFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.MoneyFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.PagesFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.StringArrayResFormatter;
import com.hardbacknutter.nevertoomanybooks.menus.MenuHandler;
import com.hardbacknutter.nevertoomanybooks.menus.SiteSearchMenuHandler;
import com.hardbacknutter.nevertoomanybooks.menus.ViewBookOnSiteMenuHandler;
import com.hardbacknutter.nevertoomanybooks.utils.Languages;

/**
 * Shared data between details and Read fragments.
 * <p>
 * FIXME: cleanup unneeded addRelatedViews for labels
 */
public class ShowBookDetailsViewModel
        extends ViewModel
        implements BookReadStatusViewModel {

    private static final String BOOK_NOT_LOADED_YET = "Book not loaded yet";

    private final MutableLiveData<Book> onBookLoaded = new MutableLiveData<>();
    private final MutableLiveData<Boolean> onReadStatusUpdateUI = new MutableLiveData<>();

    /** key: the field-key. */
    private final Map<String, Field<?, ? extends View>> fields = new HashMap<>();

    private List<MenuHandler<DataHolder>> menuHandlers;

    private boolean embedded;

    /**
     * Initially set from the args, but can be overwritten by {@link #displayBook(long)}
     * when we're in embedded mode.
     */
    @IntRange(from = 1)
    private long bookId;
    @Nullable
    private Book book;

    private BookDao bookDao;
    private LoaneeDao loaneeDao;
    private RealNumberParser realNumberParser;

    /**
     * Pseudo constructor.
     *
     * @param context current context
     * @param args    Bundle with arguments
     * @param style   to apply
     *
     * @throws IllegalArgumentException (debug) missing book id
     */
    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public void init(@NonNull final Context context,
                     @NonNull final ShowBookDetailsInput args,
                     @NonNull final Style style) {
        if (bookDao == null) {
            bookDao = ServiceLocator.getInstance().getBookDao();
            loaneeDao = ServiceLocator.getInstance().getLoaneeDao();

            menuHandlers = List.of(new ViewBookOnSiteMenuHandler(),
                                   new SiteSearchMenuHandler());

            final LocaleList userLocales = context.getResources().getConfiguration().getLocales();
            final List<Locale> allLocales = LocaleListUtils.asList(userLocales);
            realNumberParser = new RealNumberParser(allLocales);

            initFields(context, style, ServiceLocator.getInstance().getLanguages());
        }

        // Always refresh these
        embedded = args.isEmbedded();
        bookId = args.getBookId();
        // Sanity check
        if (bookId <= 0) {
            throw new IllegalArgumentException(DBKey.FK_BOOK);
        }
    }

    @NonNull
    public RealNumberParser getRealNumberParser() {
        return realNumberParser;
    }

    /**
     * Observable - triggers a UI update for the given {@link Book}.
     *
     * @return book
     */
    @NonNull
    LiveData<Book> onBookLoaded() {
        return onBookLoaded;
    }

    /**
     * Are we running in embedded mode.
     *
     * @return flag
     */
    public boolean isEmbedded() {
        return embedded;
    }

    /**
     * Tests ONLY. Load the book without triggering onBookLoaded.
     */
    @VisibleForTesting
    public void loadBook() {
        book = bookDao.findById(bookId);
    }

    /**
     * (Re)load the data for the current book and trigger a UI update.
     */
    void displayBook() {
        book = bookDao.findById(bookId);
        onBookLoaded.setValue(book);
        updateReadStatus(false);
    }

    /**
     * Load the data for the given book id and trigger a UI update.
     *
     * @param bookId to display
     */
    public void displayBook(@IntRange(from = 1) final long bookId) {
        this.bookId = bookId;
        displayBook();
    }

    /**
     * Get the currently displayed book.
     *
     * @return the book
     */
    @NonNull
    public Book getBook() {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        return book;
    }

    /**
     * The book was returned, remove the loanee.
     * <p>
     * <strong>Important:</strong> we're not using {@link #onBookLoaded}.
     * The caller MUST manually update the display and result-data.
     */
    void deleteLoan() {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        loaneeDao.delete(book);
    }

    /**
     * Delete the current book.
     * <p>
     * <strong>Important:</strong> we're not using {@link #onBookLoaded}.
     * The caller MUST manually update the display and result-data.
     *
     * @return {@code false} on any failure
     */
    @SuppressWarnings("UnusedReturnValue")
    boolean deleteBook() {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);

        if (bookDao.delete(book)) {
            book = null;
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean isRead() {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        return book.isRead();
    }

    @Override
    public void setReadNow(final boolean read) {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        bookDao.setRead(book, read);
        updateReadStatus(true);
    }

    @Override
    public void updateReadStatus(final boolean statusModified) {
        onReadStatusUpdateUI.setValue(statusModified);
    }

    @Override
    @NonNull
    public ReadingProgress getReadingProgress() {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        return book.getReadingProgress();
    }

    @Override
    public void setReadingProgress(@NonNull final ReadingProgress readingProgress) {
        Objects.requireNonNull(book, BOOK_NOT_LOADED_YET);
        bookDao.setReadingProgress(book, readingProgress);
        updateReadStatus(true);
    }

    @Override
    @NonNull
    public LiveData<Boolean> onUpdateReadStatus() {
        return onReadStatusUpdateUI;
    }


    @NonNull
    List<MenuHandler<DataHolder>> getMenuHandlers() {
        return menuHandlers;
    }

    @NonNull
    Collection<Field<?, ? extends View>> getFields() {
        return fields.values();
    }

    @NonNull
    <T, V extends View> Optional<Field<T, V>> getField(@NonNull final String key) {
        //noinspection unchecked
        final Field<T, V> field = (Field<T, V>) fields.get(key);
        return Optional.ofNullable(field);
    }

    private void addField(@NonNull final Field<?, ? extends View> field) {
        fields.put(field.getFieldKey(), field);
    }

    private void initFields(@NonNull final Context context,
                            @NonNull final Style style,
                            @NonNull final Languages languages) {
        final Locale userLocale = context.getResources().getConfiguration().getLocales().get(0);

        // These FieldFormatters are shared between multiple fields.
        final FieldFormatter<String> dateFormatter = new DateFieldFormatter(userLocale, false);
        final FieldFormatter<String> dateUtcFormatter = new DateFieldFormatter(userLocale, true);
        final FieldFormatter<Money> moneyFormatter = new MoneyFormatter(userLocale);
        final FieldFormatter<String> notesFormatter = new HtmlFormatter<String>()
                .setEnableLinks(true)
                .setConvertLineFeeds(true);
        final FieldFormatter<String> languageFormatter =
                new LanguageFormatter(userLocale, languages);
        final ListFormatter<Entity> normalDetailListFormatter =
                new ListFormatter<>(Details.Normal, style);
        final ListFormatter<Entity> fullDetailListFormatter =
                new ListFormatter<>(Details.Full, style);

        // book fields
        addField(new TextViewField<>(R.id.title, DBKey.TITLE));
        addField(new TextViewField<>(R.id.original_title,
                                     DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE));
        addField(new TextViewField<>(R.id.original_language,
                                     DBKey.BOOK.TRANSLATION_ORIGINAL_LANGUAGE,
                                     languageFormatter));

        addField(new TextViewField<>(R.id.author, Author.BKEY_LIST,
                                     DBKey.FK_AUTHOR,
                                     new ClickableListFormatter<Author>(context, (c, author) ->
                                               author.getLabel(c, Details.Full, style))));

        addField(new TextViewField<>(R.id.series_title, Series.BKEY_LIST,
                                     DBKey.FK_SERIES,
                                     fullDetailListFormatter)
                           .addRelatedViews(R.id.lbl_series));

        addField(new TextViewField<>(R.id.isbn, DBKey.BOOK.ISBN)
                           .addRelatedViews(R.id.lbl_isbn));

        addField(new TextViewField<>(R.id.description, DBKey.BOOK.DESCRIPTION,
                                     notesFormatter)
                           // The description_scroller is not present on all devices.
                           // Do NOT replace it with "description_layout" !!!
                           .addRelatedViews(R.id.description_scroller));

        addField(new TextViewField<>(R.id.language, DBKey.BOOK.LANGUAGE,
                                     languageFormatter)
                           .addRelatedViews(R.id.lbl_language));

        addField(new TextViewField<>(R.id.pages, DBKey.BOOK.PAGES,
                                     new PagesFormatter()));

        addField(new TextViewField<>(R.id.format, DBKey.BOOK.FORMAT));
        addField(new TextViewField<>(R.id.color, DBKey.BOOK.COLOR));

        addField(new TextViewField<>(R.id.publisher, Publisher.BKEY_LIST,
                                     DBKey.FK_PUBLISHER,
                                     normalDetailListFormatter));

        addField(new TextViewField<>(R.id.date_published,
                                     DBKey.BOOK.PUBLICATION_DATE,
                                     dateFormatter)
                           .addRelatedViews(R.id.lbl_date_published));

        addField(new TextViewField<>(R.id.first_publication,
                                       DBKey.FIRST_PUBLICATION_DATE,
                                       dateFormatter)
                           .addRelatedViews(R.id.lbl_first_publication));

        addField(new TextViewField<>(R.id.edition_flags, DBKey.BOOK.EDITION_FLAGS,
                                     new BitmaskFormatter(Details.Normal, Book.Edition::getAll))
                           .addRelatedViews(R.id.lbl_edition));

        addField(new TextViewField<>(R.id.edition_info, DBKey.BOOK.EDITION_INFO));

        addField(new TextViewField<>(R.id.print_run, DBKey.BOOK.PRINT_RUN));

        addField(new TextViewField<>(R.id.price_listed, DBKey.BOOK.PRICE_LISTED,
                                     moneyFormatter)
                           .addRelatedViews(R.id.lbl_price_listed));


        // Personal fields

        addField(new TextViewField<>(R.id.bookshelves, Bookshelf.BKEY_LIST,
                                     DBKey.FK_BOOKSHELF,
                                     normalDetailListFormatter)
                           .addRelatedViews(R.id.lbl_bookshelves));

        addField(new TextViewField<>(R.id.tags, Tag.BKEY_LIST,
                                     DBKey.FK_TAG,
                                     normalDetailListFormatter)
                           .addRelatedViews(R.id.lbl_tags));

        addField(new TextViewField<>(R.id.date_acquired,
                                     DBKey.BOOK.DATE_ACQUIRED,
                                     dateFormatter)
                           .addRelatedViews(R.id.lbl_date_acquired));

        addField(new TextViewField<>(R.id.location,
                                     DBKey.BOOK.LOCATION)
                           .addRelatedViews(R.id.lbl_location, R.id.lbl_location_long));

        addField(new RatingBarField(R.id.rating,
                                    DBKey.BOOK.RATING));

        addField(new TextViewField<>(R.id.condition,
                                     DBKey.BOOK.CONDITION_BOOK,
                                     new StringArrayResFormatter(
                                               context, R.array.lbl_book_condition))
                           .addRelatedViews(R.id.lbl_condition));

        addField(new TextViewField<>(R.id.condition_cover,
                                     DBKey.BOOK.CONDITION_COVER,
                                     new StringArrayResFormatter(
                                               context, R.array.lbl_dust_cover_condition))
                           .addRelatedViews(R.id.lbl_condition_cover));

        addField(new TextViewField<>(R.id.notes,
                                     DBKey.BOOK.PERSONAL_NOTES,
                                     notesFormatter)
                           .addRelatedViews(R.id.lbl_notes));

        addField(new TextViewField<>(R.id.read_start,
                                     DBKey.BOOK.READ_START__DATE,
                                     dateFormatter)
                           .addRelatedViews(R.id.lbl_read_start));

        addField(new TextViewField<>(R.id.read_end,
                                     DBKey.BOOK.READ_END__DATE,
                                     dateFormatter)
                           .addRelatedViews(R.id.lbl_read_end));

        addField(new BooleanIndicatorField(R.id.signed,
                                           DBKey.BOOK.SIGNED__BOOL));

        addField(new TextViewField<>(R.id.price_paid,
                                     DBKey.BOOK.PRICE_PAID,
                                     moneyFormatter)
                           .addRelatedViews(R.id.lbl_price_paid));


        addField(new TextViewField<>(R.id.date_added,
                                       DBKey.DATE_ADDED__UTC,
                                       dateUtcFormatter)
                           .addRelatedViews(R.id.lbl_date_added));

        addField(new TextViewField<>(R.id.date_last_updated,
                                       DBKey.DATE_LAST_UPDATED__UTC,
                                       dateUtcFormatter)
                           .addRelatedViews(R.id.lbl_date_last_updated));
    }
}
