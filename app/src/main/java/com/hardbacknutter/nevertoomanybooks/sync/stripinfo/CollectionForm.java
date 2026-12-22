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

package com.hardbacknutter.nevertoomanybooks.sync.stripinfo;

final class CollectionForm {

    /** Prefix CSS Query. */
    static final String FORM_COLLECTIE = "form#collectieform_";

    static final String CF_SCORE = "cf_score";
    static final String CF_AANKOOPDATUM = "cf_aankoopdatum";
    static final String CF_AANKOOPPRIJS = "cf_aankoopprijs";
    static final String CF_DRUK = "cf_druk";
    static final String CF_AANTAL = "cf_aantal";
    static final String CF_LOCATIE = "cf_locatie";
    static final String CF_DIGITAAL = "cf_digitaal";
    static final String CF_OPMERKING = "cf_opmerking";

    static final String FLAG_BEZIT = "bezit";
    static final String FLAG_GELEZEN = "gelezen";
    static final String FLAG_WISHLIST = "wishlist";


    private CollectionForm() {
    }
}
