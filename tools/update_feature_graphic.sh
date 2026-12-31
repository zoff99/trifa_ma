#! /bin/bash
#
# Puts a new picture into the chat on the phone of the feature graphic
# (the large picture at the top of the page in the app stores).
#
# Usage:
#   tools/update_feature_graphic.sh PICTURE                  use the middle of the picture
#   tools/update_feature_graphic.sh PICTURE LEFT TOP WIDTH   use only this part of the picture
#
# LEFT, TOP and WIDTH are pixels of PICTURE. The height is calculated.
#
# Example:
#   tools/update_feature_graphic.sh ~/bar.png 676 110 1500
#
# Needs ImageMagick (version 6 or 7).

basedir="$(cd "$(dirname "$0")/.." && pwd)"

# the feature graphic with an empty (white) place for the picture
template="$basedir/images/feature_graphic/template.png"
result="$basedir/fastlane/metadata/android/en-US/images/featureGraphic.png"

# size of the picture before it is tilted
pic_w=1540
pic_h=1072
corner_radius=76

# where the corners of the picture are in the template. the phone is tilted.
# order: top left, top right, bottom right, bottom left
c1_x=483.47; c1_y=278.26
c2_x=633.16; c2_y=240.52
c3_x=650.24; c3_y=339.28
c4_x=502.47; c4_y=379.28

# everything is drawn larger first and then made smaller, so the edges are smooth
scale=4

fail()
{
    echo "ERROR: $1" >&2
    exit 1
}

if command -v magick > /dev/null
then
    im="magick"
elif command -v convert > /dev/null
then
    im="convert"
else
    fail "ImageMagick is missing. Install it with: sudo apt install imagemagick"
fi

if [ $# -ne 1 ] && [ $# -ne 4 ]
then
    fail "usage: $0 PICTURE [LEFT TOP WIDTH]"
fi

picture="$1"

if [ ! -f "$picture" ]
then
    fail "picture not found: $picture"
fi

if [ ! -f "$template" ]
then
    fail "template not found: $template"
fi

tmpdir="$(mktemp -d)" || fail "can not make a temp directory"
trap 'rm -rf "$tmpdir"' EXIT

# 1) turn it upright (photos of phones), and remove see-through parts
$im "$picture[0]" -auto-orient -background white -alpha remove -alpha off +repage \
    "$tmpdir/upright.png" || fail "can not read the picture"

# 2) cut out the wanted part
if [ $# -eq 4 ]
then
    for number in "$2" "$3" "$4"
    do
        if ! [[ "$number" =~ ^[0-9]{1,5}$ ]]
        then
            fail "LEFT, TOP and WIDTH must be numbers"
        fi
    done

    left=$((10#$2))
    top=$((10#$3))
    width=$((10#$4))
    height=$((width * pic_h / pic_w))
    full_w=$($im "$tmpdir/upright.png" -format "%w" info:)
    full_h=$($im "$tmpdir/upright.png" -format "%h" info:)

    if [ "$height" -lt 1 ] || [ $((left + width)) -gt "$full_w" ] || [ $((top + height)) -gt "$full_h" ]
    then
        fail "this part (${width}x${height} at $left,$top) is not inside the picture (${full_w}x${full_h})"
    fi

    $im "$tmpdir/upright.png" -crop "${width}x${height}+${left}+${top}" +repage \
        "$tmpdir/part.png" || fail "can not cut the picture"
else
    cp "$tmpdir/upright.png" "$tmpdir/part.png" || fail "can not copy the picture"
fi

# 3) make it fill the place, and cut off what is too much
$im "$tmpdir/part.png" -colorspace sRGB -resize "${pic_w}x${pic_h}^" -gravity center \
    -extent "${pic_w}x${pic_h}" "$tmpdir/sized.png" || fail "can not resize the picture"

# 4) round corners
$im -size "${pic_w}x${pic_h}" xc:black -fill white \
    -draw "roundrectangle 0,0 $((pic_w - 1)),$((pic_h - 1)) $corner_radius,$corner_radius" \
    "$tmpdir/mask.png" || fail "can not make the round corners"
$im "$tmpdir/sized.png" "$tmpdir/mask.png" -alpha off -compose CopyOpacity -composite \
    "$tmpdir/round.png" || fail "can not use the round corners"

# 5) a little of the light of the photo on the glass
$im "$tmpdir/round.png" -channel RGB -evaluate multiply 0.965 -evaluate add 1.7% +channel \
    "$tmpdir/light.png" || fail "can not change the light"

# 6) tilt it like the phone, and put it on the template
corners="0,0 $c1_x,$c1_y  $pic_w,0 $c2_x,$c2_y  $pic_w,$pic_h $c3_x,$c3_y  0,$pic_h $c4_x,$c4_y"
$im "$tmpdir/light.png" -virtual-pixel transparent -background none \
    -set option:distort:viewport 1024x500+0+0 -set option:distort:scale "$scale" \
    -distort Perspective "$corners" +repage -filter Box -resize 1024x500! \
    "$tmpdir/tilted.png" || fail "can not tilt the picture"
$im "$template" "$tmpdir/tilted.png" -compose over -composite -alpha off -strip \
    -define png:color-type=2 -depth 8 "$tmpdir/result.png" || fail "can not make the result"

# the old graphic is only replaced when everything worked
cp "$tmpdir/result.png" "$result" || fail "can not write $result"
echo "OK: $result"
