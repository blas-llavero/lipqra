package com.blasllavero.lipqra;

import java.io.*;

public class VisualWordsTest {
  static float[] frame(int open, boolean round, int light) {
    int[] image = new int[72 * 48];
    for (int i = 0; i < image.length; i++) {
      int x = Math.abs(i % 72 - 36), y = Math.abs(i / 72 - 24);
      int v = light + ((x < (round ? 10 : 26) && y < open) ? 40 : y < 3 && x < 22 ? 100 : 170);
      image[i] = v * 65793;
    }
    return VisualWords.features(image);
  }

  static float[][] gesture(VisualWords w, boolean round, int speed, int light) {
    for (int i = 0; i < 10; i++) assert w.push(frame(0, round, light)) == null;
    float[][] result = null;
    for (int v : new int[] {5, 9, 13, 16, 11, 7, 4, 0})
      for (int i = 0; i < speed; i++) assert w.push(frame(v, round, light)) == null;
    for (int i = 0; i < 12 && result == null; i++) result = w.push(frame(0, round, light));
    assert result != null && result.length >= 4;
    return result;
  }

  public static void main(String[] args) throws Exception {
    VisualWords w = new VisualWords();
    assert VisualWords.features(new int[3456]) == null;
    for (int i = 0; i < 100; i++) assert w.push(frame(0, false, i % 15)) == null;
    w.reset();
    for (boolean round : new boolean[] {false, true}) {
      float[][] a = gesture(w, round, 1, 0), b = gesture(w, round, 2, 12);
      assert VisualWords.cost(a, b) < .46;
      w.bank.put(round ? "O" : "A", new float[][][] {a, b});
    }
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    w.write(new DataOutputStream(data));
    w = new VisualWords();
    w.read(new DataInputStream(new ByteArrayInputStream(data.toByteArray())));
    assert "O".equals(w.match(gesture(w, true, 1, 20)));
    assert "A".equals(w.match(gesture(w, false, 2, -10)));
    w.bank.put("same", w.bank.get("A"));
    assert w.match(gesture(w, false, 1, 0)) == null;
    assert w.match(new float[0][]) == null;
    System.out.println(
        "Synthetic gesture segmentation, timing, light, storage and ambiguity passed");
  }
}
