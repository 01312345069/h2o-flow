# পানির সময় (H2O Flow)

A private, offline water reminder for Android 10 and newer. It plays one soft
water-drop tone at each drinking time. No internet, login, ads or tracking.

- **Build:** `gradle testDebugUnitTest assembleRelease` (JDK 17, Gradle 8.9), or
  download `panir-somoy-apk` from the latest **Build APK** run under Actions.
- **Tones:** made by `python3 tools/make_tones.py`.
- **Emulator check:** `python3 tools/emulator_check.py out`
- **Signing:** `app/debug.keystore` is committed on purpose, so that a new
  version installs over the old one. The key is public, so install the app
  only from this repository.
- **Font:** Hind Siliguri, reduced to Bangla and basic Latin letters and with
  a corrected ১ (taken from its Light and Bold weights), SIL Open Font License
  (`app/src/main/assets/HindSiliguri-OFL.txt`).

This app does not give medical advice.
