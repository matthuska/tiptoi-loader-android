"""Parse the tiptoi catalogue CSV served by the Ravensburger CDN.

Written from scratch for this repo (no code taken from tt-wizard-core).

File layout as observed on 2026-12-09 (see docs/findings.md):

    line 1: header for the firmware record
    line 2: firmware record (CSV file version, firmware version, checksum, URL)
    line 3: header for the item records: Items._id,Items._version,Items._url,Items._fileName
    line 4+: one item per line: product id, version, download URL, file name (no .gme)
    last:   a trailer line '"",,,Ravensburger'

ISO-8859-1, LF line endings, plain comma separation, no quoting.
"""

from __future__ import annotations

import pathlib
import sys
import urllib.request
from dataclasses import dataclass

CATALOGUE_URL = "https://cdn.ravensburger.de/db/tiptoi.csv"
USER_AGENT = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"
)
ITEMS_HEADER = "Items._id,Items._version,Items._url,Items._fileName"


@dataclass(frozen=True)
class Item:
    product_id: int
    version: str  # "YYYYMMDD" for books
    url: str
    file_name: str  # without the .gme extension

    @property
    def is_gme(self) -> bool:
        return self.url.lower().endswith(".gme")


@dataclass(frozen=True)
class Catalogue:
    csv_version: str
    firmware_version: str
    items: list[Item]


def parse(text: str) -> Catalogue:
    lines = [line for line in text.splitlines() if line.strip()]
    firmware = lines[1].split(",")
    if lines[2] != ITEMS_HEADER:
        raise ValueError(f"unexpected items header: {lines[2]!r}")
    items = []
    for line in lines[3:]:
        cols = line.split(",")
        if len(cols) != 4:
            raise ValueError(f"expected 4 columns, got {len(cols)}: {line!r}")
        pid, version, url, name = cols
        if not pid.isdigit():
            continue  # trailer line '"",,,Ravensburger'
        items.append(Item(int(pid), version, url, name))
    return Catalogue(firmware[0], firmware[1], items)


def fetch(url: str = CATALOGUE_URL) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read().decode("iso-8859-1")


if __name__ == "__main__":
    # tiptoi_catalogue.py              fetch the live catalogue and summarise it
    # tiptoi_catalogue.py FILE         summarise a saved copy
    # tiptoi_catalogue.py --save FILE  fetch the live catalogue, save it to FILE, summarise it
    if len(sys.argv) > 2 and sys.argv[1] == "--save":
        text = fetch()
        pathlib.Path(sys.argv[2]).parent.mkdir(parents=True, exist_ok=True)
        pathlib.Path(sys.argv[2]).write_bytes(text.encode("iso-8859-1"))
    elif len(sys.argv) > 1:
        text = open(sys.argv[1], encoding="iso-8859-1").read()
    else:
        text = fetch()
    cat = parse(text)
    books = [i for i in cat.items if i.is_gme]
    print(f"CSV version {cat.csv_version}, firmware {cat.firmware_version}")
    print(f"{len(cat.items)} items, {len(books)} .gme books")
