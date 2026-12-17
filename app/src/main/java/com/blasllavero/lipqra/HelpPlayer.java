package com.blasllavero.lipqra;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.VideoView;

/** Offline player. The caller has stopped both capture and caption playback. */
public final class HelpPlayer extends Activity {
  private VideoView video;
  private MediaController controls;
  private int position;
  private boolean play = true;
  private boolean prepared;
  private boolean visible;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) {
      position = state.getInt("position");
      play = state.getBoolean("play", true);
    }
    Intent intent = getIntent();
    int id = intent.getIntExtra("video", 0);
    if (id == 0) {
      unavailable();
      return;
    }
    getWindow().setDecorFitsSystemWindows(false);
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.BLACK);
    root.setOnApplyWindowInsetsListener(
        (v, in) -> {
          Insets bars =
              in.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.systemGestures());
          v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
          return in;
        });
    video = new VideoView(this);
    video.setContentDescription(intent.getStringExtra("title"));
    root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    Button close = new Button(this);
    close.setText("×");
    close.setTextSize(25);
    close.setTextColor(Color.WHITE);
    close.setBackgroundColor(0x99000000);
    close.setContentDescription(getString(android.R.string.cancel));
    close.setOnClickListener(v -> finish());
    int size = Math.round(48 * getResources().getDisplayMetrics().density);
    root.addView(close, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.RIGHT));
    setContentView(root);
    root.requestApplyInsets();
    controls = new MediaController(this);
    video.setMediaController(controls);
    video.setOnErrorListener(
        (mp, what, extra) -> {
          unavailable();
          return true;
        });
    video.setOnPreparedListener(
        mp -> {
          if (intent.getBooleanExtra("mute", false)) mp.setVolume(0, 0);
          prepared = true;
          if (position > 0) video.seekTo(position);
          if (visible && play) video.start();
          else if (visible) controls.show(0);
        });
    video.setOnCompletionListener(mp -> finish());
    video.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + id));
  }

  private void unavailable() {
    setResult(RESULT_FIRST_USER);
    finish();
  }

  @Override
  protected void onResume() {
    super.onResume();
    visible = true;
    if (prepared && play) video.start();
  }

  @Override
  protected void onPause() {
    visible = false;
    if (video != null && prepared) {
      position = video.getCurrentPosition();
      play = video.isPlaying();
      video.pause();
    }
    if (controls != null) controls.hide();
    super.onPause();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putInt("position", position);
    state.putBoolean("play", play);
    super.onSaveInstanceState(state);
  }

  @Override
  protected void onDestroy() {
    if (video != null) video.stopPlayback();
    super.onDestroy();
  }
}
