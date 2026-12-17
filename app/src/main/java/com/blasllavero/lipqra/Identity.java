package com.blasllavero.lipqra;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import org.json.*;

final class Identity {
  static final String ISSUER = "https://auth.openai.com";

  static void require(boolean valid) throws GeneralSecurityException {
    if (!valid) throw new GeneralSecurityException("Invalid authorization");
  }

  static String encode(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  static byte[] decode(String value) {
    return Base64.getUrlDecoder().decode(value);
  }

  static String random() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return encode(bytes);
  }

  static String challenge(String verifier) throws Exception {
    return encode(
        MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
  }

  static JSONObject verify(
      String token, JSONArray keys, String client, String nonce, String previous) throws Exception {
    String[] parts = token.split("\\.", -1);
    require(parts.length == 3);
    JSONObject header = new JSONObject(new String(decode(parts[0]), StandardCharsets.UTF_8));
    require("RS256".equals(header.getString("alg")) && !header.has("crit"));
    String kid = header.getString("kid");
    require(!kid.isEmpty());
    boolean signed = false;
    for (int i = 0; i < keys.length(); i++) {
      JSONObject key = keys.getJSONObject(i);
      if (!kid.equals(key.optString("kid"))
          || !"RSA".equals(key.optString("kty"))
          || !"sig".equals(key.optString("use", "sig"))
          || !"RS256".equals(key.optString("alg", "RS256"))) continue;
      BigInteger modulus = new BigInteger(1, decode(key.getString("n")));
      require(modulus.bitLength() >= 2048);
      Signature check = Signature.getInstance("SHA256withRSA");
      check.initVerify(
          KeyFactory.getInstance("RSA")
              .generatePublic(
                  new RSAPublicKeySpec(modulus, new BigInteger(1, decode(key.getString("e"))))));
      check.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
      signed = check.verify(decode(parts[2]));
      break;
    }
    require(signed);
    JSONObject body = new JSONObject(new String(decode(parts[1]), StandardCharsets.UTF_8));
    long now = System.currentTimeMillis() / 1000;
    require(
        ISSUER.equals(body.getString("iss"))
            && body.getLong("exp") > now
            && body.optLong("nbf", 0) <= now + 60
            && body.getLong("iat") <= now + 60);
    JSONArray aud = body.optJSONArray("aud");
    boolean match = client.equals(body.optString("aud"));
    if (aud != null) {
      for (int i = 0; i < aud.length(); i++) match |= client.equals(aud.getString(i));
      if (aud.length() > 1) require(client.equals(body.getString("azp")));
    }
    require(
        match
            && client.equals(body.optString("azp", client))
            && nonce.equals(body.getString("nonce")));
    String sub = body.getString("sub");
    require(!sub.isEmpty() && (previous.isEmpty() || previous.equals(sub)));
    return body;
  }
}
