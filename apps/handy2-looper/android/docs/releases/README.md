# Preparing Handy2 Looper releases

Keep one Markdown file per version in the app’s own docs/releases folder. Start with the app name and version, then **TL;DR**, **Features**, **Fixes** and **Included pull requests**. Summarize the user impact first. Link each PR included since the previous tag and describe its contribution. Use “None” for an empty section. Keep unresolved issues separate from verified fixes. Copy these notes into the matching GitHub Release.

Use semantic versions for this app. Increment the patch for fixes, the minor for features and the major for breaking changes. Number previews from beta.1. Increase Android versionCode for every published build, including the stable build after a beta. Never reuse a published tag or replace its APK.

1. Update versionName and versionCode in build.gradle.kts. Add a matching Markdown file here with features, compatibility, installation, migration, known issues and safety notes. Confirm the results in [issue #4](https://github.com/HardOnTech/HardOnToys/issues/4).
2. From a clean checkout of the reviewed main commit, run the following in apps/handy2-looper/android using Bash, including Git Bash on Windows.

   ```bash
   bash ./prepare-release.sh
   ```

3. Sign the unsigned APK offline using the backed-up release key. Keep credentials outside Git. Verify the signed package, version and signing certificate with Android build tools. Test clean installation and an upgrade with synthetic loops. Generate SHA-256 from the signed APK.
4. Create a draft in GitHub Releases targeting that exact commit. For the first preview use tag handy2-looper-v1.2.0-beta.1, title Handy2 Looper 1.2.0-beta.1 and the matching notes. Mark beta versions as pre-releases. Attach handy2-looper-1.2.0-beta.1.apk, its SHA-256 checksum, license and third-party notices. Check the source archive matches the tag. Never distribute debug or unsigned installers.
5. After release approval, publish, test the download in a signed-out phone browser and update both READMEs with the versioned APK link. Passing PR checks alone does not publish a release.
