package com.blasllavero.lipqra;

import java.io.*;
import java.util.*;

/** Speaker-specific matching of short, manually framed mouth gestures. No audio. */
final class VisualWords {
  static final int N = 96, LIMIT = 24;
  final Map<String, float[][][]> bank = new LinkedHashMap<>();
  final List<float[]> clip = new ArrayList<>();
  float[] last, rest;
  int warm, moving, quiet;
  boolean recording;
  float motion;

  void reset() {
    clip.clear();
    last = rest = null;
    warm = moving = quiet = 0;
    recording = false;
    motion = 0;
  }

  // A 12 x 8 grid of local brightness, normalized for exposure. Input is a 72 x 48 crop.
  static float[] features(int[] rgb) {
    float[] x = new float[N];
    for (int i = 0; i < 3456; i++) {
      int p = rgb[i];
      x[i / 432 * 12 + i % 72 / 6] +=
          ((p >> 16 & 255) * .299f + (p >> 8 & 255) * .587f + (p & 255) * .114f) / 36;
    }
    float mean = 0, variance = 0;
    for (float v : x) mean += v / N;
    for (float v : x) variance += (v - mean) * (v - mean) / N;
    if (variance < 20 || mean < 18 || mean > 240) return null;
    float scale = (float) Math.sqrt(variance + 64);
    for (int i = 0; i < N; i++) x[i] = Math.max(-3, Math.min(3, (x[i] - mean) / scale));
    return x;
  }

  static float distance(float[] a, float[] b) {
    float sum = 0;
    for (int i = 0; i < N; i++) {
      float d = a[i] - b[i];
      sum += d * d;
    }
    return (float) Math.sqrt(sum / N);
  }

  // Wait for stillness, require sustained motion, then split at a pause.
  float[][] push(float[] x) {
    if (x == null) {
      reset();
      return null;
    }
    motion = last == null ? 0 : distance(x, last);
    last = x;
    if (rest == null) {
      warm = motion < .13f ? warm + 1 : 0;
      if (warm >= 7) rest = x.clone();
      return null;
    }
    float delta = distance(x, rest);
    if (!recording) {
      moving = delta > .18f && (motion > .07f || moving > 0) ? moving + 1 : 0;
      if (moving == 0) {
        for (int i = 0; i < N; i++) rest[i] += .15f * (x[i] - rest[i]);
        clip.clear();
        return null;
      }
      recording = moving >= 2;
    }
    float[] change = new float[N];
    for (int i = 0; i < N; i++) change[i] = x[i] - rest[i];
    clip.add(change);
    quiet = motion < .085f ? quiet + 1 : 0;
    if (quiet < 8 && clip.size() < 64) return null;
    int size = clip.size() - quiet;
    float[][] out =
        size >= 4 && quiet >= 8 ? clip.subList(0, size).toArray(new float[0][]) : new float[0][];
    reset();
    return out;
  }

  // Dynamic time warping accommodates different articulation rates.
  static double cost(float[][] a, float[][] b) {
    int m = a.length, n = b.length;
    if (Math.min(m, n) < 4 || Math.max(m, n) > 2.5 * Math.min(m, n)) return 2;
    double[] prev = new double[n + 1], cur = new double[n + 1];
    Arrays.fill(prev, Double.POSITIVE_INFINITY);
    prev[0] = 0;
    for (int i = 1; i <= m; i++) {
      cur[0] = Double.POSITIVE_INFINITY;
      for (int j = 1; j <= n; j++) {
        double d =
            distance(a[i - 1], b[j - 1])
                / (.2 + distance(a[i - 1], ZERO) + distance(b[j - 1], ZERO));
        cur[j] = Math.min(prev[j - 1] + 2 * d, Math.min(prev[j], cur[j - 1]) + d + .06);
      }
      double[] swap = prev;
      prev = cur;
      cur = swap;
    }
    return prev[n] / (m + n);
  }

  static final float[] ZERO = new float[N];

  String match(float[][] sample) {
    double best = 2, next = 2;
    String word = null;
    for (Map.Entry<String, float[][][]> e : bank.entrySet()) {
      float[][][] pair = e.getValue();
      double d = (cost(sample, pair[0]) + cost(sample, pair[1])) / 2;
      if (d < best) {
        next = best;
        best = d;
        word = e.getKey();
      } else next = Math.min(next, d);
    }
    return best < .46 && best + .035 < next ? word : null;
  }

  void write(DataOutput out) throws IOException {
    out.writeInt(bank.size());
    for (Map.Entry<String, float[][][]> e : bank.entrySet()) {
      out.writeUTF(e.getKey());
      for (float[][] sample : e.getValue()) {
        out.writeInt(sample.length);
        for (float[] frame : sample) for (float v : frame) out.writeByte(Math.round(v * 20));
      }
    }
  }

  void read(DataInput in) throws IOException {
    int count = in.readInt();
    if (count < 0 || count > LIMIT) throw new IOException();
    Map<String, float[][][]> loaded = new LinkedHashMap<>();
    for (int i = 0; i < count; i++) {
      String label = in.readUTF();
      float[][][] pair = new float[2][][];
      for (int j = 0; j < 2; j++) {
        int len = in.readInt();
        if (len < 4 || len > 64) throw new IOException();
        pair[j] = new float[len][N];
        for (float[] frame : pair[j]) for (int k = 0; k < N; k++) frame[k] = in.readByte() / 20f;
      }
      loaded.put(label, pair);
    }
    bank.clear();
    bank.putAll(loaded);
  }
}
