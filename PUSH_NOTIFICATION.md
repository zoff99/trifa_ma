# Push notifications for TRIfAma with ntfy.sh

This guide sets up push wake-ups for TRIfAma using the public
[ntfy.sh](https://ntfy.sh/) server and the ntfy Android app. No other
app is needed: the old "Tox ma Notify" (`tox_push_msg_app_2`) is not
used any more.

Push is used to wake TRIfAma when it is asleep. The Tox message content
itself is still fetched over Tox after wake-up.

> **Privacy warning:** The public ntfy.sh server has no accounts or
> authentication by default. Your push token is a secret ntfy topic URL.
> Anyone who learns it can subscribe and see when you receive pushes
> (timing metadata). Keep the token private and do not share screenshots
> that show the full URL.

## What you need

- TRIfAma installed and unlocked on the device.
- The ntfy Android app (F-Droid build recommended).
- Internet access for the push server.

## How it works

![Overview](images/push_ntfy/push_ntfy_overview.png)

1. A friend or Tox relay sends a wake-up push to your ntfy topic.
2. ntfy.sh delivers it to the ntfy Android app.
3. The ntfy app acts as a UnifiedPush distributor and tells TRIfAma.
4. TRIfAma connects over Tox and fetches the actual messages.

TRIfAma gives a random secret to the push app you choose. A push or a
new push token without this secret is dropped, so no other app on the
phone can wake TRIfAma or change your push token.

## Step 1: Install and prepare ntfy

![Install ntfy](images/push_ntfy/push_ntfy_install.png)

`ntfy.sh` is the hosted server. You do not need to install the server
yourself; install the ntfy Android app and keep the default server.

1. Install ntfy from F-Droid (recommended):
   <https://f-droid.org/en/packages/io.heckel.ntfy/>
   Alternative APKs:
   <https://github.com/binwiederhier/ntfy-android/releases>
2. Open ntfy once.
3. Allow notifications when Android asks.
4. Keep the default server: `https://ntfy.sh`.
5. If your build shows instant delivery / foreground service, keep it
   enabled.
6. If Android asks, allow background activity or exempt ntfy from
   battery optimization.

The F-Droid build is preferred for this setup because it uses instant
delivery and does not depend on proprietary push components.

## Step 2: Choose ntfy in TRIfAma

![Choose ntfy](images/push_ntfy/push_trifa_setup.png)

1. Open TRIfAma and unlock it.
2. Go to `Settings -> Push delivery (battery saving) -> Set up push`,
   or tap the yellow push tip on the main list.
3. Tap **ntfy**.
4. After a moment a dialog asks:
   `New Notification Token received. Use this Token?`
   Tap **yes**.
5. Open **Set up push** again. It must say **On, with ntfy** and
   **Server: ntfy.sh**.

The token is a URL like `https://ntfy.sh/up...`. Tapping **yes** stores
it and shares it with your Tox friends and relay, so they can send
wake-up pushes. If you tap **no**, the token is discarded and push stays
off.

Also check in the same settings section that these are enabled. They are
enabled by default:

- **Use push service:** sends your token to your friends, and lets you
  wake friends.
- **Allow ntfy.sh push server:** lets you wake friends who use ntfy.sh.

> Keep the token private. Anyone who knows the ntfy topic URL can see
> push timing metadata.

## Step 3: Battery saving and test

![Battery and test](images/push_ntfy/push_battery_test.png)

1. Go to `Settings → Background and startup`.
2. Enable **Battery saving mode (experimental)**.
3. Set **Battery saving interval (experimental)** to a suitable value,
   for example **120 minutes** for maximum battery saving.
4. Leave TRIfAma in the background or lock the device.
5. Send a Tox message from another device or account.
6. Confirm that the push wakes TRIfAma and the message arrives.

Longer intervals save more battery, but Tox traffic may be slower while
the app is asleep. Push wake-ups still alert TRIfAma when a friend sends
a message.

## If you stop TRIfAma with Exit

A push then only shows a notification. TRIfAma does not open by itself.
Tap the notification to open TRIfAma and get your messages.

## Updating from Tox ma Notify

Push through "Tox ma Notify" stops working with this version. Do Step 2
once, then you can uninstall "Tox ma Notify".

## Troubleshooting

- **ntfy is not listed:** Open ntfy once, grant permissions, update
  ntfy, then open **Set up push** again.
- **"Not connected":** ntfy did not answer. Check the network access,
  open ntfy once, then tap it again in **Set up push**.
- **"Will not work with this server":** Your ntfy app uses another
  server than ntfy.sh. Your friends' TRIfAma does not accept it.
  Set the default server in ntfy back to ntfy.sh, then tap ntfy again in
  **Set up push**.
- **Pushes are delayed:** Enable instant delivery / foreground service
  in ntfy, allow notifications, and exempt ntfy from battery
  optimization.
- **Messages still slow:** Battery saving mode trades latency for
  battery. Push wakes the app, but Tox connection and fetch may take
  time.

## Removing or changing the token

- To turn push off: `Set up push -> Turn off push`, or
  `Profile -> remove Push URL`.
- To get a new token: turn push off, then choose ntfy again and confirm
  the new token.
