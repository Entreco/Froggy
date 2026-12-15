# Froggy

A full-screen poem and family quiz for Android TV / Google TV, Android tablets,
desktop, and the web (including iPad browsers).

Read the poem, start the quiz, and choose one answer per question. Wrong answers
gradually transform the background portrait into a frog. Correct answers give
positive background feedback without reversing the transformation. Only an
all-wrong quiz reaches the complete frog.

The bundled experience uses your eight supplied transformation images, in order.
Supply your poem and questions through a hosted manifest. There is no runtime AI
image generation. Do not publish the bundled personal images without permission.

The bundled quiz has eight questions and eight transformation frames. Images
scale to the full screen width, removing side bars; portrait images are cropped
vertically on widescreen displays. There is no screen-wide dimming. Compact
controls stay within a scrollable **left rail occupying 26% of the available
width**, leaving the center of the portrait (eyes and mouth) unobstructed. The
glass-style panel uses blurred imagery, translucent
tint, and highlights. Web uses backdrop blur with a translucent fallback; native
blur depends on platform support (Android 12+). This is a cross-platform
glass-inspired effect, not Apple's Liquid Glass API.
During answer feedback, a 6 dp native / 6 CSS pixel web frame indicates correct
or incorrect answers; a blue glass-style result card and the selected answer
show the outcome in the rail, with written feedback as well as color. Custom
images should keep faces outside the left rail and the outer feedback frame.

**Alleen beeld** hides the quiz UI; **Toon quiz** restores the same progress.
The fullscreen, image-only/quiz, and content controls use icons with accessible
labels; browser users can also hover to see their names.
Wrong answers advance progress, and correct answers retain it. Transitions settle
on complete frames rather than leaving blended images on screen. Eight questions
span seven image transitions, so one intermediate frame is held for an extra
wrong answer. An all-wrong run shows every frame and reaches the final frog.

After the last question, the 23-second **finale movie plays for every score**.
The entire MP4 is downloaded/bundled, cached with the content revision, and
prepared by the player **before the poem/quiz opens**. Playback uses local
bytes rather than streaming during the finale. Corrupt or unsupported movies
block loading with an explicit error. Browser sound restrictions may require
pressing **Afspelen**; the file is already loaded.

The supplied movie is `content/videos/finale.mp4`; its native bundled copy is
`shared/composeResources/files/sample/videos/finale.mp4`. The manifest's optional
`finaleVideoUrl` selects it. Use MP4/H.264/AAC, up to 96 MiB. The current movie
is approximately 64 MiB, so initial loading and offline storage need extra space.
Finale controls support pause/play, replay and returning to the score; completion
returns to results automatically.

## Run

The project uses Kotlin Toolchain and YAML modules, not Gradle. The `kotlin`
wrapper provisions its own toolchain.

```sh
./kotlin run -m androidApp
./kotlin run -m desktopApp --no-compose-hot-reload
```

For a connected Android TV device or emulator, add `--device-id=<adb-device-id>`.
The Android app supports both the regular tablet launcher and the TV launcher.
The graphics runtime follows the build host's OS/architecture. Desktop video
currently bundles JavaFX 25.0.2 for **macOS ARM64**, matching this build host;
other desktop builds need matching JavaFX classifiers in `shared/module.yaml`.

The browser client uses Kotlin/JS with semantic HTML, sharing the quiz rules and
content schema with the native clients:

```sh
sh webApp/build.sh
python3 -m http.server 8087 --bind 127.0.0.1 --directory build/web
```

Open `http://127.0.0.1:8087` and select **Voorbeeld spelen**, or enter an HTTPS
manifest URL. `./kotlin run -m webApp` is not supported by the pinned toolchain;
the web build script explicitly selects the release variant to produce linked
JavaScript, then copies the complete module tree.

## Change content

Start with [`content/manifest.json`](content/manifest.json) and
[`content/poem.txt`](content/poem.txt). Host them, images, and `videos/` on HTTPS,
then enter the raw manifest URL in the app. For web, you may also launch with
`?content=<URL-encoded HTTPS manifest URL>`.

Change the poem file, question/answer entries, or ordered image URLs without
rebuilding. Increment `revision` for new content and use new image filenames when
replacing artwork. A running quiz never refreshes its content underneath you.

See [the content and hosting guide](content/README.md) for the schema, limits,
privacy considerations, and publication steps.

## Controls and recovery

- **TV:** D-pad to move focus/scroll focused text; Select to activate; Back opens a
  leave confirmation. Choices lock after submission; select Next to continue.
- **Tablet/web:** touch buttons and scroll long text.
- **Desktop/web:** arrow keys/D-pad to move focus and scroll focused text;
  Enter/Space (or remote Select) activates buttons. Tab/Shift+Tab and mouse
  also work. Escape dismisses confirmations, restores hidden controls, or exits
  fullscreen. Web confirmations keep focus inside the dialog.
- **Less motion:** toggle in the setup screen; web also respects the system's
  reduced-motion preference.

The last complete content snapshot and current answers are saved locally.
Choose **Offline spelen** to use cached content, or **Opgeslagen quiz hervatten**
to resume against the matching revision. Errors remain visible and never silently
substitute demo content. Browser cached replay requires the application page to
be available/already loaded; the app does not install an offline service worker.
Browser private mode or quota restrictions can prevent saving.

Desktop files are stored in `~/.xmas`; Android uses app-private storage with
automatic cloud backup disabled. Native movies are separate revision-keyed
files, not large Base64 strings in the JSON snapshot. The browser stores the
complete snapshot, including the movie, in IndexedDB and session metadata in
localStorage. No accounts or analytics are included.

## Validate

```sh
./kotlin test -m core -m shared -p jvm -p android
./kotlin build -m androidApp -m desktopApp -m webApp
sh webApp/build.sh
cd webApp
npm ci
npx playwright install chromium firefox webkit
npm test
```

Browser tests require Node.js 22+ and Python 3. Tests cover all-wrong/all-correct/
mixed results, answer locking, external content, keyboard use, offline selection,
and saved-session recovery across Chromium, Firefox, and tablet-sized WebKit.
WebKit emulation is not a substitute for final rehearsal on an actual iPad.

Native UI tests render poem/question/feedback/results at TV, tablet, and desktop
sizes and save smoke-test screenshots in `shared/build/native-ui-tests`. Browser
screenshots are in `build/browser-tests`; these are not automatically approved
golden-image baselines. Review final layouts with your actual photographs.
The 26% rail remains narrow on tablets too; text and buttons wrap vertically
and focused items scroll into view instead of expanding over the portrait.

## Package and publish

```sh
./kotlin package -m desktopApp -f executable-jar -v release
./kotlin package -m androidApp -f aab -v release
```

Desktop output: `build/tasks/_desktopApp_executableJarJvm/desktopApp-jvm-executable.jar`.
Run it with Java 25+ on the same OS/architecture as its build host:
`java --enable-native-access=ALL-UNNAMED -jar <jar>`.
Build on each intended desktop platform for its native runtime; native installers
are not configured.

Android output:
`build/tasks/_androidApp_bundleAndroid/gradle-project/build/_androidApp/outputs/bundle/release/gradle-project-release.aab`.
The generated bundle is **not store-ready until release signing and Play Console
requirements are completed**. Configure a private signing keystore using the
toolchain's Android signing settings; never commit it or its passwords.

Deploy **all of `build/web`**, not just `webApp.mjs`, to a static HTTPS host. No
hosting account or public deployment is configured here. The browser and desktop
backups do not depend on TV store approval.

The existing iOS scaffold remains, but a native iPad release is outside the first
release scope.

## Modules

| Module | Responsibility |
| --- | --- |
| `core` | JSON validation, HTTPS content loading, immutable snapshots, quiz state and image interpolation |
| `shared` | Compose native UI, saveable presentation state, platform storage and Android Back handling |
| `androidApp` | TV/tablet entry point, launcher declarations, banner, screen-awake behavior |
| `desktopApp` | Desktop window, fullscreen, build-host native graphics runtime |
| `webApp` | Kotlin/JS browser UI, browser persistence, static build, browser acceptance tests |
| `content` | Editable demo manifest, poem, and original image stages |

### Shared app architecture

`App` is the Compose entry point and lifecycle/composition root, not a screen or
business-logic container. Typed Navigation 3 destinations render `SetupScreen`,
`QuizScreen` (`Background` + `QuizPanel`), and `FinaleScreen`. Poem, questions,
feedback, and results are phases within `QuizPanel`. Shared glass, action, dialog,
and remote-focus components live under `shared/src/ui/`.

`AppViewModel` exposes immutable `StateFlow<AppUiState>` and named events.
`ContentLoader` prepares a complete experience, `SessionRepository` owns ordered
snapshot/session persistence, and `FinaleController` owns the prepared player,
playback intent, lifecycle suspension, and release. Constructors accept the
external dependencies used by fake-based tests. Existing pure `core/QuizState`
rules remain the only quiz engine; the web UI reuses core without depending on
the native ViewModel.

The ViewModel survives Android configuration changes. A single `rememberSaveable`
adapter stores only small serialized restoration inputs for process recreation;
images and players are reconstructed from the matching cached revision. They
are never saved in an Android Bundle. Desktop uses a composition-owned
ViewModelStore when no host owner exists.

Dutch interface text is in `shared/composeResources/values/strings.xml` and
`errors.xml`, using generated Compose resource accessors and formatted messages.
Core/platform failures carry typed reasons and parameters, not translated text;
presentation maps them to resources. Authored poem/question/answer text remains
in the content files. New translations can be added in locale-qualified resource
directories. The separate web renderer retains its own Dutch text adapter.

The bundled native sample is copied from `content` into
`shared/composeResources/files/sample`. To update that bundled demo, copy the
manifest, poem, image directory, and video directory there before building. Normal remotely hosted
content updates do not need this step.
