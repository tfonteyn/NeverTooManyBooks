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

package com.hardbacknutter.nevertoomanybooks.menus;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.database.dao.IdentifierDao;
import com.hardbacknutter.nevertoomanybooks.entities.Identifier;

abstract class ViewOnSiteMenuHandler<T>
        implements MenuHandler<T> {

    private final Map<Integer, KeyAndType> menuIds = new HashMap<>();

    @NonNull
    private final Set<Identifier.EntityType> entityTypes;
    @IdRes
    private final int subMenuResId;
    @IdRes
    private final int menuGroupResId;

    private final IdentifierDao dao;

    ViewOnSiteMenuHandler(@NonNull final Set<Identifier.EntityType> entityTypes,
                          @IdRes final int subMenuResId,
                          @IdRes final int menuGroupResId) {
        this.entityTypes = entityTypes;
        this.subMenuResId = subMenuResId;
        this.menuGroupResId = menuGroupResId;

        dao = ServiceLocator.getInstance().getIdentifierDao();
    }

    @NonNull
    abstract List<Identifier.Value> getIdentifierValues(@NonNull T data);

    @NonNull
    abstract Optional<Identifier.Value> getIdentifierValue(@NonNull T data,
                                                           @NonNull Identifier.EntityType entityType,
                                                           @NonNull String key);

    @Override
    public void onCreateMenu(@NonNull final Context context,
                             @NonNull final MenuInflater inflater,
                             @NonNull final Menu menu,
                             @NonNull final T data) {
        final MenuItem item = menu.findItem(subMenuResId);
        if (item == null) {
            menu.addSubMenu(menuGroupResId, subMenuResId,
                            context.getResources()
                                   .getInteger(R.integer.MENU_ORDER_VIEW_ON_SITE),
                            R.string.option_view_book_at)
                .setIcon(R.drawable.link_24px);
        }
    }

    @Override
    public void onPrepareMenu(@NonNull final Context context,
                              @NonNull final Menu menu,
                              @NonNull final T data) {

        final MenuItem subMenuItem = menu.findItem(subMenuResId);
        // Sanity check
        if (subMenuItem == null) {
            return;
        }

        final SubMenu parent = subMenuItem.getSubMenu();
        // Sanity check
        if (parent == null) {
            return;
        }

        menuIds.clear();
        parent.clear();

        final List<Identifier> validIdentifiers = new ArrayList<>();
        // add to the menu if the Identifier has a valid url
        for (final Identifier.Value iv : getIdentifierValues(data)) {
            final String key = iv.getKey();
            for (final Identifier.EntityType type : entityTypes) {
                final Optional<Identifier> optId = dao.find(key, type);
                if (optId.isPresent()) {
                    final Identifier id = optId.get();
                    if (id.getRawUri().isPresent()) {
                        validIdentifiers.add(id);
                    }
                }
            }
        }

        for (final Identifier identifier : validIdentifiers) {
            // generate a random id, and map it to the key/EntityType
            final int menuItemId = View.generateViewId();
            menuIds.put(menuItemId, new KeyAndType(identifier.getKey(),
                                                   identifier.getEntityType()));

            final String menuTitle = context.getString(R.string.a_bracket_b_bracket,
                                                       identifier.getName(),
                                                       identifier.getEntityType()
                                                                 .getLabel(context));

            parent.add(menuGroupResId, menuItemId, 0, menuTitle)
                  .setIcon(R.drawable.link_24px);
        }

        final boolean visible = parent.size() > 0;
        subMenuItem.setVisible(visible);
    }

    @Override
    public boolean onMenuItemSelected(@NonNull final Context context,
                                      @IdRes final int menuItemId,
                                      @NonNull final T data) {

        final KeyAndType kat = menuIds.get(menuItemId);
        if (kat == null) {
            // Not ours to handle
            return false;
        }

        final Optional<Identifier.Value> oValue = getIdentifierValue(data, kat.entityType, kat.key);
        // Sanity check, it should be there!
        if (oValue.isEmpty()) {
            return false;
        }

        final List<Identifier.Value> identifierValues = getIdentifierValues(data);

        final Optional<Uri> oUri = dao
                .find(kat.key, kat.entityType)
                .flatMap(identifier -> identifier.getUri(identifierValues, oValue.get()))
                .map(Uri::parse);

        // Sanity check, it should be there!
        if (oUri.isPresent()) {
            context.startActivity(new Intent(Intent.ACTION_VIEW, oUri.get()));
            return true;
        }
        return false;
    }

    private static final class KeyAndType {
        @NonNull
        final String key;
        @NonNull
        final Identifier.EntityType entityType;

        private KeyAndType(@NonNull final String key,
                           @NonNull final Identifier.EntityType entityType) {
            this.key = key;
            this.entityType = entityType;
        }
    }
}
