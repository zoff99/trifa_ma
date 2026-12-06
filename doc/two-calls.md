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
* A second outgoing call is started from the friend chat as usual, or
  with the "Add call" button inside the name pill on the call screen.
  The button is only shown while exactly one call is connected. It opens
  a sheet with the online friends (`AddCallDialog`). The added call is
  always a video call.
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
jni-c-toxcore-0009-video-buffer-lifetime-safety.patch
jni-c-toxcore-0010-audio-pipe-null-and-bounds-checks.patch
jni-c-toxcore-0011-playback-divzero-and-overflow-guards.patch
jni-c-toxcore-0012-video-frame-size-overflow-guards.patch
jni-c-toxcore-0013-call-slot-table-consistency.patch
jni-c-toxcore-0014-clear-pending-java-exceptions.patch
jni-c-toxcore-0015-null-jni-environment-guards.patch
jni-c-toxcore-0016-recursive-audio-mutex.patch
```

Patches 0009 to 0016 are the stability pass. They fix the places where
bad input or a race would kill the process instead of dropping a frame:

| patch | what it prevents |
| --- | --- |
| 0009 | Java frees a direct video buffer while native copies into it (SIGSEGV). A JNI global reference per slot plus a mutex around swap and copy |
| 0010 | NULL or too small audio pipes, which group audio can free or shrink while a call runs |
| 0011 | division by zero on channels/rate, and writing past the Java playback buffer |
| 0012 | int overflow in the YUV plane sizes from network strides, which became a huge memcpy |
| 0013 | a friend in two slots, and audio of an ended call still being mixed in |
| 0014 | a pending Java exception aborting the next JNI call (`-Xcheck:jni`) |
| 0015 | calling Java through an uninitialized/NULL JNIEnv on an unattached thread |
| 0016 | deadlock when Java calls back into JNI on a thread that already holds the audio mutex |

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
13. Change the incoming resolution of the second call several times
    (the peer moves between camera and screen share): no
    "Canvas: trying to use a recycled bitmap", no native crash.
14. Hang up the second call while its tile is still rendering: the tile
    disappears, the first call keeps playing.
15. Start and end a group audio call while a 1:1 call is running: the
    1:1 audio must survive (patch 0010).

## Test checklist for "Add call"

1. While a call rings: no button. After the friend picks up: button shown.
2. Add a friend: second tile appears, the button disappears.
3. Hang up either call: the button comes back.
4. Open the sheet, then let a third friend call: the sheet closes.
5. Open the sheet, then let the running call end: the sheet closes.
6. No other friend online: the sheet says so.
7. A long friend name does not cover the icons at the top right.

## Bitmap rule for the second call tile

A Bitmap that was handed to an `ImageView` must never be recycled by
us: the view and the render thread may still draw it, and recycling it
crashes with "Canvas: trying to use a recycled bitmap". `SecondCallVideo`
therefore keeps two Bitmaps, never fills the one that is on screen or on
its way to the screen, and only drops references. The garbage collector
frees the memory. Patch 0179.

## Keeping both phones in agreement

Rules for anyone who changes the call code:

* Only the main thread changes calls. News from the tox thread goes
  through `CallEvents`, which keeps their order. Every call remembers a
  number (`first_event_number`), so late news about an older call with
  the same friend is ignored.
* There are no timers and no polling. Everything is a reaction to news.
* Only the call states "finished" and "error" end a call. "None" means
  the friend paused it.
* A friend never uses two slots. If he calls while we have a call with
  him, toxav lost that call, so his new one takes over the slot. It is
  answered at once if we had called or accepted him before.
* If toxav refuses our call request, the friend may be calling us at the
  same moment (answer him), or toxav still holds an old call (remove it
  and ask again).
* News about a call that we do not have is answered with a hang up.
* A friend going offline ends his call. When we go offline, the calls of
  friends who are not connected anymore end.
* `Callstate.SLOT` is never changed in place, it is replaced as a whole.
* `SecondCallVideo.release()` comes AFTER the calls have changed.

## Test checklist for call state

1. Press call and hang up at once: the friend must not keep ringing.
2. Both press call at the same time: one connected call on both phones.
3. Call a friend, then cut his network and bring it back, let him call
   us: one connected call, no second tile.
4. Kill the friend's app during a call and restart it, let him call.
5. Friend calls and cancels at once: no ringing screen stays behind.
6. Two friends call at nearly the same time: both can be answered.
7. First call ends while the second still rings: accept button shown.
8. Switch our own network off during a call.
9. Swap and hang up repeatedly while both send video: no wrong picture,
   no crash.
