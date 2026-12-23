# Offline messages for TRIfAma with ToxProxy

This guide sets up offline message buffering for TRIfAma using
[ToxProxy](https://github.com/zoff99/ToxProxy), an always-on Tox relay
that you run on your own computer, combined with push wake-ups via
[ntfy.sh](https://ntfy.sh/).

While your phone is offline or asleep, ToxProxy buffers incoming Tox
messages. When a message arrives, it can send a push wake-up so TRIfAma
connects and fetches the buffered messages. The Tox message content
itself is still fetched over Tox after wake-up.

> **Privacy warning:** ToxProxy is a trusted relay that you run
> yourself. It sees your friend list and stores buffered messages, so
> keep its machine and data directory secure. The push token is a
> secret ntfy topic URL; anyone who knows it can see push timing
> metadata. Keep the token private and do not share screenshots or logs
> that show the full URL.

## What you need

- TRIfAma installed and unlocked on the device.
- A computer that can stay online 24/7 (Linux or Windows; other
  platforms can build ToxProxy from source).
- ToxProxy from the official release page.
- Push wake-ups set up with ntfy, see
  [PUSH_NOTIFICATION.md](PUSH_NOTIFICATION.md).

## How it works

![Overview](images/offline_messages/offline_overview.png)

1. A friend sends a Tox message while your phone is offline or asleep.
2. ToxProxy, your always-on relay, buffers the message.
3. ToxProxy sends a wake-up push to your secret ntfy topic.
4. ntfy.sh delivers it to the ntfy app, which wakes TRIfAma.
5. TRIfAma connects over Tox and fetches the buffered messages from
   the relay.

The first Tox user who adds ToxProxy as a friend becomes its "master".
ToxProxy only accepts control commands from the master, so nobody else
can control your relay.

## Step 1: Install and run ToxProxy

![Install ToxProxy](images/offline_messages/offline_toxproxy_install.png)

Download the latest stable release (prefer the latest release over the
`nightly` pre-release):

- Linux AppImage:
  <https://github.com/zoff99/ToxProxy/releases/latest/download/ToxProxy_x86_64.AppImage>
- Linux binary:
  <https://github.com/zoff99/ToxProxy/releases/latest/download/ToxProxy_linux>
- Windows binary:
  <https://github.com/zoff99/ToxProxy/releases/latest/download/ToxProxy_win.exe>

ToxProxy only writes data to the current directory and below, so give
it a dedicated directory and run it there:

```text
mkdir ~/toxproxy && cd ~/toxproxy
chmod +x ToxProxy_x86_64.AppImage
./ToxProxy_x86_64.AppImage
```

On first start it prints its ToxID, for example:

```text
ToxProxy version: 2.x.x
Connection Status changed to: Online via UDP
#############################################################

ToxID: <76 hex characters>

#############################################################
```

1. Copy the ToxID; you need it in Step 2. Do not give it to anyone
   else: the first one who adds it becomes the master.
2. Leave ToxProxy running 24/7 on the machine.
3. Keep the data directory: it holds the relay's Tox identity and the
   buffered messages. Back it up before upgrading.

## Step 2: Add ToxProxy as your relay in TRIfAma

![Add relay](images/offline_messages/offline_add_relay.png)

1. Open TRIfAma and add the ToxProxy ToxID as a friend.
2. Wait until the relay is online. ToxProxy accepts the first friend
   request by itself and makes your phone its master. It writes this to
   the file `toxblinkenwall.log` in its directory:

```text
add first friend as master for this proxy
```

3. Long-press the ToxProxy entry to select it, tap the **More** icon at
   the top and choose **add as ToxProxy**.
4. Confirm the **Add as relay?** dialog
   (`Do you want to add this friend as your relay?`) with **Yes**.
5. TRIfAma now shares your friend/relay information with the relay and
   invites it to your conferences/groups.
6. Open your Profile in TRIfAma and verify that **Relay pubkey** shows
   the ToxProxy public key (the first 64 characters of its ToxID).

## Step 3: Set up push wake-ups for the relay

![Push setup](images/offline_messages/offline_push_setup.png)

ToxProxy can only wake your phone if it knows your push token. Set up
push first, following [PUSH_NOTIFICATION.md](PUSH_NOTIFICATION.md):

1. Install the ntfy Android app (F-Droid build recommended).
2. In TRIfAma, open `Settings -> Push delivery (battery saving) ->
   Set up push` and tap ntfy.
3. In TRIfAma, confirm the **Token** dialog with **yes**.

After you confirm the token, TRIfAma sends it to your own relay
automatically, and again each time the relay comes online. ToxProxy
then prints:

```text
received token:https://ntfy.sh/up...
```

> Keep the token private. Do not share screenshots or logs that show
> the full ntfy URL.

## Step 4: Enable battery saving in TRIfAma

![Battery saving](images/offline_messages/offline_battery.png)

With a relay buffering messages and push waking the phone, TRIfAma can
sleep most of the time:

1. Go to `Settings > Background and startup`.
2. Enable **Battery saving mode (experimental)**.
3. Set **Battery saving interval (experimental)** to a suitable value,
   for example **120 minutes** for maximum battery saving.

Longer intervals save more battery. While TRIfAma sleeps, ToxProxy
buffers messages and the push wake-up brings TRIfAma back to fetch
them.

## Step 5: Test the setup

![Test](images/offline_messages/offline_test.png)

1. Keep ToxProxy running and online.
2. Leave TRIfAma in the background or lock the device.
3. Send a Tox message from another device or account.
4. ToxProxy buffers the message and sends a wake-up push.
5. Confirm that TRIfAma wakes up and the message arrives.

If the message does not arrive, work through the troubleshooting
sections below and in [PUSH_NOTIFICATION.md](PUSH_NOTIFICATION.md).

## Troubleshooting

- **ToxProxy is not online:** Check the machine's network and firewall
  and keep ToxProxy running. It connects over Tox like any other
  client.
- **ToxProxy does not accept your friend request:** It already has a
  master, for example your old Tox ID. Start ToxProxy in a new, empty
  directory and add its new ToxID as described in Step 2.
- **"add as ToxProxy" is missing in the menu:** You already have a
  relay. Remove it first, see below.
- **ToxProxy does not print `received token:`:** Confirm the token in
  TRIfAma (Token dialog, **yes**) and check that **Push URL** is set in
  your Profile. TRIfAma sends the token again when the relay comes
  online.
- **Pushes do not wake the phone:** See the troubleshooting section in
  [PUSH_NOTIFICATION.md](PUSH_NOTIFICATION.md). Exempt ntfy from
  battery optimization.
- **A push only shows a notification:** You stopped TRIfAma with Exit.
  Tap the notification to open TRIfAma and get your messages.
- **Messages arrive late after wake-up:** Tox needs time to reconnect
  and fetch buffered messages. The relay must stay online the whole
  time.
- **Reinstalled ToxProxy or lost its data directory:** The relay gets a
  new ToxID. Remove the old relay in TRIfAma and add the new ToxID as
  described in Step 2.

## Removing or changing the relay

- To remove the current relay: `Profile > remove own Relay`.
- To change it: remove the old relay, add the new ToxProxy ToxID as a
  friend, choose **add as ToxProxy**, and confirm with **Yes**. TRIfAma
  sends your push token to the new relay automatically.
- Keep the old ToxProxy data directory if you want to preserve its Tox
  identity and any buffered messages.
