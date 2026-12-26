#!/usr/bin/env python3
"""Sort a messy music folder into  <new folder>/<Genre>/<Artist>/<Title>.<ext>

Your original files are never moved, changed or deleted.

  python3 organise.py /srv/music /srv/music-sorted            # preview only, writes plan.csv
  python3 organise.py /srv/music /srv/music-sorted --apply    # make the sorted copy

Genre and artist come from plan.csv if you edit it and pass it back with --plan plan.csv.
--hardlink makes links instead of copies (no extra disk space, same drive only).
Needs ffprobe:  sudo apt install ffmpeg
"""
import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

AUDIO = {".mp3", ".flac", ".m4a", ".ogg", ".opus", ".wav", ".aac", ".wma", ".aif", ".aiff"}
BRACKET_JUNK = re.compile(
    r"\s*[(\[{]\s*(official\s+(music\s+|lyrics?\s+|hd\s+)?(video|audio|visuali[sz]er)|"
    r"lyrics?(\s+video)?|music\s+video|audio|hd|hq|4k|\d{2,3}\s?kbps)\s*[)\]}]", re.I)
SITE_PREFIX = re.compile(r"^\s*(y2mate(\.com)?|yt1s(\.com)?|snaptube|spotifydown(\.com)?)\s*[-_]\s*", re.I)
BITRATE_SUFFIX = re.compile(r"[\s_-]+\d{2,3}\s?kbps\s*$", re.I)
TRACK_NUMBER = re.compile(r"^\s*\d{1,3}(\s*[.)_]\s*|\s+-\s+)")


def clean(text):
    out = BITRATE_SUFFIX.sub("", BRACKET_JUNK.sub("", SITE_PREFIX.sub("", text)))
    if " " not in out:
        out = out.replace("_", " ")
    return out.strip() or text.strip()


def safe(name):
    """A name that is valid as a folder or file name."""
    name = re.sub(r'[\\/:*?"<>|\x00-\x1f]+', " ", name)
    name = re.sub(r"\s+", " ", name).strip(" .")
    # Linux limits names to 255 bytes; leave room for " (2)" and the extension.
    return name.encode()[:180].decode(errors="ignore").strip() or "Unknown"


def read_tags(path):
    result = subprocess.run(
        ["ffprobe", "-v", "quiet", "-print_format", "json", "-show_format", "-show_streams", str(path)],
        capture_output=True, text=True, errors="replace")
    try:
        data = json.loads(result.stdout or "{}")
    except json.JSONDecodeError:
        data = {}
    tags = {}
    # Ogg and Opus keep tags on the stream, everything else on the container.
    for source in [s.get("tags", {}) for s in data.get("streams", [])] + [data.get("format", {}).get("tags", {})]:
        tags.update({k.lower(): v.strip() for k, v in source.items() if v.strip()})
    return tags, int(data.get("format", {}).get("bit_rate") or 0)


def describe(path, root):
    tags, bitrate = read_tags(path)
    stem = TRACK_NUMBER.sub("", clean(path.stem))
    from_name = stem.split(" - ", 1) if " - " in stem else None
    folders = path.relative_to(root).parts[:-1]
    artist = tags.get("artist") or tags.get("album_artist")
    title = tags.get("title")
    if not artist and from_name:
        artist = from_name[0]
        title = title or from_name[1]
    genre = tags.get("genre", "")
    genre = re.split(r"[;/,]", genre)[0].strip()
    # An existing Genre/Artist/Song layout is better than nothing.
    if len(folders) >= 2:
        genre = genre or folders[-2]
        artist = artist or folders[-1]
    return {
        "source": str(path),
        "genre": genre.title() if genre.islower() else (genre or "Unsorted"),
        "artist": re.split(r";| feat\.? | ft\.? ", artist or "Unknown Artist", flags=re.I)[0].strip(),
        "title": clean(title or stem),
        "bitrate": bitrate,
    }


def build_plan(rows, dest):
    """Adds a target to each row. Of two copies of one song, the higher bitrate wins."""
    taken = {}
    for row in sorted(rows, key=lambda r: -int(r["bitrate"])):
        folder = dest / safe(row["genre"]) / safe(row["artist"])
        key = (safe(row["artist"]).lower(), safe(row["title"]).lower())
        if key in taken:
            row["target"] = ""
            row["note"] = "duplicate of " + taken[key]
            continue
        taken[key] = row["source"]
        row["target"] = str(folder / (safe(row["title"]) + Path(row["source"]).suffix.lower()))
        row["note"] = ""
    return sorted(rows, key=lambda r: (r["genre"].lower(), r["artist"].lower(), r["title"].lower()))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("source", type=Path)
    parser.add_argument("dest", type=Path)
    parser.add_argument("--apply", action="store_true", help="create the sorted folder")
    parser.add_argument("--hardlink", action="store_true", help="link instead of copying")
    parser.add_argument("--plan", type=Path, help="use your edited plan.csv")
    args = parser.parse_args()

    source, dest = args.source.resolve(), args.dest.resolve()
    if not source.is_dir():
        sys.exit(f"{source} is not a folder")
    if dest == source or source in dest.parents or dest in source.parents:
        sys.exit("The new folder must be separate from your music folder (not inside it or around it).")

    if args.plan:
        with args.plan.open(newline="", encoding="utf-8-sig") as f:
            rows = list(csv.DictReader(f))
    else:
        if not shutil.which("ffprobe"):
            sys.exit("ffprobe is missing. Run: sudo apt install ffmpeg")
        files = sorted(p for p in source.rglob("*") if p.is_file() and p.suffix.lower() in AUDIO)
        rows = [describe(p, source) for p in files]
    rows = build_plan(rows, dest)

    if not args.plan:
        with open("plan.csv", "w", newline="", encoding="utf-8") as f:
            writer = csv.DictWriter(f, ["genre", "artist", "title", "source", "target", "note", "bitrate"])
            writer.writeheader()
            writer.writerows(rows)

    wanted = [r for r in rows if r["target"]]
    unsorted = sum(r["genre"] == "Unsorted" for r in wanted)
    print(f"{len(rows)} files: {len(wanted)} to keep, {len(rows) - len(wanted)} duplicates, {unsorted} with no genre.")

    if not args.apply:
        print("Preview only. Check plan.csv, then run again with --apply (add --plan plan.csv if you edited it).")
        return

    done = skipped = 0
    for row in wanted:
        src, target = Path(row["source"]), Path(row["target"])
        if target.exists():
            skipped += 1
            continue
        target.parent.mkdir(parents=True, exist_ok=True)
        if args.hardlink:
            os.link(src, target)
        else:
            shutil.copy2(src, target)
        lyrics = src.with_suffix(".lrc")
        if lyrics.exists():
            shutil.copy2(lyrics, target.with_suffix(".lrc"))
        done += 1
    print(f"Done: {done} added, {skipped} already there. Originals untouched.")


if __name__ == "__main__":
    main()
