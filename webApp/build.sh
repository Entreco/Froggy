#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
./kotlin --log-level=warn build -m webApp -p js -v release
output=build/artifacts/CompiledWebArtifact/webAppjsrelease/kotlin-output
test -f "$output/webApp.mjs"
mkdir -p build/web/sample
cp -R "$output/." build/web/
cp webApp/public/index.html webApp/public/style.css build/web/
cp -R content/. build/web/sample/
printf '%s\n' "Static site ready in build/web"
