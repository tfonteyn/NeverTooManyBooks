#  @Copyright 2018-2026 HardBackNutter
#  @License GNU General Public License
#
#  This file is part of NeverTooManyBooks.
#
#  NeverTooManyBooks is free software: you can redistribute it and/or modify
#  it under the terms of the GNU General Public License as published by
#  the Free Software Foundation, either version 3 of the License, or
#  (at your option) any later version.
#
#  NeverTooManyBooks is distributed in the hope that it will be useful,
#  but WITHOUT ANY WARRANTY; without even the implied warranty of
#  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
#  See the GNU General Public License for more details.
#
#  You should have received a copy of the GNU General Public License
#  along with NeverTooManyBooks. If not, see <http://www.gnu.org/licenses/>.
# debug
# import pprint
from calibre.db.cache import Cache
from calibre.ebooks.metadata.book.base import Metadata
from calibre.ebooks.metadata.book.json_codec import datetime_to_string
from calibre.srv.errors import HTTPForbidden, HTTPNotFound
from calibre.srv.handler import Context
from calibre.srv.http_response import RequestData
from calibre.srv.routes import endpoint, json
from calibre.srv.utils import get_db
from typing import Any

from .payload_parser import (
    get_boolean,
    get_dict_list,
    opt_boolean,
    opt_cover_data,
    opt_float,
    opt_int,
    opt_iso_datetime,
    opt_non_empty_str,
    opt_str_dict,
    opt_str_list,
)


@endpoint('/nevertoomanybooks/library-info',
          postprocess=json)
def library_info(ctx: Context, rd: RequestData):
    """
    Return info about available libraries.

    This is an extended version of `/ajax/library-info`.
    The `library_map` and `default_library` are kept identical with
    the original Calibre call.

    Extra fields:
    '`plugin'`:     The version/info of this plugin
    `library_data`: Extra information on the libraries, keyed by the same libraryStringId
                    as used in `library_map`.
    """

    # lazy import to prevent circular initialisation issues.
    from . import PLUGIN_VERSION

    library_map, default_library = ctx.library_info(rd)
    library_data: dict[str, dict[str, Any]] = {}

    for libId in library_map:
        db = get_db(ctx, rd, libId)
        with db.safe_read_lock:
            details: dict[str, Any] = {
                'uuid': db.library_id,
                # repeated for completeness
                'name': library_map[libId],
                # total number of books
                'total_num': len(db.all_book_ids()),
                'custom_fields': db.field_metadata.custom_field_metadata()
            }

            virtual_libraries = db.pref('virtual_libraries')
            if virtual_libraries is not None:
                details['virtual_libraries'] = virtual_libraries

            library_data[libId] = details

    return {
        'plugin': {'version': ".".join(map(str, PLUGIN_VERSION))},
        'library_map': library_map,
        'default_library': default_library,
        'library_data': library_data
    }


@endpoint('/nevertoomanybooks/virtual-libraries-for-books/{library_id=None}',
          postprocess=json)
def virtual_libraries_for_books(ctx: Context, rd: RequestData, library_id: str | None):
    """
     Return the virtual libraries for each of the book ids as a JSON dictionary.

     Query parameters: ?ids=all    or a csv list of book ids
    """

    db = get_db(ctx, rd, library_id)
    with db.safe_read_lock:
        ids = rd.query.get('ids')
        if ids is None or ids == 'all':
            ids = db.all_book_ids()
        else:
            ids = ids.split(',')
            try:
                ids = {int(x) for x in ids}
            except Exception:
                raise HTTPNotFound('ids must a comma separated list of integers')

        return db.virtual_libraries_for_books(ids)


@endpoint('/nevertoomanybooks/ensure-custom-columns/{library_id=None}',
          needs_db_write=True,
          postprocess=json,
          methods={'POST'},
          cache_control='no-cache')
def ensure_custom_columns(ctx: Context, rd: RequestData, library_id: str | None) -> dict[str, Any]:
    """
    Ensure requested custom columns exist in the target library, optionally
    creating missing ones when `create_if_missing` is true.
    Example:
    {
      "columns": [
        {
          "name": "read_status",
          "display_name": "Read Status",
          "datatype": "text",
          "create_if_missing": true
        }
      ]
    }
    """
    payload = _parse_json_body(rd)

    columns = get_dict_list(payload, 'columns')

    db: Cache = get_db(ctx, rd, library_id)
    created: list[str] = []
    failed: list[str] = []
    existing: list[str] = []
    skipped: list[str] = []

    existing_custom_cols = db.field_metadata.custom_field_metadata()

    for entry in columns:
        raw_name = entry.get('name')
        raw_datatype = entry.get('datatype')
        if not isinstance(raw_name, str) or not isinstance(raw_datatype, str):
            continue

        col_name = raw_name.strip().lstrip('#')
        datatype = raw_datatype.strip()
        if not col_name or not datatype:
            continue

        lookup_key = f'#{col_name}'
        if lookup_key in existing_custom_cols:
            existing.append(col_name)
            continue

        create_if_missing = get_boolean(entry, 'create_if_missing', default=False)
        if not create_if_missing:
            skipped.append(col_name)
            continue

        raw_display_name = entry.get('display_name')
        if isinstance(raw_display_name, str) and raw_display_name.strip():
            display_name = raw_display_name.strip()
        else:
            display_name = col_name.replace('_', ' ').title()

        rowId = db.create_custom_column(col_name, display_name, datatype, False)
        if rowId > 0:
            created.append(col_name)
        else:
            failed.append(col_name)

    if created:
        db.reload_from_db()

    return {
        'created': created,
        'existing': existing,
        'skipped': skipped,
        'failed': failed,
    }


@endpoint('/nevertoomanybooks/prep-for-pushing/{library_id=None}',
          postprocess=json)
def prep_for_pushing(
        ctx: Context, rd: RequestData, library_id: str | None
) -> dict[int, dict[str, Any]]:
    """
    Returns a lightweight JSON map containing only `last_modified` and `identifiers`.

    Query parameters: ?ids=all    or a csv list of book ids
    """
    db = get_db(ctx, rd, library_id)
    with db.safe_read_lock:
        ids = rd.query.get('ids')
        if ids is None or ids == 'all':
            ids = db.all_book_ids()
        else:
            ids = ids.split(',')
            try:
                ids = {int(x) for x in ids}
            except Exception:
                raise HTTPNotFound('ids must a comma separated list of integers')

        res: dict[int, dict[str, Any]] = {}

        for book_id in ids:
            # Paranoia
            if not db.has_id(book_id):
                continue

            last_modified = db.field_for('last_modified', book_id)
            identifiers = db.field_for('identifiers', book_id)

            res[book_id] = {
                'last_modified': datetime_to_string(last_modified),
                'identifiers': identifiers or {}
            }

        return res

@endpoint('/nevertoomanybooks/add-book/{library_id=None}',
          needs_db_write=True,
          postprocess=json,
          methods={'POST'},
          cache_control='no-cache')
def add_book(ctx: Context, rd: RequestData, library_id: str | None):
    """
    Add a book to Calibre without a file/format.

    An alternative to the endpoint in `cdb.py`:
        `/cdb/add-book/{job_id}/{add_duplicates}/{filename}/{library_id=None}`

    All the usual `Metadata` fields can be set and in addition `last_modified` can be overwritten.
    Custom fields can be passed in.
    Cover data is optional.

    Flags:
    `add_duplicates`: boolean; whether duplicates are allowed or not

    Other:
    `ntmb_book_id`: our book id, will be passed back in results/errors.
    """
    db: Cache = get_db(ctx, rd, library_id)
    if ctx.restriction_for(rd, db):
        raise HTTPForbidden(
            'Cannot use the add book interface with a user who has per library restrictions')

    payload = _parse_json_body(rd)

    # to be passed back in error/result
    ntmb_book_id = opt_int(payload, 'ntmb_book_id')

    # See com/hardbacknutter/nevertoomanybooks/sync/calibre/coders/BookCoder.java#encode

    # CalibreBookJsonKey.TITLE
    title = opt_non_empty_str(payload, 'title')
    if not title:
        return {'error': {'msg': 'Missing required field: title',
                          'ntmb_book_id': ntmb_book_id}}

    # CalibreBookJsonKey.AUTHOR_ARRAY
    authors = opt_str_list(payload, 'authors') or ['Unknown']

    mi = Metadata(title, authors)

    # CalibreBookJsonKey.LANGUAGES_ARRAY
    languages = opt_str_list(payload, 'languages')
    if languages:
        mi.languages = languages

    # CalibreBookJsonKey.PUBLISHER
    publisher = opt_non_empty_str(payload, 'publisher')
    if publisher:
        mi.publisher = publisher

    # CalibreBookJsonKey.PUBLICATION_DATE
    pubdate = opt_iso_datetime(payload, 'pubdate')
    if pubdate is not None:
        mi.pubdate = pubdate

    # CalibreBookJsonKey.IDENTIFIERS
    # Includes the ISBN
    identifiers = opt_str_dict(payload, 'identifiers')
    if identifiers is not None:
        mi.set_identifiers(identifiers)

    # CalibreBookJsonKey.TAGS_ARRAY
    tags = opt_str_list(payload, 'tags')
    if tags:
        mi.tags = tags

    # CalibreBookJsonKey.SERIES
    series = opt_non_empty_str(payload, 'series')
    if series:
        mi.series = series
    # CalibreBookJsonKey.SERIES_INDEX
    series_index = opt_float(payload, 'series_index', min_val=0.0)
    if series_index is not None:
        mi.series_index = series_index

    # CalibreBookJsonKey.COMMENTS
    comments = opt_non_empty_str(payload, 'comments')
    if comments:
        mi.comments = comments

    # CalibreBookJsonKey.PAGES
    pages_val = opt_int(payload, 'pages', min_val=1, allow_string=True)
    if pages_val is not None:
        mi.pages = pages_val

    # CalibreBookJsonKey.RATING
    rating_val = opt_int(payload, 'rating', min_val=1, max_val=10)
    if rating_val is not None:
        mi.rating = float(rating_val)

    # CalibreBookJsonKey.COVER
    cover_data = opt_cover_data(payload, 'cover')
    if cover_data is not None:
        mi.cover_data = cover_data

    # ctx.log('NTMB mi object:\n' + _format_mi_for_log(mi))

    add_duplicates = get_boolean(payload, 'add_duplicates', False)

    # Passing {} for formats creates the book record without attached files
    ids, duplicates = db.add_books([(mi, {})], add_duplicates=add_duplicates)

    # Process the fields we could not add to the Metadata
    if ids:
        _set_custom_fields(db, payload, ids)

        # CalibreBookJsonKey.LAST_MODIFIED.
        client_last_modified = opt_iso_datetime(payload, 'last_modified')
        if client_last_modified is not None:
            _ = db.set_field('last_modified', {book_id: client_last_modified for book_id in ids})

    added_books = [
        {
            'id': book_id,
            'uuid': db.field_for('uuid', book_id),
            'ntmb_book_id': ntmb_book_id,
        }
        for book_id in ids
    ]

    duplicate_items = [
        {
            'ntmb_book_id': ntmb_book_id,
        }
        for _dup_mi, _fmt_map in duplicates
    ]

    return {
        'library_id': library_id,
        'added': added_books,
        'duplicates': duplicate_items,
    }


def _parse_json_body(
        rd: RequestData
) -> dict[str, Any]:
    raw = rd.request_body_file.read()
    if not raw:
        return {}

    data = json.loads(raw.decode('utf-8'))
    if isinstance(data, dict):
        return {str(k): v for k, v in data.items()}
    return {}


def _set_custom_fields(db: Cache, payload: dict[str, Any], ids: list[int]):

    # NEWTHINGS: Calibre adding a custom field

    # DBKey.BOOK.READ__BOOL
    read_flag = opt_boolean(payload, '#read', None)
    if read_flag is not None and _has_custom_column(db, '#read', 'bool'):
        _ = db.set_field('#read', {book_id: read_flag for book_id in ids})

    # DBKey.BOOK.READ_START__DATE
    read_start = opt_iso_datetime(payload, '#read_start')
    if read_start is not None and _has_custom_column(db, '#read_start', 'datetime'):
        _ = db.set_field('#read_start', {book_id: read_start for book_id in ids})

    # DBKey.BOOK.READ_END__DATE
    read_end = opt_iso_datetime(payload, '#read_end')
    if read_end is not None and _has_custom_column(db, '#read_end', 'datetime'):
        _ = db.set_field('#read_end', {book_id: read_end for book_id in ids})

    # DBKey.BOOK.PERSONAL_NOTES
    notes = opt_non_empty_str(payload, '#notes')
    if notes is not None and _has_custom_column(db, '#notes', 'comments'):
        _ = db.set_field('#notes', {book_id: notes for book_id in ids})


def _has_custom_column(db: Cache, col_name: str, datatype: str) -> bool:
    """
    Return True if the custom column `#col_name` exists with the given `datatype`.
    """
    key = col_name.strip()
    expected_type = datatype.strip()
    if not key or not expected_type:
        return False

    meta = db.field_metadata.custom_field_metadata().get(key)
    if meta is None:
        return False

    return meta.get('datatype') == expected_type

# def _format_mi_for_log(mi) -> str:
#     debug_mi = dict(vars(mi))
#     cover_data = debug_mi.get('cover_data')
#     if isinstance(cover_data, tuple) and len(cover_data) >= 2:
#         fmt, raw_bytes = cover_data[0], cover_data[1]
#         if isinstance(raw_bytes, (bytes, bytearray)):
#             debug_mi['cover_data'] = (fmt, raw_bytes[:8])
#     return pprint.pformat(debug_mi, indent=2, width=100)
