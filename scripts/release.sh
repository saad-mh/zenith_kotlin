#!/usr/bin/env bash
# Publishes the version in version.properties from an up to date master: tests, builds the signed APK,
# writes the latest.json that installed apps read, and creates the GitHub release with both.
# --dry-run builds everything and publishes nothing, from any branch.
set -euo pipefail
cd "$(dirname "$0")/.."

dry=${1:-}
die() { echo "release: $*" >&2; exit 1; }
repo=https://github.com/saad-mh/zenith_kotlin
value() { sed -n "s/^$1=//p" version.properties | tr -d '[:space:]'; }

major=$(value major) minor=$(value minor) build=$(value build)
release=$major.$minor
name=$release.$build
code=$((major * 1000 + build))

if [ "$dry" != --dry-run ]; then
    [ -z "$(git status --porcelain --untracked-files=no)" ] || die "commit or stash your changes first"
    git fetch -q origin master
    [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/master)" ] || die "check out an up to date master"
    # An app only takes a higher version code, so a release that does not raise it would reach nobody.
    published=$(curl -fsL "$repo/releases/latest/download/latest.json" |
        python3 -c 'import json,sys; print(json.load(sys.stdin)["versionCode"])' || echo 0)
    [ "$code" -gt "$published" ] || die "version code $code is not above the published $published"
fi

out=build/release
rm -rf "$out" && mkdir -p "$out"
awk -v head="## $release" '$0 == head {on = 1; next} /^## / {on = 0} on' CHANGELOG.md > "$out/notes.md"
[ -s "$out/notes.md" ] || die "CHANGELOG.md has no '## $release' section"

./gradlew testDebugUnitTest assembleRelease -PkeepVersion
signed=app/build/outputs/apk/release/app-release.apk
[ -f "$signed" ] || die "no signed APK; is keystore.properties there?"
apk=zenith-$name.apk
cp "$signed" "$out/$apk"

python3 - "$out" "$code" "$name" "$repo/releases/download/v$release/$apk" "$apk" <<'PY'
import hashlib, json, pathlib, sys
out, code, name, url, apk = sys.argv[1:]
folder = pathlib.Path(out)
manifest = {
    "versionCode": int(code),
    "versionName": name,
    "apk": url,
    "sha256": hashlib.sha256((folder / apk).read_bytes()).hexdigest(),
    "notes": (folder / "notes.md").read_text().replace("### ", "").strip(),
}
(folder / "latest.json").write_text(json.dumps(manifest, indent=2) + "\n")
PY

if [ "$dry" = --dry-run ]; then
    cat "$out/latest.json"
    exit 0
fi
gh release create "v$release" "$out/$apk" "$out/latest.json" \
    --target "$(git rev-parse HEAD)" --title "Zenith $release" --notes-file "$out/notes.md" --latest
