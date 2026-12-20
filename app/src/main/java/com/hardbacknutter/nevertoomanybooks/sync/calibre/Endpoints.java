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

import android.net.Uri;

import androidx.annotation.NonNull;

import java.util.Locale;

import com.hardbacknutter.nevertoomanybooks.sync.calibre.coders.CalibreBookJsonKey;

/**
 * Calibre endpoint definitions for the Calibre native "ajax" module
 * and the "nevertoomanybooks" plugin.
 */
final class Endpoints {

    /** A numeric Calibre Book ID. */
    static final String ID = "id";
    /** A Calibre Book or Library UUID string. */
    static final String UUID = "uuid";
    /** Our own Book ID send in requests and returned in the response. */
    static final String NTMB_BOOK_ID = "ntmb_book_id";

    /** Response root tag: Total number of items found in a query. */
    static final String RESPONSE_TOTAL_NUM = "total_num";
    /** Response root tag: The array of book ids returned in 'this' call. */
    static final String RESPONSE_BOOK_IDS = "book_ids";

    static final String RESPONSE_ERROR = "error";

    private Endpoints() {
    }

    /**
     * Request a book file download.
     * <p>
     * Source: {@code calibre/srv/content.py}
     * <pre>
     * {@code
     *     @endpoint('/get/{what}/{book_id}/{library_id=None}',
     *     android_workaround=True)
     * }</pre>
     * <p>
     * Response: the book file as a byte stream
     */
    static final class FetchFile {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         * Param 2: book file format
         * Param 3: calibre book id
         * Param 4: libraryStringId
         */
        private static final String URL = "%1$s/get/%2$s/%3$d/%4$s";

        private FetchFile() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          @NonNull final String bookFormat,
                          final int calibreBookId) {
            return String.format(Locale.ROOT, URL, serverUri, bookFormat, calibreBookId,
                                 libraryStringId);
        }
    }

    /**
     * Fetch all book ids for a given library.
     * <p>
     * Source: {@code calibre/srv/ajax.py}
     * <pre>
     * {@code
     *      @endpoint('/ajax/books_in/{encoded_category}/{encoded_item}/{library_id=None}',
     *      postprocess=json)
     * }
     * Optional: ?num=100&offset=0&sort=title&sort_order=asc&get_additional_fields=
     * </pre>
     * The ids are fetched in 'pages' of {number of books} starting at {offset}.
     * We're always using the "616c6c626f6f6b73" == "All books" category
     * <p>
     * Response: the books (as list of ids) present in the specified category.
     * <p>
     * Response example:
     * <pre>
     *     {
     *     "total_num": 255,
     *     "sort_order": "desc",
     *     "offset": 200,
     *     "num": 10,
     *     "sort": "timestamp",
     *     "base_url": "/ajax/books_in/616c6c626f6f6b73/30/Calibre_Library",
     *     "book_ids": [73, 72, 71, 70, 69, 68, 67, 66, 65, 64]
     *     }
     * </pre>
     */
    static final class GetBookIds {

        /**
         * Endpoint URL.
         * <p>
         * Special encoding in the url:
         * <ul>
         *     <li>{@code "616c6c626f6f6b73" == "allbooks"}</li>
         *     <li>{@code "30" == '0'} ignored, used as placeholder</li>
         * </ul>
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: number of books
         * Param 4: offset to start fetching from
         */
        private static final String URL = "%1$s/ajax/books_in/616c6c626f6f6b73/30/%2$s"
                                          + "?num=%3$d&offset=%4$d";

        private GetBookIds() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          final int numberOfBooks,
                          final int offset) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId,
                                 numberOfBooks, offset);
        }
    }

    /**
     * Get information about the libraries available on the server.
     * We're also calling this for connection validation.
     * <p>
     * Source: {@code calibre/srv/ajax.py}
     * <pre>
     * {@code
     *      @endpoint('/ajax/library-info', postprocess=json)
     * }
     * </pre>
     *
     * @see NtmbGetLibraryInfo
     */
    static final class GetLibraryInfo {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         */
        private static final String URL = "%1$s/ajax/library-info";

        private GetLibraryInfo() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri) {
            return String.format(Endpoints.GetLibraryInfo.URL, serverUri);
        }

        static class Response {

            /**
             * Present in the response from {@link GetLibraryInfo#URL}
             * and {@link NtmbGetLibraryInfo#URL}.
             * <p>
             * Contains a list of {@code libraryStringId=name} pairs for all libraries.
             */
            static final String LIBRARY_MAP = "library_map";
            /**
             * Present in the response from {@link GetLibraryInfo#URL}
             * and {@link NtmbGetLibraryInfo#URL}.
             * <p>
             * Contains the name of the default library.
             */
            static final String DEFAULT_LIBRARY = "default_library";

            private Response() {
            }
        }
    }

    /**
     * Return the metadata of a single book.
     * <p>
     * Source: {@code calibre/srv/ajax.py}
     * <pre>
     * {@code
     *      endpoint('/ajax/book/{book_id}/{library_id=None}', postprocess=json)
     * }
     * </pre>
     * Query parameters: ?category_urls=true&id_is_uuid=false&device_for_template=None
     * <p>
     * If category_urls is true the returned dictionary also contains a
     * mapping of category (field) names to URLs that return the list of books in the
     * given category.
     * <p>
     * If id_is_uuid is true then the book_id is assumed to be a book uuid instead.
     */
    static final class GetBook {

        /**
         * Fetch a single book by its numeric id.
         * <p>
         * Param 1: serverUri
         * Param 2: book id
         * Param 3: libraryStringId
         */
        private static final String BY_ID = "%1$s/ajax/book/%2$s/%3$s"
                                            + "?category_urls=false";

        /**
         * Fetch a single book by its UUID.
         * <p>
         * Param 1: serverUri
         * Param 2: book UUID
         * Param 3: libraryStringId
         */
        private static final String BY_UUID = BY_ID + "&id_is_uuid=true";

        private GetBook() {
        }

        @NonNull
        static String byId(@NonNull final Uri serverUri,
                           @NonNull final String libraryStringId,
                           final int calibreBookId) {
            return String.format(Locale.ROOT, BY_ID, serverUri, calibreBookId, libraryStringId);
        }

        @NonNull
        static String byUuid(@NonNull final Uri serverUri,
                             @NonNull final String libraryStringId,
                             @NonNull final String calibreBookUuid) {
            return String.format(Locale.ROOT, BY_UUID, serverUri, calibreBookUuid, libraryStringId);
        }
    }

    /**
     * Return the metadata of a set of books.
     * If our plugin is installed, the virtual-libraries for each will be fetched and added.
     * <p>
     * Source: {@code calibre/srv/ajax.py}
     * <pre>
     * {@code
     *      @endpoint('/ajax/books/{library_id=None}', postprocess=json)
     * }
     * </pre>
     * Query parameters: ?ids=all&category_urls=true&id_is_uuid=false&device_for_template=None
     * <p>
     * If category_urls is true the returned dictionary also contains a
     * mapping of category (field) names to URLs that return the list of books in the
     * given category.
     * <p>
     * If id_is_uuid is true then the book_id is assumed to be a book uuid instead.
     */
    static final class GetBooks {

        /**
         * Fetch a set of books by their numeric ids.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: (ids) a csv list of numeric book ids
         */
        private static final String BY_ID = "%1$s/ajax/books/%2$s"
                                            + "?ids=%3$s"
                                            + "&category_urls=false";
        /**
         * Fetch a set of books by their UUIDs.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: (ids) a csv list of book UUIDs
         */
        private static final String BY_UUID = BY_ID + "&id_is_uuid=true";

        private GetBooks() {
        }

        @NonNull
        static String byId(@NonNull final Uri serverUri,
                           @NonNull final String libraryStringId,
                           @NonNull final String csv) {
            return String.format(Locale.ROOT, BY_ID, serverUri, libraryStringId, csv);
        }

        @NonNull
        static String byUuid(@NonNull final Uri serverUri,
                             @NonNull final String libraryStringId,
                             @NonNull final String csv) {
            return String.format(Locale.ROOT, BY_UUID, serverUri, libraryStringId, csv);
        }
    }

    /**
     * Run a search.
     * <p>
     * Source: {@code calibre/srv/ajax.py}
     * <pre>
     * {@code
     *      endpoint('/ajax/search/{library_id=None}', postprocess=json)
     * }
     * </pre>
     * Optional: ?num=100&offset=0&sort=title&sort_order=asc&query=&vl=
     * <p>
     * Example query:  query=last_modified:">2021-1-10"
     * {@code
     * http://192.168.0.202:8080/ajax/search?num=10&query=last_modified:%22%3E2021-1-10%22
     * }
     * <p>
     * Example response:
     * <pre>
     * {
     *      "total_num": 9,
     *      "sort_order": "asc",
     *      "num_books_without_search": 265,
     *      "offset": 0,
     *      "num": 10,
     *      "sort": "title",
     *      "base_url": "/ajax/search/Calibre_Library",
     *      "query": "last_modified:\">2021-1-10\"",
     *      "library_id": "Calibre_Library",
     *      "book_ids": [6, 294, 219, 300, 34, 299, 298, 302, 301],
     *      "vl": ""}
     * </pre>
     */
    static final class Search {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: (num) the maximum number of entries to return
         * Param 4: (offset) the offset for the next set to return
         * Param 5: (query) the query to execute
         */
        private static final String URL = "%1$s/ajax/search/%2$s"
                                          + "?num=%3$d"
                                          + "&offset=%4$d"
                                          + "&query=%5$s";

        private Search() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          final int numberOfBooks,
                          final int offset,
                          @NonNull final String query) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId,
                                 numberOfBooks, offset, query);
        }
    }

    /**
     * Push changes for a book to the server.
     * <p>
     * Source: {@code calibre/srv/cdb.py}
     * <pre>
     * {@code
     *     endpoint('/cdb/set-fields/{book_id}/{library_id=None}',
     *              types={'book_id': int},
     *              needs_db_write=True,
     *              postprocess=msgpack_or_json,
     *              methods=receive_data_methods,
     *              cache_control='no-cache')
     * }
     * </pre>
     */
    static final class PushChanges {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         * Param 2: calibre book id
         * Param 3: libraryStringId
         * <p>
         * Type: {@code POST}
         * <p>
         * Returns: the full book data; we're ignoring this
         */
        private static final String URL = "%1$s/cdb/set-fields/%2$d/%3$s";

        private PushChanges() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          final int calibreBookId) {
            return String.format(Locale.ROOT, URL, serverUri, calibreBookId, libraryStringId);
        }

        static final class Request {

            static final String CHANGES = "changes";
            static final String LOADED_BOOK_IDS = "loaded_book_ids";

            private Request() {
            }
        }
    }

    /**
     * Create our custom columns.
     *
     * @since 1.1.0
     */
    static final class NtmbEnsureCustomColumns {
        /**
         * Create our custom columns.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         */
        private static final String URL = "%1$s/nevertoomanybooks/ensure-custom-columns/%2$s";

        private NtmbEnsureCustomColumns() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId);
        }

        static final class Request {
            static final String COLUMNS = "columns";
            static final String C_NAME = "name";
            static final String C_DISPLAY_NAME = "display_name";
            static final String C_DATATYPE = "datatype";
            static final String C_CREATE_IF_MISSING = "create_if_missing";

            private Request() {
            }
        }

        static final class Response {
            /** Created as demanded. JSONArray of names. */
            static final String CREATED = "created";
            /* Already exited. JSONArray of names. */
            static final String EXISTING = "existing";
            /** Didn't exist and not created. JSONArray of names. */
            static final String SKIPPED = "skipped";

            private Response() {
            }
        }
    }

    /**
     * A slimmed down version of {@link GetBooks}.
     * <pre>
     * {@code
     *      endpoint('/nevertoomanybooks/prep-for-pushing/{library_id=None}',
     *               postprocess=json)
     * }
     * </pre>
     * Query parameters: 'ids' with a simple csv list; example: 271,7,200
     * <p>
     * Instead of full book objects, the result contains only the fields:
     * {@link CalibreBookJsonKey#LAST_MODIFIED},
     * {@link CalibreBookJsonKey#IDENTIFIERS}.
     *
     * @since 1.0.0
     */
    static final class NtmbPrepForPushing {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: (ids) a csv list of numeric book ids
         */
        private static final String URL = "%1$s/nevertoomanybooks/prep-for-pushing/%2$s"
                                          + "?ids=%3$s";

        private NtmbPrepForPushing() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          @NonNull final String csv) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId, csv);
        }
    }

    /**
     * Request the list of virtual libraries.
     * <pre>
     * {@code
     *      endpoint('/nevertoomanybooks/virtual-libraries-for-books/{library_id=None}',
     *               postprocess=json)
     * }
     * </pre>
     * Query parameters: 'ids' with a simple csv list; example: 271,7,200
     * <p>
     * Example response:
     * <pre>
     *      {
     *          "271": ["Fiction"],
     *          "7": ["Fiction"],
     *          "200": ["Fiction", "Non-Fiction"]
     *      }
     * </pre>
     *
     * @since 1.0.0
     */
    static final class NtmbGetVirtualLibrariesForBooks {

        /**
         * Request the list of virtual libraries.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * Param 3: (ids) csv list of book ids
         *
         * @see PluginInfo
         */
        private static final String URL = "%1$s/nevertoomanybooks/virtual-libraries-for-books/%2$s"
                                          + "?ids=%3$s";

        private NtmbGetVirtualLibrariesForBooks() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId,
                          @NonNull final String csv) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId, csv);
        }
    }

    /**
     * Extended version of {@link GetLibraryInfo}.
     * <pre>
     * {@code
     *      endpoint('/nevertoomanybooks/library-info', postprocess=json)
     * }
     * </pre>
     * Example response:
     * <pre>
     *   "library_map": {
     *     "Main_Library": "Main Library",
     *     "SciFi": "Sci-Fi Books"
     *   },
     *   "default_library": "Main_Library",
     *
     *   "plugin": {
     *     "version": "1.0.0"
     *   },
     *
     *   "library_details": {
     *     "Main_Library": {
     *       "uuid": "a1b2c3d4-...",
     *       "name": "Main Library",
     *       "total_num": 1420,
     *       "custom_fields": {
     *         "#read": {
     *           "datatype": "bool",
     *           "name": "Read",
     *           "colnum": 1,
     *           "is_custom": true
     *         }
     *       },
     *       "virtual_libraries": {
     *         "Favorites": "rating:>=4"
     *       }
     *     },
     *     "SciFi": {
     *       "uuid": "e5f67890-...",
     *       "name": "Sci-Fi Books",
     *       "total_num": 350,
     *       "custom_fields": {},
     *       "virtual_libraries": {}
     *     }
     *   }
     * }
     * </pre>
     *
     * @since 1.0.0
     */
    static final class NtmbGetLibraryInfo {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         *
         * @see PluginInfo
         * @see GetLibraryInfo
         */
        private static final String URL = "%1$s/nevertoomanybooks/library-info";

        private NtmbGetLibraryInfo() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri) {
            return String.format(URL, serverUri);
        }

        @SuppressWarnings({"ExtendsUtilityClass", "StaticMethodOnlyUsedInOneClass"})
        static final class Response
                extends GetLibraryInfo.Response {

            static final String PLUGIN = "plugin";
            static final String PLUGIN_VERSION = "version";

            /**
             * Contains details about the library.
             * <ul>
             *     <li>library uuid</li>
             *     <li>library name</li>
             *     <li>virtual libraries</li>
             *     <li>custom field definitions</li>
             * </ul>
             */
            static final String LIBRARY_DATA = "library_data";
            /**
             * Contains the virtual libraries (if any).
             *
             * @see #LIBRARY_DATA
             */
            static final String VIRTUAL_LIBRARIES = "virtual_libraries";
            /**
             * Contains the custom field definitions (if any).
             *
             * @see #LIBRARY_DATA
             */
            static final String CUSTOM_FIELDS = "custom_fields";

            private Response() {
            }
        }
    }

    /**
     * Add a new book without a file (format).
     *
     * @since 1.1.0
     */
    static final class NtmbAddBook {

        /**
         * Endpoint URL.
         * <p>
         * Param 1: serverUri
         * Param 2: libraryStringId
         * <p>
         * method is a {@code POST}.
         *
         * @since 1.1.0
         */
        private static final String URL = "%1$s/nevertoomanybooks/add-book/%2$s";

        private NtmbAddBook() {
        }

        @NonNull
        static String url(@NonNull final Uri serverUri,
                          @NonNull final String libraryStringId) {
            return String.format(Locale.ROOT, URL, serverUri, libraryStringId);
        }

        static final class Request {

            /** boolean: whether it's allowed to create duplicate books. */
            static final String ADD_DUPLICATES = "add_duplicates";

            private Request() {
            }
        }

        static final class Response {
            /**
             * array of objects, each containing
             * {@link Endpoints#ID}, {@link Endpoints#UUID}, {@link Endpoints#NTMB_BOOK_ID}.
             */
            static final String ADDED = "added";
            /** array of objects, each containing {@link Endpoints#NTMB_BOOK_ID}. */
            static final String DUPLICATES = "duplicates";

            private Response() {
            }
        }
    }
}
