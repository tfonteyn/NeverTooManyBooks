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
package com.hardbacknutter.nevertoomanybooks.backup.json.coders;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.Serializable;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.booklist.style.Style;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.database.updates.GenreMigration;
import com.hardbacknutter.nevertoomanybooks.database.updates.IdentifierMigration;
import com.hardbacknutter.nevertoomanybooks.datamanager.DataManager;
import com.hardbacknutter.nevertoomanybooks.entities.Author;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;
import com.hardbacknutter.nevertoomanybooks.entities.Publisher;
import com.hardbacknutter.nevertoomanybooks.entities.Series;
import com.hardbacknutter.nevertoomanybooks.entities.Tag;
import com.hardbacknutter.nevertoomanybooks.entities.TocEntry;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreBookData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.nevertoomanybooks.sync.stripinfo.StripInfoCollectionData;
import com.hardbacknutter.nevertoomanybooks.utils.mappers.TagMapper;
import com.hardbacknutter.org.json.JSONException;
import com.hardbacknutter.org.json.JSONObject;

/**
 * Supports all types from {@link DataManager#put} except {@link Serializable}.
 * <p>
 * {@link #encode} omits {@code null} values, numeric {@code 0} values and empty lists.
 * <p>
 * For historical reasons some boolean flags are encoded as {@code 1} for {@code true},
 * or {@code 0} for {@code false}.
 * Decoding will read and store the numeric value in the {@link Book}.
 * When this value is send to the database all is well because SQLite uses {@code 0/1} for
 * booleans anyhow. When fetched with {@link Book#getBoolean(String)} the internal parser
 * will convert to booleans.
 */
public class BookCoder
        implements JsonCoder<Book> {


    private final JsonCoder<Author> authorCoder = new AuthorCoder();
    private final JsonCoder<Identifier.Value> identifierValueCoder =
            new IdentifierValueCoder(Identifier.EntityType.Book);

    private final JsonCoder<Publisher> publisherCoder = new PublisherCoder();
    private final JsonCoder<Series> seriesCoder = new SeriesCoder();
    private final JsonCoder<StripInfoCollectionData> stripInfoDataCoder = new StripInfoDataCoder();
    private final JsonCoder<Tag> tagCoder = new TagCoder();
    private final JsonCoder<TocEntry> tocEntryCoder = new TocEntryCoder();

    private final JsonCoder<Bookshelf> bookshelfCoder;
    private final JsonCoder<CalibreLibrary> calibreLibraryCoder;
    private final CalibreBookDataCoder calibreDataCoder;

    @NonNull
    private final Context context;

    private final TagMapper tagMapper;
    private final Set<String> moneyKeys;

    /**
     * Constructor.
     *
     * @param context      Current context
     * @param defaultStyle the default style to use for {@link Bookshelf}s
     */
    public BookCoder(@NonNull final Context context,
                     @NonNull final Style defaultStyle) {

        this.context = context;
        moneyKeys = DBKey.getMoneyKeys();

        bookshelfCoder = new BookshelfCoder(defaultStyle);
        calibreLibraryCoder = new CalibreLibraryCoder(context, defaultStyle);
        calibreDataCoder = new CalibreBookDataCoder(calibreLibraryCoder);

        tagMapper = new TagMapper(context.getResources().getConfiguration().getLocales().get(0));
    }

    @Override
    @NonNull
    public JSONObject encode(@NonNull final Book book)
            throws JSONException {

        final JSONObject out = new JSONObject();
        book.keySet().forEach(key -> encode(out, book, key));
        return out;
    }

    private void encode(@NonNull final JSONObject out,
                        @NonNull final Book book,
                        @NonNull final String key)
            throws JSONException {

        if (moneyKeys.contains(key)) {
            // handle the value only, the currency will be handled as a generic String below
            final String value = book.getString(key, null);
            if (value != null && !value.isBlank()) {
                out.put(key, value);
            }
            return;
        }

        switch (key) {
            case Bookshelf.BKEY_LIST: {
                final List<Bookshelf> list = book.getBookshelves();
                if (!list.isEmpty()) {
                    // FK as it's a reference
                    out.put(DBKey.FK_BOOKSHELF, bookshelfCoder.encodeReference(list));
                }
                return;
            }
            case Author.BKEY_LIST: {
                final List<Author> list = book.getAuthors();
                if (!list.isEmpty()) {
                    out.put(key, authorCoder.encode(list));
                }
                return;
            }
            case Publisher.BKEY_LIST: {
                final List<Publisher> list = book.getPublishers();
                if (!list.isEmpty()) {
                    out.put(key, publisherCoder.encode(list));
                }
                return;
            }
            case Series.BKEY_LIST: {
                final List<Series> list = book.getSeries();
                if (!list.isEmpty()) {
                    out.put(key, seriesCoder.encode(list));
                }
                return;
            }
            case TocEntry.BKEY_LIST: {
                final List<TocEntry> list = book.getToc();
                if (!list.isEmpty()) {
                    out.put(key, tocEntryCoder.encode(list));
                }
                return;
            }
            case Tag.BKEY_LIST: {
                final List<Tag> list = book.getTags();
                if (!list.isEmpty()) {
                    out.put(key, tagCoder.encode(list));
                }
                return;
            }
            case Identifier.Value.BKEY_LIST: {
                final List<Identifier.Value> list = book.getIdentifierValues();
                if (!list.isEmpty()) {
                    out.put(key, identifierValueCoder.encode(list));
                }
                return;
            }
            case CalibreBookData.BKEY: {
                book.getCalibreBookData()
                    .ifPresent(data -> {
                        // ENHANCE: already encoded as a LIST for potential future support
                        //  of multiple libraries
                        final List<CalibreBookData> list = List.of(data);
                        out.put(key, calibreDataCoder.encode(list));
                    });
                return;
            }
            case StripInfoCollectionData.BKEY: {
                book.getStripInfoCollectionData()
                    .ifPresent(scd -> out.put(key, stripInfoDataCoder.encode(scd)));
                return;
            }
        }

        // We don't care about Money here. Value/Currency are treated as Number/String
        final Object element = book.get(key);

        if (element instanceof CharSequence) {
            if (((CharSequence) element).length() > 0) {
                out.put(key, element);
            }
        } else if (element instanceof Number) {
            if (((Number) element).doubleValue() != 0) {
                out.put(key, element);
            }
        } else if (element instanceof Boolean) {
            out.put(key, element);

            // } else if (element instanceof ArrayList) {
            // } else if (element instanceof Parcelable) {
            // } else if (element instanceof Serializable) {
            //    throw new IllegalArgumentException("Serializable not implemented: "
            //                                       + element);

        } else if (element != null) {
            throw new IllegalArgumentException("key=" + key + "|o=" + element);
        }
    }

    @Override
    @NonNull
    public Book decode(@NonNull final JSONObject data)
            throws JSONException {
        final Book book = new Book();
        final Iterator<String> it = data.keys();
        while (it.hasNext()) {
            final String key = it.next();

            if (moneyKeys.contains(key)) {
                // Archive v9- stored double values.
                // v10+ stores as String.
                // Hence, explicitly convert to String.
                book.put(key, String.valueOf(data.get(key)));
                continue;
            }

            switch (key) {
                case Author.BKEY_LIST: {
                    book.setAuthors(authorCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case DBKey.FK_BOOKSHELF: {
                    // Reference as written by archive version 4+
                    // If the reference is not found,
                    // the book will be put on the preferred (or default) Bookshelf.
                    book.setBookshelves(bookshelfCoder.decodeReference(data.getJSONArray(key)));
                    break;
                }
                case Identifier.Value.BKEY_LIST: {
                    book.setIdentifierValues(identifierValueCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case Publisher.BKEY_LIST: {
                    book.setPublishers(publisherCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case Series.BKEY_LIST: {
                    book.setSeries(seriesCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case Tag.BKEY_LIST: {
                    book.setTags(tagCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case TocEntry.BKEY_LIST: {
                    book.setToc(tocEntryCoder.decode(data.getJSONArray(key)));
                    break;
                }
                case CalibreBookData.BKEY: {
                    // ENHANCE: already encoded as a LIST for potential future support
                    //  of multiple libraries
                    final Collection<CalibreBookData> list =
                            calibreDataCoder.decode(data.getJSONArray(key));
                    book.setCalibreBookData(list.iterator().next());
                    break;
                }
                case StripInfoCollectionData.BKEY: {
                    book.setStripInfoCollectionData(
                            stripInfoDataCoder.decode(data.getJSONObject(key)));
                    break;
                }
                default: {
                    if (!decodeLegacyKeys(context, key, data, book)) {
                        // All other keys
                        book.put(key, data.get(key));
                    }
                    break;
                }
            }
        }
        return book;
    }

    /**
     * Decode/migrate data from older archive version.
     *
     * @param context Current context
     * @param key     to handle
     * @param data    to decode
     * @param book    to update
     *
     * @return {@code true} if the key was handled
     */
    private boolean decodeLegacyKeys(@NonNull final Context context,
                                     @NonNull final String key,
                                     @NonNull final JSONObject data,
                                     @NonNull final Book book) {
        switch (key) {
            case "bookshelf_list": {
                // Full object as written by archive version 2..3
                book.setBookshelves(bookshelfCoder.decode(data.getJSONArray(key)));
                return true;
            }
            case "clb_lib_id": {
                // Reference as written by archive version 4..10
                calibreLibraryCoder.decodeReference(data.getJSONObject(key)).ifPresent(
                        library -> decodeLegacyCalibreData(library, data, book));
                return true;
            }
            case "calibre_library": {
                // Full object as written by archive version 2..3
                final CalibreLibrary library = calibreLibraryCoder.decode(data.getJSONObject(key));
                if (library != null) {
                    decodeLegacyCalibreData(library, data, book);
                }
                return true;
            }
            case DBKey.CALIBRE.BOOK.ID:
            case DBKey.CALIBRE.BOOK.UUID:
            case DBKey.CALIBRE.BOOK.MAIN_FORMAT: {
                // skip, already decoded by the above legacy library keys
                return true;
            }
            case "genre": {
                // Archive v7 and older used a single string for the genre
                final String genre = data.getString(key);
                book.getTags().addAll(GenreMigration.convert(genre));
                tagMapper.map(context, book);
                return true;
            }
            default: {
                // Archive v7 and older used individual Identifier keys
                final String identifierKey = IdentifierMigration.MAPPINGS.get(key);
                if (identifierKey != null) {
                    final String sid = data.optString(key, null);
                    book.setIdentifierValue(identifierKey, sid);
                    return true;
                }
                break;
            }
        }

        // key not handled
        return false;
    }

    private void decodeLegacyCalibreData(@NonNull final CalibreLibrary library,
                                         @NonNull final JSONObject data,
                                         @NonNull final Book book) {

        final CalibreBookData calibreBookData = calibreDataCoder.decode(library, data);
        if (calibreBookData != null) {
            book.setCalibreBookData(calibreBookData);
        }
    }
}
