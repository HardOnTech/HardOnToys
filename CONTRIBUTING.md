# Contributing to HardOnToys

You can help without owning a device. Share a use case, improve a setup instruction, write a test with synthetic data or review a proposed change.

## Reviewing an interface

The [UI and UX skills guide](.agents/README.md) covers the three bundled skills, setup, examples and browser testing fallback. These optional tools work from the checkout. You can also contribute screenshots or usability observations without installing an agent.

## Share an idea or report a problem

Browse [Discussions](https://github.com/HardOnTech/HardOnToys/discussions) and [search existing issues](https://github.com/HardOnTech/HardOnToys/issues) first. If someone has suggested the same thing, add your use case or a reaction to their thread.

- Share a proposal in [Ideas](https://github.com/HardOnTech/HardOnToys/discussions/categories/ideas). Describe what you want to do, what gets in the way and how you would know the change worked. A sketch or an example helps.
- Ask how to contribute in [General](https://github.com/HardOnTech/HardOnToys/discussions/categories/general). Link the discussion when a proposal becomes an issue.
- [Report a bug](https://github.com/HardOnTech/HardOnToys/issues/new?template=bug.md). Include the app version, platform, expected behaviour and what happened. For device issues, include the model, firmware and connection mode if known.
- For a new vendor or platform, explain which capabilities you need and link any public protocol documentation. Discuss the scope before investing in a large implementation.

Keep feedback respectful and focused on the work. Respect people's privacy. Never post personal recordings, pairing credentials, signing keys, device addresses or identifiable screenshots. Check logs before attaching them. For a suspected security vulnerability, use private reporting if available. Otherwise ask a maintainer for a private channel without disclosing the details.

## Make a change

All changes go through pull requests, including documentation and maintainer changes.

1. Clone the repository if you have write access. Otherwise fork it and clone your fork. Start with an up-to-date copy of `main`.
2. From the repository root, create a focused branch. For example, run `git switch -c docs/clarify-setup`.
3. Make the smallest change that solves the problem. Keep each app's code, tests and docs together under `apps/<app-name>/`. Keep platform code in its own subfolder. Handy2 Looper uses Kotlin on Android and TypeScript for the web. Match the surrounding formatting.
4. Check your changes using the guidance below. Review `git diff --staged` after staging the files you intend to share.
5. Commit, then run `git push -u origin HEAD`. [Open a pull request](https://github.com/HardOnTech/HardOnToys/compare) against `HardOnTech/HardOnToys:main`. Link the relevant issue, explain the user-visible effect and list the checks you ran.
6. Ask for review. Push revisions to the same branch and leave the merge to a maintainer after review. A draft PR is welcome if you want early feedback.

## Keep platforms in sync

Implement shared features and fixes on Android and web together. Compare controls, defaults, safety behavior and tests against the [platform table](apps/handy2-looper/README.md#compare-platforms). Explain platform constraints, document an alternative and link any outstanding differences. Keep the main README, both platform guides, in-app help, screenshots and release notes current in the same PR.

## Check your work

For documentation, preview the Markdown and check links, images and commands. For UI changes, exclude the Android status bar, keep the full app header visible and remove personal details from screenshots. Update the app README and [offline manual](apps/handy2-looper/android/docs/user-manual.md) together when controls change. Check the installed manual with **?** and confirm Stop remains accessible.

For web changes, follow the [web guide](apps/handy2-looper/web/README.md#build-and-test). From the repository root run

```bash
cd apps/handy2-looper/web
npm ci
npm test
node tests/browser.mjs
node tests/install.mjs
```

For Android changes, follow the [build guide](apps/handy2-looper/android/README.md#build-and-test). Use Bash on Linux and macOS or Git Bash on Windows. From the repository root run

```bash
cd apps/handy2-looper/android
./test.sh
./build-apk.sh
```

The first command in the app directory runs the JVM tests. The build script also runs those tests, Android lint and a debug APK build. Add a regression test for bug fixes where practical. Describe any checks you could not run.

### Motion and hardware changes

Start with simulated inputs. No contributor needs to reproduce unsafe motion, heat a motor, disable protections or change firmware limits. Read the [safety guide](apps/handy2-looper/docs/SAFETY.md) before any hardware test.

For motion or Bluetooth changes, explain what happens on Stop, loss of connection and missing temperature data. Separate requested targets from measured movement. Use [the Motion Lab report](apps/handy2-looper/docs/motion-lab.md) as an example of documenting measurements and limitations.

## Licensing

Only submit work you have permission to contribute under [GPL-3.0-only](LICENSE). Identify third-party material, its source and its licence in the PR.

## Protecting main

The [main ruleset](.github/rulesets/main.json) requires a pull request and resolved review conversations, and blocks force pushes and deletion. It allows a sole maintainer to merge their own PR without a second reviewer. The file alone does not enforce the rules.

A maintainer can inspect or apply it from the repository root. Check for an existing rule first to avoid duplicates.

```bash
gh api repos/HardOnTech/HardOnToys/rulesets
gh api --method POST repos/HardOnTech/HardOnToys/rulesets --input .github/rulesets/main.json
gh api repos/HardOnTech/HardOnToys/rules/branches/main
```

Confirm that the effective rules include `pull_request`, `deletion` and `non_fast_forward`. Enable private vulnerability reporting in GitHub security settings and verify the link in [SECURITY.md](SECURITY.md) before announcing the project.
