<p align="center">
  <img src="media/lipqra.svg" width="24%" alt="LIPQRA logo">
</p>

# LIPQRA

**Lip Interpretation and Processing for Quality Real-time Assistance** is an experimental Android captioning app. It displays speech below or over the camera preview and can read completed captions through headphones. The default camera-only mode learns a personal vocabulary. Optional speech recognition uses audio. The optional OpenAI mode also sends a sequence of mouth-area images. A benefit from these images has not yet been measured.

## Watch in English

| Introduction | How to use LIPQRA |
| --- | --- |
| [▶ Watch the introduction](app/src/main/res/raw/purpose_en.mp4) | [▶ Watch the walkthrough](app/src/main/res/raw/guide_en.mp4) |
| [English subtitles](media/subtitles/purpose_en.srt) | [English subtitles](media/subtitles/guide_en.srt) |

## Download and install on Android

**APK location** — Use the supplied **LIPQRA-0.1.8-alpha.apk** or open the [Android build runs](https://github.com/blas-llavero/lipqra/actions/workflows/android.yml). On a successful run, sign in, open **Artifacts**, download **LIPQRA-Android** and extract the ZIP. The APK is usually in **Files → Downloads** or the extracted folder under it. A directly downloaded APK normally lands at `/storage/emulated/0/Download/LIPQRA-0.1.8-alpha.apk`.

1. Use Android 12 or later with a front or rear camera and, for audio modes only, a microphone. Caption playback requires Android 13 or later.
2. In Files, tap the APK. If prompted, allow installation from this particular app only if you trust the source.
3. Tap **Install**, then **Open**. Turn off the temporary installation permission afterwards. To relaunch, tap **LIPQRA** in the app drawer.
4. This alpha uses a test key. Separate build machines generate different keys. Android may require uninstalling an earlier test build, which erases local settings. This build uses `com.blasllavero.lipqra`. Android treats it as a new installation alongside the earlier `io.lipqra` build. Settings, permissions and sessions do not migrate. Open the new build from the installer to avoid mixing them up.

## Silent lip reading · experimental

The default mode uses the camera only, even after upgrading from 0.1.7. No microphone, speech service, cloud inference or account is needed. This is a personal gesture matcher for previously taught expressions. It cannot transcribe arbitrary silent speech.

1. Choose a language for the vocabulary. Tap **Start** and allow camera access. The front camera is preferred. Keep the phone steady, use even light and fill the center box with your mouth. Keep your head still.
2. Tap **+ Teach**, type a short expression and tap **Start**. Relax your lips. When prompted, mouth the expression silently for about one second, then pause for a second. Repeat at **2/2**. Inconsistent samples require a new pair.
3. After the check mark, repeat the expression without touching the screen. Teach a second visually distinct expression and alternate between them. The bar measures motion in the box. It cannot confirm that a face or lips are present.
4. **Saved** lists up to 24 labels per language. Tap a label to delete it before retraining. The app stores text and two sequences of quantized brightness changes per label in private app storage excluded from backup. No video files are saved. Switching cameras cancels any unfinished training.
5. On a device, test with microphone permission denied and airplane mode on. Include stillness, head motion and an untaught word. Record incorrect matches as well as misses. Similar mouth shapes, changing light, camera movement and a small vocabulary can produce false matches. A single saved label is particularly easy to trigger.

Synthetic tests cover motion segmentation, time warping, lighting changes, storage and ambiguity. Accuracy on real speakers has not been measured. The matcher compares changes on a 12 × 8 grid using dynamic time warping. It does not identify individuals or track a face.

## Optional audio modes

Clear **Silent lip reading** in Settings before using these modes. The bundled videos describe audio-assisted use and play muted in silent mode.


The first launch after a fresh installation plays the introduction once in your device language, with English as the fallback. Close it with × or Back, or let it finish. Reopen it anytime with **What is the app for?** Clearing app data resets this preference.

1. Ask everyone in view and microphone range for permission. Explain any cloud transmission before enabling it.
2. In **Settings**, choose the app language and the language being spoken independently. Both default to English. Turn on **Overlay captions** to display the text over the lower edge of the preview.
3. For the first test leave OpenAI off. Tap **Save** or use **Start** from the main screen. Allow camera and microphone access. On-device recognition requires a compatible Android speech service and the corresponding offline language pack.
4. Tap the **two circular arrows** beside the status text above the preview to switch between the rear and front cameras. You can also choose a camera before tapping Start. The center dot turns mint green for the front camera. The switch is hidden on single-camera devices.
5. Aim at one consenting speaker. In cloud mode keep the lips inside the outlined area. Speak one at a time. Check uncertain names, numbers and instructions with the speaker.
6. Scroll longer captions as needed. **Stop** clears the screen and releases capture. Leaving the app also stops capture. A request already transmitted cannot be recalled.
7. **What is the app for?** and **How to use the app** play the [approved help videos](media/README.md) offline in landscape. The player uses the device language with English fallback, independently of the recognition language. Tap the video for playback controls. Use × or Back to close. Capture stops before playback. Tap Start to resume capture afterwards. A text guide with Read aloud is available if playback fails. The films use Android media output, which may be the loudspeaker.

The ten choices are English, Catalan, Spanish, French, Portuguese, Russian, Arabic, Mandarin Chinese, Hindi and Bengali. Captions follow the spoken language. Device support varies. The layout reserves navigation, gesture and display cutout space.

### Listen to captions

Select your headphones as the media output and verify the destination. Install a local voice for the spoken language. Enable **Read captions through headphones** in Settings and save. This optional feature starts off. It reads completed captions using a synthetic voice. A newer result interrupts unfinished speech to limit lag. Partial results are skipped. The cloud mode adds a three-second capture window plus processing time. Re-enable the setting after a route or voice failure.

The app checks the predicted Android route during playback. Wired headphones, USB headsets, hearing aids, BLE headsets and Bluetooth A2DP are accepted. A2DP can also refer to speakers. Sound may briefly change outputs before disconnection is detected. For sensitive conversations keep voice playback and spoken guides off.

## Continue with ChatGPT

1. Open Settings → Continue with ChatGPT. Authorize the open-source client in the system browser. LIPQRA requests automatic return to Settings when the browser callback matches the pending session. If the browser opens in a separate task or Android blocks the return, tap Return to LIPQRA on the local page. Keep the app running during sign-in. Use the same device and browser. No API key or private relay is needed for this mode.
2. Choose Review captions with ChatGPT, select the spoken language and save. Before every session, obtain permission from everyone and accept the disclosure. For local-only captions disable both ChatGPT review and OpenAI Realtime.
3. Frame the lips in the outlined box. Android on-device speech recognition provides the initial caption. For eligible requests, LIPQRA sends the final draft and up to six recent cropped frames directly to OpenAI. Audio stays on the device in this mode. The service uses your ChatGPT plan or credits, subject to eligibility and model access. The first compatible listed model is used. Responses may be delayed or inaccurate. If review is busy the next caption remains local. A failed review never starts the paid relay.
4. Sign out from Settings to clear the active credentials and attempt remote revocation. Select Continue with ChatGPT to reauthorize an existing registration or add another. Manage usage opens [ChatGPT settings](https://chatgpt.com/settings/usage).

This experimental implementation follows the [open-source authorization flow](https://developers.openai.com/siwc/token-sharing-open-source/sign-in). A temporary loopback listener bound to 127.0.0.1 receives the browser callback. The return link carries no tokens. Credentials use AES-GCM with an Android Keystore key. The app checks state, nonce, issuer, audience, signature, expiration and plan scopes. It sends streamed Responses requests with storage disabled. A ChatGPT login does not authorize the separate Realtime relay.

### Camera troubleshooting

The front camera is preferred for silent use. Switching keeps local speech recognition running and clears buffered images. In Realtime mode a partial audio clip is discarded and a new three-second clip starts. Previously sent requests cannot be recalled.

Camera2 preview is independent of speech recognition. If the camera is moving but captions are unavailable, check microphone permission and install a supported on-device language pack. Error 12 means the language is unsupported and 13 means the model is unavailable. For local error 13 on Android 13 or later, select **Download model**. Approve any system prompt. Android 14 and later can report progress and completion if the provider supports it. A requested or scheduled download may still be pending. Tap **Start** again when ready. Android 12 requires manual installation through the speech provider. LIPQRA retries without the region code for an unsupported language. If local recognition still fails, capture stops. You can change **Spoken language** or, when offered, allow the default Android speech service for this session only. That service may transmit audio over the internet. This fallback bypasses ChatGPT review and the Realtime relay. For offline use, decline it. Speak audibly and wait for Listening. The speech and processing indicators reflect Android callbacks, not lip detection. The app retries a stalled camera and hides its last frame when stopped. If preview fails, close other camera apps and tap Start again.

## Optional OpenAI Realtime relay

Run the private HTTPS relay below with an independently billed OpenAI API account. A ChatGPT subscription alone does not configure this separately billed mode. Keep the provider key on the server. The app code is MIT licensed. The remote service and Android speech implementation may be proprietary.

1. On a private server with Python 3.12 create an environment and install the dependencies. Put the API key and a separate random relay token of at least 32 characters in the server environment. Use a password manager to transfer the relay token to your phone. Never commit secrets.

```bash
cd server
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
read -rsp 'OpenAI API key ' OPENAI_API_KEY
read -rsp 'Private relay token ' LIPQRA_TOKEN
export OPENAI_API_KEY LIPQRA_TOKEN
python -m uvicorn relay:app --host 127.0.0.1 --port 8000 --no-access-log
```

2. Expose POST /caption through a private HTTPS reverse proxy with a trusted certificate, request size and rate limits, restricted access and no body logging. Use one worker. Set spending alerts.
3. In **Settings**, enable **OpenAI Realtime β**, enter your HTTPS address ending in /caption and your relay token. Tap **Save**, review the disclosure and tap **Start**. The app holds the token in memory only.
4. Three-second mono PCM16 clips at 24 kHz and up to 18 JPEG crops per clip go to the server and then to OpenAI. Crops may include other details inside the box. Review [data controls](https://developers.openai.com/api/docs/guides/your-data/), [Realtime conversations](https://developers.openai.com/api/docs/guides/realtime-conversations/) and [pricing](https://developers.openai.com/api/docs/pricing/).

## Limitations and validation

The guide is fixed. There is no automatic face tracking, open-vocabulary silent speech decoder, speaker separation or verified accuracy improvement. Independent clips may cut words. Slow requests can cause skipped clips. Do not rely on captions for critical decisions.

Local build, APK signature and seven tests passed with simulated provider responses. The JVM suite also checks PKCE and synthetic signed identity tokens. Physical device trials, live ChatGPT sign-in, live API testing and multilingual accuracy evaluation remain pending. Test Stop, leaving the app, Bluetooth disconnect, missing voices, large text and both navigation modes. Use consenting volunteers and reference transcripts to compare word error rates and delay with and without visual context.

## Build from source

Open the root in VS Code. Use Bash, JDK 17, zip, Android SDK Platform 35 and Build Tools 35.0.0. On Windows use WSL with the Linux SDK. The script compiles Java, builds DEX, packages text and video resources, aligns, signs and verifies one APK.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
bash build.sh
# Optional JVM checks download a checksum-pinned JSON test dependency
bash tests/run.sh
python3 media/verify.py LIPQRA-0.1.8-alpha.apk
# Optional tests after creating the server environment above
server/.venv/bin/python -m pip install httpx
(cd server && .venv/bin/python -m unittest -v)
```

The output is **LIPQRA-0.1.8-alpha.apk** in the project root. Keep the generated test key private. Use protected release signing before public distribution.
