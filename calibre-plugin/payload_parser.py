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

import base64
import binascii
from datetime import date, datetime, timezone, tzinfo

# Methods to parse values from a json payload.
#
# There is more code than needed due to paranoia...
# trying to prevent any changes made on the java side to cause trouble here.

from typing import Any


def get_dict_list(
        payload: dict[str, Any],
        field_name: str,
) -> list[dict[str, Any]]:
    """
    Return a list of dict entries from `payload[field_name]`,
     or an empty list if the field is missing or not a list.
    """
    raw = payload.get(field_name)
    if not isinstance(raw, list):
        return []

    result: list[dict[str, Any]] = []
    for item in raw:
        if isinstance(item, dict):
            result.append({str(k): v for k, v in item.items()})
    return result

def opt_non_empty_str(
        payload: dict[str, Any],
        field_name: str
) -> str | None:
    """
    Parse and strip a string. An empty string becomes `None`
    """

    raw = payload.get(field_name)
    if not isinstance(raw, str):
        return None
    cleaned = raw.strip()
    return cleaned if cleaned else None

def opt_str_list(
        payload: dict[str, Any],
        field_name: str
) -> list[str] | None:
    """
    Parse a string or list of strings into a `list`.
    """

    value = payload.get(field_name)
    if isinstance(value, list):
        items = [x.strip() for x in value if isinstance(x, str) and x.strip()]
        return items or None
    if isinstance(value, str) and value.strip():
        return [value.strip()]
    return None

def opt_str_dict(
        payload: dict[str, Any],
        field_name: str,
) -> dict[str, str] |  None:

    raw = payload.get(field_name)
    if not isinstance(raw, dict):
        return None

    return {str(k): str(v) for k, v in raw.items()}

def opt_float(
        payload: dict[str, Any],
        field_name: str,
        *,
        min_val: float | None = None
) -> float | None:
    """
    Parse a float (excluding bool), enforcing optional bounds.
    """

    raw = payload.get(field_name)
    if isinstance(raw, bool):
        return None

    val: float | None = None
    if isinstance(raw, (int, float)):
        val = float(raw)
    elif isinstance(raw, str) and raw.strip():
        try:
            val = float(raw.strip())
        except ValueError:
            return None

    if val is None:
        return None
    if min_val is not None and val < min_val:
        return None
    return val

def opt_int(
        payload: dict[str, Any],
        field_name: str,
        *,
        min_val: int | None = None,
        max_val: int | None = None,
        allow_string: bool = False,
) -> int | None:
    """
    Parse an integer (excluding bool), enforcing optional bounds.
    """

    raw = payload.get(field_name)
    if isinstance(raw, bool):
        return None

    value: int | None = None

    if isinstance(raw, int):
        value = raw
    elif allow_string and isinstance(raw, str):
        text = raw.strip()
        if text:
            try:
                value = int(text)
            except ValueError:
                return None

    if value is None:
        return None
    if min_val is not None and value < min_val:
        return None
    if max_val is not None and value > max_val:
        return None

    return value

def get_boolean(
        payload: dict[str, Any],
        field_name: str,
        default: bool
) -> bool:
    """
    Parse a boolean or stringified boolean, returning `default` if missing or invalid.
    """
    result = opt_boolean(payload, field_name, default)
    return default if result is None else result

def opt_boolean(
        payload: dict[str, Any],
        field_name: str,
        default: bool | None = None
) -> bool | None:
    """
    Parse an optional boolean or stringified boolean, returning `default` if missing or invalid.
    """
    raw = payload.get(field_name)
    if isinstance(raw, bool):
        return raw

    if isinstance(raw, str):
        normalized = raw.strip().lower()
        if normalized in ('true', '1', 'yes'):
            return True
        if normalized in ('false', '0', 'no'):
            return False

    return default

def opt_iso_datetime(
        payload: dict[str, Any],
        field_name: str,
        *,
        default_tz: tzinfo = timezone.utc,
) -> datetime | None:
    """
    Parse an ISO date or datetime string.
    """

    raw = payload.get(field_name)
    if not isinstance(raw, str):
        return None

    value = raw.strip()
    if not value:
        return None

    try:
        # YYYY-MM-DD
        if len(value) == 10:
            d = date.fromisoformat(value)
            return datetime(d.year, d.month, d.day, tzinfo=default_tz)

        # with trailing timestamp
        dt = datetime.fromisoformat(value)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=default_tz)
        return dt
    except ValueError:
        return None

def opt_cover_data(
        payload: dict[str, Any],
        field_name: str = 'cover'
) -> tuple[str | None, bytes] | None:
    """
    Parse a base64 encoded image into a tuple with the image format and `bytes` image data.
    """

    raw = payload.get(field_name)
    if not isinstance(raw, str):
        return None

    data_str = raw.strip()
    if not data_str:
        return None

    # Handle optional data URI prefix if ever sent, e.g. "data:image/jpeg;base64,..."
    if data_str.startswith('data:') and ';base64,' in data_str:
        data_str = data_str.split(';base64,', 1)[1]
    # transform the java generated lines
    compact_b64 = ''.join(data_str.split())
    try:
        img_bytes = base64.b64decode(compact_b64, validate=True)
    except (ValueError, binascii.Error):
        return None

    if not img_bytes:
        return None

    # Sniff format from magic bytes; None: let Calibre handle detection
    # Taken from some example...
    fmt: str | None = None
    if img_bytes.startswith(b'\xff\xd8\xff'):
        fmt = 'jpeg'
    elif img_bytes.startswith(b'\x89PNG\r\n\x1a\n'):
        fmt = 'png'
    elif img_bytes.startswith((b'GIF87a', b'GIF89a')):
        fmt = 'gif'
    elif img_bytes.startswith(b'RIFF') and img_bytes[8:12] == b'WEBP':
        fmt = 'webp'

    return fmt, img_bytes
