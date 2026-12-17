package com.blasllavero.lipqra;

import static android.Manifest.permission.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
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
  LiveCamera camera;
  final LensChoice lens = new LensChoice();
  SwitchCameraButton flip;
  FrameLayout stage;
  Toast lensToast;

  void refreshLensButton() {
    flip.setVisibility(lens.canSwitch() ? View.VISIBLE : View.GONE);
    flip.update(msg(lens.front() ? 17 : 16), lens.front());
  }

  void installPreview() {
    if (camera != null) {
      camera.stop();
      preview.setSurfaceTextureListener(null);
      ((ViewGroup) preview.getParent()).removeView(preview);
    }
    preview = new TextureView(this);
    preview.setAlpha(0);
    camera =
        new LiveCamera(
            preview,
            lens.front(),
            () -> {
              if (active) {
                stop();
                status.setText(msg(7));
                caption.setText(msg(7));
              }
            });
    stage.addView(preview, 0, new FrameLayout.LayoutParams(-1, -1));
  }

  void switchCamera() {
    if (!lens.switchLens()) return;
    if (silent) {
      resetVisual();
      prompt();
    }
    frames.clear();
    captionSequence++;
    busy = false;
    // A fresh TextureView prevents a queued frame from the old sensor being sampled.
    installPreview();
    refreshLensButton();
    flip.animate().rotationBy(180f).setDuration(250).start();
    if (lensToast != null) lensToast.cancel();
    lensToast = Toast.makeText(this, msg(lens.front() ? 18 : 19), Toast.LENGTH_SHORT);
    lensToast.show();
    if (active) {
      if (!silent && (reviewing || cloud))
        status.setText(t(16) + " · " + mode() + " · " + language());
      camera.start();
    }
  }

  Plan plan;
  boolean review, reviewing, signing;
  int captionSequence;
  Runnable afterLogin;
  final ArrayList<String[]> messages = new ArrayList<>();
  final ExecutorService auth = Executors.newSingleThreadExecutor();

  String msg(int i) {
    return messages.get(ui)[i];
  }

  String mode() {
    return systemSpeech ? "Android" : cloud ? "OpenAI Realtime β" : reviewing ? "ChatGPT" : t(10);
  }

  void usage() {
    try {
      startActivity(
          new Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/settings/usage")));
    } catch (Exception e) {
      status.setText(msg(8));
    }
  }

  void accountDone(Runnable result) {
    handler.post(
        () -> {
          if (isDestroyed() || isFinishing()) return;
          signing = false;
          if (foreground) result.run();
          else afterLogin = result;
        });
  }

  private void returnFromBrowser() {
    if (!signing || foreground || isFinishing() || isDestroyed()) return;
    try {
      startActivity(
          new Intent(this, Main.class)
              .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    } catch (ActivityNotFoundException | SecurityException ignored) {
      // The loopback page still offers a manual return on restrictive browsers.
    }
  }

  void signIn(String id) {
    if (signing) return;
    signing = true;
    status.setText(msg(13));
    String back = msg(3);
    auth.submit(
        () -> {
          try {
            plan.login(
                id,
                back,
                () -> handler.post(this::returnFromBrowser),
                url ->
                    handler.post(
                        () -> {
                          try {
                            if (isDestroyed() || isFinishing()) {
                              plan.cancelLogin();
                              return;
                            }
                            // A Custom Tab stays in this task, so CLEAR_TOP can dismiss it.
                            Intent tab =
                                new Intent(Intent.ACTION_VIEW, url)
                                    .addCategory(Intent.CATEGORY_BROWSABLE);
                            Bundle options = new Bundle();
                            options.putBinder("android.support.customtabs.extra.SESSION", null);
                            tab.putExtras(options);
                            startActivity(tab);
                          } catch (Exception ex) {
                            plan.cancelLogin();
                          }
                        }));
            accountDone(
                () -> {
                  stop();
                  review = true;
                  cloud = false;
                  token = "";
                  prefs.edit().putBoolean("review", true).putBoolean("cloud", false).apply();
                  home();
                  settings();
                });
          } catch (Exception e) {
            accountDone(
                () -> {
                  status.setText(msg(8));
                  caption.setText(msg(8));
                });
          }
        });
  }

  void chooseAccount() {
    if (signing) {
      plan.cancelLogin();
      return;
    }
    signing = true;
    auth.submit(
        () -> {
          try {
            Map<String, String> profiles = plan.accounts();
            accountDone(
                () -> {
                  if (profiles.isEmpty()) {
                    signIn("");
                    return;
                  }
                  List<String> ids = new ArrayList<>(profiles.keySet());
                  List<String> options = new ArrayList<>(profiles.values());
                  options.add(msg(14));
                  new AlertDialog.Builder(this)
                      .setTitle(msg(0))
                      .setItems(
                          options.toArray(new String[0]),
                          (d, i) -> signIn(i < ids.size() ? ids.get(i) : ""))
                      .show();
                });
          } catch (Exception e) {
            accountDone(() -> status.setText(msg(8)));
          }
        });
  }

  void signOut() {
    String id = plan.active();
    review = false;
    reviewing = false;
    prefs.edit().putBoolean("review", false).apply();
    plan.select("");
    ready();
    auth.submit(
        () -> {
          boolean ok = false;
          try {
            ok = plan.logout(id);
          } catch (Exception ignored) {
          }
          if (!ok) handler.post(() -> status.setText(msg(9)));
        });
  }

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
    try (BufferedReader r =
        new BufferedReader(new InputStreamReader(getAssets().open("messages.txt"), "UTF-8"))) {
      String line;
      while ((line = r.readLine()) != null) messages.add(line.split("\\|"));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    prefs = getPreferences(0);
    silent = prefs.getBoolean("silent", true);
    LiveCamera.detect(this, lens);
    if (silent && lens.canSwitch() && !lens.front()) lens.switchLens();
    plan = new Plan(this);
    review = !plan.active().isEmpty() && prefs.getBoolean("review", false);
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
    if (Intent.ACTION_MAIN.equals(getIntent().getAction())
        && !prefs.getBoolean("introShown", false)) {
      // Mark before launching the landscape player, including when the user skips it.
      prefs.edit().putBoolean("introShown", true).apply();
      guide(5);
    }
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

  boolean silent;
  VisualWords visual = new VisualWords();
  ProgressBar meter;
  Button saved;
  String teaching, pendingTeaching;
  float[][] first;
  long seen, previous;
  final Bitmap small = Bitmap.createBitmap(144, 192, Bitmap.Config.ARGB_8888);
  final int[] pixels = new int[72 * 48];

  android.util.AtomicFile vocabulary() {
    return new android.util.AtomicFile(new File(getNoBackupFilesDir(), "visual1-" + language()));
  }

  void loadWords() {
    visual = new VisualWords();
    try (DataInputStream in =
        new DataInputStream(new BufferedInputStream(vocabulary().openRead()))) {
      visual.read(in);
    } catch (FileNotFoundException empty) {
    } catch (IOException ex) {
      Toast.makeText(this, msg(43), Toast.LENGTH_LONG).show();
    }
  }

  boolean saveWords() {
    android.util.AtomicFile file = vocabulary();
    FileOutputStream stream = null;
    try {
      stream = file.startWrite();
      DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream));
      visual.write(out);
      out.flush();
      file.finishWrite(stream);
      saved.setText(msg(35) + " · " + visual.bank.size());
      return true;
    } catch (IOException ex) {
      file.failWrite(stream);
      loadWords();
      caption.setText(msg(43));
      return false;
    }
  }

  void manage() {
    if (visual.bank.isEmpty()) {
      teach();
      return;
    }
    String[] words = visual.bank.keySet().toArray(new String[0]);
    new AlertDialog.Builder(this)
        .setTitle(msg(35) + " · " + language())
        .setItems(
            words,
            (d, i) ->
                new AlertDialog.Builder(this)
                    .setTitle(words[i])
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(
                        msg(41),
                        (a, b) -> {
                          visual.bank.remove(words[i]);
                          if (saveWords()) caption.setText(msg(36));
                        })
                    .show())
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  void resetVisual() {
    visual.reset();
    first = null;
    teaching = null;
    seen = previous = 0;
    if (meter != null) meter.setProgress(0);
  }

  void teach() {
    if (visual.bank.size() >= VisualWords.LIMIT) {
      Toast.makeText(this, msg(35) + " · 24/24", Toast.LENGTH_LONG).show();
      manage();
      return;
    }
    resetVisual();
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setFilters(
        new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(48)});
    input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    input.setSaveEnabled(false);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle(msg(34) + " · " + language())
            .setMessage(msg(36))
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(t(3), null)
            .show();
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              String word = input.getText().toString().trim();
              if (word.isEmpty() || visual.bank.containsKey(word)) {
                input.setError(word.isEmpty() ? msg(34) : msg(35));
                return;
              }
              dialog.dismiss();
              resetVisual();
              teaching = word;
              if (!active) start();
              else prompt();
            });
  }

  void prompt() {
    caption.setText(
        teaching == null ? msg(36) : teaching + " · " + (first == null ? "1" : "2") + "/2");
  }

  void processGesture(float[][] clip) {
    if (clip.length == 0) {
      caption.setText(msg(40) + (teaching == null ? "" : " · " + teaching));
      return;
    }
    if (teaching == null) {
      String word = visual.match(clip);
      caption.setText(word == null ? msg(40) : word);
      return;
    }
    if (first == null) {
      first = clip;
      prompt();
      return;
    }
    if (VisualWords.cost(first, clip) >= .46) {
      first = null;
      caption.setText(msg(40) + "\n" + teaching + " · 1/2");
      return;
    }
    visual.bank.put(teaching, new float[][][] {first, clip});
    if (saveWords()) caption.setText(msg(35) + " ✓ " + teaching + "\n" + msg(38));
    first = null;
    teaching = null;
  }

  void scan(int id) {
    if (id != generation || !silent || !active) return;
    handler.postDelayed(() -> scan(id), 65);
    if (!camera.hasFrame() || !preview.isAvailable() || seen == camera.serial) {
      if (previous != 0 && SystemClock.elapsedRealtime() - previous > 500) {
        meter.setProgress(0);
        status.setText(msg(13));
        visual.reset();
        previous = 0;
      }
      return;
    }
    seen = camera.serial;
    long now = SystemClock.elapsedRealtime();
    if (now - previous > 350) visual.reset();
    previous = now;
    try {
      if (preview.getBitmap(small) == null) return;
      small.getPixels(pixels, 0, 72, 36, 72, 72, 48);
    } catch (IllegalStateException unavailable) {
      visual.reset();
      return;
    }
    float[] f = VisualWords.features(pixels);
    float[][] clip = visual.push(f);
    meter.setProgress(Math.min(100, (int) (visual.motion * 350)));
    int phase = f == null ? 42 : visual.rest == null ? 37 : visual.recording ? 39 : 38;
    if (clip != null && (teaching != null || !visual.bank.isEmpty())) processGesture(clip);
    String action = teaching == null && visual.bank.isEmpty() ? msg(34) : msg(phase);
    String text =
        action
            + " · "
            + language()
            + (teaching == null ? "" : " · " + (first == null ? 1 : 2) + "/2");
    if (!text.contentEquals(status.getText())) status.setText(text);
  }

  void home() {
    if (silent) loadWords();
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
    ImageView logo = new ImageView(this);
    logo.setImageResource(getResources().getIdentifier("lipqra", "drawable", getPackageName()));
    logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    bar.addView(logo, dp(52), dp(52));
    TextView title = label("LIPQRA", 22);
    title.setSingleLine();
    title.setAutoSizeTextTypeUniformWithConfiguration(
        12, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setTextColor(mint);
    cell(bar, title);
    cell(bar, button(t(2), false, v -> settings()));
    status = label("", 14);
    LinearLayout info = group(false);
    root.addView(info, -1, -2);
    info.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
    stage = new FrameLayout(this);
    stage.setBackgroundColor(0xff081623);
    root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    LiveCamera.detect(this, lens);
    installPreview();
    if (silent || cloud || review)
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
    flip = new SwitchCameraButton(this);
    flip.setOnClickListener(v -> switchCamera());
    info.addView(flip, dp(50), dp(50));
    refreshLensButton();
    toggle =
        button(
            t(3),
            true,
            v -> {
              if (active) stop();
              else begin();
            });
    if (silent) {
      meter = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
      meter.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));
      root.addView(meter, -1, dp(9));
      LinearLayout tools = group(false);
      cell(tools, button("+ " + msg(34), false, v -> teach()));
      saved =
          button(
              msg(35) + " · " + visual.bank.size(),
              false,
              v -> {
                resetVisual();
                manage();
              });
      cell(tools, saved);
      root.addView(tools, -1, -2);
    }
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
    if (silent) {
      status.setText(msg(33) + " · " + language());
      caption.setText(msg(36));
      toggle.setText(t(3));
      return;
    }
    status.setText(labels.get(spoken)[1] + " · " + (review ? "ChatGPT" : mode()));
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
    player.putExtra("mute", silent);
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
    modelStatus = null;
    releaseDownloader();
    stop();
    ScrollView scroll = new ScrollView(this);
    LinearLayout l = group(true);
    scroll.addView(l);
    CheckBox localVisual = check(l, msg(33), silent);
    l.addView(label(msg(36), 14));
    boolean signed = !plan.active().isEmpty();
    Button login = button(signing ? getString(android.R.string.cancel) : msg(0), true, null);
    l.addView(login, -1, -2);
    TextView identity = label(msg(10), 14);
    Button logout = button(msg(1), false, null);
    CheckBox inspect = new CheckBox(this);
    inspect.setChecked(review && signed);
    inspect.setText(msg(4));
    if (signed) {
      l.addView(identity, -1, -2);
      l.addView(inspect, -1, -2);
      auth.submit(
          () -> {
            try {
              String account = plan.accounts().get(plan.active());
              if (account != null) handler.post(() -> identity.setText(msg(10) + " · " + account));
            } catch (Exception ignored) {
            }
          });
      l.addView(logout, -1, -2);
    }
    l.addView(label(msg(5), 14), -1, -2);
    l.addView(button(msg(2), false, v -> usage()), -1, -2);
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
    online.setOnCheckedChangeListener(
        (v, on) -> {
          net.setVisibility(on ? 0 : 8);
          if (on) inspect.setChecked(false);
        });
    inspect.setOnCheckedChangeListener(
        (v, on) -> {
          if (on) online.setChecked(false);
        });
    net.addView(label(t(11), 15));
    Runnable choices =
        () -> {
          boolean audio = !localVisual.isChecked();
          inspect.setEnabled(audio);
          online.setEnabled(audio);
          read.setEnabled(audio && Build.VERSION.SDK_INT >= 33);
          login.setEnabled(audio);
          net.setVisibility(audio && online.isChecked() ? 0 : 8);
        };
    localVisual.setOnCheckedChangeListener((v, on) -> choices.run());
    choices.run();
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
    login.setOnClickListener(
        v -> {
          ui = a.getSelectedItemPosition();
          spoken = b.getSelectedItemPosition();
          prefs.edit().putInt("ui", ui).putInt("spoken", spoken).apply();
          dialog.dismiss();
          home();
          chooseAccount();
        });
    logout.setOnClickListener(
        v -> {
          dialog.dismiss();
          signOut();
          home();
        });
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              String endpoint = url.getText().toString().trim(),
                  value = key.getText().toString().trim();
              if (!localVisual.isChecked() && online.isChecked())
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
              silent = localVisual.isChecked();
              prefs.edit().putBoolean("silent", silent).apply();
              cloud = !silent && online.isChecked();
              review = !silent && !cloud && inspect.isChecked() && !plan.active().isEmpty();
              prefs.edit().putBoolean("review", review).apply();
              overlay = over.isChecked();
              readCaptions = !silent && read.isChecked();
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
    if (silent) {
      start();
      return;
    }
    if (signing) {
      status.setText(msg(13));
      return;
    }
    if (review) {
      new AlertDialog.Builder(this)
          .setTitle(msg(10))
          .setMessage(msg(5))
          .setNegativeButton(android.R.string.cancel, null)
          .setPositiveButton(t(3), (d, w) -> start())
          .show();
      return;
    }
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
    String[] needed = silent ? new String[] {CAMERA} : permissions;
    for (String p : needed)
      if (checkSelfPermission(p) != 0) {
        pendingTeaching = silent ? teaching : null;
        requestPermissions(needed, 12);
        return;
      }
    startSession();
  }

  boolean systemSpeech;

  void startSession() {
    startSession(false);
  }

  void startSession(boolean system) {
    if (!foreground || active) return;
    modelStatus = null;
    releaseDownloader();
    active = true;
    int id = ++generation;
    systemSpeech = system;
    reviewing = !silent && review && !system;
    toggle.setText(t(4));
    caption.setText("…");
    status.setText(t(16) + " · " + mode() + " · " + language());
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    boolean wasFront = lens.front();
    LiveCamera.detect(this, lens);
    if (wasFront != lens.front()) installPreview();
    refreshLensButton();
    camera.start();
    if (silent) {
      status.setText(msg(37));
      prompt();
      scan(id);
      return;
    }
    if (checkSelfPermission(RECORD_AUDIO) != 0) {
      stop();
      status.setText(msg(12));
      caption.setText(msg(12));
      return;
    }
    if (cloud || reviewing) sample(id);
    if (cloud) new Thread(() -> record(id)).start();
    else
      try {
        listen(id);
      } catch (Exception e) {
        speechFailure(id, SpeechRecognizer.ERROR_CLIENT);
      }
  }

  public void onRequestPermissionsResult(int code, String[] p, int[] result) {
    super.onRequestPermissionsResult(code, p, result);
    if (code != 12) return;
    String requestedWord = pendingTeaching;
    pendingTeaching = null;
    if (checkSelfPermission(CAMERA) == 0) {
      if (silent) teaching = requestedWord;
      if (foreground) startSession();
      else resumeAfterGrant = true;
    } else {
      resetVisual();
      status.setText(silent ? msg(44) : msg(12));
    }
  }

  void display(String words, boolean complete) {
    if (words == null || words.trim().isEmpty()) return;
    caption.scrollTo(0, 0);
    caption.setText(words);
    if (complete && active && readCaptions) reader.say(words, language());
  }

  Intent speechIntent() {
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language());
    intent.putExtra(
        RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
    intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
    return intent;
  }

  SpeechRecognizer downloader;
  String modelStatus;

  void releaseDownloader() {
    SpeechRecognizer old = downloader;
    downloader = null;
    if (old != null) old.destroy();
  }

  void modelUpdate(SpeechRecognizer owner, String text, boolean done) {
    if (owner != downloader || isDestroyed()) return;
    modelStatus = language() + " · " + text;
    if (foreground && !active) caption.setText(modelStatus);
    if (done) releaseDownloader();
  }

  void downloadModel() {
    if (!foreground || active || Build.VERSION.SDK_INT < 33) return;
    releaseDownloader();
    try {
      SpeechRecognizer owner = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
      downloader = owner;
      modelUpdate(owner, msg(29), false);
      if (Build.VERSION.SDK_INT >= 34) {
        owner.triggerModelDownload(
            speechIntent(),
            getMainExecutor(),
            new ModelDownloadListener() {
              public void onProgress(int percent) {
                modelUpdate(owner, msg(28) + " · " + percent + "%", false);
              }

              public void onSuccess() {
                modelUpdate(owner, msg(30), true);
              }

              public void onScheduled() {
                modelUpdate(owner, msg(29), true);
              }

              public void onError(int code) {
                if (owner != downloader) return;
                if (code == SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS)
                  requestOnly(owner);
                else modelUpdate(owner, msg(31) + " (" + code + ") " + msg(32), true);
              }
            });
      } else requestOnly(owner);
    } catch (RuntimeException e) {
      releaseDownloader();
      modelStatus = msg(31) + " · " + msg(32);
      caption.setText(modelStatus);
    }
  }

  void requestOnly(SpeechRecognizer owner) {
    try {
      owner.triggerModelDownload(speechIntent());
      modelUpdate(owner, msg(29), false);
      handler.postDelayed(
          () -> {
            if (downloader == owner) releaseDownloader();
          },
          60000);
    } catch (RuntimeException e) {
      modelUpdate(owner, msg(31) + " · " + msg(32), true);
    }
  }

  void speechFailure(int id, int code) {
    if (id != generation) return;
    boolean download = SpeechPolicy.download(systemSpeech, code, Build.VERSION.SDK_INT);
    boolean offer =
        SpeechPolicy.offer(systemSpeech, code) && SpeechRecognizer.isRecognitionAvailable(this);
    String reason = msg(code == 12 ? 20 : code == 13 ? 21 : code == 9 ? 12 : 27);
    String detail = reason + " · " + language() + " (" + code + ")";
    stop();
    status.setText(detail);
    caption.setText(detail + "\n" + t(2) + " → " + t(7));
    if (!foreground || isFinishing()) return;
    int stopped = generation;
    AlertDialog.Builder dialog =
        new AlertDialog.Builder(this)
            .setTitle(detail)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(t(2), (d, w) -> settings());
    if (download)
      dialog.setNeutralButton(
          msg(28),
          (d, w) -> {
            if (generation == stopped) downloadModel();
          });
    String hint = code == 13 && !download ? msg(32) : "";
    if (!hint.isEmpty()) dialog.setMessage(hint);
    if (offer)
      dialog
          .setMessage(hint.isEmpty() ? msg(22) : hint + "\n\n" + msg(22))
          .setPositiveButton(
              msg(23),
              (d, w) -> {
                if (generation == stopped && foreground && !cloud) startSession(true);
              });
    dialog.show();
  }

  void finalCaption(int id, String words) {
    int revision = lens.revision();
    int seq = ++captionSequence;
    if (!reviewing || busy || frames.isEmpty()) {
      display(words, true);
      return;
    }
    List<String> images = new ArrayList<>();
    int count = Math.min(6, frames.size());
    for (int i = 0; i < count; i++) images.add(frames.get((i + 1) * frames.size() / count - 1));
    frames.clear();
    busy = true;
    String lang = language();
    display(words, false);
    status.setText("ChatGPT · " + msg(13));
    uploads.submit(
        () -> {
          try {
            String corrected =
                plan.analyze(
                    images, words, lang, () -> id == generation && revision == lens.revision());
            handler.post(
                () -> {
                  if (id == generation && revision == lens.revision()) {
                    busy = false;
                    status.setText(msg(10) + " · " + lang);
                    if (seq == captionSequence) display(corrected, true);
                  }
                });
          } catch (Exception e) {
            handler.post(
                () -> {
                  if (id == generation && revision == lens.revision()) {
                    busy = false;
                    reviewing = false;
                    frames.clear();
                    if (seq == captionSequence) display(words, true);
                    status.setText(msg(15) + " · " + msg(e instanceof Plan.Limit ? 11 : 8));
                    if (e instanceof Plan.Limit && foreground)
                      new AlertDialog.Builder(this)
                          .setMessage(msg(11))
                          .setPositiveButton(msg(2), (d, w) -> usage())
                          .setNegativeButton(android.R.string.cancel, null)
                          .show();
                  }
                });
          }
        });
  }

  void listen(int id) {
    if (!systemSpeech && !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
      speechFailure(id, SpeechRecognizer.ERROR_CLIENT);
      return;
    }
    speech =
        systemSpeech
            ? SpeechRecognizer.createSpeechRecognizer(this)
            : SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
    final SpeechRecognizer owner = speech;
    status.setText(msg(13) + " · " + mode() + " · " + language());
    Intent intent = speechIntent();
    speech.setRecognitionListener(
        new RecognitionListener() {
          void phase(String label) {
            if (id == generation && owner == speech)
              status.setText(label + " · " + mode() + " · " + language());
          }

          public void onReadyForSpeech(Bundle b) {
            phase(t(16));
          }

          public void onBeginningOfSpeech() {
            phase(msg(24));
          }

          public void onEndOfSpeech() {
            phase(msg(25));
          }

          public void onEvent(int n, Bundle b) {}

          public void onBufferReceived(byte[] b) {}

          public void onRmsChanged(float n) {}

          void show(Bundle b, boolean complete) {
            if (id != generation || b == null) return;
            ArrayList<String> words = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (words != null && !words.isEmpty() && !words.get(0).trim().isEmpty()) {
              if (complete) finalCaption(id, words.get(0));
              else {
                captionSequence++;
                display(words.get(0), false);
              }
            }
          }

          void restart() {
            handler.postDelayed(
                () -> {
                  if (id == generation && owner == speech)
                    try {
                      speech.startListening(intent);
                    } catch (Exception e) {
                      speechFailure(id, SpeechRecognizer.ERROR_CLIENT);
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
            if (id != generation || owner != speech) return;
            String retry =
                SpeechPolicy.retry(n, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE));
            if (retry != null) {
              intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, retry);
              restart();
            } else if (n == 6 || n == 7) {
              phase(msg(26));
              if ("…".contentEquals(caption.getText())) caption.setText(msg(26));
              restart();
            } else speechFailure(id, n);
          }
        });
    speech.startListening(intent);
  }

  // Take only the centered crop indicated in the camera view.
  void sample(int id) {
    if (generation != id || (!cloud && !reviewing)) return;
    if (!preview.isAvailable() || preview.getWidth() == 0 || preview.getHeight() == 0) {
      handler.postDelayed(() -> sample(id), 150);
      return;
    }
    try {
      int h = Math.max(8, 8 * Math.round(40f * preview.getHeight() / preview.getWidth()));
      Bitmap frame = camera.hasFrame() ? preview.getBitmap(320, h) : null;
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
        int revision = lens.revision();
        byte[] audio = new byte[144000];
        int pos = 0;
        while (pos < audio.length && generation == id) {
          int n = mic.read(audio, pos, Math.min(4800, audio.length - pos));
          if (n <= 0) throw new IOException();
          if (revision != lens.revision()) {
            revision = lens.revision();
            pos = 0;
            continue;
          }
          pos += n;
        }
        final int clipLens = revision;
        handler.post(
            () -> {
              if (id != generation || clipLens != lens.revision()) return;
              ArrayList<String> batch = new ArrayList<>(frames);
              frames.clear();
              if (batch.isEmpty() || busy) {
                status.setText(t(15));
                return;
              }
              busy = true;
              String access = token, lang = language(), url = prefs.getString("url", "");
              uploads.submit(() -> upload(id, audio, batch, access, lang, url, clipLens));
            });
      }
    } catch (Exception e) {
      handler.post(() -> fail(id));
    } finally {
      if (mic != null) mic.release();
    }
  }

  void upload(
      int id,
      byte[] audio,
      List<String> images,
      String access,
      String lang,
      String url,
      int clipLens) {
    HttpURLConnection conn = null;
    try {
      if (id != generation || clipLens != lens.revision()) return;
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
      if (id != generation || clipLens != lens.revision()) return;
      try (OutputStream out = conn.getOutputStream()) {
        out.write(body.toString().getBytes("UTF-8"));
      }
      try (BufferedReader r =
          new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
        String line = new JSONObject(r.readLine()).getString("caption");
        handler.post(
            () -> {
              if (id == generation && clipLens == lens.revision()) {
                status.setText("OpenAI β · " + lang);
                display(line, true);
              }
            });
      }
    } catch (Exception e) {
      handler.post(
          () -> {
            if (clipLens == lens.revision()) fail(id);
          });
    } finally {
      if (conn != null) conn.disconnect();
      pending = null;
      handler.post(
          () -> {
            if (id == generation && clipLens == lens.revision()) busy = false;
          });
    }
  }

  void fail(int id) {
    if (id == generation) {
      // End recording and remote requests but keep the live preview until Stop.
      ++generation;
      busy = false;
      reviewing = false;
      frames.clear();
      if (speech != null) {
        speech.destroy();
        speech = null;
      }
      status.setText(t(15));
      caption.setText(t(15));
    }
  }

  void stop() {
    resetVisual();
    small.eraseColor(Color.BLACK);
    Arrays.fill(pixels, 0);
    ++generation;
    active = false;
    systemSpeech = false;
    busy = false;
    frames.clear();
    reader.stop();
    voice.stop();
    if (speech != null) {
      speech.destroy();
      speech = null;
    }
    if (camera != null) camera.stop();
    reviewing = false;
    HttpURLConnection reviewConnection = plan.inference;
    if (reviewConnection != null) new Thread(reviewConnection::disconnect).start();
    HttpURLConnection c = pending;
    if (c != null) new Thread(c::disconnect).start();
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    ready();
  }

  protected void onResume() {
    super.onResume();
    foreground = true;
    if (!active && modelStatus != null) caption.setText(modelStatus);
    if (afterLogin != null) {
      Runnable task = afterLogin;
      afterLogin = null;
      task.run();
    }
    if (resumeAfterGrant) {
      resumeAfterGrant = false;
      startSession();
    }
  }

  protected void onPause() {
    foreground = false;
    stop();
    super.onPause();
  }

  protected void onDestroy() {
    releaseDownloader();
    plan.cancelLogin();
    auth.shutdownNow();
    uploads.shutdownNow();
    reader.close();
    voice.shutdown();
    super.onDestroy();
  }
}
