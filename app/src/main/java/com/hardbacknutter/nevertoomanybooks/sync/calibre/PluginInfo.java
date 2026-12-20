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

import androidx.annotation.NonNull;

import java.util.regex.Pattern;

import com.hardbacknutter.org.json.JSONObject;

public final class PluginInfo {

    private static final Pattern VERSION_PATTERN = Pattern.compile("\\.");

//    private static final int latestMajor;
//    private static final int latestMinor;
//    private static final int latestPatch;
//
//    static {
//        final String[] version = VERSION_PATTERN.split(BuildConfig.CALIBRE_PLUGIN);
//        // Dont bother with NumberFormatException. If we throw one its a bug.
//        latestMajor = Integer.parseInt(version[0]);
//        latestMinor = Integer.parseInt(version[1]);
//        latestPatch = Integer.parseInt(version[2]);
//    }

    private final int major;
    private final int minor;
    private final int patch;

    private PluginInfo() {
        this.major = 0;
        this.minor = 0;
        this.patch = 0;
    }

    private PluginInfo(final int major,
                       final int minor,
                       final int patch) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    @NonNull
    static PluginInfo none() {
        return new PluginInfo();
    }

    @NonNull
    static PluginInfo create(@NonNull final JSONObject pluginResponse) {
        final JSONObject plugin = pluginResponse.getJSONObject(
                Endpoints.NtmbGetLibraryInfo.Response.PLUGIN);

        final String[] version = VERSION_PATTERN.split(plugin.getString(
                Endpoints.NtmbGetLibraryInfo.Response.PLUGIN_VERSION
        ));
        // Dont bother with NumberFormatException. If we throw one its a bug.
        final int major = Integer.parseInt(version[0]);
        final int minor = Integer.parseInt(version[1]);
        final int patch = Integer.parseInt(version[2]);

        return new PluginInfo(major, minor, patch);
    }

    /**
     * Is the plugin installed. Any version is fine.
     *
     * @return flag
     */
    public boolean isInstalled() {
        return major > 0;
    }

    /**
     * Is the plugin installed. Must be at least the given version.
     *
     * @param wantedMajor minimal
     * @param wantedMinor minimal
     * @param wantedPatch minimal
     *
     * @return flag
     */
    public boolean isInstalled(final int wantedMajor,
                               final int wantedMinor,
                               final int wantedPatch) {
        return wantedMajor > 0 && compare(wantedMajor, wantedMinor, wantedPatch) >= 0;
    }

    /**
     * Compares two major.minor.patch versions.
     *
     * @param wantedMajor minimal
     * @param wantedMinor minimal
     * @param wantedPatch minimal
     *
     * @return negative if current is lower, 0 if equal, positive if current is higher
     */
    private int compare(final int wantedMajor,
                        final int wantedMinor,
                        final int wantedPatch) {
        if (major != wantedMajor) {
            return Integer.compare(major, wantedMajor);
        }
        if (minor != wantedMinor) {
            return Integer.compare(minor, wantedMinor);
        }
        return Integer.compare(patch, wantedPatch);
    }

    @Override
    @NonNull
    public String toString() {
        return "PluginInfo{"
               + "major=" + major
               + ", minor=" + minor
               + ", patch=" + patch
               + '}';
    }
}
