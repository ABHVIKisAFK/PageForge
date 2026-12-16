# Shizuku setup for Scribd2Text (Termux)

This guide explains how to install Shizuku, start it on your Android phone, connect it to Termux, and check that Scribd2Text can use it.

> **Important:** Shizuku is a separate Android app. Scribd2Text does not install or start it for you. On Android 11 and newer, you can start Shizuku with Wireless debugging without a computer. Android requires you to start it again after a phone reboot.

## 1. Install Shizuku

**F-Droid note:** Shizuku is available through the **IzzyOnDroid** repository, which is compatible with F-Droid clients. It is not the same as being listed in the main F-Droid repository.

- [Shizuku on IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/apk/moe.shizuku.privileged.api)
- [Official Shizuku releases on GitHub](https://github.com/RikkaApps/Shizuku/releases)
- [Official Shizuku setup manual](https://shizuku.rikka.app/guide/setup/)

If you use the F-Droid app, add the IzzyOnDroid repository if it is not already available, then find **Shizuku** and install it. You can also use the download options on the IzzyOnDroid page.

## 2. Turn on Android Developer options

The names and locations of these menus vary by phone.

1. Open **Settings → About phone**.
2. Find **Build number** (sometimes under Software information).
3. Tap **Build number** seven times. Confirm your screen lock if Android asks.
4. Go back to Settings and open **Developer options**.
5. Turn on **USB debugging**.
6. Find **Wireless debugging** and turn it on.

Do not turn off Developer options or USB debugging while using this setup.

## 3. Pair and start Shizuku

Keep your phone connected to Wi-Fi. You do not need a PC for this method on Android 11+.

1. Open the **Shizuku** app.
2. Tap **Pairing** (or **Start via Wireless debugging**, depending on the app version) and follow the prompt to open Wireless debugging.
3. In Android's **Wireless debugging** screen, tap **Pair device with pairing code**.
4. Android displays a Wi-Fi pairing code and sends a notification.
5. Enter that code in the Shizuku pairing notification.
6. Return to Shizuku and tap **Start**.
7. Wait until Shizuku shows that its service is running.

If pairing fails, toggle Wireless debugging off and on, then retry. Make sure Shizuku is allowed to show notifications and run in the background.

**After every phone restart:** open Shizuku and start it again using Wireless debugging. This is an Android limitation, not a Scribd2Text error.

## 4. Connect Shizuku to Termux (rish)

Scribd2Text uses Shizuku's terminal helper, called **rish**, to send normal Android shell commands such as screen capture and scrolling.

1. Open Shizuku.
2. Open **Use Shizuku in terminal apps**.
3. Choose **Export files** and export both **rish** and **rish_shizuku.dex** into a folder in your phone's Downloads directory. For these commands, use a folder named **Shizuku**.
4. Open Termux and run:

```bash
termux-setup-storage
mkdir -p "$PREFIX/bin"
cp ~/storage/downloads/Shizuku/rish "$PREFIX/bin/rish"
cp ~/storage/downloads/Shizuku/rish_shizuku.dex "$PREFIX/bin/rish_shizuku.dex"
chmod 700 "$PREFIX/bin/rish"
chmod 400 "$PREFIX/bin/rish_shizuku.dex"
grep -qxF 'export RISH_APPLICATION_ID=com.termux' ~/.bashrc || echo 'export RISH_APPLICATION_ID=com.termux' >> ~/.bashrc
source ~/.bashrc
```

If you chose a different export folder, change the Downloads/Shizuku path in the two **cp** commands to match it.

## 5. Test the connection

In Termux, run:

```bash
rish -c id
```

A working connection should return an Android shell identity, usually containing **uid=2000(shell)**.

If Termux says **rish: command not found**, check that the file is at **$PREFIX/bin/rish** and that it is executable.

If it cannot find **rish_shizuku.dex**, check that the file is at **$PREFIX/bin/rish_shizuku.dex** and that it is readable.

If Shizuku is not running, go back to the Shizuku app and start it. If the pairing has expired, pair again using Step 3.

## 6. Check Scribd2Text

Once **rish -c id** works, run:

```bash
scribd2text doctor
```

Then start the local interface:

```bash
scribd2text-web
```

Open **http://127.0.0.1:8765** in your browser. The **Android browser capture** panel uses Shizuku for normal screen capture and scrolling.

You can also use the command line:

```bash
scribd2text phone capture "https://www.scribd.com/document/123456/example"
```

Use this only for documents you own or are authorised to reproduce. Scribd2Text does not bypass subscriptions, DRM, secure-screen restrictions, or other access controls.

## Troubleshooting

- **Shizuku stops after reboot:** start it again from the Shizuku app.
- **Pairing code notification does not appear:** allow notifications for Shizuku and reopen the pairing screen.
- **Shizuku cannot find the pairing service:** keep Wireless debugging enabled and allow Shizuku to run in the background.
- **rish -c id fails:** confirm Shizuku says its service is running, re-export both helper files, and repeat Step 4.
- **Screen captures are black or empty:** the viewer may block screen capture. Scribd2Text stops instead of trying to bypass that restriction.

For device-specific issues, use the [official Shizuku setup manual](https://shizuku.rikka.app/guide/setup/).
