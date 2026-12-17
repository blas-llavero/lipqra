package com.blasllavero.lipqra;

public class LensChoiceTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) {
    LensChoice lens = new LensChoice();
    lens.detect(false, false);
    check(!lens.canSwitch() && !lens.switchLens());
    lens.detect(true, false);
    check(!lens.front() && !lens.switchLens());
    lens.detect(true, true);
    check(lens.canSwitch() && !lens.front());
    int original = lens.revision();
    for (int n = 1; n <= 100; n++) {
      check(lens.switchLens());
      lens.detect(true, true);
      check(lens.front() == (n % 2 == 1));
      check(lens.revision() == original + n);
    }
    check(!lens.front() && lens.revision() != original);
    lens.detect(false, true);
    check(lens.front() && !lens.switchLens());
    lens.detect(true, false);
    check(!lens.front() && !lens.canSwitch());
    System.out.println("Single camera, dual camera and 100 successive lens changes passed.");
  }
}
