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

import java.security.SecureRandom;

/**
 * The one place that knows how the keys of TRIfA are made.
 * <p>
 * There is one secret text, the "database key" K:
 * <ul>
 * <li>without a password ("skip"): K is a random text stored in the
 * preferences ("DB_secrect_key").</li>
 * <li>with a password: K = Base64(SHA-256(UTF-8(password))). It is never
 * stored, it is made again from the password at each start.</li>
 * </ul>
 * K opens the messages database (main.db) and the encrypted files (files.db)
 * as it is. The Tox profile (savedata.tox and its mid file) uses
 * T = Base64(SHA-256(UTF-8(K))), so K hashed one more time.
 * <p>
 * The hashing uses exactly the same helper functions as the rest of the
 * app (TrifaSetPatternActivity), so the bytes can never differ.
 */
final class PasswordKeys
{
    /** Length of a new random key ("skip" mode). 62 possible characters: about 190 bits. */
    static final int AUTO_KEY_LENGTH = 32;

    /**
     * Characters of a new random key: only ASCII letters and digits, so the key
     * is the same bytes everywhere and never needs quoting in SQL.
     */
    private static final String AUTO_KEY_CHARACTERS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private PasswordKeys()
    {
    }

    /** K for a password the user typed. Same as CheckPasswordActivity and SetPasswordActivity do. */
    static String db_key_from_password(String password) throws Exception
    {
        return hash_and_encode(password);
    }

    /** T for a database key K. Same as MainActivity and HelperGeneric do for tox. */
    static String tox_passphrase_from_db_key(String db_key) throws Exception
    {
        return hash_and_encode(db_key);
    }

    /** True if the password is long enough. Same rule as when a password is set at the first start. */
    static boolean is_password_long_enough(String password)
    {
        if (password == null)
        {
            return false;
        }
        return SetPasswordActivity.isPasswordValid(password);
    }

    /**
     * A new random key for "skip" mode, from a cryptographically secure
     * random source (the old keys used java.util.Random).
     */
    static String new_auto_key()
    {
        final SecureRandom random = new SecureRandom();
        final StringBuilder key = new StringBuilder(AUTO_KEY_LENGTH);
        for (int i = 0; i < AUTO_KEY_LENGTH; i++)
        {
            key.append(AUTO_KEY_CHARACTERS.charAt(random.nextInt(AUTO_KEY_CHARACTERS.length())));
        }
        return key.toString();
    }

    /** Base64(SHA-256(UTF-8(text))). Throws instead of returning a wrong key. */
    private static String hash_and_encode(String text) throws Exception
    {
        if ((text == null) || (text.length() == 0))
        {
            throw new Exception("hash_and_encode: empty text");
        }
        final byte[] bytes = TrifaSetPatternActivity.StringToBytes2(text);
        if (bytes == null)
        {
            throw new Exception("hash_and_encode: UTF-8 conversion failed");
        }
        return TrifaSetPatternActivity.bytesToString(TrifaSetPatternActivity.sha256(bytes));
    }
}
