"""Match catalogue entries (product id + file name) to DNB products (article number).

Scores every catalogue entry against every DNB record by weighted token overlap
of the file name with the DNB title, series and keywords, then uses edition
hints to separate white and orange editions of the same title:

- `_RL` in the file name (orange relaunch) prefers newer records
- a plain name whose `_RL` sibling exists prefers older records
- product ids are handed out roughly chronologically, so the expected
  publication year is estimated from confident matches and used as a tie-break

Usage: python3 match_catalogue.py cache/tiptoi.csv fixtures/dnb_tiptoi.tsv > fixtures/id_article.tsv
Prints a summary to stderr.
"""

from __future__ import annotations

import bisect
import csv
import math
import re
import sys
import unicodedata
from collections import Counter
from dataclasses import dataclass

import tiptoi_catalogue

# Abbreviations used in catalogue file names
EXPANSIONS = {
    "www": "wieso weshalb warum",
    "lsw": "lern spiel welt",
    "rl": "",
}
STOPWORDS = set(
    "der die das den dem des ein eine einer und mit von im in am an auf zu zum zur fuer "
    "mein meine meinen ich du wir unser unsere tiptoi ravensburger buch spiel ab jahre "
    "jahren lernsystem spielerische spielerisches das macht wissen lebendig".split()
)


def fold(text: str) -> str:
    text = text.replace("ß", "ss").replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
    text = text.replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue")
    text = unicodedata.normalize("NFKD", text)
    return "".join(c for c in text if not unicodedata.combining(c))


def tokens(text: str, expand: bool = False) -> list[str]:
    text = re.sub(r"([a-z])([A-Z])", r"\1 \2", fold(text))  # split CamelCase
    words = re.findall(r"[a-z0-9]+", text.lower())
    out = []
    for w in words:
        if expand and w in EXPANSIONS:
            out.extend(EXPANSIONS[w].split())
        else:
            out.append(w)
    return [w for w in out if w not in STOPWORDS and len(w) > 1]


@dataclass
class Product:
    article: str
    ean: str
    year: int
    title: str
    text: set[str]


def load_dnb(path: str) -> list[Product]:
    out = []
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            text = set(tokens(" ".join([row["title"], row["series"], row["keywords"]])))
            out.append(Product(row["article"], row["ean"], int(row["year"] or 0), row["title"], text))
    return out


def main() -> None:
    cat = [i for i in tiptoi_catalogue.parse(open(sys.argv[1], encoding="iso-8859-1").read()).items if i.is_gme]
    dnb = load_dnb(sys.argv[2])
    names = {i.file_name for i in cat}

    # idf over DNB texts: rare words count more
    df = Counter(w for p in dnb for w in p.text)
    idf = {w: math.log(len(dnb) / df[w]) for w in df}
    max_idf = math.log(len(dnb))

    def score(item_tokens: list[str], p: Product) -> float:
        # Words that occur in no DNB record get the highest weight: they are
        # distinctive (e.g. "Eiskoenigin"), and a match that lacks them is suspect.
        words = set(item_tokens)
        if not words:
            return 0.0
        total = sum(idf.get(w, max_idf) for w in words)
        hit = sum(idf[w] for w in words if w in p.text)
        return hit / total

    # Pass 1: pure text score
    scored = {}
    for item in cat:
        toks = tokens(item.file_name, expand=True)
        ranked = sorted(((score(toks, p), p) for p in dnb), key=lambda x: -x[0])
        scored[item.file_name] = ranked[:5]

    # Estimate year from product id using clear text matches (score >= 0.9, unique best)
    anchors = sorted(
        (item.product_id, r[0][1].year)
        for item in cat
        if (r := scored[item.file_name])[0][0] >= 0.9 and r[1][0] < r[0][0] - 0.2 and r[0][1].year
    )
    ids = [a for a, _ in anchors]

    def expected_year(pid: int) -> float | None:
        if not anchors:
            return None
        i = bisect.bisect_left(ids, pid)
        near = anchors[max(0, i - 4) : i + 4]
        ys = sorted(y for _, y in near)
        return ys[len(ys) // 2]

    print("product_id\tfile_name\tarticle\tean\tyear\ttitle\tscore\tstatus\talternatives")
    stats = Counter()
    for item in cat:
        ey = expected_year(item.product_id)
        is_rl = item.file_name.endswith("_RL")
        has_rl_sibling = item.file_name + "_RL" in names

        top = scored[item.file_name]
        best_raw = top[0][0]
        # Records that match the text about equally well are different editions
        # (or near-duplicates). Choose between them by edition, then by year.
        tied = [sp for sp in top if sp[0] >= best_raw - 0.1 and sp[1].year]
        if len(tied) > 1 and is_rl:
            tied.sort(key=lambda sp: -sp[1].year)  # orange relaunch: newest
        elif len(tied) > 1 and has_rl_sibling:
            tied.sort(key=lambda sp: sp[1].year)  # white original: oldest
        elif len(tied) > 1 and ey:
            tied.sort(key=lambda sp: abs(sp[1].year - ey))
        ranked = tied + [sp for sp in top if sp not in tied]
        best = ranked[0][1]
        decided_by_edition = len(tied) > 1 and (is_rl or has_rl_sibling) and ranked[0][1].year != ranked[1][1].year
        margin = 1.0 if decided_by_edition else (best_raw - max((sp[0] for sp in top if sp[1] is not best), default=0))
        if best_raw >= 0.8 and margin >= 0.1:
            status = "confident"
        elif best_raw >= 0.5:
            status = "check"
        else:
            status = "none"
        stats[status] += 1
        alts = "; ".join(f"{p.article} {p.year} {p.title[:50]} ({sc:.2f})" for sc, p in ranked[1:3])
        if status == "none":
            print(f"{item.product_id}\t{item.file_name}\t\t\t\t\t{best_raw:.2f}\t{status}\t{best.article} {best.title[:50]}; {alts}")
        else:
            print(
                f"{item.product_id}\t{item.file_name}\t{best.article}\t{best.ean}\t{best.year}\t{best.title}\t{best_raw:.2f}\t{status}\t{alts}"
            )
    print(f"{len(cat)} catalogue entries: {dict(stats)}", file=sys.stderr)


if __name__ == "__main__":
    main()
