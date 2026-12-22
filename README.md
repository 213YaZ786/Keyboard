# Keyboard

Keyboard for Android, a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard).

## Install

Download the APK from [Releases](https://github.com/213YaZ786/Keyboard/releases),
install it, then turn Keyboard on in Android's keyboard settings when its
guide asks. Android 12 or newer.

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

## Credits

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

## License

GPL-3.0, see [LICENSE](LICENSE). Parts under Apache-2.0 and CC-BY-SA-4.0 as
marked, see [LICENSE-Apache-2.0](LICENSE-Apache-2.0) and
[LICENSE-CC-BY-SA-4.0](LICENSE-CC-BY-SA-4.0).
