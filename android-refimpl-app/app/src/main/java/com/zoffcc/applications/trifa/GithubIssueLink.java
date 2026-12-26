/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
 * <p>
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * version 2 as published by the Free Software Foundation.
 * <p>
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * <p>
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the
 * Free Software Foundation, Inc., 51 Franklin Street, Fifth Floor,
 * Boston, MA  02110-1301, USA.
 */

package com.zoffcc.applications.trifa;

import java.net.URLEncoder;

import static com.zoffcc.applications.trifa.HelperGeneric.get_trifa_build_str;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_GITHUB_NEW_ISSUE_URL;

/**
 * The link to report a bug on github. The version and the build of the app are filled in already.
 */
final class GithubIssueLink
{
    private static final String UNKNOWN = "unknown";

    private GithubIssueLink()
    {
    }

    static String new_bug_url()
    {
        return TRIFA_GITHUB_NEW_ISSUE_URL +
               "?labels=bug" +
               "&title=Bug:%20" +
               "&template=bug.yaml" +
               "&trifa_version=" + encoded(MainActivity.versionName) +
               "&build=" + encoded(get_trifa_build_str());
    }

    private static String encoded(final String text)
    {
        try
        {
            return URLEncoder.encode(text, "UTF-8");
        }
        catch (Exception e)
        {
            return UNKNOWN;
        }
    }
}
