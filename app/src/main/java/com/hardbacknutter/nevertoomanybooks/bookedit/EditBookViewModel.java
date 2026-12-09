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
package com.hardbacknutter.nevertoomanybooks.bookedit;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.android.material.textfield.TextInputLayout;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.booklist.style.Style;
import com.hardbacknutter.nevertoomanybooks.bookreadstatus.BookReadStatusViewModel;
import com.hardbacknutter.nevertoomanybooks.bookreadstatus.ReadingProgress;
import com.hardbacknutter.nevertoomanybooks.core.parsers.DateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.FullDateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.ISODateParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.MoneyParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.NumberParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RealNumberParser;
import com.hardbacknutter.nevertoomanybooks.core.storage.StorageException;
import com.hardbacknutter.nevertoomanybooks.core.utils.LocaleListUtils;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.database.dao.AuthorDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookRepository;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookshelfDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.ColorDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.FormatDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.IdentifierDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.LanguageDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.LocationDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.PublisherDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.SeriesDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.StylesHelper;
import com.hardbacknutter.nevertoomanybooks.database.dao.TagDao;
import com.hardbacknutter.nevertoomanybooks.database.dao.TocEntryDao;
import com.hardbacknutter.nevertoomanybooks.datamanager.ValidatorConfig;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.BigDecimalValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.BlankValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.DataValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.LongValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.NonBlankValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.OrValidator;
import com.hardbacknutter.nevertoomanybooks.datamanager.validators.ValidatorException;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.DataHolder;
import com.hardbacknutter.nevertoomanybooks.entities.Details;
import com.hardbacknutter.nevertoomanybooks.entities.Entity;
import com.hardbacknutter.nevertoomanybooks.entities.EntityStage;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.Tag;
import com.hardbacknutter.nevertoomanybooks.entities.TocEntry;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ISBN;
import com.hardbacknutter.nevertoomanybooks.fields.AutoCompleteTextField;
import com.hardbacknutter.nevertoomanybooks.fields.BitmaskChipGroupField;
import com.hardbacknutter.nevertoomanybooks.fields.CompoundButtonField;
import com.hardbacknutter.nevertoomanybooks.fields.DecimalEditTextField;
import com.hardbacknutter.nevertoomanybooks.fields.EditTextField;
import com.hardbacknutter.nevertoomanybooks.fields.EntityListDropDownMenuField;
import com.hardbacknutter.nevertoomanybooks.fields.Field;
import com.hardbacknutter.nevertoomanybooks.fields.FragmentId;
import com.hardbacknutter.nevertoomanybooks.fields.IdentifierField;
import com.hardbacknutter.nevertoomanybooks.fields.RatingBarEditField;
import com.hardbacknutter.nevertoomanybooks.fields.StringArrayDropDownMenuField;
import com.hardbacknutter.nevertoomanybooks.fields.TextViewField;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.BigDecimalFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.DateFieldFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.FieldFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.LanguageFormatter;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.ListFormatter;
import com.hardbacknutter.nevertoomanybooks.menus.MenuHandler;
import com.hardbacknutter.nevertoomanybooks.menus.SiteSearchMenuHandler;
import com.hardbacknutter.nevertoomanybooks.menus.ViewBookOnSiteMenuHandler;
import com.hardbacknutter.nevertoomanybooks.utils.Languages;

@SuppressWarnings("WeakerAccess")
public class EditBookViewModel
        extends ViewModel
        implements BookReadStatusViewModel {

    /**
     * The {@link Identifier} keys we allow the user to edit.
     * NEWTHINGS: adding a new search engine:
     *  optional: external id KEY add a field; Keep them alphabetic.
     */
    static final List<String> KEYS = List.of(
            Identifier.SID_ASIN,
            Identifier.SID_BEDETHEQUE,
            Identifier.SID_BIBLIOTECE_PL,
            Identifier.SID_BNF,
            Identifier.SID_DATABAZE_KNIH,
            Identifier.SID_DNB,
            Identifier.SID_GOODREADS,
            Identifier.SID_ISFDB,
            Identifier.SID_KBNL,
            Identifier.SID_LAST_DODO_NL,
            Identifier.SID_LIBRARY_THING,
            Identifier.SID_OPEN_LIBRARY,
            Identifier.SID_STRIP_INFO);

    /** key: the field-key. */
    private final Map<String, Field<?, ? extends View>> fields = new HashMap<>();
    /** key: the field-key. */
    private final Map<String, FragmentId> fieldFragment = new HashMap<>();
    /** key: the fragment tag. */
    private final Collection<FragmentId> fragmentsWithUnfinishedEdits =
            EnumSet.noneOf(FragmentId.class);

    private final MutableLiveData<Boolean> onReadStatusUpdateUI = new MutableLiveData<>();

    private List<MenuHandler<DataHolder>> menuHandlers;

    /** Prevent recreating fields after a device rotation etc. */
    private boolean initFieldsMain;
    private boolean initFieldsPublication;
    private boolean initFieldsNotes;
    private boolean initFieldsToc;
    private boolean initFieldsExternalId;
    /**
     * The Book we're editing (creating/updating).
     * It will never be {@code null} after being loaded in {@link #init(Context, EditBookInput)}.
     */
    private Book book;

    /** Validator and validator results. */
    @Nullable
    private ValidatorConfig validatorConfig;

    /**
     * Field drop down lists.
     * Lists in database so far, we cache them for performance but only load
     * them when really needed.
     * <p>
     * FIXME: sometimes the user will have added a new item; and then accesses
     *  the list again... and it will not show. => we don't refresh these lists!
     */
    @Nullable
    private List<Tag> tags;
    /** Field drop down list. */
    @Nullable
    private List<String> locations;
    /** Field drop down list. */
    @Nullable
    private List<String> formats;
    /** Field drop down list. */
    @Nullable
    private List<String> colors;
    /** Field drop down list. */
    @Nullable
    private List<String> languagesCodes;
    /** Field drop down list. */
    @Nullable
    private List<String> pricePaidCurrencies;
    /** Field drop down list. */
    @Nullable
    private List<String> listPriceCurrencies;
    /** Field drop down list. */
    @Nullable
    private List<String> authorNamesFormatted;
    /** Field drop down list. */
    @Nullable
    private List<String> authorFamilyNames;
    /** Field drop down list. */
    @Nullable
    private List<String> authorGivenNames;
    /** Field drop down list. */
    @Nullable
    private List<String> publisherNames;
    /** Field drop down list. */
    @Nullable
    private List<String> seriesTitles;
    /** The currently displayed tab. */
    private int currentTab;
    /** These FieldFormatters can be shared between multiple fields. */
    private FieldFormatter<String> dateFormatter;
    private FieldFormatter<String> languageFormatter;
    private ListFormatter<Entity> listFormatterAutoDetails;
    private ListFormatter<Entity> listFormatterNormalDetails;
    private BigDecimalFormatter bigDecimalFormatter;
    /** {@code true} if the book was changed and successfully saved. */
    private boolean modified;
    private String errStrNonBlankRequired;
    private String errStrReadStartAfterEnd;
    private DateParser<LocalDateTime> dateParser;
    private RealNumberParser realNumberParser;
    private RealNumberParser moneyParser;
    private Style style;
    private List<Locale> userLocales;

    private AuthorDao authorDao;
    private BookDao bookDao;
    private BookRepository bookRepository;

    private BookshelfDao bookshelfDao;
    private ColorDao colorDao;
    private FormatDao formatDao;
    private LanguageDao languageDao;
    private LocationDao locationDao;
    private PublisherDao publisherDao;
    private SeriesDao seriesDao;
    private TagDao tagDao;
    private TocEntryDao tocEntryDao;
    /** Reference as-is. Transform to a Set only when actually needed. */
    private List<Bookshelf> initialBookshelfList;

    int getCurrentTab() {
        return currentTab;
    }

    void setCurrentTab(final int currentTab) {
        this.currentTab = currentTab;
    }

    /**
     * Pseudo constructor.
     *
     * @param context current context
     * @param args    {@link Intent#getExtras()} or {@link Fragment#getArguments()}
     */
    void init(@NonNull final Context context,
              @Nullable final EditBookInput args) {

        if (authorDao == null) {
            final ServiceLocator serviceLocator = ServiceLocator.getInstance();
            authorDao = serviceLocator.getAuthorDao();
            bookDao = serviceLocator.getBookDao();
            bookRepository = new BookRepository(context);

            bookshelfDao = serviceLocator.getBookshelfDao();
            colorDao = serviceLocator.getColorDao();
            formatDao = serviceLocator.getFormatDao();
            languageDao = serviceLocator.getLanguageDao();
            locationDao = serviceLocator.getLocationDao();
            publisherDao = serviceLocator.getPublisherDao();
            seriesDao = serviceLocator.getSeriesDao();
            tagDao = serviceLocator.getTagDao();
            tocEntryDao = serviceLocator.getTocEntryDao();

            errStrNonBlankRequired = context.getString(R.string.vldt_non_blank_required);
            errStrReadStartAfterEnd = context.getString(R.string.vldt_read_start_after_end);

            menuHandlers = List.of(new ViewBookOnSiteMenuHandler(),
                                   new SiteSearchMenuHandler());

            // Lookup the provided style or use the default if not found.
            final String styleUuid = args != null ? args.getStyleUuid() : null;
            final StylesHelper stylesHelper = serviceLocator.getStyles();
            style = stylesHelper.getStyle(styleUuid).orElseGet(stylesHelper::getDefault);

            final Locale systemLocale = serviceLocator.getSystemLocaleList().get(0);
            userLocales = LocaleListUtils.asList(
                    context.getResources().getConfiguration().getLocales());
            final Locale userLocale = userLocales.get(0);

            realNumberParser = new RealNumberParser(userLocales);
            // We need a FullDateParser to cope with international Locale formats
            // as the fields will contain user-locale specific representations.
            dateParser = new FullDateParser(new ISODateParser(systemLocale), userLocales);

            final Languages languages = serviceLocator.getLanguages();

            dateFormatter = new DateFieldFormatter(userLocale, false);
            languageFormatter = new LanguageFormatter(userLocale, languages);

            moneyParser = RealNumberParser.money(userLocales);
            bigDecimalFormatter = new BigDecimalFormatter(moneyParser);

            listFormatterAutoDetails = new ListFormatter<>(Details.AutoSelect, style);
            listFormatterNormalDetails = new ListFormatter<>(Details.Normal, style);

            if (args != null) {
                // 1. Do we have a Book? e.g. after an internet search
                @SuppressWarnings("deprecation")
                final Book bookFromArguments = args.getBook();
                if (bookFromArguments != null) {
                    book = bookFromArguments;
                    // It should always be a new book here, but paranoia...
                    if (book.isNew()) {
                        // DATE_ACQUIRED is always used
                        book.ensureDateAcquired();
                        // if BOOK_CONDITION is wanted, assume the user got a new book.
                        book.ensureCondition();
                        // it's all new data, not saved yet, hence 'Dirty'
                        book.setStage(EntityStage.Stage.Dirty);
                    }

                } else {
                    // 2. Do we have an id?, e.g. user clicked on a book in a list.
                    final long bookId = args.getBookId();
                    if (bookId > 0) {
                        book = bookDao.findById(bookId);
                    } else {
                        book = new Book();
                    }
                    // has unchanged data, hence 'WriteAble'
                    book.setStage(EntityStage.Stage.WriteAble);
                }
            } else {
                // 3. No args, we want an empty new book (e.g. user wants to add one manually).
                book = new Book();
                // has no data, hence 'WriteAble'
                book.setStage(EntityStage.Stage.WriteAble);
            }

            initValidators();

            book.ensureBookshelf();
            book.ensureLanguage(userLocale);

            initialBookshelfList = book.getBookshelves();
        }
    }

    private void initValidators() {

        validatorConfig = new ValidatorConfig();

        final DataValidator priceValidator = new OrValidator(
                new BlankValidator(),
                new BigDecimalValidator(moneyParser));
        final DataValidator longValidator = new LongValidator();
        final DataValidator nonBlankValidator = new NonBlankValidator();

        validatorConfig.addValidator(DBKey.TITLE,
                                     nonBlankValidator, R.string.lbl_title);
        validatorConfig.addValidator(Author.BKEY_LIST,
                                     nonBlankValidator, R.string.lbl_author);
        //URGENT: force a bookshelf te be entered?
        // 2024-11-28: up to now, no-shelf automatically adds the book
        // to the default shell, which we presume is ok for the large majority of users.
        // We came across this situation when manually edit the bookshelves list
        // and deliberately removing all.
        //validatorConfig.addValidator(BKEY_BOOKSHELF_LIST,
        //                             nonBlankValidator, R.string.lbl_bookshelf);

        validatorConfig.addValidator(DBKey.BOOK.LANGUAGE,
                                     nonBlankValidator, R.string.lbl_language);

        // FIXME: do we really need a validator on EDITION_FLAGS ?
        validatorConfig.addValidator(DBKey.BOOK.EDITION_FLAGS,
                                     longValidator, R.string.lbl_edition);
        // FIXME: do we really need a validator on CONTENT_TYPE ?
        validatorConfig.addValidator(DBKey.BOOK.CONTENT_TYPE,
                                     longValidator, R.string.lbl_table_of_content);

        validatorConfig.addValidator(DBKey.BOOK.PRICE_LISTED,
                                     priceValidator, R.string.lbl_price_listed);
        validatorConfig.addValidator(DBKey.BOOK.PRICE_PAID,
                                     priceValidator, R.string.lbl_price_paid);

        validatorConfig.addCrossValidator((c, book) -> {
            final String start = book.getString(DBKey.BOOK.READ_START__DATE);
            if (start.isEmpty()) {
                return;
            }
            final String end = book.getString(DBKey.BOOK.READ_END__DATE);
            if (end.isEmpty()) {
                return;
            }
            if (start.compareToIgnoreCase(end) > 0) {
                throw new ValidatorException(c.getString(R.string.vldt_read_start_after_end));
            }
        });
    }

    /**
     * Run all validators.
     * <p>
     * If this method returns {@code false}
     * call {@link #getValidationExceptionMessage} for the failure message.
     *
     * @param context Current context
     *
     * @return {@code true} if all validations passed
     */
    boolean validateBook(@NonNull final Context context) {
        //noinspection DataFlowIssue
        return validatorConfig.validate(context, book);
    }

    /**
     * Retrieve the text message associated with the {@link #validateBook} exceptions (if any).
     *
     * @param context Current context
     *
     * @return a user displayable list of error messages, or {@code null} if none present
     */
    @Nullable
    String getValidationExceptionMessage(@NonNull final Context context) {
        //noinspection DataFlowIssue
        return validatorConfig.getValidationExceptionMessage(context);
    }

    /**
     * The generic real-number parser; not specifically set to Money.
     *
     * @return shared parser
     */
    @NonNull
    RealNumberParser getRealNumberParser() {
        return realNumberParser;
    }

    @NonNull
    DateParser<LocalDateTime> getDateParser() {
        return dateParser;
    }

    @NonNull
    List<MenuHandler<DataHolder>> getMenuHandlers() {
        return menuHandlers;
    }

    /**
     * Get the list of fields displayed by the given fragment.
     *
     * @param fragmentId to get the list for
     *
     * @return fields
     */
    @NonNull
    List<Field<?, ? extends View>> getFields(@NonNull final FragmentId fragmentId) {
        return fieldFragment.entrySet()
                            .stream()
                            .filter(entry -> entry.getValue() == fragmentId)
                            .map(Map.Entry::getKey)
                            .map(fields::get)
                            .collect(Collectors.toList());
    }

    /**
     * Get the Field (across all fragments) for the given key.
     *
     * @param key Field key
     * @param <T> type of Field value.
     * @param <V> type of View for this field.
     *
     * @return Optional with the Field
     */
    @NonNull
    <T, V extends View> Optional<Field<T, V>> getField(@NonNull final String key) {
        //noinspection unchecked
        final Field<T, V> field = (Field<T, V>) fields.get(key);
        return Optional.ofNullable(field);
    }

    /**
     * Get the Field for the given key.
     *
     * @param key Field key
     * @param <T> type of Field value.
     * @param <V> type of View for this field.
     *
     * @return Field.
     *
     * @throws IllegalArgumentException if the field was not found
     */
    @NonNull
    <T, V extends View> Field<T, V> requireField(@NonNull final String key) {
        //noinspection unchecked
        final Field<T, V> field = (Field<T, V>) fields.get(key);
        if (field != null) {
            return field;
        }
        throw new IllegalArgumentException("Field not found: " + key);
    }

    /**
     * Save the values of the specified field group to the given Book.
     *
     * @param fragmentId the hosting fragment for this set of fields
     * @param book       to put the field values in
     */
    void saveFields(@NonNull final FragmentId fragmentId,
                    @NonNull final Book book) {
        getFields(fragmentId).stream()
                             .filter(Field::isAutoPopulated)
                             .forEach(field -> field.doSave(book));
    }

    /**
     * Get the list of fragments (their tags) which have unfinished edits.
     *
     * @return list
     */
    @NonNull
    Collection<FragmentId> getUnfinishedEdits() {
        return fragmentsWithUnfinishedEdits;
    }

    @NonNull
    Style getStyle() {
        return style;
    }

    @NonNull
    Book getBook() {
        return book;
    }

    @Override
    public boolean isRead() {
        return book.isRead();
    }

    @Override
    public void setReadNow(final boolean read) {
        book.setReadNow(read);
        book.setStage(EntityStage.Stage.Dirty);
        updateReadStatus(true);
    }

    @Override
    @NonNull
    public ReadingProgress getReadingProgress() {
        return book.getReadingProgress();
    }

    @Override
    public void setReadingProgress(@NonNull final ReadingProgress readingProgress) {
        book.setReadingProgress(readingProgress);
        book.setStage(EntityStage.Stage.Dirty);
        updateReadStatus(true);
    }

    @Override
    public void updateReadStatus(final boolean statusModified) {
        onReadStatusUpdateUI.setValue(statusModified);
    }

    /**
     * Called when a picker returns a newly selected date.
     *
     * @param fieldKeys  to update
     * @param selections date(s) to set
     */
    void onDateSet(@NonNull final String[] fieldKeys,
                   @NonNull final Long[] selections) {
        for (int i = 0; i < fieldKeys.length; i++) {
            if (selections[i] == null) {
                onDateSet(fieldKeys[i], "");
            } else {
                onDateSet(fieldKeys[i], Instant.ofEpochMilli(selections[i])
                                               .atZone(ZoneId.systemDefault())
                                               .format(DateTimeFormatter.ISO_LOCAL_DATE));
            }
        }
    }

    /**
     * Called when a picker returns a newly selected date.
     *
     * @param fieldKey to update
     * @param dateStr  to set
     */
    void onDateSet(@NonNull final String fieldKey,
                   @NonNull final String dateStr) {

        final Field<String, TextView> field = requireField(fieldKey);
        final String previous = field.getValue();

        // Update BOTH the book and the field
        book.putString(field.getFieldKey(), dateStr);
        field.setValue(dateStr);
        field.notifyIfChanged(previous);

        // If we are setting the read-end date,
        // then we must set the read-flag/progress accordingly
        if (DBKey.BOOK.READ_END__DATE.equals(fieldKey) && !dateStr.isEmpty()) {
            book.putBoolean(DBKey.BOOK.READ__BOOL, true);
            book.putString(DBKey.BOOK.READ_PROGRESS, "");
            // Update *this* fragment + the ReadStatusFragment
            updateReadStatus(false);
        }
        // Note we're NOT calling updateReadStatus() when the R.id.read_start field
        // is updated; there is no need
    }

    @NonNull
    @Override
    public LiveData<Boolean> onUpdateReadStatus() {
        return onReadStatusUpdateUI;
    }

    boolean isAnthology() {
        final Field<Long, View> typeField = requireField(DBKey.BOOK.CONTENT_TYPE);
        return Objects.equals(typeField.getValue(), Book.ContentType.Anthology.getId());
    }

    /**
     * Insert/update the book into the database, store cover files, and prepare activity results.
     *
     * @param context Current context
     *
     * @throws StorageException on image storage failures
     */
    void saveBook(@NonNull final Context context)
            throws StorageException {

        if (book.isNew()) {
            bookRepository.insert(context, book, Set.of());
        } else {
            bookRepository.update(context, book, Set.of());
        }
        modified = true;
        book.setStage(EntityStage.Stage.Clean);
    }

    /**
     * Final check when leaving the edit screen: was the book modified AND saved.
     *
     * @return flag
     */
    public boolean isModified() {
        return modified;
    }

    /**
     * Delete an individual {@link TocEntry}.
     *
     * @param context  Current context
     * @param tocEntry to delete.
     *
     * @return {@code true} if a row was deleted
     */
    boolean deleteTocEntry(@NonNull final Context context,
                           @NonNull final TocEntry tocEntry) {
        return tocEntryDao.delete(context, tocEntry);
    }

    /**
     * Check if the book already exists in the database.
     *
     * @return {@code true} if it does
     */
    boolean bookExists() {
        if (book.isNew()) {
            final String codeStr = book.getRawProductCode();
            if (!codeStr.isEmpty()) {
                // all codes accepted, including invalid ones
                return bookDao.bookExists(ISBN.parse(codeStr));
            }
        }

        return false;
    }

    /**
     * Add any fields the book does not have yet (does not overwrite existing ones).
     *
     * @param args to check
     */
    void addFieldsFromArguments(@Nullable final Bundle args) {
        if (args != null) {
            @SuppressWarnings("deprecation")
            final Book bookFromArguments = args.getParcelable(Book.BKEY_BOOK_DATA);
            if (bookFromArguments != null) {
                // FIXME: the money fields should use the moneyParser
                bookFromArguments.keySet()
                                 .stream()
                                 .filter(key -> !book.contains(key))
                                 .forEach(key -> book.put(key, bookFromArguments
                                         .get(key, realNumberParser)));
            }
        }
    }

    @NonNull
    List<Bookshelf> getAllBookshelves() {
        // not cached.
        // This allows the user to edit the global list of shelves while editing a book.
        return bookshelfDao.getAll();
    }

    /**
     * Load an {@link Author} names list.
     *
     * @return list of names
     */
    @NonNull
    List<String> getAllAuthorNames() {
        if (authorNamesFormatted == null) {
            authorNamesFormatted = authorDao.getNames(DBKey.AUTHOR.FORMATTED_FULL_NAME);
        }
        return authorNamesFormatted;
    }

    /**
     * Load an {@link Author} Family names list.
     *
     * @return list of names
     */
    @NonNull
    List<String> getAllAuthorFamilyNames() {
        if (authorFamilyNames == null) {
            authorFamilyNames = authorDao.getNames(DBKey.AUTHOR.FAMILY_NAME);
        }
        return authorFamilyNames;
    }

    /**
     * Load an {@link Author} Given names list.
     *
     * @return list of names
     */
    @NonNull
    List<String> getAllAuthorGivenNames() {
        if (authorGivenNames == null) {
            authorGivenNames = authorDao.getNames(DBKey.AUTHOR.GIVEN_NAMES);
        }
        return authorGivenNames;
    }

    /**
     * Load a {@link Publisher} names list.
     *
     * @return list of names
     */
    @NonNull
    List<String> getAllPublisherNames() {
        if (publisherNames == null) {
            publisherNames = publisherDao.getNames();
        }
        return publisherNames;
    }

    /**
     * Load a {@link Series} titles list.
     *
     * @return list of titles
     */
    @NonNull
    List<String> getAllSeriesTitles() {
        if (seriesTitles == null) {
            seriesTitles = seriesDao.getNames();
        }
        return seriesTitles;
    }

    /**
     * Add or remove the given fragment tag from the list of unfinished edits.
     *
     * @param fragmentId         of fragment
     * @param hasUnfinishedEdits flag
     */
    void setUnfinishedEdits(@NonNull final FragmentId fragmentId,
                            final boolean hasUnfinishedEdits) {
        if (hasUnfinishedEdits) {
            // Flag up this fragment as having unfinished edits.
            fragmentsWithUnfinishedEdits.add(fragmentId);
        } else {
            fragmentsWithUnfinishedEdits.remove(fragmentId);
        }
    }

    /**
     * Get a unique list of all languages (ISO codes) in the database.
     * The list is ordered by {@link DBKey#DATE_LAST_UPDATED__UTC}.
     * It's extended with a set of defaults.
     *
     * @return The list of ISO 639-2 codes
     */
    @NonNull
    private List<String> getAllLanguagesCodes() {
        if (languagesCodes == null) {
            final Set<String> set = new LinkedHashSet<>(languageDao.getList());
            // Provide defaults: the device language + the set we explicitly support
            set.addAll(ServiceLocator.getInstance().getLanguages().getDefaultCodes(userLocales));
            languagesCodes = new ArrayList<>(set);
        }
        return languagesCodes;
    }

    /**
     * Get a unique list of all book-formats in the database, ordered alphabetically.
     * It's extended with a set of defaults.
     *
     * @param context Current context
     *
     * @return List of formats
     */
    @NonNull
    private List<String> getAllFormats(@NonNull final Context context) {
        if (formats == null) {
            final Set<String> set = new LinkedHashSet<>(formatDao.getList());
            // Provide some defaults
            set.add(context.getString(R.string.book_format_paperback));
            set.add(context.getString(R.string.book_format_paperback_large));
            set.add(context.getString(R.string.book_format_softcover));
            set.add(context.getString(R.string.book_format_hardcover));
            formats = new ArrayList<>(set);
        }
        return formats;
    }

    /**
     * Get a unique list of all book-colours in the database, ordered alphabetically.
     * It's extended with a set of defaults.
     *
     * @param context Current context
     *
     * @return List of colours
     */
    @NonNull
    private List<String> getAllColors(@NonNull final Context context) {
        if (colors == null) {
            final Set<String> set = new LinkedHashSet<>(colorDao.getList());
            // Provide some defaults
            set.add(context.getString(R.string.book_color_black_and_white));
            set.add(context.getString(R.string.book_color_full_color));
            colors = new ArrayList<>(set);
        }
        return colors;
    }

    /**
     * Get a unique list of all tags in the database, ordered alphabetically.
     *
     * @return list
     */
    @NonNull
    List<Tag> getAllTags() {
        if (tags == null) {
            tags = tagDao.getAll();
        }
        return tags;
    }

    /**
     * Get a unique list of all locations in the database, ordered alphabetically.
     *
     * @return List of locations
     */
    @NonNull
    private List<String> getAllLocations() {
        if (locations == null) {
            locations = locationDao.getList();
        }
        return locations;
    }

    /**
     * Get a unique list of all currencies (ISO codes) used for the list-price in the database,
     * ordered alphabetically.
     * It's extended with a set of defaults.
     *
     * @return List of ISO currency codes
     */
    @NonNull
    private List<String> getAllListPriceCurrencies() {
        if (listPriceCurrencies == null) {
            final Set<String> set = new LinkedHashSet<>(
                    bookDao.getCurrencies(DBKey.BOOK.PRICE_LISTED));
            set.addAll(getDefaultCurrencies());
            listPriceCurrencies = new ArrayList<>(set);
        }
        return listPriceCurrencies;
    }

    /**
     * Get a unique list of all currencies (ISO codes) used for the paid-price in the database,
     * ordered alphabetically.
     * It's extended with a set of defaults.
     *
     * @return List of ISO currency codes
     */
    @NonNull
    private List<String> getAllPricePaidCurrencies() {
        if (pricePaidCurrencies == null) {
            final Set<String> set = new LinkedHashSet<>(
                    bookDao.getCurrencies(DBKey.BOOK.PRICE_PAID));
            set.addAll(getDefaultCurrencies());
            pricePaidCurrencies = new ArrayList<>(set);
        }
        return pricePaidCurrencies;
    }

    @NonNull
    private List<String> getDefaultCurrencies() {
        // sure, this is very crude and discriminating - oh well
        return List.of(MoneyParser.EUR, MoneyParser.GBP, MoneyParser.USD, MoneyParser.CNY);
    }

    /**
     * Check if the passed Author is only used by this book.
     *
     * @param context Current context
     * @param author  to check
     *
     * @return {@code true} if the Author is only used by this book
     */
    boolean isSingleUsage(@NonNull final Context context,
                          @NonNull final Author author) {
        if (author.getId() == 0) {
            final Locale userLocale = userLocales.get(0);
            final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
            authorDao.fixId(context, author, bookLocale);
            if (author.getId() == 0) {
                return true;
            }
        }

        final int books = authorDao.countBooks(author);
        final int tocEntries = tocEntryDao.count(author);

        // If the book is new, then there should be no other references.
        // If the book exists in the database, then obv. there should be 1 reference.
        final int zeroOrOneRef = book.isNew() ? 0 : 1;

        // edge case: if an Author has ONE book and there is a single TOCEntry for
        // that book (with obviously the same Author) then it's considered single use.
        if (books == zeroOrOneRef && tocEntries == zeroOrOneRef) {
            return true;
        }

        return (books + tocEntries) <= zeroOrOneRef;
    }

    /**
     * Check if the passed Series is only used by this book.
     *
     * @param context Current context
     * @param series  to check
     *
     * @return {@code true} if the Series is only used by this book
     */
    boolean isSingleUsage(@NonNull final Context context,
                          @NonNull final Series series) {
        if (series.getId() == 0) {
            final Locale userLocale = userLocales.get(0);
            final Locale seriesLocale = series.getLocale(userLocale).orElseGet(
                    () -> book.getLocale(userLocale).orElse(userLocale));
            seriesDao.fixId(context, series, seriesLocale);
            if (series.getId() == 0) {
                return true;
            }
        }

        final int nrOfReferences = seriesDao.countBooks(series);
        return nrOfReferences <= (book.isNew() ? 0 : 1);
    }

    /**
     * Check if the passed Publisher is only used by this book.
     *
     * @param context   Current context
     * @param publisher to check
     *
     * @return {@code true} if the Publisher is only used by this book
     */
    boolean isSingleUsage(@NonNull final Context context,
                          @NonNull final Publisher publisher) {
        if (publisher.getId() == 0) {
            final Locale userLocale = userLocales.get(0);
            final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
            publisherDao.fixId(context, publisher, bookLocale);
            if (publisher.getId() == 0) {
                return true;
            }
        }

        final int nrOfReferences = publisherDao.countBooks(publisher);
        return nrOfReferences <= (book.isNew() ? 0 : 1);
    }

    void updateAuthors(@NonNull final List<Author> list) {
        // Update BOTH the book and the field
        book.setAuthors(list);
        requireField(Author.BKEY_LIST).setValue(list);
    }

    void updateSeries(@NonNull final List<Series> list) {
        // Update BOTH the book and the field
        book.setSeries(list);
        requireField(Series.BKEY_LIST).setValue(list);
    }

    void updatePublishers(@NonNull final List<Publisher> list) {
        // Update BOTH the book and the field
        book.setPublishers(list);
        requireField(Publisher.BKEY_LIST).setValue(list);
    }

    void updateTags(@NonNull final List<Tag> list) {
        // Update BOTH the book and the field
        book.setTags(list);
        requireField(Tag.BKEY_LIST).setValue(list);
    }

    /**
     * We get here from the user having brought up the dialog
     * with the list of all bookshelves + checkboxes.
     *
     * @param previousSelection the previously checked shelves
     * @param bookshelfIds      the new selection of checked shelves
     * @param extras            unused
     */
    void updateBookshelves(@NonNull final Set<Long> previousSelection,
                           @NonNull final Set<Long> bookshelfIds,
                           @Nullable final Bundle extras) {
        if (previousSelection.equals(bookshelfIds)) {
            // No changes made
            return;
        }

        final Field<List<Bookshelf>, TextView> field = requireField(Bookshelf.BKEY_LIST);
        final List<Bookshelf> previous = field.getValue();

        final List<Bookshelf> selected =
                getAllBookshelves()
                        .stream()
                        .filter(bookshelf -> bookshelfIds.contains(bookshelf.getId()))
                        .collect(Collectors.toList());

        // Update BOTH the book and the field
        book.setBookshelves(selected);
        field.setValue(selected);
        field.notifyIfChanged(previous);
    }

    /**
     * We get here from the user having used the bookshelves editor (add/delete/rename...).
     */
    public void updateBookshelves() {
        // Reload, so any renames/deleted are updated.
        final List<Bookshelf> dbList = bookshelfDao.getByBookId(book.getId());

        final Field<List<Bookshelf>, TextView> field = requireField(Bookshelf.BKEY_LIST);
        final List<Bookshelf> previous = field.getValue();

        final List<Bookshelf> currentList;
        if (previous != null) {
            currentList = new ArrayList<>(previous);
        } else {
            // We should never get here... flw
            // but creating a new list is the right thing to do.
            currentList = new ArrayList<>();
        }

        mergeBookshelfLists(dbList, currentList);

        // Update BOTH the book and the field
        book.setBookshelves(currentList);
        field.setValue(currentList);
        field.notifyIfChanged(previous);
    }

    /**
     * Merge the reloaded list from the database
     * with the current/edited list.
     * <p>
     * The result is the (potentially) updated currentList.
     *
     * @param dbList      to merge
     * @param currentList to merge with
     */
    private void mergeBookshelfLists(@NonNull final List<Bookshelf> dbList,
                                     @NonNull final List<Bookshelf> currentList) {

        final Set<Long> initialDbIds = initialBookshelfList
                .stream().map(Bookshelf::getId).collect(Collectors.toSet());
        final Map<Long, Bookshelf> dbMap = dbList
                .stream().collect(Collectors.toMap(Bookshelf::getId, Function.identity()));

        final ListIterator<Bookshelf> iterator = currentList.listIterator();
        while (iterator.hasNext()) {
            final long id = iterator.next().getId();
            final Bookshelf dbItem = dbMap.get(id);
            if (dbItem != null) {
                // Exists in DB -> replace to have potential renames
                iterator.set(dbItem);

            } else if (initialDbIds.contains(id)) {
                // Existed originally, but now deleted from DB
                iterator.remove();
            }
            // others were newly added by user, keep them.
        }
    }

    void changeForThisBook(@NonNull final Context context,
                           @NonNull final Author original,
                           @NonNull final Author modified)
            throws StorageException {

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        authorDao.insert(context, modified, bookLocale);
        final List<Author> list = book.getAuthors();
        // unlink the original, and link with the new one
        // Note that the original *might* be orphaned at this time.
        // That's OK, it will get garbage collected from the database sooner or later.
        list.remove(original);
        list.add(modified);
        book.setAuthors(list);
        book.pruneAuthors(context);
    }

    void changeForAllBooks(@NonNull final Context context,
                           @NonNull final Author original,
                           @NonNull final Author modified)
            throws StorageException {
        // copy all new data
        original.copyFrom(modified, true);

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        authorDao.update(context, original, bookLocale);
        book.pruneAuthors(context);
        book.refreshAuthors(context);
    }

    void changeForThisBook(@NonNull final Context context,
                           @NonNull final Series original,
                           @NonNull final Series modified) {

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        seriesDao.insert(context, modified, bookLocale);
        final List<Series> list = book.getSeries();
        // unlink the original, and link with the new one
        // Note that the original *might* be orphaned at this time.
        // That's OK, it will get garbage collected from the database sooner or later.
        list.remove(original);
        list.add(modified);
        book.setSeries(list);
        book.pruneSeries(context);
    }

    void changeForAllBooks(@NonNull final Context context,
                           @NonNull final Series original,
                           @NonNull final Series modified) {
        // copy all new data
        original.copyFrom(modified, true);

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        seriesDao.update(context, original, bookLocale);
        book.pruneSeries(context);
        book.refreshSeries(context);
    }

    void changeForThisBook(@NonNull final Context context,
                           @NonNull final Publisher original,
                           @NonNull final Publisher modified) {

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        publisherDao.insert(context, modified, bookLocale);
        final List<Publisher> list = book.getPublishers();
        // unlink the original, and link with the new one
        // Note that the original *might* be orphaned at this time.
        // That's OK, it will get garbage collected from the database sooner or later.
        list.remove(original);
        list.add(modified);
        book.setPublishers(list);
        book.prunePublishers(context);
    }

    void changeForAllBooks(@NonNull final Context context,
                           @NonNull final Publisher original,
                           @NonNull final Publisher modified) {
        // copy all new data
        original.copyFrom(modified);

        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        publisherDao.update(context, original, bookLocale);
        book.prunePublishers(context);
        book.refreshPublishers(context);
    }

    void fixId(@NonNull final Context context,
               @NonNull final Author author) {
        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        authorDao.fixId(context, author, bookLocale);
    }

    void fixId(@NonNull final Context context,
               @NonNull final Series series) {
        final Locale userLocale = userLocales.get(0);
        seriesDao.fixId(context, series, series.getLocale(userLocale).orElseGet(
                () -> book.getLocale(userLocale).orElse(userLocale)));
    }

    void fixId(@NonNull final Context context,
               @NonNull final Publisher publisher) {
        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        publisherDao.fixId(context, publisher, bookLocale);
    }

    void fixId(@NonNull final Context context,
               @NonNull final TocEntry tocEntry) {
        final Locale userLocale = userLocales.get(0);
        final Locale bookLocale = book.getLocale(userLocale).orElse(userLocale);
        tocEntryDao.fixId(context, tocEntry, bookLocale);
    }

    /**
     * Add the field and remember to which fragment it belong.
     * <p>
     * If the field is already present, the new copy will replace the old one.
     * Keys needs to be unique across fragments.
     * i.e. a field can only be present on one fragment. Not enforced but essential.
     *
     * @param fragmentId the hosting fragment of the field
     * @param field      to add
     */
    void addField(@NonNull final FragmentId fragmentId,
                  @NonNull final Field<?, ? extends View> field) {
        fields.put(field.getFieldKey(), field);
        fieldFragment.put(field.getFieldKey(), fragmentId);
    }

    @SuppressWarnings("SameParameterValue")
    void initFieldsMain(@NonNull final FragmentId fragmentId) {
        if (initFieldsMain) {
            return;
        }
        initFieldsMain = true;

        addField(fragmentId, new TextViewField<>(R.id.author, Author.BKEY_LIST,
                                                 DBKey.FK_AUTHOR,
                                                 listFormatterAutoDetails)
                .setTextInputLayoutId(R.id.lbl_author)
                .setValidator(field -> field.setErrorIfEmpty(errStrNonBlankRequired)));

        addField(fragmentId, new TextViewField<>(R.id.series_title, Series.BKEY_LIST,
                                                 DBKey.FK_SERIES,
                                                 listFormatterAutoDetails)
                .setTextInputLayoutId(R.id.lbl_series));

        addField(fragmentId, new EditTextField<>(R.id.title, DBKey.TITLE)
                .setTextInputLayoutId(R.id.lbl_title)
                .setCapitalization(EditTextField.Capitalization.Title)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
                .setValidator(field -> field.setErrorIfEmpty(errStrNonBlankRequired)));

        addField(fragmentId, new EditTextField<>(R.id.original_title,
                                                 DBKey.BOOK.TRANSLATION_ORIGINAL_TITLE)
                .setTextInputLayoutId(R.id.lbl_original_title)
                .setCapitalization(EditTextField.Capitalization.Title)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        addField(fragmentId, new AutoCompleteTextField(R.id.original_language,
                                                       DBKey.BOOK.TRANSLATION_ORIGINAL_LANGUAGE,
                                                       c -> getAllLanguagesCodes())
                .setFormatter(languageFormatter, true)
                .setTextInputLayoutId(R.id.lbl_original_language));

        addField(fragmentId, new EditTextField<>(R.id.description, DBKey.BOOK.DESCRIPTION)
                .setTextInputLayoutId(R.id.lbl_description)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        // Not using a EditIsbn custom View, as we want to be able to enter all product-codes here.
        addField(fragmentId, new EditTextField<>(R.id.isbn, DBKey.BOOK.ISBN)
                .setTextInputLayoutId(R.id.lbl_isbn));
        // don't do this for now. There is a scan icon as end-icon.
        //                  .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)

        addField(fragmentId, new AutoCompleteTextField(R.id.language, DBKey.BOOK.LANGUAGE,
                                                       c -> getAllLanguagesCodes())
                .setFormatter(languageFormatter, true)
                .setTextInputLayoutId(R.id.lbl_language)
                .setValidator(field -> field.setErrorIfEmpty(errStrNonBlankRequired)));

        // Personal fields
        addField(fragmentId, new TextViewField<>(R.id.tags, Tag.BKEY_LIST,
                                                 DBKey.FK_TAG,
                                                 listFormatterNormalDetails)
                .addRelatedViews(R.id.lbl_tags));

        addField(fragmentId, new TextViewField<>(R.id.bookshelves, Bookshelf.BKEY_LIST,
                                                 DBKey.FK_BOOKSHELF,
                                                 listFormatterNormalDetails)
                .setTextInputLayoutId(R.id.lbl_bookshelves)
                .setValidator(field -> field.setErrorIfEmpty(errStrNonBlankRequired)));
    }

    @SuppressWarnings("SameParameterValue")
    void initFieldsPublication(@NonNull final FragmentId fragmentId) {
        if (initFieldsPublication) {
            return;
        }
        initFieldsPublication = true;

        addField(fragmentId, new AutoCompleteTextField(R.id.format, DBKey.BOOK.FORMAT,
                                                       this::getAllFormats)
                .setTextInputLayoutId(R.id.lbl_format));

        addField(fragmentId, new AutoCompleteTextField(R.id.color, DBKey.BOOK.COLOR,
                                                       this::getAllColors)
                .setTextInputLayoutId(R.id.lbl_color));

        addField(fragmentId, new TextViewField<>(R.id.publisher, Publisher.BKEY_LIST,
                                                 DBKey.FK_PUBLISHER,
                                                 listFormatterNormalDetails)
                .setTextInputLayoutId(R.id.lbl_publisher));

        addField(fragmentId, new TextViewField<>(R.id.first_publication,
                                                 DBKey.FIRST_PUBLICATION_DATE,
                                                 dateFormatter)
                .setTextInputLayoutId(R.id.lbl_first_publication)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        addField(fragmentId, new TextViewField<>(R.id.date_published,
                                                 DBKey.BOOK.PUBLICATION_DATE,
                                                 dateFormatter)
                .setTextInputLayoutId(R.id.lbl_date_published)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        addField(fragmentId, new EditTextField<>(R.id.pages, DBKey.BOOK.PAGES)
                .setTextInputLayoutId(R.id.lbl_pages)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));


        // MUST be defined before the currency field is defined.
        final DecimalEditTextField plField =
                new DecimalEditTextField(R.id.price_listed, DBKey.BOOK.PRICE_LISTED);
        plField.setFormatter(bigDecimalFormatter, false)
               .setTextInputLayoutId(R.id.lbl_price_listed)
               .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
               // Copy PRICE_LISTED to PRICE_PAID field if applicable
               .addOnFocusChangeListener((view, hasFocus) -> {
                   if (!hasFocus) {
                       getField(DBKey.BOOK.PRICE_PAID).ifPresent(destField -> {
                           if (destField.isUsed()) {
                               // Test the value from the book!
                               // The field might not have been loaded yet if the
                               // fragment containing it has not been shown yet
                               final String pps = getBook().getString(DBKey.BOOK.PRICE_PAID, null);
                               if (NumberParser.isZero(pps)) {
                                   // Paranoia... parse it.
                                   final Object source =
                                           requireField(DBKey.BOOK.PRICE_LISTED).getValue();
                                   try {
                                       final BigDecimal value = moneyParser.toBigDecimal(source);
                                       // Update BOTH the book and the field
                                       getBook().putBigDecimal(DBKey.BOOK.PRICE_PAID, value);
                                       destField.setValue(value);
                                   } catch (@NonNull final NumberFormatException ignore) {
                                       // ignore
                                   }
                               }
                           }
                       });
                   }
               });
        plField.addRelatedViews(R.id.lbl_price_listed,
                                R.id.lbl_price_listed_currency,
                                R.id.price_listed_currency);
        addField(fragmentId, plField);


        final AutoCompleteTextField plcField =
                new AutoCompleteTextField(R.id.price_listed_currency,
                                          DBKey.BOOK.PRICE_LISTED_CURRENCY,
                                          c -> getAllListPriceCurrencies());
        plcField.setUsedKey(DBKey.BOOK.PRICE_LISTED);
        plcField.setTextInputLayoutId(R.id.lbl_price_listed_currency)
                // Copy to price_paid_currency field if applicable
                .addOnFocusChangeListener((v, hasFocus) -> {
                    if (!hasFocus) {
                        getField(DBKey.BOOK.PRICE_PAID_CURRENCY).ifPresent(destField -> {
                            if (destField.isUsed()) {
                                // Test the value from the book!
                                // The field might not have been loaded yet if the
                                // fragment containing it has not been shown yet
                                if (getBook().getString(DBKey.BOOK.PRICE_PAID_CURRENCY).isBlank()) {
                                    final String source = (String)
                                            requireField(DBKey.BOOK.PRICE_LISTED_CURRENCY).getValue();
                                    if (source != null) {
                                        // Update BOTH the book and the field
                                        getBook().putString(DBKey.BOOK.PRICE_PAID_CURRENCY, source);
                                        destField.setValue(source);
                                    }
                                }
                            }
                        });
                    }
                });
        addField(fragmentId, plcField);

        addField(fragmentId, new EditTextField<>(R.id.print_run, DBKey.BOOK.PRINT_RUN)
                .setTextInputLayoutId(R.id.lbl_print_run)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        addField(fragmentId, new BitmaskChipGroupField(R.id.edition_flags, DBKey.BOOK.EDITION_FLAGS,
                                                       Book.Edition::getAll)
                .addRelatedViews(R.id.lbl_edition));

        addField(fragmentId, new EditTextField<>(R.id.edition_info, DBKey.BOOK.EDITION_INFO)
                .setTextInputLayoutId(R.id.lbl_edition_info)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));
    }

    @SuppressWarnings("SameParameterValue")
    void initFieldsNotes(@NonNull final FragmentId fragmentId) {
        if (initFieldsNotes) {
            return;
        }
        initFieldsNotes = true;

        addField(fragmentId, new CompoundButtonField(R.id.cbx_signed, DBKey.BOOK.SIGNED__BOOL));

        addField(fragmentId, new RatingBarEditField(R.id.rating, DBKey.BOOK.RATING));

        addField(fragmentId, new EditTextField<>(R.id.notes, DBKey.BOOK.PERSONAL_NOTES)
                .setTextInputLayoutId(R.id.lbl_notes)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        // MUST be defined before the currency.
        addField(fragmentId, new DecimalEditTextField(R.id.price_paid, DBKey.BOOK.PRICE_PAID)
                .setFormatter(bigDecimalFormatter, false)
                .setTextInputLayoutId(R.id.lbl_price_paid)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
                .addRelatedViews(R.id.lbl_price_paid,
                                 R.id.lbl_price_paid_currency,
                                 R.id.price_paid_currency));

        addField(fragmentId, new AutoCompleteTextField(R.id.price_paid_currency,
                                                       DBKey.BOOK.PRICE_PAID_CURRENCY,
                                                       c -> getAllPricePaidCurrencies())
                .setTextInputLayoutId(R.id.lbl_price_paid_currency)
                .setUsedKey(DBKey.BOOK.PRICE_PAID));

        addField(fragmentId, new StringArrayDropDownMenuField(R.id.condition,
                                                              DBKey.BOOK.CONDITION_BOOK,
                                                              R.array.lbl_book_condition)
                .setTextInputLayoutId(R.id.lbl_condition));

        addField(fragmentId, new StringArrayDropDownMenuField(R.id.condition_cover,
                                                              DBKey.BOOK.CONDITION_COVER,
                                                              R.array.lbl_dust_cover_condition)
                .setTextInputLayoutId(R.id.lbl_condition_cover));

        addField(fragmentId, new AutoCompleteTextField(R.id.location, DBKey.BOOK.LOCATION,
                                                       c -> getAllLocations())
                .setTextInputLayoutId(R.id.lbl_location));

        addField(fragmentId, new TextViewField<>(R.id.date_acquired, DBKey.BOOK.DATE_ACQUIRED,
                                                 dateFormatter)
                .setTextInputLayoutId(R.id.lbl_date_acquired)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT));

        addField(fragmentId, new TextViewField<>(R.id.read_start, DBKey.BOOK.READ_START__DATE,
                                                 dateFormatter)
                .setTextInputLayoutId(R.id.lbl_read_start)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
                .setValidator(this::validateReadStartAndEndFields));

        addField(fragmentId, new TextViewField<>(R.id.read_end, DBKey.BOOK.READ_END__DATE,
                                                 dateFormatter)
                .setTextInputLayoutId(R.id.lbl_read_end)
                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
                .setValidator(this::validateReadStartAndEndFields));
    }

    private boolean validateReadStartAndEndFields(@NonNull final Field<String, TextView> field) {

        // we ignore the passed field, so we can use this validator for both fields.
        final Field<String, TextView> startField = requireField(DBKey.BOOK.READ_START__DATE);
        final Field<String, TextView> endField = requireField(DBKey.BOOK.READ_END__DATE);

        final String start = startField.getValue();
        if (start == null || start.isEmpty()) {
            startField.setError(null);
            endField.setError(null);
            return true;
        }

        final String end = endField.getValue();
        if (end == null || end.isEmpty()) {
            startField.setError(null);
            endField.setError(null);
            return true;
        }

        if (start.compareToIgnoreCase(end) > 0) {
            endField.setError(errStrReadStartAfterEnd);
            return false;
        } else {
            startField.setError(null);
            endField.setError(null);
            return true;
        }
    }

    @SuppressWarnings("SameParameterValue")
    void initFieldsToc(@NonNull final FragmentId fragmentId) {
        if (initFieldsToc) {
            return;
        }
        initFieldsToc = true;

        addField(fragmentId, new EntityListDropDownMenuField<>(R.id.book_type,
                                                               DBKey.BOOK.CONTENT_TYPE,
                                                               Book.ContentType.getAll())
                .setTextInputLayoutId(R.id.lbl_book_type));
    }

    @SuppressWarnings("SameParameterValue")
    void initFieldsExternalId(@NonNull final FragmentId fragmentId) {
        if (initFieldsExternalId) {
            return;
        }
        initFieldsExternalId = true;

        addField(fragmentId, new CompoundButtonField(R.id.btn_auto_update_allowed,
                                                     DBKey.BOOK.AUTO_UPDATE));

        // Identifiers are all 'String' values.
        // Use a custom formatter to keep the field empty instead of displaying "0" values.
        final FieldFormatter<String> sidLongFormatter =
                (context, value) -> value != null && !"0".equals(value) ? value : "";

        final IdentifierDao dao = ServiceLocator.getInstance().getIdentifierDao();
        for (final String key : EditBookViewModel.KEYS) {
            final Optional<Identifier> oIdentifier = dao.find(key, Identifier.EntityType.Book);
            // prevent crashing if a KNOWN identifier was somehow
            // removed from the database by the user
            if (oIdentifier.isPresent()) {
                final Identifier identifier = oIdentifier.get();
                final EditTextField<String, EditText> field =
                        new IdentifierField<>(View.generateViewId(), identifier)
                                .setTextInputLayoutId(View.generateViewId())
                                .setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);

                if (identifier.getType() == Identifier.Type.Number) {
                    field.setFormatter(sidLongFormatter, true);
                }
                addField(fragmentId, field);
            }
        }
    }

    /**
     * Check if the given fragment handles (displays) the given field.
     *
     * @param fragmentId the hosting fragment for this set of fields
     * @param fieldKey   to check for
     *
     * @return {@code true} if the given fragment handles the given field
     */
    public boolean handlesField(@NonNull final FragmentId fragmentId,
                                @NonNull final String fieldKey) {
        return fieldFragment.get(fieldKey) == fragmentId;
    }
}
