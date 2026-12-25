# Repository workflow

Follow [CONTRIBUTING.md](CONTRIBUTING.md) for testing, privacy and hardware safety. Report what you verified and what remains untested.

- While the repository is private, work directly on main without opening new pull requests. Keep existing PRs open until explicitly asked to merge them.

- For phone screenshots, exclude the Android status bar with the time and system icons. Keep the entire app header, including its sensor readings, visible. Verify the crop before sharing or committing.

## Issues and project tracking

- Prefix every issue and PR title with the app folder name in brackets. Use `[handy2-looper]` for shared work, `[handy2-looper/android]` for Android and `[handy2-looper/web]` for web. Follow the same pattern for other apps.
- Set GitHub’s native issue **Type** to **Bug** for defects, **Feature** for enhancements or **Task** for research, verification and release work. Verify the saved Type even when a template already applies a label.
- Apply the relevant device and platform labels, such as `toy/Handy2`, `platform/Android` and `platform/Web`. Use both platform labels when both are affected.
- Add every new issue from HardOnTech/HardOnToys to [HardOnToys KANBAN](https://github.com/users/HardOnTech/projects/1). Keep its status in sync with the work and verify the board entry.

## Repository conventions

- When the user establishes or revises a standing workflow convention, update this file in the same task through the normal PR process. Keep one-off exceptions and temporary task details out of these instructions.

## Once public

- Start changes on a separate branch based on the latest `main`. Keep follow-up edits on the existing PR branch.
- Submit changes through a pull request targeting `main`, including documentation. Do not push directly to `main`.
- Leave the PR open for review unless the user explicitly requests a merge.
