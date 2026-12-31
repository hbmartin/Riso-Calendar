# Publishing an Android release

Ordinary builds need no release key. GitHub Releases is the only publication destination. Signing locally creates files in `build/signed/`. Uploading them requires an explicit `--publish` request or the release workflow, which stays idle until you enable it. Once enabled, it starts when you push a `v*` tag and waits for your approval before it signs or publishes anything.

The app's **Check for updates** link opens the release that GitHub marks as latest. A plain version tag such as `v0.2.0` becomes the latest release. A tag with a suffix, such as `v0.2.0-beta` or `v0.2.0-rc.1`, is published as a pre-release and never becomes the latest.

## Before the first release

Choose a permanent application ID, update the launcher icon, review the license and backup exclusions, and check operation offline. Pick one Android signing key for the lifetime of the app. Use the same certificate for local and automated releases so Android can install updates over existing data.

If you already have a release keystore, use that one. To make a new key, use Android Studio's **Generate Signed Bundle / APK** dialog or run the following command with a private path outside the repository. Enter passwords at the prompts.

```sh
keytool -genkeypair -keystore "$HOME/keys/app-release.p12" -storetype PKCS12 \
  -alias release -keyalg RSA -keysize 4096 -validity 10000
keytool -list -v -keystore "$HOME/keys/app-release.p12" -alias release
```

Create the private directory first. Record the alias and the certificate's SHA-256 fingerprint independently. Store encrypted backup copies and recovery instructions separately from the passwords. Test restoring a copy and checking the fingerprint before publishing. A lost key can prevent updates to existing installations. If the key might be compromised, stop publishing and review [Android signing and upgrade options](https://developer.android.com/studio/publish/app-signing) before changing it.

Google plans to extend [developer verification](https://developer.android.com/developer-verification) to all apps on certified Android devices in 2027, including apps downloaded from GitHub. From then on, such a device refuses to install or update an app from an unregistered developer unless its owner has gone through a one-time setup with a day's wait. Register as a developer and register the application ID with the release key before that date.

## Verify a version

1. Raise `versionCode` above the last published value and set `versionName` in `app/build.gradle.kts`. Keep the package, namespace and version declarations as single literal assignments so the inspection scripts can read them. The tag must be `v` followed by the version name.
2. Commit and review the intended changes. Run `./scripts/verify.sh` and the [device checks](DEVICE-TESTING.md). Inspect the changes to the release graph in `build/reports/release-dependencies.txt` and retain the R8 mapping in `app/build/outputs/mapping/release/` privately for crash reports.
3. Push the reviewed commit to the intended GitHub repository, tag it (for example `git tag -a v0.1.0 -m "Release 0.1.0"`), and push the tag (`git push origin v0.1.0`). Do not move a published tag.
4. For local signing, from a clean checkout of the tagged commit run `./scripts/check-release.sh`. It builds the unsigned minified APK, checks the packaged manifest, permissions, launcher, exported components, backup flag, version, R8 output, debug markers and resolved runtime dependencies. When the checkout is clean, `build/reports/checked-apk.txt` records the commit and unsigned APK digest.

Verification and signing check for untracked files even if your Git configuration hides them. They also look for ignored Gradle scripts and files under `src/`, including inside ignored repositories and linked worktrees. A checkout with only notes is fine, but a directory link in it that leads outside the project blocks signing because the check does not follow links. If a module named `build` or `output` is hidden, [add a module exception](DEVELOPMENT.md#maintain-a-generated-project) and commit its sources and build script before tagging.

For projects with a tracked `build.gradle` or `build.gradle.kts`, the check treats `build/kotlin-dsl/plugins-blocks/` and generated sources under `build/<generator>/…/src/` as output. Direct `build/src/` files and `build/build.gradle.kts` still count as inputs. So do hidden files in a `build/<module>/` directory that has committed files. The check skips `.DS_Store` and the initializer's root `.riso-stage-*` directories. Keep custom source directories and other build inputs in version control.

The release check allows the launcher, AndroidX's DUMP-protected profile receiver and the package-specific AndroidX receiver permission. It also allows the calendar read and write permissions, the notification permission, and two exported receivers: `ReminderReceiver` for the calendar storage's reminder broadcasts and `WidgetRefreshReceiver` for calendar, clock and language changes. Both receivers ignore everything in the broadcast but a reminder's time, and read the calendar storage themselves. Changes to the release policy should accompany a documented need for any new permission, export or service.

## Sign locally

In a separate shell after verification, set `KEYSTORE_FILE` to the absolute path of the external keystore, `KEY_ALIAS` to its alias and `SIGNER_SHA256` to the expected certificate fingerprint. Supply `KEYSTORE_PASSWORD` and `KEY_PASSWORD` through a password manager or a hidden prompt. Use the store password for both if the keystore uses one password. Avoid printing the values, storing them in shell history or passing them to Gradle.

```sh
./scripts/sign-release.sh --tag v0.1.0
(cd build/signed && shasum -a 256 -c *.sha256)
```

The script checks the clean commit, local tag, version, checked input digest and app identity. It signs a temporary copy with `apksigner`, verifies the certificate and metadata, then writes `PACKAGE-VERSION.apk` and its `.sha256` file. Test an in-place update on a dedicated device. To create the release, confirm the repository with `gh repo view`, authenticate GitHub CLI and run

```sh
./scripts/sign-release.sh --tag v0.1.0 --publish
unset KEYSTORE_PASSWORD KEY_PASSWORD KEYSTORE_FILE KEY_ALIAS SIGNER_SHA256
```

The publisher checks the GitHub tag commit again. A run without `--publish` never uploads anything.

## Enable automated signing

1. Review `.github/workflows/release.yml` and the signing scripts. In **Settings → Rules → Rulesets** protect tags matching `v*`: enable **Restrict creations**, **Restrict updates** and **Restrict deletions**, and add yourself (or the Repository Admin role) to the **Bypass list** so you can push new `v*` tags while preventing unauthorized creation or tag movement. In **Settings → Environments** create a [deployment environment](https://docs.github.com/en/actions/concepts/workflows-and-actions/deployment-environments) named `signing`. Add yourself as a required reviewer and restrict deployment to tags matching `v*`. If you are the only maintainer, leave **Prevent self-review** off, or nobody can approve your releases. Keep publishing disabled if these protections are unavailable.
2. Add the key to **that environment**. The first command sends the keystore straight to GitHub's secret store. The next three prompt for a value, so none of them ends up in the shell history. Base64 is reversible. Never commit it or print it in CI.

```sh
base64 < "$HOME/keys/app-release.p12" | tr -d '\n' | gh secret set KEYSTORE_BASE64 --env signing
gh secret set KEY_ALIAS --env signing
gh secret set KEYSTORE_PASSWORD --env signing
gh secret set KEY_PASSWORD --env signing
gh variable set SIGNER_SHA256 --env signing --body "CERTIFICATE_SHA256_FINGERPRINT"
```

A PKCS12 keystore uses one password, so enter it for both password secrets. `SIGNER_SHA256` is the certificate fingerprint you recorded independently.

3. Switch the workflow on once the tagged commit will contain this version of it.

```sh
gh variable set ENABLE_RELEASES --body true
```

Switch it off again with `gh variable delete ENABLE_RELEASES`. Tags you push after that do not start signing or publication.

## Publish a release

1. Finish [Verify a version](#verify-a-version) and push the reviewed commit and `v<versionName>` tag.
2. Pushing the tag starts the workflow automatically (alongside the tag's CI and emulator checks). It checks that the tag matches `versionName`, builds and inspects the unsigned APK, and pauses for approval. Nothing is published to GitHub Releases yet.
3. Review the exact tagged commit, the build result and the tag's CI and emulator results, then approve the `signing` environment. Approval authorizes signing **and publication**. The workflow signs the APK, creates the GitHub release with auto-generated notes (as a pre-release for suffixed tags such as `v0.2.0-rc.1`), and attaches the signed APK and its `.sha256` file. You can edit the release notes on GitHub afterward.

Always start with the tag, never from the **Releases** page. A release you publish there is public at once without an APK, and the workflow then fails at its last step because the release already exists. If that happens, delete the release, keep the tag and choose **Re-run failed jobs**. With GitHub's immutable releases switched on, a deleted release's tag can't be used again, so publish a new version under a new tag instead.

The build job has no key. The isolated signing job takes the unsigned APK and its SHA-256 from that build, runs no Gradle tasks, verifies the signature and removes the temporary keystore. Only the final `publish` job can write to the repository; it checks the signed checksum and remote tag commit before creating the release, so the release appears publicly only after the signed APK is attached (and works with GitHub Immutable Releases).

If a job fails for a temporary reason, such as a download that timed out, choose **Re-run failed jobs**. If the code or the version is wrong, reject the `signing` approval, fix it and push a new version under a new tag — nothing was published yet.

The full release that is published last becomes the latest. When you publish more than one, approve them in version order and wait until each is published before you approve the next. After you publish a fix to an older version, edit the newest release on GitHub and select **Set as the latest release**.

### Rehearse the first release

Set `versionName` to `0.1.0-rc.1`, commit, tag `v0.1.0-rc.1` and push the tag. This runs every step with the real key and publishes a pre-release. Install its APK on a dedicated device and choose Ink. Then raise `versionCode`, set `versionName` to `0.1.0`, commit, tag `v0.1.0` and push the tag. Update with `adb -s SERIAL install -r PATH_TO_NEW_APK`, and check that Ink remains selected and **Check for updates** opens the new release. A signing mismatch must stop release. Never resolve it by asking users to remove the existing installation.
