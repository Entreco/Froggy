# Content, hosting, and TV publication

## Authoring

Copy `manifest.json`, `poem.txt`, `images/`, and `videos/` to your own hosting directory.
The app needs the direct HTTPS URL of the JSON file, not a share page or an HTML
preview. UTF-8 text preserves Dutch characters and blank lines.

| Field | Meaning |
| --- | --- |
| `schemaVersion` | Must be `1` |
| `contentId` | Stable non-empty identifier for this quiz |
| `revision` | Non-empty revision string; change it when changing content |
| `title` | Non-empty display title |
| `poemUrl` | Raw UTF-8 plain-text poem URL |
| `finaleVideoUrl` | Optional MP4 finale URL, e.g. `./videos/finale.mp4`; omit for quiz without video |
| `backgrounds.stages` | Ordered PNG/JPEG URLs, portrait first and full frog last |
| `questions` | Ordered list of multiple-choice questions |
| `questions[].id` | Non-empty unique question ID |
| `questions[].text` | Non-empty question text |
| `questions[].answers` | Choices with non-empty unique `id` and non-empty `text` |
| `questions[].correctAnswerId` | ID of exactly one choice in that question |
| `questions[].explanation` | Optional feedback text |

Asset URLs may be absolute HTTPS URLs or relative to the manifest, such as
`./poem.txt` and `./images/portrait.jpg`. URLs must not contain usernames or
passwords. The loader does not follow redirects: provide the final download URL.
No HTML/Markdown interpretation, executable content, or embedded credentials is
supported.

Limits are 1-100 questions, 2-8 choices per question, 2-12 background stages,
256 KiB manifest, 128 KiB poem, 4 MiB per image, and 24 MiB of images total.
Image dimensions must be at most 8192 pixels per side; all stages together must
contain at most 32 megapixels to bound decoded image memory. Prefer 1920x1080
images rather than a long sequence of 4K frames.
Unsupported schema versions, malformed files, missing images, and invalid
answers are displayed as errors.

## Finale movie

Put the movie in `content/videos/finale.mp4`, and copy it to
`shared/composeResources/files/sample/videos/finale.mp4` for native bundled play.
Both manifests currently reference it using `"finaleVideoUrl": "./videos/finale.mp4"`.
Use H.264 video and AAC audio in MP4, at most **96 MiB**. The supplied 1080p movie
is about 64 MiB and 23 seconds long. Only publish it with permission.

All movie bytes are loaded and the player is prepared before the poem opens;
the finale does not depend on network availability during the quiz. A movie
failure blocks starting rather than silently skipping the finale. It plays
fullscreen after the last question, for any score, then returns to results.
D-pad/Select controls pause/play, replay and returning to results. Web may
require an extra **Afspelen** press to permit audio.

The browser stores the movie in its complete offline snapshot. Native apps keep
it in a separate app-private file, keyed to the same content revision, to avoid
holding a large Base64 video in memory. Storage failures remain visible;
cached/offline play is only guaranteed after a successful save.
Video downloads allow up to three minutes; do not use redirected/share-page URLs.

## Transformation artwork

Provide a sequence of pre-made images with the same camera angle, framing, and
dimensions. Recommended presentation format: landscape 16:9, with space for
readable text along the left edge. The app fits to the screen width, so keep important
details away from the top and bottom edges.

The current sequence contains your eight supplied transformation images.
Only publish images you have permission to use, including edited portraits.
Images fill the screen width with vertical cropping on widescreen TVs, rather
than leaving side bars. Keep important facial details near the center of the
image. Controls occupy only the left 15% of the available width in a scrollable
glass-style rail, leaving the central eyes and mouth clear. D-pad arrows move
focus; focused text scrolls and Select activates buttons. Use **Alleen beeld**
for an unobstructed image, then **Toon quiz** to resume.

The number of questions does not have to match the number of images:
transformation progress is `wrong answers / total questions`, mapped to the
nearest image stage. The last stage is reserved for an all-wrong quiz. Transitions
blend neighboring stages, then settle on a complete image. Correct answers keep
the stage unchanged and add positive background feedback. Results retain an
intermediate stage for a mixed score. With the bundled eight questions and eight
images, an all-wrong run shows all frames; one intermediate stage is held for
an extra wrong answer because there are only seven image-to-image transitions.

## Content updates and caching

The app downloads the manifest, poem, every required image, and optional finale
movie before beginning.
Image decode errors prevent starting the quiz. One immutable content revision
is used throughout the session. Leave the quiz before loading an updated URL.

Use a new `revision` and versioned filenames such as `portrait-v2.jpg` when
changing content. Prefer short/no cache lifetime for the manifest and poem;
versioned image assets can use long-lived caching. A saved session resumes only
with its matching URL, content ID, and revision; mismatches are explicit errors.

A previous complete snapshot can be chosen when remote loading fails.
This is deliberate, labeled cached content, not an automatic success fallback.
Browser cache availability depends on storage permissions/quota and on having
the application page available.

## Hosting and privacy

Host the web client and content on the same HTTPS origin where practical.
For cross-origin content, allow the app origin with CORS and serve JSON/text/
images using their appropriate content types. Verify actual raw downloads from
the intended devices; many file-sharing services return HTML or redirect.

Example static response settings:

```text
manifest.json: Content-Type: application/json; charset=utf-8
poem.txt: Content-Type: text/plain; charset=utf-8
images/*.png: Content-Type: image/png
videos/*.mp4: Content-Type: video/mp4
cross-origin content: Access-Control-Allow-Origin: https://your-app-host.example
```

An unlisted static URL is not private. Do not publish the portrait, poem, or
family-specific questions to a public repository or public site without
permission. No private-host authentication flow is implemented; arrange a
separate access strategy before using restricted hosting. The quiz's answer
keys are visible to clients by design.

Deploy the complete generated `build/web` directory with HTTPS and correct
JavaScript module MIME types. Test the deployed page and manifest together,
including CORS. The app uses no CDN scripts or third-party analytics.

## Android TV release checklist

1. Replace the demo content and finalize artwork permissions. Rehearse the full
   poem/quiz on the actual TV, including long questions and every background.
2. Verify remote-only D-pad/Select/Back operation, text readability, focus,
   safe margins, offline replay, and restart. Check tablet touch behavior too.
3. Finalize the launcher icon and branded 320×180 TV banner, app title, version
   code/name, and a private release signing configuration. The included banner
   is a demo.
4. Build a signed release AAB; confirm current Play target-SDK and TV-quality
   requirements in Play Console. Do not upload an unsigned bundle.
5. Complete developer-account verification, any required testing track,
   store listing, TV screenshots, content rating, privacy policy, and accurate
   data-safety declarations. Remote image/content hosting must match those
   declarations.
6. Submit for Android TV distribution and allow for review; approval is not
   guaranteed. Keep the hosted web version and desktop distribution usable
   independently. Direct APK installation can be a rehearsal fallback where
   your device permits it.

Native Apple TV, Samsung/LG TV apps, multiplayer, native iPad delivery, a content
editor, and AI face morphing are not included.
