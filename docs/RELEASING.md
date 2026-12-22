# Publishing and updating CutCut APKs

The signed-release workflow builds and tests CutCut with JDK 17, verifies the APK signature, and uploads `CutCut-release-apk` as an Actions artifact. On a version tag push it also creates a GitHub **pre-release** with generated notes, app details and `CutCut-release.apk`. The app is early-stage; a passing build does not replace testing on physical devices.

## One-time signing setup

An Android update must use the same application ID and signing certificate as the installed APK. A repository administrator must configure a permanent private signing key in GitHub Actions; never put it in the repository, an issue, a release, or chat.

1. On a computer you control, install a JDK and create a keystore **outside the Git checkout**:
   ```sh
   keytool -genkeypair -v -keystore cutcut-release.jks -alias cutcut -keyalg RSA -keysize 3072 -validity 10000
   ```
   Follow the prompts and use strong passwords. Save the keystore, its passwords and the alias in a secure, backed-up location. Losing or changing the key prevents compatible updates to existing installs.
2. Encode the file into a single-line Base64 file. On Linux:
   ```sh
   base64 -w 0 cutcut-release.jks > cutcut-release.base64
   ```
   On macOS: `base64 -i cutcut-release.jks -o cutcut-release.base64`. Treat this file like the keystore; delete it securely after configuring GitHub.
3. In GitHub, open the repository → **Settings → Secrets and variables → Actions → New repository secret**, and add:
   - `KEYSTORE_BASE64`: contents of the Base64 file.
   - `KEYSTORE_PASSWORD`: keystore password.
   - `KEY_ALIAS`: `cutcut`, if you used the command above.
   - `KEY_PASSWORD`: key password.
4. Ensure Actions is enabled and allowed to publish releases using `contents: write`. Restrict who may edit workflows and push version tags: workflows with access to these secrets can misuse the signing key.

Do not send the key or secret values in chat. The agent's GitHub connection could not access repository Actions secrets; a repository administrator must configure them.

## Publish a release

1. Make sure the code and `.github/workflows/release.yml` are present on the commit you intend to release. Update `release/RELEASE_NOTES.md` with accurate app details and limitations, and confirm the Android build and tests are green.
2. Create and push a new version tag such as `v0.2.0` pointing at that exact commit. The `v*` tag push starts **Signed APK release**. The workflow accepts tags beginning with `v` followed by letters, numbers, `.`, `_` or `-` (up to 64 characters after `v`); semantic versions such as `v0.2.0` are recommended.
3. Open that Actions run and verify the tests, signing verification, artifact upload and publication succeeded. Open [Releases](https://github.com/smfahadelahi/CutCut/releases), check the notes and download `CutCut-release.apk`. The release is marked pre-release because the app is not yet production-ready.
4. Test install, editing, export and upgrade on actual devices before sharing it widely. The workflow does not automatically update phones.

A repository administrator can also start the workflow using **Actions → Signed APK release → Run workflow**, selecting the target branch or tag. Leave `release_tag` blank to build a signed **artifact only**, or enter an existing `v*` tag that points to the checked-out commit to create a release. GitHub requires a `workflow_dispatch` workflow to exist on the default branch before it can be started manually. An existing release is not overwritten; use a new tag. If a failed publication left a draft, inspect it before retrying.

## Publish later updates

1. Commit and test your code changes. Change `release/RELEASE_NOTES.md` to describe them, and tag the new commit with a **new** version tag.
2. The same workflow builds the tagged commit. It uses `1000000 + GITHUB_RUN_NUMBER` as the Android version code, records the commit and code in the release notes, and checks prior marked releases for a matching signing certificate and lower code. Do not delete/recreate the workflow or re-run an old release to publish an update. Keep the same keystore, alias, passwords and application ID (`com.cutcut.editor`).
3. Download the new release APK and install it over the previous signed APK. Check the version and source commit in the release notes if the app looks unchanged.

The checks depend on markers in releases created by CutCut's workflows; deleting releases or editing markers, external releases, changed application IDs and installations signed elsewhere are not automatically verifiable. Always test an actual upgrade.

## Troubleshooting

- **"App not installed" / different signing certificate:** prior debug APKs may use a different temporary key. Android may require uninstalling the debug app before installing a release. **Uninstalling deletes local drafts.** CutCut has no project-backup function yet; export finished videos and retain source media first. Gallery exports are separate.
- **Downgrade blocked:** a new APK must have a sufficient version code; publish a fresh run rather than reinstalling an older build.
- **Code appears unchanged:** pushing code does not modify installed APKs. Verify the release notes' source commit, download the latest asset again and install it.
- **Signing or publication failed:** verify the four GitHub secrets, alias, permissions and Actions logs without exposing secrets. Keep the same key. Replacing the key breaks compatibility with existing installations.
