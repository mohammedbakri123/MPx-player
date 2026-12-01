#!/usr/bin/env bash
# release.sh — one-command MPx Player release (LOCAL fallback).
#
# NOTE (2026-12-01): CI releases are now the standard path. Pushing a tag
# vX.Y.Z triggers the build-minified job, which restores a stable debug
# keystore from the ANDROID_DEBUG_KEYSTORE secret, builds the minified
# APKs, verifies their signer, and creates the GitHub release — so a
# release needs no local work at all. This script remains for local
# releases: it builds on this machine with the local debug keystore
# (~/.android/debug.keystore), whose fingerprint is also pinned in
# F-Droid metadata (AllowedAPKSigningKeys) alongside the CI key.
#
# Usage:
#   ./scripts/release.sh 0.4.76 [--dry-run]
#   ./scripts/release.sh v0.4.76 [--dry-run]
#
# What it does, in order:
#   1. Bumps the static F-Droid version literals in app/build.gradle.kts to the
#      new version (via a pull request, because master is protected), unless
#      they already match. F-Droid's fdroidserver parses that file without
#      evaluating it, so the tag-derived values alone are invisible to it and
#      `fdroid checkupdates` fails; the literals must be in the tagged commit.
#      The computed assignments still override them at build time, so release
#      APKs keep stamping their tag (issue #414).
#   2. Tags vX.Y.Z on master and pushes the tag (this also triggers CI, which
#      builds the minified APKs as artifacts).
#   3. Builds the minified APKs LOCALLY (both flavors, both ABIs). The build
#      must happen on the machine whose debug keystore signs the releases —
#      F-Droid pins that key (AllowedAPKSigningKeys). (CI releases use the
#      stable CI keystore instead; see the NOTE at the top.)
#   4. Verifies every built APK is signed with the pinned key, and refuses to
#      publish if any APK carries a different signer.
#   5. Creates the GitHub release with all four APKs attached (github + fdroid
#      flavors, arm64-v8a + armeabi-v7a). The fdroid APK has to be in the
#      release: F-Droid downloads it as the reference binary and byte-compares
#      it with its own build.
#
# After this finishes, the F-Droid metadata update is a separate step (it can
# only be pushed once this release exists) — tell Socrates the release is live.
#
# Requirements: git, gh (authenticated), JDK 17 + Android SDK (for ./gradlew),
# keytool (ships with the JDK) or apksigner (in build-tools).
set -euo pipefail

# Pinned signer: the debug key in F-Droid metadata (AllowedAPKSigningKeys).
# Must match the debug keystore on this machine (~/.android/debug.keystore).
EXPECTED_FINGERPRINT="8e155323deec67677a1860cb59db8690ad602a38ac415f03470234c4abe7097d"
GRADLE_FILE="app/build.gradle.kts"

DRY_RUN=0
VERSION=""

usage() {
    echo "Usage: $0 <version> [--dry-run]"
    echo "  version: e.g. 0.4.76 or v0.4.76"
    echo "  --dry-run: print the plan and exit without changing anything"
    exit 1
}

for arg in "$@"; do
    case "$arg" in
        --dry-run) DRY_RUN=1 ;;
        -h|--help) usage ;;
        *) if [ -n "$VERSION" ]; then usage; else VERSION="$arg"; fi ;;
    esac
done
[ -n "$VERSION" ] || usage
VERSION="${VERSION#v}"

if ! [[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "Error: version '$VERSION' is not X.Y.Z" >&2
    exit 1
fi

MAJOR="${VERSION%%.*}"
REST="${VERSION#*.}"
MINOR="${REST%%.*}"
PATCH="${REST#*.}"
CODE=$(( MAJOR * 10000 + MINOR * 100 + PATCH ))
TAG="v$VERSION"
BRANCH="release/$TAG"

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

say() { echo "==> $*"; }
die() { echo "Error: $*" >&2; exit 1; }

# --- Preconditions (read-only) -------------------------------------------
command -v git >/dev/null || die "git not found"
command -v gh >/dev/null || die "gh CLI not found (needed for the PR and the GitHub release)"
gh auth status >/dev/null 2>&1 || die "gh is not authenticated — run 'gh auth login' first"
[ -f "$GRADLE_FILE" ] || die "$GRADLE_FILE not found (run from the repo root)"
[ -z "$(git status --porcelain)" ] || die "working tree is not clean — commit or stash first"
BRANCH_NOW="$(git rev-parse --abbrev-ref HEAD)"
[ "$BRANCH_NOW" = "master" ] || die "must run from master (currently on $BRANCH_NOW)"
git fetch origin --tags --quiet
LOCAL_HEAD="$(git rev-parse HEAD)"
ORIGIN_HEAD="$(git rev-parse origin/master)"
[ "$LOCAL_HEAD" = "$ORIGIN_HEAD" ] || die "local master ($LOCAL_HEAD) is not up to date with origin/master — pull first"
if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
    die "tag $TAG already exists"
fi
# Latest release by creation date, not by version number: the v2.x tags are
# an old Flutter-era line (2026-04) and must not block the 0.4.x line.
LATEST_TAG="$(git tag --list 'v*' --sort=-creatordate | head -n 1)"
if [ -n "$LATEST_TAG" ]; then
    HIGHER="$(printf '%s\n%s\n' "$LATEST_TAG" "$TAG" | sort -V | tail -n 1)"
    [ "$HIGHER" = "$TAG" ] || die "$TAG is not newer than the latest tag $LATEST_TAG"
fi

# Current static literals in the gradle file (the quoted versionName line and
# the digits-only versionCode line; the computed assignments match neither).
CUR_NAME="$(grep -E '^[[:space:]]*versionName = "' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionName = "([^"]*)".*/\1/')"
CUR_CODE="$(grep -E '^[[:space:]]*versionCode = [0-9][0-9_]*$' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionCode = ([0-9][0-9_]*).*/\1/')"
[ -n "$CUR_NAME" ] && [ -n "$CUR_CODE" ] || die "could not read the static version literals from $GRADLE_FILE"

if [ "$CUR_NAME" = "$VERSION" ] && [ "$CUR_CODE" = "$CODE" ]; then
    NEED_BUMP=0
else
    NEED_BUMP=1
fi

say "Release $TAG (versionCode $CODE)"
say "Static literals now: $CUR_NAME ($CUR_CODE) — bump needed: $([ "$NEED_BUMP" = 1 ] && echo yes || echo no)"
say "Latest tag: ${LATEST_TAG:-none}"

if [ "$DRY_RUN" = 1 ]; then
    echo "--- dry run: nothing will be changed ---"
    if [ "$NEED_BUMP" = 1 ]; then
        echo "would: bump literals to $VERSION ($CODE), commit on $BRANCH, open a PR, merge it"
    fi
    echo "would: tag $TAG on origin/master and push the tag"
    echo "would: ./gradlew --no-daemon assembleMinified"
    echo "would: verify the 4 APKs are signed with $EXPECTED_FINGERPRINT"
    echo "would: gh release create $TAG --generate-notes with the 4 APKs attached"
    exit 0
fi

# --- Step 1: bump the static literals (via PR, master is protected) ------
if [ "$NEED_BUMP" = 1 ]; then
    say "Bumping static literals to $VERSION ($CODE)"
    if git rev-parse -q --verify "refs/heads/$BRANCH" >/dev/null; then
        git checkout "$BRANCH"
    elif git ls-remote --exit-code --heads origin "$BRANCH" >/dev/null 2>&1; then
        git checkout -b "$BRANCH" "origin/$BRANCH"
    else
        git checkout -b "$BRANCH"
    fi
    # Only the literal lines match: digits-only versionCode, quoted versionName.
    # The computed assignments (releaseVersionCode / releaseTag) are untouched.
    sed -i.bak -E "s/^([[:space:]]*)versionCode = [0-9][0-9_]*$/\1versionCode = $CODE/" "$GRADLE_FILE"
    sed -i.bak -E "s/^([[:space:]]*)versionName = \"[^\"]*\"$/\1versionName = \"$VERSION\"/" "$GRADLE_FILE"
    rm -f "$GRADLE_FILE.bak"
    NEW_NAME="$(grep -E '^[[:space:]]*versionName = "' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionName = "([^"]*)".*/\1/')"
    NEW_CODE="$(grep -E '^[[:space:]]*versionCode = [0-9][0-9_]*$' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionCode = ([0-9][0-9_]*).*/\1/')"
    [ "$NEW_NAME" = "$VERSION" ] && [ "$NEW_CODE" = "$CODE" ] || die "literal bump failed (got $NEW_NAME/$NEW_CODE)"
    grep -q 'versionCode = releaseVersionCode' "$GRADLE_FILE" || die "computed versionCode assignment went missing"
    grep -q 'versionName = releaseTag' "$GRADLE_FILE" || die "computed versionName assignment went missing"
    if [ -z "$(git status --porcelain)" ]; then
        say "Literals already at $VERSION ($CODE) on $BRANCH — nothing to commit"
    else
        git add "$GRADLE_FILE"
        git -c user.name="$(git config user.name)" -c user.email="$(git config user.email)" \
            commit -m "build: bump static version literals to $VERSION for F-Droid checkupdates" \
            -m "The literals must match the release tag so fdroidserver parses the" \
            -m "code at the tag as $VERSION ($CODE). Runtime versions still come" \
            -m "from the tag itself (issue #414)."
        git push -u origin "$BRANCH"
    fi
    PR_URL="$(gh pr list --head "$BRANCH" --json url --jq '.[0].url // empty')"
    if [ -z "$PR_URL" ]; then
        PR_URL="$(gh pr create --base master --head "$BRANCH" \
            --title "build: bump static version literals to $VERSION for F-Droid checkupdates" \
            --body "Static literals for fdroidserver, which parses $GRADLE_FILE without evaluating it. Runtime versions still come from the tag (issue #414).")"
    fi
    say "Merging $PR_URL"
    gh pr merge --squash --delete-branch "$PR_URL"
    git checkout master
    git pull --ff-only --quiet
    # Confirm the merged master carries the new literals.
    M_NAME="$(grep -E '^[[:space:]]*versionName = "' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionName = "([^"]*)".*/\1/')"
    M_CODE="$(grep -E '^[[:space:]]*versionCode = [0-9][0-9_]*$' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*versionCode = ([0-9][0-9_]*).*/\1/')"
    [ "$M_NAME" = "$VERSION" ] && [ "$M_CODE" = "$CODE" ] || die "master does not carry the new literals after merge (got $M_NAME/$M_CODE)"
else
    say "Static literals already at $VERSION ($CODE) — no bump needed"
fi

# --- Step 2: tag -----------------------------------------------------------
say "Tagging $TAG on $(git rev-parse --short HEAD)"
git tag "$TAG"
git push origin "$TAG"

# The APK must stamp its own tag: git describe has to return the new tag.
DESCRIBED="$(git describe --tags --abbrev=0)"
[ "$DESCRIBED" = "$TAG" ] || die "git describe returned $DESCRIBED, expected $TAG"

# --- Step 3: build locally -------------------------------------------------
say "Building minified APKs (both flavors, both ABIs)"
./gradlew --no-daemon assembleMinified

APKS=(
    "app/build/outputs/apk/github/minified/app-github-arm64-v8a-minified.apk"
    "app/build/outputs/apk/github/minified/app-github-armeabi-v7a-minified.apk"
    "app/build/outputs/apk/fdroid/minified/app-fdroid-arm64-v8a-minified.apk"
    "app/build/outputs/apk/fdroid/minified/app-fdroid-armeabi-v7a-minified.apk"
)
for apk in "${APKS[@]}"; do
    [ -f "$apk" ] || die "expected APK missing after build: $apk"
done

# --- Step 4: verify the signer ---------------------------------------------
apk_fingerprint() {
    local apk="$1" fp="" apksigner_bin=""
    if command -v keytool >/dev/null 2>&1; then
        fp="$(keytool -printcert -jarfile "$apk" 2>/dev/null | grep -i 'SHA256:' | head -n 1 | sed -E 's/.*SHA256:[[:space:]]*//; s/://g; s/[[:space:]]//g' | tr 'A-F' 'a-f')"
    fi
    # keytool only reads v1 (JAR) signatures; these APKs carry v2/v3 only,
    # so fall back to apksigner. It is rarely on PATH — look in the SDK.
    if [ -z "$fp" ]; then
        if command -v apksigner >/dev/null 2>&1; then
            apksigner_bin="apksigner"
        else
            apksigner_bin="$(find "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}/build-tools" -name apksigner -type f 2>/dev/null | sort -V | tail -n 1)"
        fi
        if [ -n "$apksigner_bin" ] && [ -x "$apksigner_bin" ]; then
            fp="$("$apksigner_bin" verify --print-certs "$apk" 2>/dev/null | grep -i 'SHA-256 digest:' | head -n 1 | sed -E 's/.*SHA-256 digest:[[:space:]]*//; s/://g; s/[[:space:]]//g' | tr 'A-F' 'a-f')"
        fi
    fi
    echo "$fp"
}

say "Verifying APK signers against pinned key ${EXPECTED_FINGERPRINT:0:12}…"
for apk in "${APKS[@]}"; do
    FP="$(apk_fingerprint "$apk")"
    [ -n "$FP" ] || die "could not read the signing certificate of $apk (need keytool or apksigner)"
    [ "$FP" = "$EXPECTED_FINGERPRINT" ] || die "$apk is signed with $FP, not the pinned key $EXPECTED_FINGERPRINT — refusing to publish (F-Droid would reject it)"
    echo "  ok: $apk"
done

# --- Step 5: GitHub release --------------------------------------------------
say "Creating GitHub release $TAG"
gh release create "$TAG" --title "$TAG" --generate-notes "${APKS[@]}"

say "Done. Release: $(gh release view "$TAG" --json url --jq '.url')"
echo "Next: the F-Droid metadata update is a separate step (it needs this"
echo "release to exist first) — tell Socrates the release is live."
