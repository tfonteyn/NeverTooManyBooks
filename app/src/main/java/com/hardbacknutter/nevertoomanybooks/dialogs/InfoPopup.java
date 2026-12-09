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

package com.hardbacknutter.nevertoomanybooks.dialogs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.method.LinkMovementMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.fields.formatters.HtmlFormatter;

public final class InfoPopup {

    private InfoPopup() {
    }

    /**
     * Show a popup info text.
     * The message will be taken from the content-description attribute of the anchor.
     *
     * @param anchor the view on which to pin the popup window
     */
    public static void show(@NonNull final View anchor) {
        show(anchor, 0, 0, anchor.getContentDescription(), false);
    }

    /**
     * Show a popup info text.
     *
     * @param anchor  the view on which to pin the popup window
     * @param message to show
     * @param linkify flag: enable links in the message
     */
    public static void show(@NonNull final View anchor,
                            @NonNull final CharSequence message,
                            final boolean linkify) {
        show(anchor, 0, 0, message, linkify);
    }

    /**
     * Show a popup info text. A tap outside the popup will make it go away again.
     *
     * @param anchor  the view on which to pin the popup window
     * @param xoff    A horizontal offset from the anchor in pixels
     * @param yoff    A vertical offset from the anchor in pixels
     * @param text    to display
     * @param linkify flag: enable links in the message
     */
    @SuppressLint("UseCompatLoadingForDrawables")
    public static void show(@NonNull final View anchor,
                            final int xoff,
                            final int yoff,
                            @NonNull final CharSequence text,
                            final boolean linkify) {
        final Context context = anchor.getContext();
        @SuppressLint("InflateParams")
        final View root = LayoutInflater.from(context).inflate(R.layout.popup_info, null, false);
        final TextView infoView = root.findViewById(R.id.info);
        if (linkify) {
            infoView.setText(HtmlFormatter.linkify(text.toString()));
            infoView.setMovementMethod(LinkMovementMethod.getInstance());
        } else {
            infoView.setText(text);
        }

        final PopupWindow popup = new PopupWindow(context);
        popup.setContentView(root);
        // make the rounded corners transparent
        popup.setBackgroundDrawable(context.getDrawable(R.drawable.bg_info_popup));
        popup.setFocusable(true);
        popup.showAsDropDown(anchor, xoff, yoff);
    }
}
