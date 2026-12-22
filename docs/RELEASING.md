# Publishing and updating CutCut APKs

CutCut is early-stage software. Releases produced by this workflow are marked **pre-release** and include `CutCut-release.apk`, app details, limitations, source commit, version name and Android version code. The APK is signed, not a debug build. A successful build does not replace physical-device testing.

## One-time signing setup (repository owner)

A private signing key is necessary to update an already-installed Android app. Do this on a computer you control, **not in this repository or chat**:

1. Install a JDK with `keytool`. In a secure location outside the Git checkout, create a keystore:
   ```sh
   keytool -genkeypair -v -keystore cutcut-release.jks -alias cutcut -keyalg RSA -keysize 3072 -validity 10000
   ```
   Follow the prompts and use strong passwords. When asked for a key password, use a known password you can enter in GitHub later. Never commit the keystore, passwords or encoded content to Git.
2. Back up the keystore and passwords securely in more than one safe place. **Losing or replacing this key prevents updates to existing installs** under the same application ID. Do not share the key with users.
3. Create a single-line Base64 encoding of the keystore. For example on Linux:
   ```sh
   base64 -w 0 cutcut-release.jks > cutcut-release.base64
   ```
   On macOS use `base64 -i cutcut-release.jks -o cutcut-release.base64`. Treat that file exactly like the private keystore; delete it securely after configuring the secret.
4. In GitHub open the repository → **Settings → Secrets and variables → Actions → New repository secret**. Add these four secrets there (do not paste their values into a GitHub issue, source file, commit, or chat):
   - `CUTCUT_KEYSTORE_BASE64`: contents of the Base64 file.
   - `CUTCUT_STORE_PASSWORD`: keystore password.
   - `CUTCUT_KEY_ALIAS`: `cutcut`, if you used the command above.
   - `CUTCUT_KEY_PASSWORD`: password for that key.
5. Ensure GitHub Actions is enabled and allowed to create releases with `contents: write`. Protect the branch and restrict who can modify release workflows: **any workflow with access to signing secrets can misuse the signing key**.

The agent's GitHub connection could not access repository Actions secrets, so this setup must be performed by a repository administrator. No keystore or credentials are included in CutCut.

## Publish the first signed APK

1. With the signing secrets configured, edit `release/release.properties`: change `enabled=false` to `enabled=true` and keep or choose a unique `versionName`, such as `0.2.0`. Update `release/RELEASE_NOTES.md` with accurate app details.
2. Commit and push the request on the branch containing the code you want to publish. A push that changes `release/release.properties` starts **Publish signed Android pre-release**. (The workflow file must be present on that branch.)
3. In GitHub Actions, open the run and confirm all tests, signing verification, and publication succeed. Open **Releases** and check the new pre-release has `CutCut-release.apk` and accurate notes. If a run fails, inspect the error; no successful release should be assumed.
4. Test installation, playback, export, and an update on physical devices. Download only the release APK; Actions debug APKs use a different, potentially changing key.

The workflow refuses an existing tag rather than overwriting it. If a failed publication left a draft or tag, inspect and resolve it in GitHub before using a fresh version name. If the workflow is available on the repository's default branch, it can also be started using **Actions → Publish signed Android pre-release → Run workflow**, selecting the branch. GitHub requires a `workflow_dispatch` workflow to exist on the default branch for manual dispatch; the push trigger works on this working branch before it is merged.

## Release a later update

1. Commit your code changes to the intended branch and check the regular Android build succeeds.
2. Update `release/RELEASE_NOTES.md` to describe the changes and limitations. In `release/release.properties`, leave `enabled=true` and change `versionName` to a **new, unused** version, e.g. `0.2.1`.
3. Commit and push the changed release request. The release workflow builds the exact triggering commit. GitHub Actions assigns a new Android version code from `1000 + GITHUB_RUN_NUMBER`; don't delete/recreate this workflow or re-run an older release to publish an update. The workflow checks marked prior releases for a lower version code and matching signing certificate. It refuses mismatches rather than publishing an incompatible update. Keep the same signing secrets, keystore, key alias and `applicationId` (`com.cutcut.editor`).
4. Install the new APK over the signed release without uninstalling. The source commit and version code are in the release notes, so you can verify which code produced the APK. A newer build requires a **new release request and APK**; updating repository code alone cannot update an APK already installed on a phone. There is no automatic in-app updater.

The certificate/version checks use markers in releases created by this workflow; deleted releases, edited markers, external releases, changed application IDs, or previously installed builds are not automatically verifiable. Test update installation before announcing a release.

## Troubleshooting install/update failures

- **Different certificate / "App not installed"**: both APKs must have the same signing certificate and application ID. Existing debug builds are usually signed with a different or temporary key. Android normally requires uninstalling them before installing the signed release. **Uninstalling deletes app-local project drafts.** CutCut currently has no project-backup/export function; save/export any finished videos and retain source media first. Gallery exports are separate from app storage.
- **Downgrade blocked**: the new APK needs a higher `versionCode`; publish a fresh release run rather than installing an older APK.
- **Code looks unchanged**: check the release's source commit and version, download its APK again, and confirm the phone installed that file. Changes in GitHub don't change existing APKs. Avoid confusing Actions debug artifacts with signed release assets.
- **Build/signing failure**: confirm all four GitHub secrets, passwords and alias are correct; check the Actions log without posting secrets. Keep the same key for all releases.
