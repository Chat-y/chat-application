# Release builds

How a Chaty release build gets its version, its signature and its APK, what is
still missing before one can be uploaded to a store, and what has deliberately
been left out of this change.

Everything here is done by GitHub Actions. No PC is needed to produce a signed
APK.

## Version

`VERSION` at the repo root is the only place the app version lives. It holds a
`MAJOR.MINOR.PATCH` string, currently `1.6.0`.

`app/build.gradle.kts` reads that file at configure time:

- `versionName` is the file's string, so `1.6.0`.
- `versionCode` is derived from it: `major * 10000 + minor * 100 + patch`, so
  `1.6.0` becomes `10600`. It is reproducible, and it only goes up when the
  file goes up, which is what an upload needs.
- A missing file or a malformed string fails the build. There is no default.
- `-PchatyVersionCode=` / `-PchatyVersionName=` (or `CHATY_VERSION_CODE` /
  `CHATY_VERSION_NAME` in the environment) override a single build. Use them
  only for a one-off, never in CI, because they are not recorded anywhere.

To ship a new version: edit `VERSION`, commit, run the build.

Keep the code going up. If a build carries a `versionCode` lower than the one
installed, Android refuses to install it over the old app and a store rejects
the upload.

## Signing

The release identity is one keystore, alias `chaty`, at
`ci/keystore/chaty-release.jks`. The file is not in the repo (`*.jks` is
ignored). The offline backup belongs with the app owner.

CI writes the keystore from two repository secrets, set under
Settings, Secrets and variables, Actions:

- `CHATY_KEYSTORE_B64`: the `.jks` file, base64 encoded (`base64 -w0`).
- `CHATY_KEYSTORE_PASSWORD`: its store password. The key password is the same.

A release build fails closed. Before R8 runs, the `verifyReleaseSigning` task
fails the build when:

- the keystore file does not exist,
- the password is empty,
- the password is the placeholder the old CI fallback used (`android`),
- the keystore has no `chaty` alias,
- `CHATY_CERT_SHA256` is set and the certificate does not match it.

The last one is the only way to catch a throwaway key sitting at the right path.
Set it to the release certificate's SHA-256, lowercase hex, colons optional:

```
keytool -list -v -keystore chaty-release.jks -alias chaty | grep -i sha256
```

or take it from a build's own log line (`Release signing identity verified:
alias 'chaty', certificate SHA-256 ...`), or from `apksigner verify
--print-certs` on an APK you know was signed with the real key.

If the real keystore's password ever happens to be `android`, this check blocks
the build on purpose. Change the password once (`keytool -storepasswd -keystore
chaty-release.jks -alias chaty`), update `CHATY_KEYSTORE_PASSWORD`, and keep the
new one with the offline backup.

Debug builds may still fall back to the debug key when the release keystore is
absent. A debug APK is not a distributable build.

## Producing a signed APK without a PC

1. Open the repo on github.com in the phone browser, or in the GitHub app.
2. Actions tab, workflow **Build Kotlin APK**, **Run workflow**, branch
   `kotlin`, Run.
3. The job builds `:app:assembleRelease` with `-PsplitApks=true`, takes the
   `arm64-v8a` slice, and keeps it as the `chaty-arm64-v8a-release` artifact for
   14 days. If `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHANNEL_ID` are set it also
   posts the APK (or a zip of it) to Telegram, which is the easiest way to get
   it onto a phone.
4. The same workflow also runs on every push to `kotlin`.

A run that fails at the signing step is telling you a secret is missing or
wrong. It is not a flaky build. Do not retry it until the identity is fixed.

## Checking an APK before upload

```
apksigner verify --print-certs chaty.apk
aapt dump badging chaty.apk | head -n 1
```

The first must print the Chaty release certificate, the same SHA-256 every
build has used. The second must print the `versionCode` and `versionName` you
expect from `VERSION`. A build whose certificate changed cannot update an
installed Chaty, and one whose `versionCode` did not go up will be rejected.

## The release path you think you have does not exist on `kotlin`

`release-apk.yml`, the fail-closed signed-release workflow, exists only on the
two `codex/*` temp branches. It is not on `kotlin` and not on `main`. On
`kotlin` the only workflow is `build-kotlin-apk.yml`, the one that generates a
throwaway keystore when the signing secrets are absent.

Even lifted across, `release-apk.yml` would not run on `kotlin` as it stands: it
uses `./.github/actions/android-toolchain` and `ci/gradle-retry.sh`, and neither
file exists on `kotlin`.

It also stamps `versionCode = ${{ github.run_number }}` into the build, which
would fight the version in `VERSION`. Run numbers are in the hundreds, `1.6.0`
derives `10600`, so an APK built that way would be a downgrade and could not
install over a build made from `VERSION`.

## What is not in this change, and why

The workflow edits are not here. They are approved one at a time, and the one
approval given today was for a different line in a different file. Each of these
is a separate yes:

- **The artifact name.** `build-kotlin-apk.yml` derives the version by grepping
  `versionName` out of `app/build.gradle.kts`. Now that the version comes from
  `VERSION`, that grep returns the assignment line instead of a number, so the
  file name and the Telegram caption carry junk. One-line fix, replacing the
  grep and its `1.0.0` fallback:

  ```diff
  -          VERSION="$(grep -E '^\s*versionName\s*=' app/build.gradle.kts | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/' || true)"
  -          VERSION="${VERSION:-1.0.0}"
  +          VERSION="$(tr -d '[:space:]' < VERSION)"
  +          if [ -z "$VERSION" ]; then echo "::error::VERSION is missing or empty"; exit 1; fi
  ```

- **The keystore fallback.** `build-kotlin-apk.yml` should stop generating a
  throwaway keystore and fail instead, exactly as `release-apk.yml` does. The
  Gradle check above already catches that keystore when it is used, but the
  workflow still spends a full build before it gets there.

- **An AAB job.** A store upload needs `bundleRelease` and its `.aab`. Nothing
  builds one today.

- **The profileable build type and the generated baseline profile.** Right
  next step, and it needs a CI job on an emulator to produce a profile, so it
  costs Actions minutes and needs its own yes. See below.

## Recommended next change: a measured baseline profile

Today's profile is `app/src/main/baseline-prof.txt`: four hand-written lines,
two of them wildcards over whole packages
(`HSPLcom/example/chat/ui/auth/**->**(**)`, same for
`ui/core/components/auth/**`) plus three named classes, with a comment saying
they are not a measured result. The generator module already exists
(`:baselineprofile`, `AuthBaselineProfileGenerator`, which walks Welcome, Login,
Forgot Password and Register), but there is no build type for it to profile, and
nothing runs it.

Three edits, then one emulator job. Not verified by a build yet, so run it once
on a temp branch before trusting it.

`app/build.gradle.kts`, inside `buildTypes`, after `debug`:

```kotlin
        // Performance work only. Same as release, signed with the debug key so it
        // installs on a test device, profileable so Macrobenchmark and the profile
        // generator can measure it. Never distributed.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs["debug"]
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
```

`app/src/benchmark/AndroidManifest.xml` (new file, the tag AGP needs to allow
profiling; `tools:targetApi` keeps the manifest merger quiet on minSdk 24):

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">
    <application>
        <profileable android:shell="true" tools:targetApi="29" />
    </application>
</manifest>
```

Then generation, on an API 28 or newer emulator with root, which is why this
belongs in a workflow rather than a phone:

```
./gradlew :app:generateBaselineProfile
```

The plugin writes the measured profile into
`app/src/release/generated/baselineProfiles/` and the release build packages it
in place of the hand-written file. After that, `app/src/main/baseline-prof.txt`
can be deleted. The CI job should upload the profile as an artifact and fail if
the file is empty, so a green run proves a profile was actually produced.

Until that exists, the hand-written file stays: it is better than nothing, and
it is not a claim of a measured speedup.
