#! /bin/sh

files='
design_screen_android_29_001_main_list.png
design_screen_android_29_002_main_list_search.png
design_screen_android_29_003_main_list_row_sheet.png
design_screen_android_29_004_main_list_select_mode.png
design_screen_android_29_005_main_list_select_more_sheet.png
design_screen_android_29_006_main_list_pinned.png
design_screen_android_29_007_main_list_unpin_sheet.png
design_screen_android_29_008_friend_chat.png
design_screen_android_29_009_friend_header_menu.png
design_screen_android_29_010_friend_message_sheet.png
design_screen_android_29_011_friend_info_sheet.png
design_screen_android_29_012_friend_select_mode.png
design_screen_android_29_013_friend_search_hits.png
design_screen_android_29_014_friend_search_no_hit.png
design_screen_android_29_015_friend_tab_media.png
design_screen_android_29_016_friend_tab_files.png
design_screen_android_29_017_friend_tab_voice.png
design_screen_android_29_018_friend_call_confirm_sheet.png
design_screen_android_29_019_friend_emoji_picker.png
design_screen_android_29_020_friend_link_sheet.png
design_screen_android_29_021_friend_chat_large_font.png
design_screen_android_29_022_friend_info_screen.png
design_screen_android_29_023_group_chat.png
design_screen_android_29_024_group_header_menu.png
design_screen_android_29_025_group_peer_panel_real.png
design_screen_android_29_026_group_peer_panel_examples.png
design_screen_android_29_027_group_message_sheet.png
design_screen_android_29_028_group_info_sheet.png
design_screen_android_29_029_group_select_mode.png
design_screen_android_29_030_group_private_peer_picker.png
design_screen_android_29_031_group_search_hits.png
design_screen_android_29_032_group_search_no_hit.png
design_screen_android_29_033_group_tab_media.png
design_screen_android_29_034_group_tab_files.png
design_screen_android_29_035_group_tab_voice.png
design_screen_android_29_036_group_info_screen.png
design_screen_android_29_037_group_invite_picker.png
design_screen_android_29_038_group_invite_picker_picked.png
design_screen_android_29_039_share_text_picker.png
design_screen_android_29_040_share_text_picker_picked.png
design_screen_android_29_041_share_picker_search.png
design_screen_android_29_042_share_photo_picker.png
design_screen_android_29_043_screen_settings.png
design_screen_android_29_044_screen_profile.png
design_screen_android_29_045_screen_add_friend.png
design_screen_android_29_046_screen_add_private_group.png
design_screen_android_29_047_screen_add_public_group.png
design_screen_android_29_048_screen_maintenance.png
design_screen_android_29_049_screen_encrypted_storage.png
design_screen_android_29_050_screen_change_password.png
design_screen_android_29_051_screen_language.png
design_screen_android_29_052_screen_statistics.png
design_screen_android_29_053_screen_export.png
design_screen_android_29_054_dark_group_chat.png
design_screen_android_29_055_dark_group_peer_panel.png
design_screen_android_29_056_dark_group_message_sheet.png
design_screen_android_29_057_dark_main_list.png
design_screen_android_29_058_dark_friend_chat.png
design_screen_android_29_059_dark_friend_message_sheet.png
design_screen_android_29_060_dark_friend_tab_voice.png
design_screen_android_29_061_dark_main_list_row_sheet.png
design_screen_android_29_062_dark_share_picker_picked.png
design_screen_android_29_063_screen_dark_settings.png
design_screen_android_29_064_screen_dark_maintenance.png
design_screen_android_29_065_main_list_pill_sheet.png
design_screen_android_29_066_screen_chat_background_default.png
design_screen_android_29_067_screen_chat_background_photo.png
design_screen_android_29_068_main_sidebar.png
design_screen_android_29_069_dark_main_sidebar.png
'



url_pre='https://github.com/zoff99/trifa_ma/releases/download/nightly/'

_HOME2_=$(dirname $0)
export _HOME2_
_HOME_=$(cd $_HOME2_;pwd)
export _HOME_

basedir="$_HOME_""/../"

cd "$basedir" || exit 1

dst_dir="./fastlane/metadata/android/en-US/images/phoneScreenshots"
prefix="555_"

# download everything into a temp dir first.
# the old screenshots are only replaced when ALL downloads worked.
tmp_dir=$(mktemp -d) || exit 1

for i in $files; do
    echo "$i"
    if ! wget -q "$url_pre""$i" -O "$tmp_dir/$prefix""$i"; then
        echo "ERROR: download failed: $i"
        echo "nothing was changed in $dst_dir"
        rm -rf "$tmp_dir"
        exit 1
    fi
    if [ ! -s "$tmp_dir/$prefix""$i" ]; then
        echo "ERROR: empty file: $i"
        echo "nothing was changed in $dst_dir"
        rm -rf "$tmp_dir"
        exit 1
    fi
done

# remove the old design screenshots (their names and numbers change over time)
rm -f "$dst_dir/$prefix"design_screen_android_*.png

mv "$tmp_dir/$prefix"design_screen_android_*.png "$dst_dir/"
rm -rf "$tmp_dir"
echo "done"
