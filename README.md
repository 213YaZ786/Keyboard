<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="">

# Keyboard

A keyboard for Android, a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard).
No account, no tracking, no ads.

## What it does

- Suggests and corrects words as you type, in several languages at once,
  with dictionaries fetched in one tap; a tap saves a word it does not know.
- Offers a phrase you often write, whole, from the third time. Settings lists
  every word and phrase learned, to forget one or all; incognito, password
  fields and the apps you choose teach nothing.
- Glide typing, worked out on the phone.
- Dictation, written by [Language](https://github.com/213YaZ786/Language) or by
  the phone's own recognizer; a pop-up says it when the microphone is off.
- Translates what you type, with Language.
- Clipboard: clips pinned, shown as a QR code or deleted; the history is off
  until you turn it on; trackers are taken out of pasted links.
- Emoji with a search, animated emoji, and signs such as ﷺ.
- A swipe from Delete erases word by word.
- Each key learns where you tap it.
- Arabic, Kabyle and Tifinagh, on a physical keyboard too for the last two.
- Your wallpaper's colours, by day and by night, and other themes.

## Install

Android 12 or newer. Install and update it with
[Store](https://github.com/213YaZ786/Store), or download the APK from
[Releases](https://github.com/213YaZ786/Keyboard/releases); then turn
Keyboard on in Android's keyboard settings when its guide asks.

## Check the file

Each release gives the file's SHA-512 and SHA-256 and the SHA-256 of the certificate that signed it.

- The file: `sha512sum Keyboard-<version>.apk` must give the release's line.
- The certificate: `apksigner verify --print-certs Keyboard-<version>.apk` must give `f006b86dadc9be1c68deab3f53500dc04f7cb03a69d5bbd79daa0cad8160431b`.
- Where it was built: `gh attestation verify Keyboard-<version>.apk -R 213YaZ786/Keyboard`.

## Privacy

What you type stays on your phone. The only connections are a dictionary
you choose to download (codeberg.org) and the check for a new version on
GitHub; the Network switch in Settings turns both off. A copied password
leaves the clipboard history after 20 seconds.

Permissions: the microphone for dictation, asked the first time you use
it; your contacts' names as suggestions, only once you turn that on;
Android's personal dictionary; vibration; notifications and installing
packages for its updates; starting at boot to keep its settings in line;
our Language app's translation and our Store's door, signed by us.

## Thanks

GPL-3.0, see [LICENSE](LICENSE). Parts under Apache-2.0 and CC-BY-SA-4.0 as
marked, see [LICENSE-Apache-2.0](LICENSE-Apache-2.0) and
[LICENSE-CC-BY-SA-4.0](LICENSE-CC-BY-SA-4.0).

- [HeliBoard](https://github.com/HeliBorg/HeliBoard) (GPL-3.0), itself based on
  [OpenBoard](https://github.com/openboard-team/openboard) and the
  [AOSP keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/)
  (Apache-2.0). Their copyright notices stay in each file.
- [KeyboardKit](https://github.com/KeyboardKit/KeyboardKit) 9.9.1 (MIT): the
  callouts and the suggestion bar.
- [FlorisBoard](https://github.com/florisboard/florisboard) (Apache-2.0): the
  clipboard layout, a clip's menu and the glide typing classifier.
- [GrapheneOS's keyboard](https://github.com/GrapheneOS/platform_packages_inputmethods_LatinIME)
  (Apache-2.0): each new copy offered in the bar for two minutes.
- [AdaptKey](https://github.com/m-froehlich/adaptkey) (GPL-3.0-or-later): each
  key learning where its user taps.
- [Mozc](https://github.com/google/mozc) (BSD-3-Clause, see
  [LICENSE-BSD-3-Clause](LICENSE-BSD-3-Clause)): when a usual phrase is offered,
  and when it is dropped.
- [ZXing](https://github.com/zxing/zxing) 3.5.4 (Apache-2.0): a clip shown as a
  QR code.
- [Material Symbols](https://github.com/google/material-design-icons)
  (Apache-2.0): the icons.
- [Scribe-Android](https://github.com/scribe-org/Scribe-Android) (GPL-3.0): the
  CMake build of the dictionary engine.
- [Translator](https://github.com/DavidVentura/offline-translator) (GPL-3.0): the
  interface of its translation service (AIDL files), served by our Language app
  and used by the Translate tool.
- [URLCheck](https://github.com/TrianguloY/URLCheck) (CC BY 4.0): the
  cleaning of pasted links, with the tracking rules of
  [ClearURLs](https://github.com/ClearURLs/Rules) (LGPL-3.0) and the
  [Public Suffix List](https://publicsuffix.org) (MPL-2.0).
- Dictionaries from [aosp-dictionaries](https://codeberg.org/Helium314/aosp-dictionaries):
  Arabic from [aosp-dictionary-tools](https://github.com/remi0s/aosp-dictionary-tools)
  (Apache-2.0); Kabyle from word lists of [OPUS](https://opus.nlpl.eu/)
  (CC BY 4.0).
- Emoji search dictionaries (English, French, Arabic, Kabyle, German,
  Spanish) from [aosp-dictionaries](https://codeberg.org/Helium314/aosp-dictionaries):
  words from [CLDR](https://cldr.unicode.org) (Unicode License v3) and the
  [emoji-search-index of Signal](https://github.com/signalapp/emoji-search-index)
  (AGPL-3.0); these data files stay under the AGPL-3.0.
- [xkeyboard-config](https://gitlab.freedesktop.org/xkeyboard-config/xkeyboard-config)
  symbols/dz (MIT) and AOSP's [InputDevices](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/InputDevices)
  (Apache-2.0): the two Berber hardware layouts of Android's Physical keyboard settings.
- [Konfetti](https://github.com/DanielMartinus/Konfetti) 2.0.5 (ISC): the confetti
  of the easter eggs.
- [Noto Animated Emoji](https://googlefonts.github.io/noto-emoji-animation/)
  (Google, CC BY 4.0): the animated emoji, resized to 160 px.
- [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android)
  (LGPL-2.1-or-later): the theme thumbnails of Appearance.
