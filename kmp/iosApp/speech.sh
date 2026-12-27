#!/bin/sh
# Fetches the iPhone build of Vosk, the speech engine. Xcode runs this before it compiles.
# Vosk only publishes one on request, so this is the copy inside the react-native-vosk package, checked against a known hash.
set -eu
cd "$(dirname "$0")"
version=2.2.0
sum=2cde8569f5da2c1505dd0885594b829ef8d8f0ee72d4e3e2df0d86bf856c1db6
out=build/speech
[ "$(cat "$out/sum" 2>/dev/null)" = "$sum" ] && exit 0

rm -rf "$out"
mkdir -p "$out"
curl -fsSL --retry 3 -o "$out/vosk.tgz" "https://registry.npmjs.org/react-native-vosk/-/react-native-vosk-$version.tgz"
echo "$sum  $out/vosk.tgz" | shasum -a 256 -c -
tar -xzf "$out/vosk.tgz" -C "$out" --strip-components 2 package/ios/libvosk.xcframework package/ios/Vosk-API.h
rm "$out/vosk.tgz"
echo "$sum" > "$out/sum"
