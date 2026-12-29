#!/usr/bin/env bash
# Makes the key that signs AURA's uploads to Google Play. Run it yourself, in a terminal: it asks for the passwords, and nobody
# else should ever see them. Output (outside the repository): ~/.aura-signing/aura-upload.jks and ~/.aura-signing/keystore.properties.
#
# KEEP A COPY of both files somewhere safe (a password manager, an encrypted backup). With Play App Signing, Google holds the app
# signing key and this one is only the upload key, so a lost upload key can be reset through Play support. It is still a hassle.
# Never put either file in the repository.
set -euo pipefail

DIR=$HOME/.aura-signing
STORE=$DIR/aura-upload.jks
mkdir -p "$DIR" && chmod 700 "$DIR"
[ ! -e "$STORE" ] || { echo "$STORE already exists. Move it away first; this script never overwrites a key."; exit 1; }

read -r -s -p "Password for the key store (at least 12 characters): " PASS; echo
[ "${#PASS}" -ge 12 ] || { echo "Too short."; exit 1; }
read -r -s -p "Again: " AGAIN; echo
[ "$PASS" = "$AGAIN" ] || { echo "They differ."; exit 1; }

KEYTOOL=${KEYTOOL:-keytool}
"$KEYTOOL" -genkeypair -v -keystore "$STORE" -alias aura-upload -keyalg RSA -keysize 4096 -validity 9125 \
  -storepass "$PASS" -keypass "$PASS" -dname "CN=AURA upload key"

umask 077
cat > "$DIR/keystore.properties" <<PROPS
storeFile=$STORE
storePassword=$PASS
keyAlias=aura-upload
keyPassword=$PASS
PROPS
echo "Done. Back up $DIR now. Then: ./gradlew :app:bundleLiveRelease"
