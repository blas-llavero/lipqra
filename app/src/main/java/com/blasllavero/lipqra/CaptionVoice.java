package com.blasllavero.lipqra;

import android.content.Context;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import java.util.*;

final class CaptionVoice {
  private final Handler main = new Handler(Looper.getMainLooper());
  private final AudioManager audio;
  private final TextToSpeech engine;
  private final Runnable warning;
  private final AudioAttributes attributes =
      new AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
          .build();
  private boolean ready, closed, speaking;
  private int sequence;
  private String liveId;

  private final Runnable watchdog =
      new Runnable() {
        public void run() {
          if (!speaking || closed) return;
          if (!privateRoute()) fail();
          else main.postDelayed(this, 150);
        }
      };
  private final AudioDeviceCallback devices =
      new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
          if (speaking) fail();
        }

        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
          if (speaking && !privateRoute()) fail();
        }
      };

  CaptionVoice(Context context, Runnable warning) {
    this.warning = warning;
    audio = context.getSystemService(AudioManager.class);
    engine =
        new TextToSpeech(
            context,
            status ->
                main.post(
                    () -> {
                      if (!closed) ready = status == TextToSpeech.SUCCESS;
                    }));
    engine.setOnUtteranceProgressListener(
        new UtteranceProgressListener() {
          public void onStart(String id) {}

          public void onDone(String id) {
            finish(id, false);
          }

          public void onError(String id) {
            finish(id, true);
          }

          public void onStop(String id, boolean interrupted) {
            finish(id, false);
          }
        });
    audio.registerAudioDeviceCallback(devices, main);
  }

  private void finish(String id, boolean error) {
    main.post(
        () -> {
          if (closed || !Objects.equals(id, liveId)) return;
          if (error) fail();
          else {
            speaking = false;
            main.removeCallbacks(watchdog);
          }
        });
  }

  private boolean privateRoute() {
    if (Build.VERSION.SDK_INT < 33) return false;
    try {
      List<AudioDeviceInfo> outputs = audio.getAudioDevicesForAttributes(attributes);
      if (outputs.size() != 1) return false;
      switch (outputs.get(0).getType()) {
        case AudioDeviceInfo.TYPE_WIRED_HEADSET:
        case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
        case AudioDeviceInfo.TYPE_USB_HEADSET:
        case AudioDeviceInfo.TYPE_BLE_HEADSET:
        case AudioDeviceInfo.TYPE_HEARING_AID:
        case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
          return true;
        default:
          return false;
      }
    } catch (RuntimeException e) {
      return false;
    }
  }

  void say(String words, String tag) {
    if (closed || words == null || !words.codePoints().anyMatch(Character::isLetterOrDigit)) return;
    if (!ready || !privateRoute()) {
      fail();
      return;
    }
    Locale locale = Locale.forLanguageTag(tag);
    Voice best = null;
    Set<Voice> voices = engine.getVoices();
    if (voices != null)
      for (Voice v : voices) {
        if (v.isNetworkConnectionRequired()
            || !locale.getLanguage().equals(v.getLocale().getLanguage())
            || (v.getFeatures() != null
                && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))
          continue;
        if (best == null || score(v, locale) > score(best, locale)) best = v;
      }
    if (best == null
        || engine.setVoice(best) != TextToSpeech.SUCCESS
        || engine.setAudioAttributes(attributes) != TextToSpeech.SUCCESS
        || !privateRoute()) {
      fail();
      return;
    }
    liveId = "caption-" + (++sequence);
    speaking = true;
    main.removeCallbacks(watchdog);
    main.post(watchdog);
    if (engine.speak(words, TextToSpeech.QUEUE_FLUSH, null, liveId) == TextToSpeech.ERROR) fail();
  }

  private int score(Voice v, Locale l) {
    return (v.getLocale().equals(l) ? 1000 : 0) + v.getQuality() - v.getLatency() / 4;
  }

  private void fail() {
    stop();
    warning.run();
  }

  void stop() {
    liveId = null;
    speaking = false;
    main.removeCallbacks(watchdog);
    engine.stop();
  }

  void close() {
    closed = true;
    stop();
    audio.unregisterAudioDeviceCallback(devices);
    engine.shutdown();
  }
}
