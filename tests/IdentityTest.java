package com.blasllavero.lipqra;

import static com.blasllavero.lipqra.Identity.*;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import org.json.*;

public class IdentityTest {
  static String signed(JSONObject body, KeyPair pair) throws Exception {
    String header =
        encode("{\"kid\":\"local-test\",\"alg\":\"RS256\"}".getBytes(StandardCharsets.UTF_8));
    String payload = header + "." + encode(body.toString().getBytes(StandardCharsets.UTF_8));
    Signature s = Signature.getInstance("SHA256withRSA");
    s.initSign(pair.getPrivate());
    s.update(payload.getBytes(StandardCharsets.US_ASCII));
    return payload + "." + encode(s.sign());
  }

  static void reject(String jwt, JSONArray keys, String expected) throws Exception {
    try {
      verify(jwt, keys, "client", "nonce", expected);
      throw new AssertionError("Unexpected token acceptance");
    } catch (GeneralSecurityException validRejection) {
    }
  }

  public static void main(String[] args) throws Exception {
    require(
        challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
            .equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair pair = generator.generateKeyPair();
    RSAPublicKey k = (RSAPublicKey) pair.getPublic();
    JSONArray keys =
        new JSONArray()
            .put(
                new JSONObject()
                    .put("kid", "local-test")
                    .put("kty", "RSA")
                    .put("n", encode(k.getModulus().toByteArray()))
                    .put("e", encode(k.getPublicExponent().toByteArray())));
    long now = System.currentTimeMillis() / 1000;
    JSONObject claims =
        new JSONObject()
            .put("sub", "test")
            .put("aud", "client")
            .put("iss", ISSUER)
            .put("iat", now)
            .put("exp", now + 120)
            .put("nonce", "nonce");
    String jwt = signed(claims, pair);
    require(verify(jwt, keys, "client", "nonce", "test").getString("sub").equals("test"));
    reject(jwt, keys, "other-account");
    reject(jwt, new JSONArray(), "test");
    reject(signed(claims, generator.generateKeyPair()), keys, "test");
    for (String name : new String[] {"aud", "nonce", "iss", "azp"}) {
      reject(signed(new JSONObject(claims.toString()).put(name, "wrong"), pair), keys, "test");
    }
    reject(signed(claims.put("exp", now - 1), pair), keys, "test");
    System.out.println("PKCE and signed identity checks passed");
  }
}
