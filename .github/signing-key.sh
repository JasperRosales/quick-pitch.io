#!/usr/bin/env bash
# Puts the Android signing key where the build expects it. The first run makes the key and every later run reuses it,
# because Android only installs an update that has the same key as the app already on the phone.
#
# The key is kept in a draft release. GitHub shows drafts only to people who can push to the repository, and a workflow
# isn't able to save a secret for itself. If the ANDROID_KEYSTORE secret exists, that key is used instead.
set -euo pipefail
umask 077

tag=signing-key
key=$RUNNER_TEMP/release.jks
password=$RUNNER_TEMP/password.txt

fail() { echo "::error::$1"; exit 1; }

# The key of the last release, unless that one was only signed for testing.
used=""
last=$(gh api "repos/$GH_REPO/releases?per_page=100" --jq '[.[] | select((.draft | not) and any(.assets[]; .name == "quick-pitch.apk"))][0].tag_name // empty')
if [ -n "$last" ]; then
  gh release download "$last" --pattern quick-pitch.apk --output "$RUNNER_TEMP/last.apk" --clobber
  tools=$(printf '%s\n' "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
  signer=$("$tools/apksigner" verify --print-certs "$RUNNER_TEMP/last.apk")
  if ! grep -q "CN=Android Debug" <<< "$signer"; then
    used=$(sed -n 's/.*certificate SHA-256 digest: //p' <<< "$signer" | sort -u)
    [ -n "$used" ] || fail "Couldn't read which key signed $last."
  fi
fi

find_draft() {
  gh api --paginate "repos/$GH_REPO/releases?per_page=100" \
    --jq ".[] | select(.tag_name == \"$tag\") | [.id, .draft, (.assets | map(select(.name == \"release.jks\")) | .[0] | .id, .browser_download_url), (.assets | map(select(.name == \"password.txt\")) | .[0] | .id)] | @tsv"
}

if [ -n "${KEYSTORE:-}" ]; then
  echo "Using the key in the repository's secrets."
  base64 --decode --ignore-garbage <<< "$KEYSTORE" > "$key"
  printf '%s' "$KEYSTORE_PASSWORD" > "$password"
else
  draft=$(find_draft)
  made=false
  if [ -z "$draft" ]; then
    # A new key here would leave everyone who has the app unable to update it.
    [ -z "$used" ] || fail "The draft release with the signing key is gone, but $last was signed with it. Put the key back as described in kmp/README.md."
    echo "Making the signing key. This only happens once."
    openssl rand -hex 24 | tr -d '\n' > "$password"
    PASSWORD=$(cat "$password") keytool -genkeypair -keystore "$key" -storetype PKCS12 -alias quickpitch -storepass:env PASSWORD \
      -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Quick Pitch" 2> /dev/null
    gh release create "$tag" "$key" "$password" --draft --title "Signing key: don't publish or delete" --notes \
      "The Release workflow signs the Android app with this key. Only people who can push to this repository can see this draft. Publishing it would make the key public, and deleting it would stop people from updating the app. Keep a copy of both files somewhere private." > /dev/null
    made=true
    for wait in 2 4 8 16; do
      draft=$(find_draft)
      [ -z "$draft" ] || break
      sleep "$wait"
    done
  fi
  [ "$(grep -c . <<< "$draft")" = 1 ] || fail "Expected one draft release called $tag."
  IFS=$'\t' read -r id private key_id key_url password_id <<< "$draft"
  [ "$private" = true ] || fail "The release called $tag is published, so its key is public. Turn it back into a draft and change the key."
  [ -n "$key_id" ] && [ -n "$password_id" ] || fail "The draft release called $tag is missing a file."

  # Ask for the key the way a stranger would.
  page=$(curl -s -o /dev/null -m 30 -w '%{http_code}' "$key_url" || true)
  api=$(curl -s -o /dev/null -m 30 -w '%{http_code}' "https://api.github.com/repos/$GH_REPO/releases/assets/$key_id" || true)
  echo "Without signing in, GitHub answers $page and $api for the key."
  if [ "$page" != 404 ] || [[ "$api" = [23]* ]]; then
    [ "$made" = false ] || gh api -X DELETE "repos/$GH_REPO/releases/$id"
    fail "Couldn't confirm that the signing key is private, so nothing was built."
  fi

  gh api -H "Accept: application/octet-stream" "repos/$GH_REPO/releases/assets/$key_id" > "$key"
  gh api -H "Accept: application/octet-stream" "repos/$GH_REPO/releases/assets/$password_id" > "$password"
fi
echo "::add-mask::$(cat "$password")"

certificate=$(PASSWORD=$(cat "$password") keytool -exportcert -keystore "$key" -alias quickpitch -storepass:env PASSWORD 2> /dev/null | sha256sum | cut -d ' ' -f 1) \
  || fail "The signing key or its password is wrong."
if [ -n "$used" ] && [ "$used" != "$certificate" ]; then
  fail "This key isn't the one that signed $last, so people couldn't update to this version. Use the old key again, as described in kmp/README.md."
fi
echo "Signing with certificate $certificate."
echo "ANDROID_KEYSTORE_FILE=$key" >> "$GITHUB_ENV"
