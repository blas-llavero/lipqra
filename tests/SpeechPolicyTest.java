package com.blasllavero.lipqra;

public class SpeechPolicyTest {
  public static void main(String[] args) {
    assert SpeechPolicy.download(false, 13, 33);
    assert SpeechPolicy.download(false, 13, 35);
    assert !SpeechPolicy.download(false, 13, 32);
    assert !SpeechPolicy.download(false, 12, 35);
    assert !SpeechPolicy.download(true, 13, 35);
    assert "ca".equals(SpeechPolicy.retry(12, "ca-ES"));
    assert SpeechPolicy.retry(12, "ca") == null;
    assert SpeechPolicy.retry(13, "ca-ES") == null;
    for (int n : new int[] {5, 12, 13}) {
      assert SpeechPolicy.offer(false, n);
      assert !SpeechPolicy.offer(true, n);
    }
    for (int n : new int[] {3, 6, 7, 9}) assert !SpeechPolicy.offer(false, n);
    System.out.println("Speech policy passed");
  }
}
