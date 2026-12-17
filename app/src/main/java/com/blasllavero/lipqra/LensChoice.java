package com.blasllavero.lipqra;

/** Orientation selection is local to this activity. Never switch silently on failure. */
final class LensChoice {
  private boolean front;
  private boolean both;
  private volatile int revision;

  void detect(boolean rearAvailable, boolean frontAvailable) {
    both = rearAvailable && frontAvailable;
    if (!both && (frontAvailable || rearAvailable)) front = frontAvailable;
  }

  boolean canSwitch() {
    return both;
  }

  boolean front() {
    return front;
  }

  int revision() {
    return revision;
  }

  boolean switchLens() {
    if (!both) return false;
    front = !front;
    revision++;
    return true;
  }
}
