package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.media.MediaRecorder;
import android.util.Log;

import com.github.piasy.rxandroidaudio.AudioRecorder;

import java.io.File;

/**
 * Starts the recording of a voice message. Shared by the friend chat and the
 * group chat: picks a new file in the temp folder and starts the recorder.
 */
final class ChatVoiceRecordStart
{
    private static final String TAG = "trifa.VoiceRecStart";

    /** Sample rate of a voice message, in Hz. */
    private static final int SAMPLE_RATE_HZ = 44100;
    /** Bitrate of a voice message. Do NOT use a higher one: the file gets too large for group file transfers. */
    private static final int BITRATE = 20000;
    /** So many times a new file name is tried when the name is already taken. */
    private static final int MAX_NAME_TRIES = 50;
    /** Pause between two tries, in ms. */
    private static final long NAME_TRY_PAUSE_MS = 50;
    /** Only used to make the hash part of the file name. */
    private static final long NAME_HASH_SIZE = 1000;
    private static final String FILE_ENDING = ".file.m4a";

    private ChatVoiceRecordStart()
    {
        // only static helpers
    }

    /**
     * Picks a file that does not exist yet and starts recording into it.
     * Must not run on the UI thread (it can wait a little).
     *
     * @param name_key start of the file name: the public key of the friend or the group id
     * @return the full file name, or null when the recording could not be started
     *         (a short message is shown when the recorder itself failed)
     */
    static String start(final Activity activity, final AudioRecorder recorder, final String name_key)
    {
        try
        {
            final String filename = new_recording_filename(name_key);
            if (filename == null)
            {
                return null;
            }

            final boolean prepared = recorder.prepareRecord(MediaRecorder.AudioSource.MIC,
                                                            MediaRecorder.OutputFormat.MPEG_4,
                                                            MediaRecorder.AudioEncoder.AAC, SAMPLE_RATE_HZ, BITRATE,
                                                            new File(filename));
            if (!prepared)
            {
                Log.i(TAG, "record_audio:prepare failed");
                ChatUI.audioToast(activity, activity.getString(R.string.chat_audio_start_failed));
                return null;
            }

            if (!recorder.startRecord())
            {
                // HINT: some problem on starting the recording
                Log.i(TAG, "record_audio:start failed");
                ChatUI.audioToast(activity, activity.getString(R.string.chat_audio_start_failed));
                return null;
            }
            return filename;
        }
        catch (Exception e)
        {
            Log.i(TAG, "record_audio:EE:" + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /** A file name in the temp folder that is not used yet, or null after too many tries. */
    private static String new_recording_filename(final String name_key)
    {
        try
        {
            for (int tries = 0; tries <= MAX_NAME_TRIES; tries++)
            {
                final String base = MainActivity.SD_CARD_TMP_DIR + "/" + name_key + "_" + System.nanoTime();
                final String filename = base + "_" + VfsFiles.get_uniq_tmp_filename(base, NAME_HASH_SIZE) + FILE_ENDING;
                if (!new File(filename).exists())
                {
                    return filename;
                }
                Thread.sleep(NAME_TRY_PAUSE_MS);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        // HINT: just in case of an endless loop, we give up here
        return null;
    }
}
