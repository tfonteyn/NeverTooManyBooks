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
package com.hardbacknutter.nevertoomanybooks;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.StrictMode;

import androidx.annotation.CallSuper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

import com.hardbacknutter.nevertoomanybooks.backup.ExportHelper;
import com.hardbacknutter.nevertoomanybooks.booklist.RebuildBooklist;
import com.hardbacknutter.nevertoomanybooks.booklist.style.BuiltinStyle;
import com.hardbacknutter.nevertoomanybooks.booklist.style.FieldVisibility;
import com.hardbacknutter.nevertoomanybooks.booklist.style.Style;
import com.hardbacknutter.nevertoomanybooks.booklist.style.UserStyle;
import com.hardbacknutter.nevertoomanybooks.booklist.style.WritableStyle;
import com.hardbacknutter.nevertoomanybooks.core.parsers.MoneyParser;
import com.hardbacknutter.nevertoomanybooks.core.parsers.RealNumberParser;
import com.hardbacknutter.nevertoomanybooks.covers.CoverVolume;
import com.hardbacknutter.nevertoomanybooks.database.DBKey;
import com.hardbacknutter.nevertoomanybooks.entities.Book;
import com.hardbacknutter.nevertoomanybooks.entities.codes.ProductCodeValidity;
import com.hardbacknutter.nevertoomanybooks.network.NetworkCheckerImpl;
import com.hardbacknutter.nevertoomanybooks.searchengines.EngineId;
import com.hardbacknutter.nevertoomanybooks.settings.FastScrollerMode;
import com.hardbacknutter.nevertoomanybooks.settings.identifiers.IdentifiersEditorContract;
import com.hardbacknutter.nevertoomanybooks.utils.AppLocale;
import com.hardbacknutter.nevertoomanybooks.utils.ReorderHelper;
import com.hardbacknutter.nevertoomanybooks.utils.mappers.ColorMapper;
import com.hardbacknutter.nevertoomanybooks.utils.mappers.FormatMapper;
import com.hardbacknutter.nevertoomanybooks.widgets.popupmenu.ExtMenuButton;
import com.hardbacknutter.org.json.JSONObject;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings({"OverlyBroadThrowsClause", "MissingJavadoc"})
public class BaseDBTest {

    protected static void assertPriceListed(@NonNull final Book book,
                                            @NonNull final String expectedValue,
                                            @Nullable final String expectedCurrency,
                                            @NonNull final MoneyParser parser) {
        assertPriceEqual(book, DBKey.BOOK.PRICE_LISTED,
                         new BigDecimal(expectedValue), expectedCurrency, parser);
    }

    protected static void assertPriceListed(@NonNull final Book book,
                                            @NonNull final BigDecimal expectedValue,
                                            @Nullable final String expectedCurrency,
                                            @NonNull final MoneyParser parser) {
        assertPriceEqual(book, DBKey.BOOK.PRICE_LISTED,
                         expectedValue, expectedCurrency, parser);
    }

    protected static void assertPricePaid(@NonNull final Book book,
                                          @NonNull final String expectedValue,
                                          @Nullable final String expectedCurrency,
                                          @NonNull final MoneyParser parser) {
        assertPriceEqual(book, DBKey.BOOK.PRICE_PAID,
                         new BigDecimal(expectedValue), expectedCurrency, parser);
    }

    protected static void assertPricePaid(@NonNull final Book book,
                                          @NonNull final BigDecimal expectedValue,
                                          @Nullable final String expectedCurrency,
                                          @NonNull final MoneyParser moneyParser) {
        assertPriceEqual(book, DBKey.BOOK.PRICE_PAID,
                         expectedValue, expectedCurrency, moneyParser);
    }

    private static void assertPriceEqual(@NonNull final Book book,
                                         @NonNull final String key,
                                         @NonNull final BigDecimal expectedValue,
                                         @Nullable final String expectedCurrency,
                                         @NonNull final MoneyParser parser) {

        final RealNumberParser realNumberParser = parser.getRealNumberParser();
        final BigDecimal price = book.getBigDecimal(key, realNumberParser);
        assertEquals(0, expectedValue.compareTo(price),
                     () -> "expected: " + expectedValue + ", but was: " + price);
        assertEquals(expectedCurrency, book.getString(key + DBKey.CURRENCY_SUFFIX, null));
    }

    @BeforeEach
    @CallSuper
    protected void setup()
            throws Exception {
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                                       .detectLeakedSqlLiteObjects()
                                       .detectLeakedClosableObjects()
                                       .penaltyDeath()
                                       .penaltyLog()
                                       .build());

        final Context context = createContext(AppLocale.SYSTEM_LANGUAGE);

        final ServiceLocator serviceLocator = ServiceLocator.getInstance();

        final SharedPreferences.Editor editor = serviceLocator.getSharedPreferences()
                                                              .edit();
        editor.putString(CoverVolume.PK_VOLUME_INDEX, "0")
              .putBoolean(IdentifiersEditorContract.PK_EDIT_BOOK_TABS_EXTERNAL_ID, false)
              .putBoolean(NetworkCheckerImpl.PK_NETWORK_ALLOW_METERED, true)
              .putBoolean(ColorMapper.PK_SEARCH_REFORMAT_COLOR, true)
              .putBoolean(FormatMapper.PK_SEARCH_REFORMAT_FORMAT, true)
              .putBoolean(ReorderHelper.PK_SORT_TITLE_REORDERED, true)
              .putInt(ExportHelper.PK_BACKUP_COUNTDOWN, 5)
              // Bit pattern with most valid field bits turned on
              .putLong(FieldVisibility.PK_FIELD_VISIBILITY, 9223372036854775807L)
              .putString(ExtMenuButton.PK_MODE, "0")
              .putString(FastScrollerMode.PK_OVERLAY, "3")
              .putString(RebuildBooklist.PK_BOOKLIST_REBUILD_STATE, "0")
              .putString(ProductCodeValidity.PK_EDIT_BOOK_PRODUCT_CODE_CHECKS,
                         String.valueOf(ProductCodeValidity.ValidCodes.getId()))

              .putBoolean("tips.tip.book_list", false)
              .putBoolean("tips.tip.booklist_styles_editor", false)
              .putBoolean("tips.tip.configure_sites", false)
              .putBoolean("tips.tip.view_only_help", false);

        // Disabled ALL sites, so we don't accidentally start any without realising
        Arrays.stream(EngineId.values()).forEach(eid -> editor
                .putBoolean("search.site." + eid.getPreferenceKey() + ".data.enabled", false));

        // This is not critical at all; just for some consistency
        editor.putString("search.siteOrder.data",
                         "amazon,googlebooks,isfdb,bookfinder,openlibrary,stripinfo"
                         + ",lastdodo,stripweb,bedetheque,kbnl,bol,dnb,douban")
              .apply();

        // Bootstrap the cover storage
        final int configuredVolume = CoverVolume.getVolume();
        assertEquals(0, configuredVolume);
        final boolean available = CoverVolume.isAvailable(context, configuredVolume);
        assertTrue(available);
        serviceLocator.getCoverStorage().initDir();

        // Bootstrap the database
        serviceLocator.getDb();
        // and the cookie manager
        serviceLocator.getCookieManager();

        // Ensure we have a user-style for our tests
        if (getUserStyle().isEmpty()) {
            final Style style = getBuiltinStyle();
            final UserStyle clone = (UserStyle) style.clone(context);
            clone.setName("A user style");
            serviceLocator.getStyles().insertOrUpdate(context, clone);
        }
    }

    @NonNull
    protected Context createContext() {
        return createContext(AppLocale.SYSTEM_LANGUAGE);
    }

    @NonNull
    protected Context createContext(@NonNull final String uiLocale) {
        ServiceLocator.getInstance()
                      .getSharedPreferences()
                      .edit()
                      .putString(AppLocale.PK_UI_LOCALE, uiLocale)
                      .apply();
        return ServiceLocator.getInstance().getLocalizedAppContext();
    }

    /**
     * Get a semi-random built-in style.
     *
     * @return style
     */
    @NonNull
    protected Style getBuiltinStyle() {
        final ServiceLocator serviceLocator = ServiceLocator.getInstance();
        return BuiltinStyle.ALL.stream()
                               .filter(def -> def.getId() == BuiltinStyle.ID_FOR_TESTING_ONLY)
                               .findFirst()
                               .map(BuiltinStyle.Definition::getUuid)
                               .map(uuid -> serviceLocator.getStyles().getStyle(uuid))
                               .orElseThrow()
                               .orElseThrow();
    }

    /**
     * Get a semi-random user defined style.
     *
     * @return style
     */
    @NonNull
    protected Optional<WritableStyle> getUserStyle() {
        final ServiceLocator serviceLocator = ServiceLocator.getInstance();
        return serviceLocator.getStyles()
                             .getStyles(true)
                             .stream()
                             .filter(def -> def.getType() == Style.Type.User)
                             .map(style -> (WritableStyle) style)
                             .findFirst();
    }

    /**
     * Load and parse a JSoup document from a raw HTML resource.
     *
     * @param resId          resource file to load
     * @param charset        override, or leave {@code null} to use the meta-tag value found
     * @param locationHeader the actual url of the page which is not always identical
     *                       to the embedded location
     */
    @NonNull
    protected Document loadHtml(final int resId,
                                @Nullable final String charset,
                                @NonNull final String locationHeader)
            throws IOException {
        return loadDocument(resId, charset, locationHeader, Parser.htmlParser());
    }

    /**
     * Load and parse a JSoup document from a raw resource.
     *
     * @param resId          resource file to load
     * @param charset        override, or leave {@code null} to use the meta-tag value found
     * @param locationHeader the actual url of the page which is not always identical
     *                       to the embedded location
     */
    @NonNull
    protected Document loadXml(final int resId,
                               @Nullable final String charset,
                               @NonNull final String locationHeader)
            throws IOException {
        return loadDocument(resId, charset, locationHeader, Parser.xmlParser());
    }

    @NonNull
    private Document loadDocument(final int resId,
                                  @Nullable final String charset,
                                  @NonNull final String locationHeader,
                                  @NonNull final Parser parser)
            throws IOException {
        final Document document;
        // getContext(): we want the "androidTest" context which is where our test resources live
        try (InputStream is = InstrumentationRegistry.getInstrumentation().getContext()
                                                     .getResources().openRawResource(resId)) {
            assertNotNull(is);

            document = Jsoup.parse(is, charset, locationHeader, parser);
            assertNotNull(document);
            assertTrue(document.hasText());
        }
        return document;
    }

    @NonNull
    protected JSONObject loadJSONObject(final int resId)
            throws IOException {
        // getContext(): we want the "androidTest" context which is where our test resources live
        try (InputStream is = InstrumentationRegistry.getInstrumentation().getContext()
                                                     .getResources().openRawResource(resId);
             InputStreamReader isr = new InputStreamReader(is, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(isr)) {

            final String response = reader.lines().collect(Collectors.joining());
            return new JSONObject(response);
        }
    }
}
