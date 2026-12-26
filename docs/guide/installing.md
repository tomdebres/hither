# Installing

**Guide:** Installing · [Signing in](signing-in.md) · [Requesting](requesting.md) · [Approving](approving.md) · [Common problems](problems.md)

- [Android TV and Google TV](#android-tv-and-google-tv)
- [Apple TV](#apple-tv)

## Android TV and Google TV

Hither isn't in the Play Store yet, so you download it yourself. It takes about five minutes, once. Your TV or box needs Android 9
or later.

### On the TV, with the Downloader app

[Downloader](https://play.google.com/store/apps/details?id=com.esaba.downloader) is a free app, by AFTVnews, that fetches a file from
an address or a short code you type.

1. **Turn on developer options.** TVs hide the setting you need until you do. In the TV's **Settings**, open **System**, then
   **About**, and press OK on **Android TV OS build** seven times, until it says you're a developer. On some TVs, About is under
   **Device Preferences**, or the line is called **Build**.
2. **Get Downloader** from the Play Store on the TV. Search for "Downloader AFTVnews": there are copies with similar names.
3. **Open Downloader**, choose the box at the top, type this code and choose **Load**:

   ```
   6285894
   ```

   A page counts down for five seconds, then the download starts. Don't press anything while it counts: that pauses it.

   The code always fetches the latest version, from [Hither's releases](https://github.com/tomdebres/hither/releases/latest) here on
   GitHub.

   <img src="../pictures/guide-install-address.webp" alt="Downloader's address box with Hither's code, 6285894, typed in" width="640">

4. **Allow it to install.** The TV says it isn't allowed to install apps from Downloader. Choose **Settings** and turn **Downloader** on.

   <img src="../pictures/guide-install-allow.webp" alt="Install unknown apps: the switch beside Downloader" width="640">

5. **Choose Install.** The TV asks about Hither by itself. **Cancel** is already selected, so move left to **Install**.

   <img src="../pictures/guide-install-confirm.webp" alt="Do you want to install this app? Install, Cancel" width="640">

6. **Choose Open**, or find Hither with your other apps later.

If you cancel by mistake, go back to Downloader and choose **Install** again. Afterwards, its **Delete** button removes the file you no
longer need.

### From a computer

For anyone who already uses `adb`, Android's own tool
([Platform Tools](https://developer.android.com/tools/releases/platform-tools)).

1. Turn on developer options, as in step 1 above. Then, in **Developer options**, turn on **USB debugging** (on a Shield, **Network
   debugging** too) or **Wireless debugging**.
2. Download `hither.apk` from [the latest release](https://github.com/tomdebres/hither/releases/latest).
3. Connect and install, with your TV's address in place of `YOUR-TV-ADDRESS`, and say yes when the TV asks:

   ```sh
   adb connect YOUR-TV-ADDRESS
   adb install hither.apk
   ```

   With Wireless debugging, pair first: the TV shows the address and the code for `adb pair`.

#### Or ask your AI agent

An agent that can run commands on your computer, such as Claude Code or Codex, can do steps 2 and 3. The computer and the TV need to
be on the same network. Do step 1 yourself, then paste this, with your TV's address in place of `YOUR-TV-ADDRESS`:

```text
Install Hither on my Android TV over adb. The TV's address is YOUR-TV-ADDRESS and debugging is on.
Download hither.apk and the .sha256 file from https://github.com/tomdebres/hither/releases/latest
and check that they match. Get adb from Google's Platform Tools if I don't have it.
Connect to the TV, wait while I accept the prompt on its screen, then install with "adb install -r".
Change nothing else on the TV, and disconnect when you've finished.
```

The TV's address is in its Settings, under **Network & Internet**. For Wireless debugging, give the agent the pairing address and
code the TV shows.

Turn debugging off again when you've finished.

### If the TV won't install it

| What you see | What to do |
|---|---|
| **Unknown sources is disabled**, or there's no switch for Downloader | Developer options aren't on yet. Do step 1 again. |
| **Blocked by Play Protect** | Google warns about apps it doesn't know. Choose **Details**, then **Install anyway**, if you got the file with the code above or from this repository. |
| **There was a problem parsing the package** | The download was cut short, or the TV is older than Android 9. Delete the file and download it again. |

To check that a file is really Hither's, compare it with the `.sha256` file and the certificate on
[the release's page](https://github.com/tomdebres/hither/releases/latest).

### Updating

Hither doesn't update itself. Install the new version the same way, over the one you have. Your sign-in stays. To hear about new
versions, choose **Watch**, **Custom**, **Releases** on [Hither's page](https://github.com/tomdebres/hither).

## Apple TV

Hither isn't in the App Store yet. The test version is open to anyone, up to 500 people, through TestFlight, Apple's own app for trying
apps early. You need an Apple TV with tvOS 26 or later, and an iPhone or iPad signed in to the App Store with the same Apple Account.

1. **Get TestFlight** from the App Store, on the Apple TV and on the iPhone or iPad. It's free.
2. **Join on the iPhone or iPad.** Open this link there, choose **View in TestFlight**, and accept:

   **<https://testflight.apple.com/join/tNEQmaS1>**

3. **Install on the Apple TV.** Open TestFlight there, choose **Hither TV**, and install it.

If Hither TV isn't in TestFlight on the Apple TV, check that both devices use the same Apple Account for the App Store.

**Updating:** new test versions come through TestFlight too. Each one works for 90 days, so install the next when TestFlight offers it.

**What TestFlight shares:** as with any test app, Apple shows Hither's developer how often a test version is opened, when it crashes, on
which kind of device, and any feedback you send. If you joined with the link, you appear there without a name. Hither itself still
sends the developer nothing ([privacy](../privacy-tvos.md)).

**Next:** [Signing in](signing-in.md)
