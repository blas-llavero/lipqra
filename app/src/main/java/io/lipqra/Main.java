package io.lipqra;

import static android.Manifest.permission.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.media.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity {
  private final String[] voiceLabel = {
    "Read captions through headphones (Android 13+)",
    "Llegeix els subtítols pels auriculars (Android 13+)",
    "Leer subtítulos por auriculares (Android 13+)",
    "Lire les sous-titres au casque (Android 13+)",
    "Ler legendas nos fones (Android 13+)",
    "Читать субтитры в наушниках (Android 13+)",
    "قراءة النص عبر سماعات الرأس (Android 13+)",
    "通过耳机朗读字幕 (Android 13+)",
    "हेडफ़ोन पर उपशीर्षक सुनें (Android 13+)",
    "হেডফোনে লেখা শুনুন (Android 13+)"
  };
  private final String[] unavailable = {
    "Check headphones and offline voice", "Comprova els auriculars i la veu local",
    "Comprueba los auriculares y la voz local", "Vérifiez le casque et la voix locale",
    "Verifique os fones e a voz local", "Проверьте наушники и локальный голос",
    "تحقق من السماعات والصوت المحلي", "检查耳机和本地语音",
    "हेडफ़ोन और ऑफ़लाइन आवाज़ जाँचें", "হেডফোন ও অফলাইন কণ্ঠ পরীক্ষা করুন"
  };

  final int ink = 0xff102339, mint = 0xff60ebc3, slate = 0xff233951;
  final Handler handler = new Handler(Looper.getMainLooper());
  final ExecutorService uploads = Executors.newSingleThreadExecutor();
  final String[] permissions = {CAMERA, RECORD_AUDIO};
  final ArrayList<String[]> labels = new ArrayList<>();
  final List<String> frames = new ArrayList<>();
  SharedPreferences prefs;
  int ui, spoken;
  volatile int generation;
  String token = "";
  boolean active, cloud, overlay, foreground, readCaptions, busy, resumeAfterGrant;
  TextureView preview;
  TextView status, caption;
  Button toggle;
  Camera camera;
  SpeechRecognizer speech;
  TextToSpeech voice;
  CaptionVoice reader;
  volatile HttpURLConnection pending;

  String t(int i) {
    return labels.get(ui)[i];
  }

  String language() {
    return labels.get(spoken)[0];
  }

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    getWindow().setDecorFitsSystemWindows(false);
    try (BufferedReader r =
        new BufferedReader(new InputStreamReader(getAssets().open("labels.txt"), "UTF-8"))) {
      String line;
      while ((line = r.readLine()) != null) labels.add(line.split("\\|"));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    prefs = getPreferences(0);
    ui = prefs.getInt("ui", 0);
    spoken = prefs.getInt("spoken", 0);
    cloud = prefs.getBoolean("cloud", false);
    overlay = prefs.getBoolean("overlay", false);
    readCaptions = Build.VERSION.SDK_INT >= 33 && prefs.getBoolean("read", false);
    voice = new TextToSpeech(this, s -> {});
    reader =
        new CaptionVoice(
            this,
            () -> {
              readCaptions = false;
              prefs.edit().putBoolean("read", false).apply();
              if (status != null) status.setText(unavailable[ui]);
            });
    home();
  }

  LinearLayout group(boolean vertical) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(vertical ? 1 : 0);
    l.setGravity(Gravity.CENTER);
    return l;
  }

  TextView label(String s, int size) {
    TextView v = new TextView(this);
    v.setTextColor(Color.WHITE);
    v.setText(s);
    v.setGravity(Gravity.CENTER);
    v.setTextSize(size);
    v.setPadding(dp(6), dp(5), dp(6), dp(5));
    return v;
  }

  Button button(String s, boolean primary, View.OnClickListener action) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextSize(primary ? 18 : 14);
    b.setTextColor(primary ? ink : Color.WHITE);
    b.setMinHeight(dp(50));
    b.setPadding(dp(7), dp(5), dp(7), dp(5));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(primary ? mint : slate);
    bg.setCornerRadius(dp(14));
    b.setBackground(bg);
    b.setOnClickListener(action);
    return b;
  }

  void cell(LinearLayout row, View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
    p.setMargins(5, 6, 5, 6);
    row.addView(v, p);
  }

  void home() {
    LinearLayout root = group(true);
    root.setBackgroundColor(ink);
    root.setLayoutDirection(ui == 6 ? 1 : 0);
    root.setOnApplyWindowInsetsListener(
        (v, in) -> {
          Insets a =
              in.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.systemGestures());
          v.setPadding(a.left + dp(8), a.top + dp(4), a.right + dp(8), a.bottom + dp(6));
          return in;
        });
    LinearLayout bar = group(false);
    root.addView(bar, -1, -2);
    TextView title = label("LIPQRA", 22);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setTextColor(mint);
    cell(bar, title);
    cell(bar, button(t(2), false, v -> settings()));
    status = label("", 14);
    root.addView(status, -1, -2);
    FrameLayout stage = new FrameLayout(this);
    stage.setBackgroundColor(0xff081623);
    root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    preview = new TextureView(this);
    stage.addView(preview, -1, -1);
    if (cloud)
      stage.addView(
          new View(this) {
            protected void onDraw(Canvas c) {
              Paint p = new Paint();
              p.setColor(mint);
              p.setStyle(Paint.Style.STROKE);
              p.setStrokeWidth(dp(2));
              c.drawRect(
                  getWidth() * .25f,
                  getHeight() * .375f,
                  getWidth() * .75f,
                  getHeight() * .625f,
                  p);
            }
          },
          -1,
          -1);
    caption = label("", 22);
    caption.setLines(overlay ? 3 : 4);
    caption.setBackgroundColor(0xd9000000);
    caption.setMovementMethod(new android.text.method.ScrollingMovementMethod());
    caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    if (overlay) stage.addView(caption, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    else root.addView(caption, -1, -2);
    toggle =
        button(
            t(3),
            true,
            v -> {
              if (active) stop();
              else begin();
            });
    root.addView(toggle, -1, -2);
    LinearLayout row = group(false);
    root.addView(row, -1, -2);
    cell(row, button(t(5), false, v -> guide(5)));
    cell(row, button(t(6), false, v -> guide(6)));
    setContentView(root);
    root.requestApplyInsets();
    ready();
  }

  void ready() {
    status.setText(labels.get(spoken)[1] + " · " + (cloud ? "OpenAI β" : t(10)));
    caption.setText(t(13));
    toggle.setText(t(3));
  }

  private String[] deviceLanguage() {
    String language =
        android.content.res.Resources.getSystem()
            .getConfiguration()
            .getLocales()
            .get(0)
            .getLanguage();
    for (String[] row : labels) if (row[0].startsWith(language + "-")) return row;
    return labels.get(0);
  }

  void guide(int which) {
    stop();
    String[] row = deviceLanguage();
    String name =
        (which == 5 ? "purpose_" : "guide_") + Locale.forLanguageTag(row[0]).getLanguage();
    int id = getResources().getIdentifier(name, "raw", getPackageName());
    if (id == 0) {
      showText(which);
      return;
    }
    Intent player = new Intent(this, HelpPlayer.class);
    player.putExtra("video", id);
    player.putExtra("title", row[which]);
    startActivityForResult(player, which);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if ((request == 5 || request == 6) && result == RESULT_FIRST_USER) showText(request);
  }

  void showText(int which) {
    stop();
    final String[] row = deviceLanguage();
    new AlertDialog.Builder(this)
        .setTitle(row[which])
        .setMessage(row[which + 8])
        .setPositiveButton(android.R.string.ok, null)
        .setNeutralButton(
            row[18],
            (d, w) -> {
              if (voice.setLanguage(Locale.forLanguageTag(row[0])) >= 0)
                voice.speak(row[which + 8], 0, null, "guide");
              else status.setText(t(15));
            })
        .show();
  }

  Spinner languages(int index) {
    Spinner sp = new Spinner(this);
    ArrayList<String> names = new ArrayList<>();
    for (String[] a : labels) names.add(a[1]);
    sp.setAdapter(
        new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, names));
    sp.setSelection(index);
    return sp;
  }

  CheckBox check(LinearLayout parent, String name, boolean checked) {
    CheckBox box = new CheckBox(this);
    box.setText(name);
    box.setChecked(checked);
    parent.addView(box, -1, -2);
    return box;
  }

  void settings() {
    stop();
    ScrollView scroll = new ScrollView(this);
    LinearLayout l = group(true);
    scroll.addView(l);
    Spinner a = languages(ui), b = languages(spoken);
    l.addView(label(t(8), 16));
    l.addView(a, -1, -2);
    l.addView(label(t(7), 16));
    l.addView(b, -1, -2);
    CheckBox over = check(l, t(9), overlay),
        read = check(l, voiceLabel[ui], readCaptions),
        online = check(l, "OpenAI Realtime β", cloud);
    read.setEnabled(Build.VERSION.SDK_INT >= 33);
    LinearLayout net = group(true);
    l.addView(net, -1, -2);
    net.setVisibility(cloud ? 0 : 8);
    online.setOnCheckedChangeListener((v, on) -> net.setVisibility(on ? 0 : 8));
    net.addView(label(t(11), 15));
    EditText url = new EditText(this);
    url.setHint("https://…/caption");
    url.setSingleLine();
    url.setText(prefs.getString("url", ""));
    net.addView(url, -1, -2);
    EditText key = new EditText(this);
    key.setHint(t(12));
    key.setInputType(129);
    key.setSaveEnabled(false);
    key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    key.setText(token);
    net.addView(key, -1, -2);
    url.addTextChangedListener(
        new android.text.TextWatcher() {
          public void beforeTextChanged(CharSequence s, int x, int y, int z) {}

          public void afterTextChanged(android.text.Editable s) {
            key.setText("");
          }

          public void onTextChanged(CharSequence s, int x, int y, int z) {}
        });
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle(t(2))
            .setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(t(19), null)
            .show();
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              String endpoint = url.getText().toString().trim(),
                  value = key.getText().toString().trim();
              if (online.isChecked())
                try {
                  URL u = new URL(endpoint);
                  if (!"https".equals(u.getProtocol())
                      || u.getHost().isEmpty()
                      || u.getUserInfo() != null
                      || value.length() < 32
                      || value.startsWith("sk-")) throw new Exception();
                } catch (Exception e) {
                  url.setError(t(17));
                  return;
                }
              ui = a.getSelectedItemPosition();
              spoken = b.getSelectedItemPosition();
              cloud = online.isChecked();
              overlay = over.isChecked();
              readCaptions = read.isChecked();
              token = cloud ? value : "";
              prefs
                  .edit()
                  .putString("url", endpoint)
                  .putInt("ui", ui)
                  .putInt("spoken", spoken)
                  .putBoolean("cloud", cloud)
                  .putBoolean("overlay", overlay)
                  .putBoolean("read", readCaptions)
                  .apply();
              dialog.dismiss();
              home();
              begin();
            });
  }

  void begin() {
    if (!cloud) {
      start();
      return;
    }
    if (token.isEmpty()) {
      settings();
      return;
    }
    new AlertDialog.Builder(this)
        .setMessage(t(11))
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(t(3), (d, w) -> start())
        .show();
  }

  void start() {
    if (!foreground || active) return;
    voice.stop();
    for (String p : permissions)
      if (checkSelfPermission(p) != 0) {
        requestPermissions(permissions, 12);
        return;
      }
    if (!preview.isAvailable() || preview.getWidth() == 0 || preview.getHeight() == 0) {
      int id = generation;
      handler.postDelayed(
          () -> {
            if (id == generation) start();
          },
          150);
      return;
    }
    active = true;
    int id = ++generation;
    toggle.setText(t(4));
    caption.setText("…");
    status.setText(t(16) + " · " + (cloud ? "OpenAI β" : t(10)) + " · " + language());
    try {
      Camera.CameraInfo info = new Camera.CameraInfo();
      for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
        Camera.getCameraInfo(i, info);
        if (info.facing == 0) {
          camera = Camera.open(i);
          break;
        }
      }
      if (camera == null) throw new IOException();
      int rotation = (info.orientation - getDisplay().getRotation() * 90 + 360) % 360;
      camera.setDisplayOrientation(rotation);
      Camera.Parameters params = camera.getParameters();
      if (params.getSupportedFocusModes().contains("continuous-video"))
        params.setFocusMode("continuous-video");
      camera.setParameters(params);
      Camera.Size size = params.getPreviewSize();
      float ratio =
          rotation % 180 == 0 ? (float) size.width / size.height : (float) size.height / size.width;
      int w = preview.getWidth(), h = preview.getHeight();
      float scale = ratio * h / w;
      Matrix m = new Matrix();
      m.setScale(Math.max(1, scale), Math.max(1, 1 / scale), w / 2f, h / 2f);
      preview.setTransform(m);
      camera.setPreviewTexture(preview.getSurfaceTexture());
      camera.startPreview();
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      if (cloud) {
        sample(id);
        new Thread(() -> record(id)).start();
      } else listen(id);
    } catch (Exception e) {
      fail(id);
    }
  }

  public void onRequestPermissionsResult(int code, String[] p, int[] result) {
    super.onRequestPermissionsResult(code, p, result);
    if (result.length == 2 && result[0] == 0 && result[1] == 0) {
      if (foreground) start();
      else resumeAfterGrant = true;
    } else status.setText(t(15));
  }

  void display(String words, boolean complete) {
    if (words == null || words.trim().isEmpty()) return;
    caption.scrollTo(0, 0);
    caption.setText(words);
    if (complete && active && readCaptions) reader.say(words, language());
  }

  void listen(int id) {
    if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
      fail(id);
      return;
    }
    speech = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language());
    intent.putExtra(
        RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
    intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
    speech.setRecognitionListener(
        new RecognitionListener() {
          public void onReadyForSpeech(Bundle b) {}

          public void onBeginningOfSpeech() {}

          public void onEndOfSpeech() {}

          public void onEvent(int n, Bundle b) {}

          public void onBufferReceived(byte[] b) {}

          public void onRmsChanged(float n) {}

          void show(Bundle b, boolean complete) {
            if (id != generation || b == null) return;
            ArrayList<String> words = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (words != null && !words.isEmpty()) display(words.get(0), complete);
          }

          void restart() {
            handler.postDelayed(
                () -> {
                  if (id == generation)
                    try {
                      speech.startListening(intent);
                    } catch (Exception e) {
                      fail(id);
                    }
                },
                350);
          }

          public void onPartialResults(Bundle b) {
            show(b, false);
          }

          public void onResults(Bundle b) {
            show(b, true);
            restart();
          }

          public void onError(int n) {
            if (n == 6 || n == 7) restart();
            else fail(id);
          }
        });
    speech.startListening(intent);
  }

  // Take only the centered crop indicated in the camera view.
  void sample(int id) {
    if (generation != id) return;
    try {
      int h = Math.max(8, 8 * Math.round(40f * preview.getHeight() / preview.getWidth()));
      Bitmap frame = preview.getBitmap(320, h);
      if (frame != null) {
        Bitmap crop = Bitmap.createBitmap(frame, 80, h * 3 / 8, 160, h / 4);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        crop.compress(Bitmap.CompressFormat.JPEG, 82, bytes);
        frames.add(android.util.Base64.encodeToString(bytes.toByteArray(), 2));
        frame.recycle();
        crop.recycle();
        if (frames.size() > 18) frames.remove(0);
      }
      handler.postDelayed(() -> sample(id), 166);
    } catch (Exception e) {
      fail(id);
    }
  }

  // Capture three seconds of 24 kHz mono PCM16. Avoid building up a stale queue.
  void record(int id) {
    AudioRecord mic = null;
    try {
      int min = AudioRecord.getMinBufferSize(24000, 16, 2);
      mic =
          new AudioRecord(
              MediaRecorder.AudioSource.VOICE_RECOGNITION, 24000, 16, 2, Math.max(min * 2, 48000));
      mic.startRecording();
      while (generation == id) {
        byte[] audio = new byte[144000];
        int pos = 0;
        while (pos < audio.length && generation == id) {
          int n = mic.read(audio, pos, Math.min(4800, audio.length - pos));
          if (n <= 0) throw new IOException();
          pos += n;
        }
        handler.post(
            () -> {
              if (id != generation) return;
              ArrayList<String> batch = new ArrayList<>(frames);
              frames.clear();
              if (batch.isEmpty() || busy) {
                status.setText(t(15));
                return;
              }
              busy = true;
              String access = token, lang = language(), url = prefs.getString("url", "");
              uploads.submit(() -> upload(id, audio, batch, access, lang, url));
            });
      }
    } catch (Exception e) {
      handler.post(() -> fail(id));
    } finally {
      if (mic != null) mic.release();
    }
  }

  void upload(int id, byte[] audio, List<String> images, String access, String lang, String url) {
    HttpURLConnection conn = null;
    try {
      if (id != generation) return;
      JSONObject body =
          new JSONObject()
              .put("language", lang)
              .put("frames", new JSONArray(images))
              .put("pcm", android.util.Base64.encodeToString(audio, 2));
      conn = (HttpURLConnection) new URL(url).openConnection();
      pending = conn;
      conn.setInstanceFollowRedirects(false);
      conn.setConnectTimeout(5000);
      conn.setReadTimeout(12000);
      conn.setRequestMethod("POST");
      conn.setDoOutput(true);
      conn.setRequestProperty("Content-Type", "application/json");
      conn.setRequestProperty("Authorization", "Bearer " + access);
      if (id != generation) return;
      try (OutputStream out = conn.getOutputStream()) {
        out.write(body.toString().getBytes("UTF-8"));
      }
      try (BufferedReader r =
          new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
        String line = new JSONObject(r.readLine()).getString("caption");
        handler.post(
            () -> {
              if (id == generation) {
                status.setText("OpenAI β · " + lang);
                display(line, true);
              }
            });
      }
    } catch (Exception e) {
      handler.post(() -> fail(id));
    } finally {
      if (conn != null) conn.disconnect();
      pending = null;
      handler.post(
          () -> {
            if (id == generation) busy = false;
          });
    }
  }

  void fail(int id) {
    if (id == generation) {
      stop();
      status.setText(t(15));
    }
  }

  void stop() {
    ++generation;
    active = false;
    busy = false;
    frames.clear();
    reader.stop();
    voice.stop();
    if (speech != null) {
      speech.destroy();
      speech = null;
    }
    if (camera != null) {
      camera.release();
      camera = null;
    }
    HttpURLConnection c = pending;
    if (c != null) new Thread(c::disconnect).start();
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    ready();
  }

  protected void onResume() {
    super.onResume();
    foreground = true;
    if (resumeAfterGrant) {
      resumeAfterGrant = false;
      start();
    }
  }

  protected void onPause() {
    foreground = false;
    stop();
    super.onPause();
  }

  protected void onDestroy() {
    uploads.shutdownNow();
    reader.close();
    voice.shutdown();
    super.onDestroy();
  }
}
