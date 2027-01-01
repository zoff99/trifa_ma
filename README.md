<img src="fastlane/metadata/android/en-US/images/featureGraphic.png" alt="TRIfAma chat on a phone">

# TRIfAma - More Appeal, same Tox

Now with 73% more "oh, that's actually nice."

TRIfA represents a comprehensive engineering effort to bring P2P
communication to mobile platforms, balancing security, performance,
and usability while maintaining full compatibility with the broader
Tox ecosystem.

The codebase demonstrates advanced Android development
techniques including JNI integration, battery optimization, and secure
storage implementation.

<a href="https://f-droid.org/app/com.zoffcc.applications.trifama"><img src="https://raw.githubusercontent.com/zoff99/trifa_ma/master/images/f-droid.png" width="200"></a>

Status
=
[![Android CI](https://github.com/zoff99/trifa_ma/workflows/Android%20startup/badge.svg)](https://github.com/zoff99/trifa_ma/actions?query=workflow%3A%22Android+startup%22)
[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0.en.html)
[![Liberapay](https://img.shields.io/liberapay/goal/zoff.svg?logo=liberapay)](https://liberapay.com/zoff/donate)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/zoff99/trifa_ma)

Latest Automated Screenshots
=
<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/screen_shot_android_29_02.png" width="190">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/screen_shot_android_29_03.png" width="190">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/screen_shot_android_29_11.png" width="190">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_070_screen_technical_info.png" width="190">
<br>
Startup Test Automated Screenshots
<br>

<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/android_screen01_21.png" width="120">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/android_screen01_29.png" width="120">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/android_screen01_33.png" width="120">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/android_screen01_35.png" width="120">

Push Notifications
=
TRIfAma supports push wake-ups via UnifiedPush apps like ntfy. This lets the app sleep in battery saving mode and wake
when a message arrives, while the Tox message content is still fetched
over Tox. See [PUSH_NOTIFICATION.md](PUSH_NOTIFICATION.md) for setup
and privacy notes.

Offline Messages
=
With ToxProxy, an always-on relay you run yourself, TRIfAma can
receive messages sent while it is offline or asleep. ToxProxy buffers
messages and can send push wake-ups. See
[OFFLINE_MESSAGES.md](OFFLINE_MESSAGES.md) for setup and privacy notes.

Default Avatars
=
Friends without an avatar get a generated picture, made from their Tox
public key. See [IDENTICON.md](IDENTICON.md) for how to calculate it in
any programming language.

Screenshots
=
<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_001_main_list.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_002_main_list_search.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_003_main_list_row_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_004_main_list_select_mode.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_005_main_list_select_more_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_006_main_list_pinned.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_007_main_list_unpin_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_008_friend_chat.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_009_friend_header_menu.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_010_friend_message_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_011_friend_info_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_012_friend_select_mode.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_013_friend_search_hits.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_014_friend_search_no_hit.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_015_friend_tab_media.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_016_friend_tab_files.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_017_friend_tab_voice.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_018_friend_call_confirm_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_019_friend_emoji_picker.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_020_friend_link_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_021_friend_chat_large_font.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_022_friend_info_screen.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_023_group_chat.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_024_group_header_menu.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_025_group_peer_panel_real.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_026_group_peer_panel_examples.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_027_group_message_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_028_group_info_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_029_group_select_mode.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_030_group_private_peer_picker.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_031_group_search_hits.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_032_group_search_no_hit.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_033_group_tab_media.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_034_group_tab_files.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_035_group_tab_voice.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_036_group_info_screen.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_037_group_invite_picker.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_038_group_invite_picker_picked.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_039_share_text_picker.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_040_share_text_picker_picked.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_041_share_picker_search.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_042_share_photo_picker.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_043_screen_settings.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_044_screen_profile.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_045_screen_add_friend.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_046_screen_add_private_group.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_047_screen_add_public_group.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_048_screen_maintenance.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_049_screen_encrypted_storage.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_050_screen_change_password.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_051_screen_language.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_052_screen_statistics.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_053_screen_export.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_054_dark_group_chat.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_055_dark_group_peer_panel.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_056_dark_group_message_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_057_dark_main_list.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_058_dark_friend_chat.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_059_dark_friend_message_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_060_dark_friend_tab_voice.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_061_dark_main_list_row_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_062_dark_share_picker_picked.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_063_screen_dark_settings.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_064_screen_dark_maintenance.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_065_main_list_pill_sheet.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_066_screen_chat_background_default.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_067_screen_chat_background_photo.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_068_main_sidebar.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_069_dark_main_sidebar.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/design_screen_android_29_070_screen_technical_info.png" width="90">


Password Change Test Screenshots
=
Set a password, remove it, set it again and start the app with it.
<br>
<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s1_001_first_start.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s1_002_main_skip.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s2_001_set_form.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s2_002_mismatch.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s2_003_filled.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s2_005_main_password.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s3_001_remove_form.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s3_002_wrong_password.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s3_003_filled.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s3_005_main_skip.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s4_001_set_form.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s4_002_filled.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s4_004_main_password.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s5_001_enter_password.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/password_change_android_29_s5_002_main.png" width="90">

Compact Storage Test Screenshots
=
Compacting the encrypted storage, from the browser to the result.
<br>
<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/vfs_compact_android_29_001_browser.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/vfs_compact_android_29_002_menu.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/vfs_compact_android_29_003_start.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/vfs_compact_android_29_005_done.png" width="90">&nbsp;<img src="https://github.com/zoff99/trifa_ma/releases/download/nightly/vfs_compact_android_29_006_browser_after.png" width="90">


Updating the emojis
=
```
tools/update_emojis_docker.sh
```
(runs in docker, nothing needs to be installed. without docker: ```pip install pillow imagequant zopfli``` and ```tools/update_emojis.sh```)<br>
this downloads the latest ```emoji-datasource-google``` package (https://github.com/iamcal/emoji-data, the Noto emoji pictures of Google)
and makes the list of emojis and their pictures in ```android-refimpl-app/app/src/main/assets/emoji/``` new.<br>
the emoji picker library itself (```com.vanniktech:emoji```) stays at the same version.


🚀 Featured Applications
=
Join a growing community of security-conscious people. Check out these featured applications:

*   **[TRIfA](https://github.com/zoff99/ToxAndroidRefImpl)**: The Tox flagship secure messenger for Android.
*   **[TRIfAma](https://github.com/zoff99/trifa_ma)**: The Tox flagship messenger - More Appeal, same Tox.
*   **[TRIfA for Desktop](https://github.com/Zoxcore/trifa_material)**: The feature rich Tox Desktop Messaging Client.
*   **[Tox Push Msgs](https://github.com/zoff99/tox_push_msg_app)**: The Companion App for TRIfA and TRIfA for Desktop to enable Push Messages.
*   **[ToxProxy](https://github.com/zoff99/ToxProxy)**: Offline message relay functionality for TRIfA and TRIfA for Desktop.
*   **[ToLoShare](https://github.com/zoff99/ToLoShare)**: A specialized Android application for secure, peer-to-peer real-time location sharing.
*   **[ToLoShare for Desktop](https://github.com/zoff99/ToLoShare_material)**: A cross-platform desktop application for secure peer-to-peer real-time location sharing.
*   **[ToFShare](https://github.com/zoff99/ToFShare)**: Secure decentralized file sharing for Android using the Tox protocol.
*   **[tox_videoplayer](https://github.com/zoff99/tox_videoplayer)**: A command-line application that streams video and audio content over the Tox network.
*   **[Tox Kodi video addon](https://github.com/zoff99/kodi_tox_plugin)**: Kodi add-on for streaming video from a Tox client.
*   **[EasyFill](https://github.com/zoff99/easyfill)**: Private, offline, one-click Firefox form filler.

