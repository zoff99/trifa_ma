/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2021 Zoff <zoff@zoff.cc>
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

// inspired by https://github.com/commonsguy/cw-omnibus/tree/master/ContentProvider/Pipe

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.os.ParcelFileDescriptor.AutoCloseOutputStream;
import android.os.ProxyFileDescriptorCallback;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;
import android.webkit.MimeTypeMap;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import info.guardianproject.iocipher.File;
import info.guardianproject.iocipher.FileInputStream;

import static com.zoffcc.applications.trifa.MainActivity.PREF__allow_open_encrypted_file_via_intent;

public class IOCipherContentProvider extends AbstractFileProvider
{
    public static final String TAG = "IOCipherContentProvider";
    public static final Uri FILES_URI = Uri.parse("content://" + TRIFAGlobals.EXT1_FILEPROVIDER_AUTHORITY + "/");
    private static final int PIPE_BLOCKSIZE = 8192; // do not change this. its the blocksize of IOCipher.
    // first part of a token uri: content://<authority>/t/<token>/<file name>
    private static final String TOKEN_URI_PREFIX = "t";
    private static final int TOKEN_URI_SEGMENT_COUNT = 3;
    private static final int TOKEN_RANDOM_BYTES = 16;
    // the oldest tokens are forgotten when there are more than this
    private static final int MAX_TOKENS = 400;
    private static final SecureRandom TOKEN_RANDOM = new SecureRandom();
    // a token that nobody has used for this long does not work anymore (2000 minutes, about 33 hours).
    // HINT: some apps read a shared file much later, like a mail app when the mail is sent
    private static final long TOKEN_UNUSED_MAX_MS = 2000L * 60 * 1000;
    // token -> file inside the encrypted container. only in memory, gone after an app restart.
    private static final Map<String, SharedFile> TOKEN_TO_FILE = new LinkedHashMap<String, SharedFile>()
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SharedFile> eldest)
        {
            return size() > MAX_TOKENS;
        }
    };
    private MimeTypeMap mimeTypeMap;

    /** A file that another app can read with a token. */
    private static final class SharedFile
    {
        // real path inside the encrypted container
        final String path;
        // to see if it is still the same file, and not a new one with the same name.
        // HINT: do not compare the date of the file. the encrypted storage also changes the date
        //       when a file is only read, and many apps open a shared file more than once
        final long size;
        long last_used_ms;

        SharedFile(final String path_)
        {
            path = path_;
            final File file = new File(path_);
            size = file.length();
            last_used_ms = SystemClock.elapsedRealtime();
        }

        boolean is_same_file()
        {
            final File file = new File(path);
            return (file.exists()) && (file.length() == size);
        }

        boolean is_too_old()
        {
            return (SystemClock.elapsedRealtime() - last_used_ms) > TOKEN_UNUSED_MAX_MS;
        }
    }

    /**
     * Gives out a uri for a file inside the encrypted container.
     * The uri has a random token instead of the real path, so the other app
     * does not see the path and can not guess the uri of any other file.
     * Example: content://<authority>/t/b71d0a9e44c2f8a3d6e15b07c9a2f381/photo.jpg
     * Returns null on any error.
     */
    public static Uri uri_for_vfs_path(final String vfs_path)
    {
        try
        {
            if ((vfs_path == null) || (vfs_path.isEmpty()))
            {
                return null;
            }

            // remove double slashes and make sure the path starts with "/"
            String clean_path = ("/" + vfs_path).replaceAll("/+", "/");
            String file_name = clean_path.substring(clean_path.lastIndexOf('/') + 1);
            if (file_name.isEmpty())
            {
                return null;
            }

            String token = new_random_token();
            synchronized (TOKEN_TO_FILE)
            {
                TOKEN_TO_FILE.put(token, new SharedFile(clean_path));
            }

            return FILES_URI.buildUpon().appendPath(TOKEN_URI_PREFIX).appendPath(token).appendPath(file_name).build();
        }
        catch (Exception e)
        {
            Log.i(TAG, "uri_for_vfs_path:EE:" + e.getMessage());
            return null;
        }
    }

    /**
     * Call this when a file (or a whole directory) is deleted from the encrypted container.
     * Removes every token that points to that file, or to a file inside that directory,
     * so an old uri can never open a new file that later gets the same path.
     */
    public static void forget_vfs_path(final String vfs_path)
    {
        try
        {
            if ((vfs_path == null) || (vfs_path.isEmpty()))
            {
                return;
            }

            // same cleaning as in uri_for_vfs_path(), also remove a "/" at the end
            String clean_path = ("/" + vfs_path).replaceAll("/+", "/");
            if ((clean_path.length() > 1) && (clean_path.endsWith("/")))
            {
                clean_path = clean_path.substring(0, clean_path.length() - 1);
            }
            final String dir_prefix = clean_path + "/";

            synchronized (TOKEN_TO_FILE)
            {
                Iterator<Map.Entry<String, SharedFile>> it = TOKEN_TO_FILE.entrySet().iterator();
                while (it.hasNext())
                {
                    String path = it.next().getValue().path;
                    if ((clean_path.equals(path)) || (path.startsWith(dir_prefix)))
                    {
                        it.remove();
                    }
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "forget_vfs_path:EE:" + e.getMessage());
        }
    }

    /** Makes a random hex string, for example "b71d0a9e44c2f8a3d6e15b07c9a2f381". */
    private static String new_random_token()
    {
        byte[] random_bytes = new byte[TOKEN_RANDOM_BYTES];
        TOKEN_RANDOM.nextBytes(random_bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : random_bytes)
        {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    /**
     * Finds the real path for a token uri.
     * Returns null if the uri is not a token uri or the token is unknown.
     * Uris with a real path in them are always refused.
     */
    private static String vfs_path_for_uri(final Uri uri)
    {
        try
        {
            List<String> segments = uri.getPathSegments();
            if ((segments == null) || (segments.size() != TOKEN_URI_SEGMENT_COUNT))
            {
                return null;
            }
            if (!TOKEN_URI_PREFIX.equals(segments.get(0)))
            {
                return null;
            }
            final String token = segments.get(1);
            final SharedFile shared_file;
            synchronized (TOKEN_TO_FILE)
            {
                shared_file = TOKEN_TO_FILE.get(token);
                if (shared_file == null)
                {
                    return null;
                }
                if (shared_file.is_too_old())
                {
                    TOKEN_TO_FILE.remove(token);
                    return null;
                }
                shared_file.last_used_ms = SystemClock.elapsedRealtime();
            }

            // safety net: the file was deleted or replaced somewhere without forget_vfs_path(), drop the token
            if (!shared_file.is_same_file())
            {
                synchronized (TOKEN_TO_FILE)
                {
                    TOKEN_TO_FILE.remove(token);
                }
                return null;
            }
            return shared_file.path;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    @Override
    public boolean onCreate()
    {
        mimeTypeMap = MimeTypeMap.getSingleton();
        return true;
    }

    @Override
    public long getDataLength(Uri uri)
    {
        if (!PREF__allow_open_encrypted_file_via_intent)
        {
            // Log.i(TAG, "getDataLength:ret:001:allow_open_encrypted_file_via_intent");
            return 0;
        }

        String path = vfs_path_for_uri(uri);
        if (path == null)
        {
            return 0;
        }
        long filesize = new File(path).length();
        if ((filesize < 1) || (filesize > (Long.MAX_VALUE - 2)))
        {
            filesize = AssetFileDescriptor.UNKNOWN_LENGTH;
        }
        // Log.i(TAG, "getDataLength:ret=" + filesize);

        return filesize;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException
    {
        if (!PREF__allow_open_encrypted_file_via_intent)
        {
            // Log.i(TAG, "openFile:err:002:allow_open_encrypted_file_via_intent");
            throw new FileNotFoundException("No Access");
        }

        final String path = vfs_path_for_uri(uri);
        if (path == null)
        {
            throw new FileNotFoundException("No Access");
        }

        // --- ANDROID 8.0+ (API 26) PROXY FILE DESCRIPTOR ---
        // This allows native apps (PDF/Video viewers) to use kernel-level lseek() on our virtual file system
        // without decrypting to a temporary file on disk. It intercepts native read/seek calls and routes them
        // to our Java callback, keeping the file strictly in memory/encrypted storage.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        {
            try
            {
                StorageManager sm = (StorageManager) getContext().getSystemService(Context.STORAGE_SERVICE);

                // We need a dedicated background thread to handle the asynchronous read/seek requests from the kernel
                HandlerThread ht = new HandlerThread("IOCipherProxy_" + System.currentTimeMillis());
                ht.start();
                Handler handler = new Handler(ht.getLooper());

                return sm.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, new ProxyFileDescriptorCallback()
                {
                    private info.guardianproject.iocipher.FileInputStream currentStream;
                    private long currentStreamPos = 0;
                    private final Object lock = new Object();

                    /**
                     * Helper to ensure our InputStream is at the exact byte offset requested by the viewer app.
                     * Since standard InputStreams cannot seek backwards efficiently, we reopen the stream if needed.
                     */
                    private void ensureStreamAt(long offset) throws IOException
                    {
                        synchronized (lock)
                        {
                            if (currentStream == null)
                            {
                                currentStream = new info.guardianproject.iocipher.FileInputStream(new info.guardianproject.iocipher.File(path));
                                currentStreamPos = 0;
                            }
                            if (offset != currentStreamPos)
                            {
                                if (offset < currentStreamPos)
                                {
                                    // IOCipher streams cannot seek backwards, so we must reopen and skip forward
                                    currentStream.close();
                                    currentStream = new info.guardianproject.iocipher.FileInputStream(new info.guardianproject.iocipher.File(path));
                                    currentStreamPos = 0;
                                }
                                long toSkip = offset - currentStreamPos;
                                while (toSkip > 0)
                                {
                                    long skipped = currentStream.skip(toSkip);
                                    if (skipped <= 0)
                                    {
                                        break;
                                    } // EOF or error
                                    toSkip -= skipped;
                                    currentStreamPos += skipped;
                                }
                            }
                        }
                    }

                    @Override
                    public long onGetSize() throws ErrnoException
                    {
                        return new info.guardianproject.iocipher.File(path).length();
                    }

                    @Override
                    public int onRead(long offset, int size, byte[] data) throws ErrnoException
                    {
                        try
                        {
                            ensureStreamAt(offset);
                            synchronized (lock)
                            {
                                int bytesRead = currentStream.read(data, 0, size);
                                if (bytesRead > 0)
                                {
                                    currentStreamPos += bytesRead;
                                }
                                return bytesRead;
                            }
                        }
                        catch (IOException e)
                        {
                            throw new ErrnoException("onRead", OsConstants.EIO);
                        }
                    }

                    @Override
                    public void onFsync() throws ErrnoException
                    {
                        // Read-only virtual file, nothing to sync to disk
                    }

                    @Override
                    public void onRelease()
                    {
                        // Called when the external app closes the file. Clean up resources.
                        synchronized (lock)
                        {
                            if (currentStream != null)
                            {
                                try
                                {
                                    currentStream.close();
                                }
                                catch (IOException ignored)
                                {
                                }
                                currentStream = null;
                            }
                        }
                        ht.quitSafely();
                    }
                }, handler);
            }
            catch (Exception e)
            {
                Log.e(TAG, "Error opening ProxyFileDescriptor, falling back to pipe", e);
            }
        }

        // --- FALLBACK FOR ANDROID < 8.0 (PIPE) ---
        // Pipes do not support seeking (lseek), but we keep this for legacy devices.
        // Sharing apps (Telegram, Drive) will still work fine on this fallback.
        ParcelFileDescriptor[] pipe = null;
        InputStream in = null;

        try
        {
            pipe = ParcelFileDescriptor.createPipe();
            // Log.i(TAG, "openFile:streaming " + path + " mode=" + mode + "tid = " + Thread.currentThread().getId());

            long filesize = new File(path).length();
            if ((filesize < 1) || (filesize > (Long.MAX_VALUE - 2)))
            {
                filesize = AssetFileDescriptor.UNKNOWN_LENGTH;
            }
            // Log.i(TAG, "openFile:getDataLength:ret=" + filesize);

            in = new FileInputStream(new File(path));
            new PipeFeederThread(in, new AutoCloseOutputStream(pipe[1])).start();
        }
        catch (IOException e)
        {
            Log.e(TAG, "Error opening pipe", e);
            throw new FileNotFoundException("Could not open pipe for: " + uri.toString());
        }

        return (pipe[0]);
    }

    static class PipeFeederThread extends Thread
    {
        InputStream in;
        OutputStream out;

        PipeFeederThread(InputStream in, OutputStream out)
        {
            this.in = in;
            this.out = out;
        }

        @Override
        public void run()
        {
            byte[] buf = new byte[PIPE_BLOCKSIZE];
            int len;

            try
            {
                while ((len = in.read(buf)) >= 0)
                {
                    // Log.i(TAG, "write_data:" + len + " buf.length=" + buf.length + " buf=" + buf + " tid=" +
                    //            Thread.currentThread().getId());
                    out.write(buf, 0, len);
                }

                in.close();
                out.flush();
                out.close();
            }
            catch (IOException e)
            {
                // Log.e(TAG, "File transfer failed:", e);
                try
                {
                    in.close();
                }
                catch (Exception ignored)
                {
                }
                try
                {
                    out.flush();
                }
                catch (Exception ignored)
                {
                }
                try
                {
                    out.close();
                }
                catch (Exception ignored)
                {
                }
            }
        }
    }
}
