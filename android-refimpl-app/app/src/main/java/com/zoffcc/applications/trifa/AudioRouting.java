package com.zoffcc.applications.trifa;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import static com.zoffcc.applications.nativeaudio.NativeAudio.set_rec_preset;

/**
 * Switches the audio between speaker, earpiece and headset, and starts and
 * stops the native audio system for calls.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class AudioRouting
{
    private static final String TAG = "trifa.AudioRouting";

    /*
     all stuff here should be moved somewhere else at some point
     */
    static final Object audio_system_start_stop_lock = new Object();

    synchronized public static void set_calling_audio_mode()
    {
        // NOOP , now!
    }

    synchronized public static void reset_audio_mode()
    {
        DebugLog.get_caller_method();
        try
        {
            DebugLog.print_stack_trace();
            MainActivity.audio_manager_s.setMode(AudioManager.MODE_NORMAL);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            {
                MainActivity.audio_manager_s.clearCommunicationDevice();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            set_rec_preset(true);
        }
        catch(Exception ignored)
        {
        }

        if ((Callstate.get().state != 0) || (Callstate.get().audio_group_active) || (Callstate.get().audio_ngc_group_active))
        {
            Log.i(TAG,"stop_audio_system:001:preset_TRUE");
            stop_audio_system();
        }
    }

    synchronized public static void set_audio_to_loudspeaker(AudioManager manager)
    {
        try
        {
            set_rec_preset(true);
        }
        catch(Exception ignored)
        {
        }

        if ((Callstate.get().state != 0) || (Callstate.get().audio_group_active) || (Callstate.get().audio_ngc_group_active))
        {
            Log.i(TAG,"restart_audio_system__normal_call:002:preset_TRUE");
            restart_audio_system();
        }

        try
        {
            Log.i(TAG, "AUDIOROUTE:set_audio_to_loudspeaker");
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            {
                manager.setMode(AudioManager.MODE_NORMAL);
                Boolean result = null;
                ArrayList<Integer> targetTypes = new ArrayList<>();
                targetTypes.add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
                List<AudioDeviceInfo> devices = manager.getAvailableCommunicationDevices();
                for (Integer targetType : targetTypes)
                {
                    for (AudioDeviceInfo device : devices)
                    {
                        if (!(device.getType() == targetType))
                        {
                            continue;
                        }
                        result = manager.setCommunicationDevice(device);
                        Log.i(TAG, "AUDIOROUTE:setCommunicationDevice type:" + targetType + " result:" + result);
                        if (!(result))
                        {
                            continue;
                        }
                        Callstate.get().audio_speaker = true;

                    }
                }
            }
            else
            {
                DebugLog.print_stack_trace();
                manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
                manager.setWiredHeadsetOn(false);
                manager.setBluetoothScoOn(false);
                manager.setSpeakerphoneOn(true);
                Callstate.get().audio_speaker = true;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "AUDIOROUTE:set_audio_to_loudspeaker:EE:" + e.getMessage());
        }
    }

    synchronized public static void set_audio_to_ear(AudioManager manager)
    {
        try
        {
            Log.i(TAG, "AUDIOROUTE:set_audio_to_ear");

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            {
                manager.setMode(AudioManager.MODE_NORMAL);
                Boolean result = null;
                ArrayList<Integer> targetTypes = new ArrayList<>();
                targetTypes.add(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE);
                List<AudioDeviceInfo> devices = manager.getAvailableCommunicationDevices();
                for (Integer targetType : targetTypes)
                {
                    for (AudioDeviceInfo device : devices)
                    {
                        if (!(device.getType() == targetType))
                        {
                            continue;
                        }
                        result = manager.setCommunicationDevice(device);
                        Log.i(TAG, "AUDIOROUTE:setCommunicationDevice type:" + targetType + " result:" + result);
                        if (!(result))
                        {
                            continue;
                        }
                        Callstate.get().audio_speaker = false;

                    }
                }
            }
            else
            {
                DebugLog.print_stack_trace();
                manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
                manager.setWiredHeadsetOn(false);
                manager.setBluetoothScoOn(false);
                manager.setSpeakerphoneOn(false);
                Callstate.get().audio_speaker = false;
            }

            try
            {
                set_rec_preset(false);
            }
            catch(Exception ignored)
            {
            }

            if ((Callstate.get().state != 0) || (Callstate.get().audio_group_active) || (Callstate.get().audio_ngc_group_active))
            {
                Log.i(TAG,"restart_audio_system__normal_call:003:preset_false");
                restart_audio_system();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "AUDIOROUTE:set_audio_to_ear:EE:" + e.getMessage());
        }
    }

    synchronized public static void set_audio_to_headset(AudioManager manager)
    {
        try
        {
            Log.i(TAG, "AUDIOROUTE:set_audio_to_headset");
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            {
                manager.setMode(AudioManager.MODE_NORMAL);
                Boolean result = null;
                ArrayList<Integer> targetTypes = new ArrayList<>();
                targetTypes.add(AudioDeviceInfo.TYPE_WIRED_HEADSET);
                targetTypes.add(AudioDeviceInfo.TYPE_USB_DEVICE);
                targetTypes.add(AudioDeviceInfo.TYPE_USB_HEADSET);
                List<AudioDeviceInfo> devices = manager.getAvailableCommunicationDevices();
                for (Integer targetType : targetTypes)
                {
                    for (AudioDeviceInfo device : devices)
                    {
                        if (!(device.getType() == targetType))
                        {
                            continue;
                        }
                        result = manager.setCommunicationDevice(device);
                        Log.i(TAG, "AUDIOROUTE:setCommunicationDevice type:" + targetType + " result:" + result);
                        if ((result))
                        {
                            continue;
                        }
                        continue;

                        // HINT: set some var here?

                    }
                }
            }
            else
            {
                DebugLog.print_stack_trace();
                manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
                manager.setBluetoothScoOn(false);
                manager.setSpeakerphoneOn(false);
                manager.setWiredHeadsetOn(true);
            }

            try
            {
                set_rec_preset(false);
            }
            catch(Exception ignored)
            {
            }

            if ((Callstate.get().state != 0) || (Callstate.get().audio_group_active) || (Callstate.get().audio_ngc_group_active))
            {
                Log.i(TAG,"restart_audio_system__normal_call:004:preset_false");
                restart_audio_system();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "AUDIOROUTE:set_audio_to_headset:EE:" + e.getMessage());
        }
    }

    static void restart_audio_system()
    {
        DebugLog.get_caller_method();
        Log.i(TAG, "restart_audio_system:enter");
        stop_audio_system();
        start_audio_system();
        Log.i(TAG, "restart_audio_system:DONE");
    }

    static void start_audio_system()
    {
        DebugLog.get_caller_method();
        Log.i(TAG, "start_audio_system:enter");
        synchronized (audio_system_start_stop_lock)
        {
            try
            {
                if (AudioReceiver.stopped)
                {
                    CallingActivity.audio_receiver_thread = new AudioReceiver();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                if (AudioRecording.stopped)
                {
                    CallingActivity.audio_thread = new AudioRecording();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        Log.i(TAG, "start_audio_system:DONE");
    }

    static void stop_ngc_audio_system()
    {
        DebugLog.get_caller_method();
        Log.i(TAG, "stop_ngc_audio_system:enter");
        synchronized (audio_system_start_stop_lock)
        {
            try
            {
                if (!AudioRecording.stopped)
                {
                    AudioRecording.close();
                    GroupMessageListActivity.NGC_Group_video_play_thread.join();
                    GroupMessageListActivity.NGC_Group_video_play_thread = null;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                if (!AudioReceiver.stopped)
                {
                    AudioReceiver.close();
                    GroupMessageListActivity.NGC_Group_video_play_thread.join();
                    GroupMessageListActivity.NGC_Group_video_play_thread = null;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        Log.i(TAG, "stop_ngc_audio_system:DONE");
    }

    static void stop_audio_system()
    {
        DebugLog.get_caller_method();
        Log.i(TAG, "stop_audio_system:enter");
        synchronized (audio_system_start_stop_lock)
        {
            try
            {
                if (!AudioRecording.stopped)
                {
                    AudioRecording.close();
                    CallingActivity.audio_thread.join();
                    CallingActivity.audio_thread = null;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                if (!AudioReceiver.stopped)
                {
                    AudioReceiver.close();
                    CallingActivity.audio_receiver_thread.join();
                    CallingActivity.audio_receiver_thread = null;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        Log.i(TAG, "stop_audio_system:DONE");
    }

    /** Value of Callstate.audio_device: wired headset. */
    private static final int AUDIO_DEVICE_WIRED_HEADSET = 1;
    /** Value of Callstate.audio_device: bluetooth headset. */
    private static final int AUDIO_DEVICE_BLUETOOTH = 2;

    /**
     * Start of a group or conference audio session: when a headset is there,
     * the audio goes to it (bluetooth first, then wired). Without a headset
     * nothing changes.
     */
    static void route_audio_to_headset_if_present(final Context context, final DetectHeadset detect_headset)
    {
        try
        {
            final AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (!detect_headset._Detect())
            {
                Log.i(TAG, "route_audio_to_headset_if_present:no headset");
                return;
            }

            if (HeadsetStateReceiver.isBluetoothConnected())
            {
                Log.i(TAG, "AUDIOROUTE:startBluetoothSco");
                manager.startBluetoothSco();
                Callstate.get().audio_device = AUDIO_DEVICE_BLUETOOTH;
            }
            else
            {
                // headset plugged in
                Log.i(TAG, "AUDIOROUTE:headset:plugged in");
                Callstate.get().audio_device = AUDIO_DEVICE_WIRED_HEADSET;
                set_audio_to_headset(manager);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "route_audio_to_headset_if_present:EE:" + e.getMessage());
        }
    }
}
