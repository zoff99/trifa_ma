# Two simultaneous video calls

TRIfA can hold two one-on-one video calls at the same time. This file
describes how it works, what is shared, and how to test it.

## Slot model

There are exactly two call slots.

* **Slot 0** is the call the app has always had. All existing code reads
  it through `Callstate.get()`.
* **Slot 1** is the second call. It has its own `Callstate` object, its
  own incoming video buffer and renderer (`SecondCallVideo`), and its own
  incoming audio pipe in native code.

`HelperCall.MAX_CALLS` is the single switch for the feature.

Native code (`jni-c-toxcore.c` in the ToxAndroidRefImpl repository) keeps
a small table that maps a tox friend number to a call slot. Java owns
that table:

```
set_call_slot(friend, slot)   when a call starts
set_call_slot(friend, -1)     when a call ends
```

An unknown friend maps to slot 0, which is the old single call behavior.

## What is shared, and why

| Resource | Shared? | Consequence |
|---|---|---|
| toxav call itself | no | c-toxcore keeps one `ToxAVCall` per friend |
| Incoming video buffer | no | one direct buffer per slot |
| Incoming audio pipe | no | one ring buffer per slot |
| Audio player | **yes** | the two calls are mixed in native code with 16 bit saturation |
| Microphone | **yes** | the same PCM frame is sent to both friends |
| Camera | **yes** | the same frame is sent to both friends |
| H264 encoder | **yes** | both calls use the same resolution and bitrate |

Per call playback volume (`set_call_audio_play_gain(slot, percent)`) is
applied **before** mixing, so muting one call does not affect the other.
The volume rail on the call screen stays the master volume.

## When one call ends

`HelperCall.end_call_slot()` ends only that call. The audio system, the
audio mode, the camera and the encoder are only torn down when the last
call ends.

If **slot 0** ends while slot 1 is still running, the remaining call is
promoted into slot 0 (`Callstate.promote_to_primary()` swaps the two
array entries) and re-registered in native code. The normal call screen
then simply continues with the remaining call.

## UI

* The second call appears as a tile in the top right corner with its own
  video, name, mute button and hangup button.
* An incoming second call shows a banner with Accept / Decline.
* A second outgoing call is started from the friend chat as usual.
* The ongoing call notification shows both names; its stop button ends
  both calls.

## Required native patches

The Java side needs these patches in `zoff99/ToxAndroidRefImpl`
(branch `zoff99/dev003`, file `jni-c-toxcore/jni-c-toxcore.c`):

```
jni-c-toxcore-0001-video-copy-helper.patch
jni-c-toxcore-0002-call-slot-table.patch
jni-c-toxcore-0003-video-buffer-per-slot.patch
jni-c-toxcore-0004-video-receive-per-slot.patch
jni-c-toxcore-0005-audio-pipe-per-slot.patch
jni-c-toxcore-0006-audio-receive-per-slot.patch
jni-c-toxcore-0007-audio-mix-two-calls.patch
jni-c-toxcore-0008-incoming-call-keeps-audio.patch
```

Without them the new native methods are missing. The Java wrappers catch
`Throwable`, so the app keeps working with one call, but the second call
will not receive video or audio.

## Test checklist

1. One call: start, video, hang up. Must be identical to before.
2. Call A, then call B from the friend list. Both tiles live, both peers
   hear and see us.
3. Call A, B calls us: banner, accept, two tiles.
4. A hangs up: B continues with video and audio, no audio restart.
5. We hang up A: B continues (it is promoted to the main view).
6. B hangs up too: activity closes, microphone released.
7. Decline the second call: A untouched.
8. Third call while two are active: ignored, logged, no crash.
9. Resolution change in one call: only that stream reallocates.
10. Mute the second call: the first one stays audible.
11. Background the app: notification shows both names, audio continues.
12. Ten minute soak with two calls: no buffer growth, no ANR.
