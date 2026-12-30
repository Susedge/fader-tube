# Fader Tube

A small Android TV app for a family living room. It opens **YouTube's own TV website** in full screen. No browser tabs, address bar, additional player or server. This is an independent, unofficial browser, not YouTube Premium or a Google product.

![Searching for NASA on the TV with the D-pad](docs/search.png)

## First use

The Fader Remote shortcut `fadertube://open` opens or resumes Fader Tube. It does not accept a video or website URL. The TV browser still starts at the built-in YouTube TV page on a fresh launch.

The left menu automatically keeps the profile row and Settings within the visible screen when space permits. This adjustment is independent of ad filtering and does not change the video size or the TV's display settings.

1. Open **Fader Tube** from the TV's Apps row. This app is separate from Fader TV, SmartTube and the official YouTube app. The remote's dedicated YouTube button still opens its usual app.
2. To try it without an account, choose **More options → Watch as guest** if YouTube offers it. On a fresh profile, **Search** may be the best place to start. For sign-in, use YouTube's on-screen phone pairing instructions. The app does not import your Google TV account or ask for a password.
3. When YouTube asks **Who's watching?** at startup, Fader Tube selects the first available saved profile in the order shown. It skips Add account, Guest, Kids and visibly locked profiles. If there is no eligible saved profile, sign in normally. PIN and account verification prompts still apply.
4. Press **OK** on a video. Press **Back** to return to the previous YouTube screen. Hold **Back** for the Fader Tube menu.

**Touchscreens** can swipe up or down to move between rows and left or right to browse videos in a row. A longer drag moves through several items. Tap to open a video. The options and retry panels scroll vertically when the screen is short.

**To choose a different profile**, use the remote as the picker appears or open YouTube's profile menu later. The automatic choice runs only at startup, not while browsing. It does not switch accounts if YouTube already opened the home page, and does not store credentials or profile names. On a shared TV, watch history and recommendations may be associated with the selected profile.

| Remote | Action |
| --- | --- |
| Arrows / OK | Browse, use the on-screen keyboard, select a video or control playback |
| Hold OK | Ask the TV speech recognizer for a Fader Tube search |
| Mic / Search | Starts voice search if the TV sends the button to the open app |
| Back | Go back one step inside YouTube |
| Hold Back / Menu | Open the native options panel |
| Back while the panel is open | Close it without losing your place |
| Home | Return to the TV launcher |

**Voice search** opens the TV's speech dialog. Say a title or topic, for example “GMA 24 Oras”. Fader Tube receives the recognized text and shows YouTube TV results. Back cancels the prompt. If there is no speech recognizer, the YouTube TV search keyboard opens instead.

Google TV may reserve the [Assistant button](https://developer.android.com/reference/android/view/KeyEvent#KEYCODE_VOICE_ASSIST) even when a video app is in front. Fader Tube accepts Android search callbacks and queries directed to it, but cannot force Google Assistant to forward a global request. If your mic key goes to Assistant, **hold OK** while browsing or watching, or use **Hold Back → Voice search**. No global button remapping or Assistant changes are made.

**YouTube home** reloads the TV site. **Ad filter** switches filtering on or off, saves that choice on this device and reopens the home page. **Exit Fader Tube** closes the app. If a page won't load, use the retry screen or try again without the filter.

![Fader Tube's options menu over NASA's live stream](docs/menu.png)

## Limits and privacy

- The local filter is on by default. It blocks selected advertising requests and removes recognized ad entries from TV feeds and player data. It doesn't skip sponsorships recorded inside videos. Changes to YouTube can break playback or let ads through. It isn't a guarantee of ad-free viewing.
- Some videos require YouTube sign-in or verification even when browsing works as a guest. Fader Tube does not bypass those checks, content restrictions or paid access.
- The app uses Android System WebView for browsing, playback, cookies and site storage. Only the HTTPS YouTube TV page is allowed for top-level navigation. Media and embedded resources still use YouTube's own services and CDNs. There is no native JavaScript bridge, remote filter download, developer analytics service or API key.
- The only requested Android permission is internet access. The system speech service handles audio and may process it online. Fader Tube does not record audio, give the web page microphone access or log queries. Search words are sent to YouTube and may appear in your YouTube history. To remove a saved session, sign out in YouTube or clear **Fader Tube** data in Android TV settings (this also resets the filter).
- Requires Android 6.0 or newer and a compatible, up-to-date Android System WebView. Actual support depends on the TV website, its sign-in rules and the device's codecs. On older WebViews without document-start scripting the filter is less effective.

## Install or update

Download the signed APK from [Releases](https://github.com/Susedge/fader-tube/releases/latest). Use the device's installer or an authorized Android debugging connection. Install over an existing signed release to keep this app's data. Do not remove Fader TV or SmartTube.

## Development

Use JDK 17 and Android SDK platform 35. Set `ANDROID_HOME` or configure your SDK in Android Studio. The project includes the Gradle wrapper.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
node --test tools/filter.test.mjs tools/guide-fit.test.mjs
# Optional: on a dedicated emulator, test a synthetic profile picker and speech results
.\gradlew.bat connectedDebugAndroidTest
# Only when provisioning a new signing identity, not for updates:
.\tools\New-SigningKey.ps1
.\gradlew.bat :app:personalApk
```

Keep the private signing material under `~/.android/fader-tube/` backed up outside Git. The signed output is `dist/Fader-Tube.apk`. Use the same key and increment the version code for updates. Only debug builds enable browser inspection.

Before a release, test with a remote: sign out or use a separate test profile, search for a video, play it, return to the same results, open and close the options menu, change the filter and check offline recovery. Never capture a sign-in QR code or pairing details in release screenshots.
