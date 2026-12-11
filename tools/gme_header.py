"""Read the identifying fields from a GME file header.

Layout (from tttool's GME-Format.md, confirmed on real files):

    0x14  uint32 LE   product id
    0x20  uint8       length n of the comment string
    0x21  n bytes     comment, e.g. "CHOMPTECH DATA FORMAT CopyRight 2009 Ver2.10.0901"
    0x21+n 8 bytes    ASCII date "YYYYMMDD"; matches the catalogue's version column

Usage: python3 gme_header.py FILE.gme [...]
"""

from __future__ import annotations

import struct
import sys
from dataclasses import dataclass

HEADER_SIZE = 512


@dataclass(frozen=True)
class GmeHeader:
    product_id: int
    comment: str
    date: str | None


def parse(header: bytes) -> GmeHeader:
    if len(header) < 0x21:
        raise ValueError("header too short")
    (product_id,) = struct.unpack_from("<I", header, 0x14)
    n = header[0x20]
    comment = header[0x21 : 0x21 + n].decode("ascii", errors="replace")
    raw_date = header[0x21 + n : 0x21 + n + 8]
    date = raw_date.decode("ascii") if len(raw_date) == 8 and raw_date.isdigit() else None
    return GmeHeader(product_id, comment, date)


if __name__ == "__main__":
    for path in sys.argv[1:]:
        with open(path, "rb") as f:
            h = parse(f.read(HEADER_SIZE))
        print(f"{path}: id={h.product_id} date={h.date} comment={h.comment!r}")
