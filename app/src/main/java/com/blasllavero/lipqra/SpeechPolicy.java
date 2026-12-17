package com.blasllavero.lipqra;

final class SpeechPolicy {
  // Retry a rejected regional tag once without changing languages.
  static String retry(int error, String tag) {
    int region = tag == null ? -1 : tag.indexOf('-');
    return error == 12 && region > 0 ? tag.substring(0, region) : null;
  }

  static boolean download(boolean system, int error, int sdk) {
    return !system && error == 13 && sdk >= 33;
  }

  static boolean offer(boolean system, int error) {
    return !system && (error == 12 || error == 13 || error == 5);
  }
}
