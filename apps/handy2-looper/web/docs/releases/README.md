# <img src="../../../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper web releases

Use `handy2-looper-web-v<version>` for each published browser build. A tag identifies an exact repository commit, including shared code. Android has an [independent release workflow](../../../android/docs/releases/README.md).

1. Match the semantic version in `package.json`, the lockfile and the versioned notes in this folder. Include a TL;DR, features, fixes, breaking changes and PRs since the prior web tag.
2. Merge through review. Build and verify the hosted bundle and standalone HTML from the same commit on main. Complete [#20](https://github.com/HardOnTech/HardOnToys/issues/20) and obtain explicit publication approval under [#21](https://github.com/HardOnTech/HardOnToys/issues/21).
3. Create an annotated tag at the tested commit. For example, replace the placeholder in `git tag -a handy2-looper-web-v0.1.0-beta.1 <tested-commit> -m "Handy2 Looper Web 0.1.0-beta.1"`. Confirm the commit using `git rev-parse 'handy2-looper-web-v0.1.0-beta.1^{commit}'` and push only that tag with `git push origin refs/tags/handy2-looper-web-v0.1.0-beta.1`.
4. Select the existing tag for the GitHub Release. Include the standalone HTML, checksum, release notes and license. Mark preview builds as pre-releases.
5. Before publishing, select **Create a discussion for this release** and choose [Announcements](https://github.com/HardOnTech/HardOnToys/discussions/categories/announcements). With GitHub CLI, include `--discussion-category "Announcements"` when publishing the draft. This applies to pre-releases too.
6. Verify the release links to its announcement. Check for an existing discussion before retrying. Verify the hosted and downloaded HTML match the tested artifact and link the version in the guides.

A web tag alone does not deploy Pages or sign an APK. Never move a published tag or replace the files under a published version.
