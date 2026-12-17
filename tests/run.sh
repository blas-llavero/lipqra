#!/usr/bin/env bash
set -eu
mkdir -p out/tests
jar=out/tests/json.jar
if [ ! -f "$jar" ]; then
  curl -fsSL --retry 2 https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar -o "$jar"
fi
echo "3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796  $jar" | sha256sum -c -
javac -cp "$jar" -d out/tests app/src/main/java/com/blasllavero/lipqra/Identity.java tests/IdentityTest.java
java -cp "out/tests:$jar" com.blasllavero.lipqra.IdentityTest
javac -d out/tests app/src/main/java/com/blasllavero/lipqra/LensChoice.java tests/LensChoiceTest.java
java -cp out/tests com.blasllavero.lipqra.LensChoiceTest
javac -d out/tests app/src/main/java/com/blasllavero/lipqra/SpeechPolicy.java tests/SpeechPolicyTest.java
java -ea -cp out/tests com.blasllavero.lipqra.SpeechPolicyTest
javac -d out/tests app/src/main/java/com/blasllavero/lipqra/VisualWords.java tests/VisualWordsTest.java
java -ea -cp out/tests com.blasllavero.lipqra.VisualWordsTest
