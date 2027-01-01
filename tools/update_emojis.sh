#! /bin/sh
#
# update the emojis of the emoji picker (the list of emojis and their pictures) in
#   android-refimpl-app/app/src/main/assets/emoji/
#
#   emoji_list.txt   <- all emojis of the newest emoji-datasource-google package
#   sheet_<N>.png    <- the pictures of these emojis (Noto emoji of Google, 64x64 pixels)
#
# the emoji picker library itself (com.vanniktech:emoji) is not changed by this.
#
# usage:
#   tools/update_emojis.sh
#
# needs: python3, tar, Pillow, imagequant and zopfli (pip install pillow imagequant zopfli)
# or run it in docker, then nothing needs to be installed:  tools/update_emojis_docker.sh
#
# optional environment variables:
#   EMOJI_DATA_VERSION   version of emoji-datasource-google (default: latest), e.g. 16.0.0
#   EMOJI_DATA_TGZ       use this already downloaded package file, do not download
#   PYTHON               python interpreter (default: python3)

set -e

_HOME2_=$(dirname "$0")
_HOME_=$(cd "$_HOME2_";pwd)
basedir=$(cd "$_HOME_""/../";pwd)
emojidir="$basedir""/android-refimpl-app/app/src/main/assets/emoji"
tool="$_HOME_""/emoji_tool.py"

PYTHON="${PYTHON:-python3}"
EMOJI_DATA_VERSION="${EMOJI_DATA_VERSION:-latest}"

if [ "$#" != "0" ]; then
    echo "usage: $0"
    exit 1
fi

"$PYTHON" -c 'import PIL, imagequant, zopfli.png' 2>/dev/null || {
    echo "ERROR: Pillow, imagequant or zopfli is missing, install them with: pip install pillow imagequant zopfli"
    exit 1
}

tmpdir=$(mktemp -d)
trap 'rm -Rf "$tmpdir"' EXIT

echo "=== current emojis ==="
"$PYTHON" "$tool" info "$emojidir"

echo
echo "=== downloading ==="
if [ "$EMOJI_DATA_TGZ""x" != "x" ]; then
    echo "using:    ""$EMOJI_DATA_TGZ"
    cp "$EMOJI_DATA_TGZ" "$tmpdir""/package.tgz"
else
    "$PYTHON" "$tool" download "$EMOJI_DATA_VERSION" "$tmpdir""/package.tgz"
fi
# only these 3 files of the package are needed
tar -xzf "$tmpdir""/package.tgz" -C "$tmpdir" \
    package/package.json package/emoji.json package/img/google/sheets-clean/64.png

echo
echo "=== making the list and the pictures (takes about 2 minutes) ==="
mkdir "$tmpdir""/emoji"
"$PYTHON" "$tool" build "$tmpdir""/package" "$tmpdir""/emoji"

# everything worked, now replace the files
echo
echo "=== installing ==="
mkdir -p "$emojidir"
changed=0
for old in "$emojidir"/*; do
    name=$(basename "$old")
    if [ -f "$old" ] && [ ! -f "$tmpdir""/emoji/""$name" ]; then
        rm "$old"
        echo "removed:   ""$name"
        changed=1
    fi
done
for new in "$tmpdir"/emoji/*; do
    name=$(basename "$new")
    if ! cmp -s "$new" "$emojidir""/""$name"; then
        cp "$new" "$emojidir""/""$name"
        changed=1
    fi
done
if [ "$changed" = "1" ]; then
    echo "updated:   ""$emojidir"
else
    echo "unchanged"
fi

echo
echo "=== new emojis ==="
"$PYTHON" "$tool" info "$emojidir"
