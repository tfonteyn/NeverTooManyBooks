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

import android.os.Bundle;

import androidx.annotation.NonNull;

import java.util.List;

import com.hardbacknutter.nevertoomanybooks.sync.SyncReaderMetaData;

public class CalibreSyncReaderMetaData
        extends SyncReaderMetaData {

    @NonNull
    private final CalibreLibrary library;

    @NonNull
    private final List<CalibreLibrary> allLibraries;
    @NonNull
    private final PluginInfo pluginInfo;

    /**
     * Constructor.
     *
     * @param library         the requested (or default) library
     * @param allLibraries    the full list from the server
     * @param pluginInfo      flag and info
     */
    CalibreSyncReaderMetaData(@NonNull final CalibreLibrary library,
                              @NonNull final List<CalibreLibrary> allLibraries,
                              @NonNull final PluginInfo pluginInfo) {
        super(new Bundle());

        this.library = library;
        this.allLibraries = allLibraries;
        this.pluginInfo = pluginInfo;
    }

    @NonNull
    public PluginInfo getPluginInfo() {
        return pluginInfo;
    }

    @NonNull
    public CalibreLibrary getLibrary() {
        return library;
    }

    @NonNull
    public List<CalibreLibrary> getAllLibraries() {
        return allLibraries;
    }
}
