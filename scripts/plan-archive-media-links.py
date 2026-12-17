#!/usr/bin/env python3
"""Read a JSON export of archive rows and print proposed image/video links.

Input is an array of objects with id, media_type and description. The first
X status URL is the parent, matching the archive upload convention. Review
the JSON before using --execute with --sql-output to write an idempotent
SQL draft for that export. This script never connects to a database.
"""

import argparse
from collections import defaultdict
import itertools
import json
from pathlib import Path
import re


STATUS_URL = re.compile(
    r"https?://(?:www\.)?(?:x\.com|twitter\.com)/(?:[a-z0-9_]+/status|i/web/status)/"
    r"([0-9]{1,20})(?=[/?#\s)\"<>.,!;\]]|$)",
    re.IGNORECASE | re.ASCII,
)


def plan(rows):
    by_post = defaultdict(lambda: {"IMAGE": set(), "VIDEO": set()})
    seen = set()
    unresolved = []
    for row in rows:
        card_id = row["id"]
        if type(card_id) is not int or not 0 < card_id < 2**63 or card_id in seen:
            raise ValueError(f"Invalid or duplicate archive id: {card_id}")
        seen.add(card_id)
        kind = row["media_type"]
        if kind not in ("IMAGE", "VIDEO"):
            continue
        match = STATUS_URL.search(row["description"] or "")
        parent = match.group(1).lstrip("0") if match else ""
        if parent:
            by_post[parent][kind].add(card_id)
        else:
            unresolved.append(card_id)

    candidates = []
    for parent, groups in sorted(by_post.items()):
        for photo, video in itertools.product(sorted(groups["IMAGE"]), sorted(groups["VIDEO"])):
            candidates.append({"xPostId": parent, "photoId": photo, "videoId": video})
    return {"candidates": candidates, "unresolvedIds": sorted(unresolved)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path)
    parser.add_argument("--execute", action="store_true", help="write SQL for manual review")
    parser.add_argument("--sql-output", type=Path)
    args = parser.parse_args()
    if args.execute != bool(args.sql_output):
        parser.error("--execute and --sql-output are required together")
    report = plan(json.loads(args.export.read_text(encoding="utf-8")))
    if args.execute:
        with args.sql_output.open("x", encoding="utf-8") as output:
            output.write("-- Draft for a disposable database. Review against the export before applying.\n")
            output.write("START TRANSACTION;\n")
            for candidate in report["candidates"]:
                lower, higher = sorted((candidate["photoId"], candidate["videoId"]))
                parent = candidate["xPostId"]
                output.write(
                    "INSERT INTO archive_media_link (lower_archive_id, higher_archive_id, x_post_id) "
                    f"VALUES ({lower}, {higher}, '{parent}') ON DUPLICATE KEY UPDATE x_post_id = x_post_id;\n"
                )
            output.write("COMMIT;\n")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
