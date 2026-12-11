"""Check every catalogue entry against the header of its .gme file.

Fetches only the first 512 bytes of each file (HTTP Range request) and the
Content-Length, then compares the header's product id and date with the
catalogue's id and version columns. Writes a TSV report to stdout.

Usage: python3 check_catalogue_headers.py cache/tiptoi.csv > report.tsv
"""

from __future__ import annotations

import sys
import time
import urllib.request

import gme_header
import tiptoi_catalogue


def fetch_header(url: str) -> tuple[bytes, int | None]:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": tiptoi_catalogue.USER_AGENT,
            "Range": f"bytes=0-{gme_header.HEADER_SIZE - 1}",
        },
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = resp.read(gme_header.HEADER_SIZE)
        # "Content-Range: bytes 0-511/18936068" gives the full size
        total = resp.headers.get("Content-Range", "").rpartition("/")[2]
        return data, int(total) if total.isdigit() else None


def main() -> None:
    text = open(sys.argv[1], encoding="iso-8859-1").read()
    books = [i for i in tiptoi_catalogue.parse(text).items if i.is_gme]
    print("csv_id\tcsv_version\tfile_name\thdr_id\thdr_date\tsize\tid_ok\tdate_ok")
    for item in books:
        try:
            data, size = fetch_header(item.url)
            h = gme_header.parse(data)
            row = [h.product_id, h.date, size, h.product_id == item.product_id, h.date == item.version]
        except Exception as e:  # report and keep going
            row = [f"ERROR {e}", "", "", False, False]
        print("\t".join(str(x) for x in [item.product_id, item.version, item.file_name, *row]), flush=True)
        time.sleep(0.2)  # be gentle with the CDN


if __name__ == "__main__":
    main()
