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
package com.hardbacknutter.nevertoomanybooks.sync;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RestrictTo;

import java.util.Objects;

import com.hardbacknutter.nevertoomanybooks.io.DataWriterViewModel;

@SuppressWarnings("WeakerAccess")
public class SyncWriterViewModel
        extends DataWriterViewModel<SyncWriterResults> {

    private static final String ERROR_SYNC_HELPER = "syncWriterHelper";
    @Nullable
    private SyncWriterHelper syncWriterHelper;

    /**
     * Pseudo constructor.
     *
     * @param args    all arguments
     */
    public void init(@NonNull final SyncServerInput args) {
        if (syncWriterHelper == null) {
            syncWriterHelper = new SyncWriterHelper(args.getSyncServerId());
        }
    }

    @RestrictTo(RestrictTo.Scope.SUBCLASSES)
    @Override
    @NonNull
    protected SyncWriterHelper getDataWriterHelper() {
        return Objects.requireNonNull(syncWriterHelper, ERROR_SYNC_HELPER);
    }

    @Override
    @NonNull
    public String getDestinationDisplayName(@NonNull final Context context) {
        return getDataWriterHelper().getSyncServer().getLabel(context);
    }

    @Override
    public boolean isReadyToGo() {
        return !getDataWriterHelper().getRecordTypes().isEmpty();
    }


    void setDeleteLocalBooks(final boolean deleteLocalBooks) {
        getDataWriterHelper().setDeleteLocalBooks(deleteLocalBooks);
    }

    @NonNull
    Bundle getExtraArgs() {
        return getDataWriterHelper().getExtraArgs();
    }
}
