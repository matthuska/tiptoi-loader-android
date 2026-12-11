"""Fetch all tiptoi books from the German National Library (DNB) catalogue.

Uses the public SRU interface (metadata is CC0) with the query `woe=tiptoi or woe=Hörstift`
(either word anywhere in the record; some tiptoi books only mention the "Hörstift") and writes one TSV row per ISBN:

    article  ean  year  title  series  keywords

(for books the EAN is the ISBN-13)

Ravensburger ISBNs are 978-3-473-AAAAA-C and Ravensburger EANs (games, puzzles)
are 400555-6-AAAAA-C. In both, AAAAA is the article number, which is also the key
for cover images:
https://ravensburger.cloud/images/produktseiten/520x445/<article>.webp

Usage: python3 dnb_tiptoi.py > fixtures/dnb_tiptoi.tsv
"""

from __future__ import annotations

import re
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

SRU = "https://services.dnb.de/sru/dnb"
QUERY = "woe=tiptoi or woe=Hörstift"
PAGE = 100
NS = {"m": "http://www.loc.gov/MARC21/slim"}


def fetch(start: int) -> ET.Element:
    params = {
        "version": "1.1",
        "operation": "searchRetrieve",
        "query": QUERY,
        "recordSchema": "MARC21-xml",
        "maximumRecords": str(PAGE),
        "startRecord": str(start),
    }
    url = SRU + "?" + urllib.parse.urlencode(params)
    with urllib.request.urlopen(url, timeout=60) as resp:
        return ET.fromstring(resp.read())


def subfields(rec: ET.Element, tag: str, code: str) -> list[str]:
    out = []
    for df in rec.findall(f".//m:datafield[@tag='{tag}']", NS):
        for sf in df.findall(f"m:subfield[@code='{code}']", NS):
            if sf.text:
                out.append(sf.text.strip())
    return out


def clean(text: str) -> str:
    # MARC non-sorting markers (U+0098/U+009C) and tabs/newlines
    text = text.replace("\x98", "").replace("\x9c", "")
    return re.sub(r"\s+", " ", text).strip()


def main() -> None:
    first = fetch(1)
    total = int(first.findtext(".//{*}numberOfRecords") or 0)
    print(f"{total} records", file=sys.stderr)
    print("article\tean\tyear\ttitle\tseries\tkeywords")
    seen = set()
    page, start = first, 1
    while True:
        for rec in page.iter("{http://www.loc.gov/MARC21/slim}record"):
            codes = subfields(rec, "020", "a") + subfields(rec, "024", "a")
            isbns = [c for c in codes if re.fullmatch(r"(978347|400555)\d{7}", c)]
            if not isbns:
                continue  # not Ravensburger (other publishers, displays, ...)
            isbn = isbns[0]
            if isbn in seen:
                continue
            seen.add(isbn)
            title = " : ".join(subfields(rec, "245", "a")[:1] + subfields(rec, "245", "b")[:1])
            year = next(iter(re.findall(r"\d{4}", " ".join(subfields(rec, "264", "c")))), "")
            series = "; ".join(subfields(rec, "490", "a"))
            keywords = "; ".join(k for k in subfields(rec, "653", "a") if "tiptoi" in k.lower())
            print("\t".join(clean(x) for x in [isbn[7:12], isbn, year, title, series, keywords]))
        start += PAGE
        if start > total:
            break
        time.sleep(2)  # be gentle
        page = fetch(start)


if __name__ == "__main__":
    main()
