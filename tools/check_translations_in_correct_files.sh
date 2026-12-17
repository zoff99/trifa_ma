#!/usr/bin/env bash
#
# check_translations_in_correct_files.sh
#
# Checks that the texts to translate live only in strings.xml files, and that
# strings.xml files contain only texts.
#
# Why this exists:
#   Android merges all files of a "values" folder, so a text works in any
#   file. But translators and translation tools only look at strings.xml.
#   A text in chat_ui.xml (or a color in strings.xml) is easy to miss and
#   leads to untranslated screens or broken translation files.
#
# The rules (for every res/values*/ folder under android-refimpl-app):
#   1. <string>, <string-array> and <plurals> (and <item type="string">,
#      <item type="plurals">, <item type="array">) are only allowed in files
#      named strings.xml.
#   2. A strings.xml file contains only those texts: no <color>, <dimen>,
#      <style>, <integer>, <bool>, <attr>, <declare-styleable>, ... at all.
#   3. The one exception to rule 1 is values/donottranslate.xml (English
#      folder only): it holds texts/values that must NEVER be translated,
#      for example the setting-value lists. Every entry there must have
#      translatable="false", and the file must not exist in any other
#      folder (values-de, values-night, ...).
#
# How it works (plain bash, no other tools needed for the check):
#   Each file is read line by line. Comments (<!-- ... -->) and CDATA blocks
#   are skipped, also when they span several lines. Every tag is counted to
#   know how deep we are. The entries directly inside <resources> (depth 1)
#   are the ones that get checked.
#   Known limit: a ">" inside an attribute value is not supported (Android
#   resource files do not use that).
#
# Usage:
#   tools/check_translations_in_correct_files.sh            # all tracked files
#   tools/check_translations_in_correct_files.sh path ...   # only these files/dirs
#   tools/check_translations_in_correct_files.sh -h         # help
#
# Output (one line per problem):
#   path/to/file.xml:LINE: <tag name="..."> ... reason
#
# Requires: bash 4+, git (to list the tracked files).
#
# Exit status: 0 clean, 1 problems found, 2 setup/usage error.

set -u

# byte-wise matching: faster, and all tag and attribute names are ASCII
export LC_ALL=C

_HOME2_=$(dirname "$0")
_HOME_=$(cd "$_HOME2_" && pwd)
basedir="$_HOME_/.."
cd "$basedir" || exit 2

usage() {
    cat <<'EOF'
Usage: check_translations_in_correct_files.sh [-h] [path ...]

Checks the Android resource folders (res/values*/) under android-refimpl-app:
  1. texts (<string>, <string-array>, <plurals>) are only in strings.xml
  2. strings.xml files contain only texts (no colors, styles, dimens, ...)
  3. values/donottranslate.xml may hold texts that must not be translated;
     each entry needs translatable="false", and the file is not allowed in
     any other folder

With no path arguments, all tracked res/values*/*.xml files are checked.
With path arguments, only those files or directories are checked.

Exit status: 0 clean, 1 problems found, 2 setup/usage error.
EOF
}

if [[ ${1:-} == "-h" || ${1:-} == "--help" ]]; then
    usage
    exit 0
fi

if (( BASH_VERSINFO[0] < 4 )); then
    echo 'Error: bash 4 or newer is required.' >&2
    exit 2
fi

# ---------------------------------------------------------------------------
# Collect the files to check
# ---------------------------------------------------------------------------
files=()
if (( $# == 0 )); then
    # all tracked xml files directly inside a res/values*/ folder
    while IFS= read -r f; do
        files+=("$f")
    done < <(git ls-files 'android-refimpl-app/**/res/values*/*.xml')
else
    for p in "$@"; do
        if [[ -d $p ]]; then
            while IFS= read -r f; do
                files+=("$f")
            done < <(find "$p" -path '*/res/values*/*.xml' -type f | sort)
        elif [[ -f $p ]]; then
            files+=("$p")
        else
            printf 'Error: no such file or directory: %s\n' "$p" >&2
            exit 2
        fi
    done
fi

if (( ${#files[@]} == 0 )); then
    echo 'Error: no res/values*/*.xml files found to check.' >&2
    exit 2
fi

problems=0
checked=0

# ---------------------------------------------------------------------------
# is_text_entry TAGTEXT
#   TAGTEXT is everything between "<" and ">" of an opening tag.
#   Returns 0 (true) if this resource entry is a text to translate.
# ---------------------------------------------------------------------------
is_text_entry() {
    local tagtext=$1
    local tagname=${tagtext%%[[:space:]/]*}
    case $tagname in
        string|string-array|plurals)
            return 0
            ;;
        item)
            # <item type="string|plurals|array" ...> is a text, other items are not
            if [[ $tagtext =~ [[:space:]]type=\"(string|plurals|array)\" ]]
            then
                return 0
            fi
            ;;
    esac
    return 1
}

# ---------------------------------------------------------------------------
# check_entry FILE MODE LINE TAGTEXT
#   Called for every entry directly inside <resources>.
#   MODE is "strings" (a strings.xml), "donottranslate" (values/donottranslate.xml)
#   or "other" (any other file, for example chat_ui.xml or colors.xml).
# ---------------------------------------------------------------------------
check_entry() {
    local file=$1
    local mode=$2
    local line=$3
    local tagtext=$4
    local tagname=${tagtext%%[[:space:]/]*}
    local name=''

    if [[ $tagtext =~ [[:space:]]name=\"([^\"]*)\" ]]
    then
        name=${BASH_REMATCH[1]}
    fi

    if [[ $mode == "donottranslate" ]]
    then
        # only texts/values that must never be translated, each one marked
        if ! is_text_entry "$tagtext"
        then
            printf '%s:%d: <%s name="%s"> is not a text; it does not belong in donottranslate.xml\n' "$file" "$line" "$tagname" "$name"
            problems=$((problems + 1))
        elif [[ ! $tagtext =~ [[:space:]]translatable=\"false\" ]]
        then
            printf '%s:%d: <%s name="%s"> needs translatable="false" in donottranslate.xml\n' "$file" "$line" "$tagname" "$name"
            problems=$((problems + 1))
        fi
        return
    fi

    if is_text_entry "$tagtext"
    then
        if [[ $mode != "strings" ]]
        then
            printf '%s:%d: <%s name="%s"> is a text; move it to strings.xml\n' "$file" "$line" "$tagname" "$name"
            problems=$((problems + 1))
        fi
    else
        if [[ $mode == "strings" ]]
        then
            printf '%s:%d: <%s name="%s"> is not a text; it does not belong in strings.xml\n' "$file" "$line" "$tagname" "$name"
            problems=$((problems + 1))
        fi
    fi
}

# ---------------------------------------------------------------------------
# check_file FILE
#   Reads the file line by line and finds the entries inside <resources>.
# ---------------------------------------------------------------------------
check_file() {
    local file=$1
    local mode='other'     # strings / donottranslate / other (see check_entry)
    local folder
    local line_no=0
    local depth=0          # 0 = outside <resources>, 1 = inside <resources>
    local in_comment=0     # inside <!-- ... -->
    local in_cdata=0       # inside <![CDATA[ ... ]]>
    local tag_buf=''       # a tag that started on an earlier line
    local tag_line=0       # line where tag_buf started
    local line rest tagtext tagname

    folder=${file%/*}
    folder=${folder##*/}

    if [[ ${file##*/} == "strings.xml" ]]
    then
        mode='strings'
    elif [[ ${file##*/} == "donottranslate.xml" ]]
    then
        if [[ $folder != "values" ]]
        then
            printf '%s:1: donottranslate.xml is only allowed in the English values folder, not in %s\n' "$file" "$folder"
            problems=$((problems + 1))
            return
        fi
        mode='donottranslate'
    fi

    while IFS= read -r line || [[ -n $line ]]
    do
        line_no=$((line_no + 1))
        rest=$line

        while true
        do
            if (( in_comment == 1 ))
            then
                # skip until the end of the comment
                if [[ $rest == *'-->'* ]]
                then
                    rest=${rest#*'-->'}
                    in_comment=0
                    continue
                fi
                break
            fi

            if (( in_cdata == 1 ))
            then
                # skip until the end of the CDATA block
                if [[ $rest == *']]>'* ]]
                then
                    rest=${rest#*']]>'}
                    in_cdata=0
                    continue
                fi
                break
            fi

            if [[ -n $tag_buf ]]
            then
                # finish a tag that started on an earlier line
                if [[ $rest == *'>'* ]]
                then
                    tagtext="$tag_buf ${rest%%'>'*}"
                    rest=${rest#*'>'}
                    tag_buf=''
                else
                    tag_buf="$tag_buf $rest"
                    break
                fi
            else
                # find the next tag on this line
                if [[ $rest != *'<'* ]]
                then
                    break
                fi
                rest=${rest#*'<'}

                if [[ $rest == '!--'* ]]
                then
                    rest=${rest#'!--'}
                    in_comment=1
                    continue
                fi
                if [[ $rest == '![CDATA['* ]]
                then
                    rest=${rest#'![CDATA['}
                    in_cdata=1
                    continue
                fi

                tag_line=$line_no
                if [[ $rest == *'>'* ]]
                then
                    tagtext=${rest%%'>'*}
                    rest=${rest#*'>'}
                else
                    # the tag continues on the next line
                    tag_buf=$rest
                    break
                fi
            fi

            # --- a complete tag is in tagtext (without < and >) ---
            if [[ $tagtext == '?'* || $tagtext == '!'* ]]
            then
                # <?xml ...?> or <!DOCTYPE ...>: not an element
                continue
            fi

            if [[ $tagtext == '/'* ]]
            then
                # closing tag
                depth=$((depth - 1))
                continue
            fi

            tagname=${tagtext%%[[:space:]/]*}
            if (( depth == 1 ))
            then
                check_entry "$file" "$mode" "$tag_line" "$tagtext"
            fi

            # remove trailing spaces, then check for a self-closing tag "<x ... />"
            tagtext=${tagtext%"${tagtext##*[![:space:]]}"}
            if [[ $tagtext != *'/' ]]
            then
                depth=$((depth + 1))
            fi
        done
    done < "$file"

    if (( depth != 0 || in_comment == 1 || in_cdata == 1 )) || [[ -n $tag_buf ]]
    then
        printf '%s: cannot be read as XML: unbalanced tags or unclosed comment\n' "$file"
        problems=$((problems + 1))
    fi
}

for f in "${files[@]}"
do
    checked=$((checked + 1))
    check_file "$f"
done

echo '----------------------------------------------------------------'
echo "checked $checked resource file(s)"
if (( problems > 0 ))
then
    echo "FAIL: $problems problem(s)"
    exit 1
fi
echo 'OK: texts are only in strings.xml (or values/donottranslate.xml), and strings.xml contains only texts'
exit 0
