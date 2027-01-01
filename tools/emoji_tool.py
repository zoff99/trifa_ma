#! /usr/bin/env python3
#
# Makes the list of emojis and the pictures of the emojis for the emoji picker.
#
# It reads the "emoji-datasource-google" package (the Noto emoji pictures of Google, made
# ready by the emoji-data project) and writes:
#
#   <outdir>/emoji_list.txt    all emojis, and where the picture of each one is
#   <outdir>/sheet_<N>.png     the pictures. one file is one column of the big picture
#
# The app reads these files in TrifaEmojiProvider.java and TrifaEmoji.java
#
# Normally you do not run this file yourself, use tools/update_emojis.sh
#
# Usage:
#   emoji_tool.py build <package-dir> <outdir>    package-dir is the unpacked package
#   emoji_tool.py download <version> <tgz-file>   version is e.g. 16.0.0 or "latest"
#   emoji_tool.py info <outdir>                   show what is in the repo now

import hashlib
import base64
import io
import json
import os
import sys
import urllib.request

PACKAGE_NAME = "emoji-datasource-google"
REGISTRY_URL = "https://registry.npmjs.org/" + PACKAGE_NAME + "/"

# one emoji in the big picture is 64x64 pixels, with an empty border of 1 pixel around it.
# HINT: TrifaEmoji.java needs the same 2 numbers
EMOJI_SIZE = 64
CELL_SIZE = 66

# the tabs of the emoji picker, in this order. on the right is how the data calls them.
# HINT: TrifaEmojiProvider.java needs the same names
CATEGORIES = [
    ("smileysandpeople", ["Smileys & Emotion", "People & Body"]),
    ("animalsandnature", ["Animals & Nature"]),
    ("foodanddrink", ["Food & Drink"]),
    ("activities", ["Activities"]),
    ("travelandplaces", ["Travel & Places"]),
    ("objects", ["Objects"]),
    ("symbols", ["Symbols"]),
    ("flags", ["Flags"]),
]
# these are only the 5 skin colors, they are not emojis for the picker
IGNORED_CATEGORIES = ["Component"]

# the star is sometimes sent with an extra invisible character (FE0F), the app must know both
STAR = "2B50"
STAR_VARIANT = "2B50-FE0F"

# if there are fewer emojis than this then something is wrong with the data
MIN_EMOJIS = 3000

LIST_NAME = "emoji_list.txt"
SHEET_NAME = "sheet_%d.png"


def fail(text):
    print("ERROR: " + text)
    sys.exit(1)


def download(version, tgz_file):
    try:
        with urllib.request.urlopen(REGISTRY_URL + version, timeout=60) as response:
            info = json.load(response)
        url = info["dist"]["tarball"]
        wanted_hash = info["dist"]["integrity"]
        print("version:  " + info["version"])
        print("download: " + url + " (about 75 MB)")
        urllib.request.urlretrieve(url, tgz_file)
    except Exception as e:
        fail("could not download " + PACKAGE_NAME + " " + version + ": " + str(e))

    # the registry tells us the checksum of the file, like "sha512-<base64>"
    if not wanted_hash.startswith("sha512-"):
        fail("unknown checksum type: " + wanted_hash[:10])
    sha512 = hashlib.sha512()
    with open(tgz_file, "rb") as f:
        for part in iter(lambda: f.read(1024 * 1024), b""):
            sha512.update(part)
    if base64.b64encode(sha512.digest()).decode() != wanted_hash[len("sha512-"):]:
        fail("the downloaded file is broken (wrong checksum)")
    print("checksum: ok")


def check_codepoints(codepoints):
    # like "1F44D" or "1F44B-1F3FB"
    for part in codepoints.split("-"):
        number = int(part, 16)
        if number < 1 or number > 0x10FFFF:
            fail("bad emoji in the data: " + codepoints)


def variants_of(emoji):
    if emoji["unified"] == STAR:
        return [(STAR_VARIANT, emoji["sheet_x"], emoji["sheet_y"])]
    variants = []
    for variant in (emoji.get("skin_variations") or {}).values():
        if variant.get("has_img_google"):
            variants.append((variant["unified"], variant["sheet_x"], variant["sheet_y"]))
    return variants


def make_list(emojis, version):
    """Returns the lines of emoji_list.txt and the number of rows that each column needs."""
    newest = max(float(emoji["added_in"]) for emoji in emojis)
    lines = [
        "# The emojis of the emoji picker. Made by tools/update_emojis.sh, do not change it by hand.",
        "# source: " + PACKAGE_NAME + " " + version + " (up to Emoji " + str(newest) + ")",
        "#",
        "# C <name of the tab>",
        "# E <emoji> <column> <row> <short names>     an emoji. column and row say where its picture is",
        "# V <emoji> <column> <row>                   the same emoji as the E line above, in another skin color",
    ]
    rows_of_column = {}
    count = 0
    known = [name for _, names in CATEGORIES for name in names] + IGNORED_CATEGORIES
    for emoji in emojis:
        if emoji["category"] not in known:
            fail("the data has a new category: " + emoji["category"] + " (add it to CATEGORIES)")

    for tab, names in CATEGORIES:
        lines.append("C " + tab)
        in_tab = []
        # HINT: sorted() keeps the order of emojis with the same number
        for name in names:
            in_tab += sorted([e for e in emojis if e["category"] == name], key=lambda e: e["sort_order"])
        for emoji in in_tab:
            if not emoji.get("has_img_google"):
                continue
            short_names = ",".join(emoji.get("short_names") or [])
            entries = [("E", emoji["unified"], emoji["sheet_x"], emoji["sheet_y"], " " + short_names)]
            for codepoints, x, y in variants_of(emoji):
                entries.append(("V", codepoints, x, y, ""))
            for kind, codepoints, x, y, rest in entries:
                check_codepoints(codepoints)
                if not rest.isascii() or " " in rest.strip():
                    fail("bad short name in the data: " + codepoints)
                lines.append("%s %s %d %d%s" % (kind, codepoints, x, y, rest.rstrip()))
                rows_of_column[x] = max(rows_of_column.get(x, 0), y + 1)
                count += 1

    if count < MIN_EMOJIS:
        fail("only %d emojis in the data, that can not be right" % count)
    print("emojis:   %d (up to Emoji %s)" % (count, newest))
    return lines, rows_of_column


def save_png(picture, name):
    # Pillow packs a PNG file with the zlib of the operating system, so the same picture can be
    # a different file on another computer. then git shows a change where nothing has changed.
    # zopfli has its own code for the packing, the file is the same everywhere (and smaller).
    import zopfli.png

    packed_by_pillow = io.BytesIO()
    picture.save(packed_by_pillow, format="PNG")
    with open(name, "wb") as f:
        f.write(zopfli.png.optimize(packed_by_pillow.getvalue()))


def make_sheets(sheet_file, rows_of_column, outdir):
    # Pillow cuts the big picture, imagequant reduces it to 256 colors per file
    from PIL import Image
    import imagequant

    Image.MAX_IMAGE_PIXELS = None
    sheet = Image.open(sheet_file).convert("RGBA")
    columns = max(rows_of_column) + 1
    if sheet.size[0] < columns * CELL_SIZE:
        fail("the big picture is too small for the emojis in the list")
    if sheet.size[0] % CELL_SIZE != 0:
        fail("the big picture does not have emojis of %d pixels" % EMOJI_SIZE)

    total = 0
    for column in range(columns):
        rows = rows_of_column.get(column, 1)
        if sheet.size[1] < rows * CELL_SIZE:
            fail("the big picture is too small for the emojis in the list")
        part = sheet.crop((column * CELL_SIZE, 0, (column + 1) * CELL_SIZE, rows * CELL_SIZE))
        small = imagequant.quantize_pil_image(part, dithering_level=1.0, max_colors=256)
        name = os.path.join(outdir, SHEET_NAME % column)
        save_png(small, name)
        total += os.path.getsize(name)
    print("pictures: %d files, %d kB" % (columns, total // 1024))


def build(package_dir, outdir):
    with open(os.path.join(package_dir, "package.json"), encoding="utf-8") as f:
        package = json.load(f)
    if package.get("name") != PACKAGE_NAME:
        fail("this is not " + PACKAGE_NAME)
    with open(os.path.join(package_dir, "emoji.json"), encoding="utf-8") as f:
        emojis = json.load(f)

    lines, rows_of_column = make_list(emojis, package["version"])
    os.makedirs(outdir, exist_ok=True)
    make_sheets(os.path.join(package_dir, "img", "google", "sheets-clean", "%d.png" % EMOJI_SIZE),
                rows_of_column, outdir)
    with open(os.path.join(outdir, LIST_NAME), "w", encoding="ascii", newline="\n") as f:
        f.write("\n".join(lines) + "\n")


def info(outdir):
    list_file = os.path.join(outdir, LIST_NAME)
    if not os.path.isfile(list_file):
        print("no emojis yet in " + outdir)
        return
    with open(list_file, encoding="ascii") as f:
        lines = f.read().split("\n")
    count = len([line for line in lines if line.startswith("E ") or line.startswith("V ")])
    sheets = [name for name in os.listdir(outdir) if name.startswith("sheet_") and name.endswith(".png")]
    size = sum(os.path.getsize(os.path.join(outdir, name)) for name in sheets)
    print(lines[1].lstrip("# "))
    print("emojis:   %d" % count)
    print("pictures: %d files, %d kB" % (len(sheets), size // 1024))


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "build":
        build(sys.argv[2], sys.argv[3])
    elif len(sys.argv) == 4 and sys.argv[1] == "download":
        download(sys.argv[2], sys.argv[3])
    elif len(sys.argv) == 3 and sys.argv[1] == "info":
        info(sys.argv[2])
    else:
        print("usage: emoji_tool.py build <package-dir> <outdir>")
        print("       emoji_tool.py download <version> <tgz-file>")
        print("       emoji_tool.py info <outdir>")
        sys.exit(1)
