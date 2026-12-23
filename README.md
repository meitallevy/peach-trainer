# Peach Trainer

A personal ear training app for Android. It works fully offline and keeps all progress in a database on the phone. The internet is used only to look for a new version here on GitHub.

## Change a lesson

The lessons are in [`app/src/main/assets/lessons/notes.json`](app/src/main/assets/lessons/notes.json): their order, texts, tunes, notes and pass marks. Notes are numbered from 0 (C) to 11 (B), and tunes are lists of `midi:beats`. The tests check that every lesson makes sense.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew testDebugUnitTest      # run the tests
    ./gradlew recordRoborazziDebug   # draw every screen into app/build/outputs/roborazzi
    ./gradlew assembleDebug          # build an APK for trying out

## Publish a new version

1. Raise `appVersion` in [`app/build.gradle.kts`](app/build.gradle.kts).
2. Describe the changes in [`RELEASE_NOTES.md`](RELEASE_NOTES.md).
3. Run the **Release** workflow under Actions.

The workflow needs the `SIGNING_KEY` secret. Every version must be signed with the same key, or Android refuses the update.

## Credits

- Piano: [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) upright piano, recorded by Simon Dalzell for Versilian Studios, CC0. [`tools/make_piano.py`](tools/make_piano.py) turns it into the app's samples.
- Font: [Nunito](https://github.com/googlefonts/nunito), [SIL Open Font License](licenses/Nunito-OFL.txt).
