# <img src="../images/looper-icon.png" width="48" alt="" align="absmiddle"> Preparing Handy2 Looper releases

Keep one Markdown file per version in the app’s own docs/releases folder. Use `# Handy2 Looper` as the first line. Put `Android · <version>` on the next nonblank line. Use level-two headings for **TL;DR**, **Features**, **Fixes**, **Breaking changes** and **Included pull requests**. In combined notes, give each app its own level-one heading and repeat these sections under it. Summarize the user impact first. Link each PR included since the previous Android tag and describe its contribution. Use “None” for an empty section. Keep unresolved issues separate from verified fixes. Copy these notes into the matching GitHub Release.

Use semantic versions for this app. Increment the patch for fixes, the minor for features and the major for breaking changes. Number previews from beta.1. Increase Android versionCode for every published build, including the stable build after a beta. Never reuse a published tag or replace its APK.

Git tags identify repository commits. Android uses `handy2-looper-android-v<version>`. [Web releases](../../../web/docs/releases/README.md) use a separate version and tag. Use the same commit for both tags only when both builds were tested from it.

## Local signing

With the repository variable `LOOPER_CI_SIGNING_ENABLED` unset, a tag runs the unsigned build only. Sign the verified build outside the repository with the pinned release identity. Verify with apksigner, compare the certificate SHA-256 against the workflow, verify the package and version, and attach the APK, checksum, license and notices to the matching tagged prerelease. Keep passwords out of command arguments and logs.

## One-time setup for CI signing

Set the repository variable `LOOPER_CI_SIGNING_ENABLED` to `true` only after configuring the protected environments below.

Create two protected GitHub environments under **Settings → Environments**. Allow only tags matching handy2-looper-android-v* and require maintainer review on each. A solo maintainer must be able to approve their own deployment. Restrict creation, modification and deletion of these tags to trusted maintainers. Review the workflow at the target commit before approving access.

- **handy2-looper-release** holds ANDROID_KEYSTORE_BASE64 (the Base64-encoded PKCS12), ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD. Store them as environment secrets. Keep a recoverable encrypted backup of the keystore and its password separately. Never put signing credentials in Git, logs or PRs.
- **handy2-looper-publish** has no signing credentials. Set its environment variable LOOPER_PUBLISH_ENABLED to true only after protection is configured. Without this variable the publication step fails closed.

The signing job checks the public certificate fingerprint pinned in the workflow. The Gradle build has no signing secrets. Only the publication job can write releases.

## Cut a release

1. Update versionName and versionCode in build.gradle.kts and add matching notes. Remove draft wording before tagging. Include every PR since the last version. Confirm the requirements in [issue #4](https://github.com/HardOnTech/HardOnToys/issues/4), including safety checks and third-party notices.
2. Merge through review. Check out the tested main commit and confirm the release workflow is present. For a local unsigned build run `bash ./prepare-release.sh` from apps/handy2-looper/android. The PR workflow also tests this without credentials.
3. Tag that commit and push only that tag. For example, use `git tag -a handy2-looper-android-v1.2.0-beta.1 <tested-commit> -m "Handy2 Looper Android 1.2.0-beta.1"` then `git push origin refs/tags/handy2-looper-android-v1.2.0-beta.1`. A regular merge does not publish. The workflow checks the version and main history.
4. Review the tagged code and approve signing. Download the signed artifact from the run, check its SHA-256, verify its certificate and test clean installation and upgrade with synthetic loops. Confirm the release notes, license, source and required notices. If using a draft, attach any additional notices there before publication. Leave the APK, checksum and LICENSE asset names free for automation.
5. Approve publication only after verification. The workflow uses the matching draft or creates one, attaches the APK, checksum and license and publishes the tagged notes. Beta versions are marked as pre-releases. Existing public releases and conflicting assets stop the job. Inspect partial draft uploads before retrying.
6. Publishing the draft also starts a linked discussion in [Announcements](https://github.com/HardOnTech/HardOnToys/discussions/categories/announcements). Verify the link from the release. If publication was interrupted, check the release and existing discussions before retrying.
7. Verify download from a signed-out phone browser and link the versioned APK in both READMEs.
