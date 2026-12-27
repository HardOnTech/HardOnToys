# Repository workflow

Follow [CONTRIBUTING.md](CONTRIBUTING.md) for testing, privacy and hardware safety. Report what you verified and what remains untested.

- While the repository is private, work directly on main without opening new pull requests. Keep existing PRs open until explicitly asked to merge them.

- For phone screenshots, exclude the Android status bar with the time and system icons. Keep the entire app header, including its sensor readings, visible. Verify the crop before sharing or committing.

## Issues and project tracking

- Prefix every issue and PR title with the app folder name in brackets. Use `[handy2-looper]` for shared work, `[handy2-looper/android]` for Android and `[handy2-looper/web]` for web. Follow the same pattern for other apps.
- Set GitHub’s native issue **Type** to **Bug** for defects, **Feature** for enhancements or **Task** for research, verification and release work. Set the Type at creation using `gh issue create --type` or the native Type field. Verify it and correct any untyped ticket during triage. Never apply the `bug` or `enhancement` labels. Keep device, platform and other relevant labels.
- Apply the relevant device and platform labels, such as `toy/Handy2`, `platform/Android` and `platform/Web`. Use both platform labels when both are affected.
- Link each PR to its implementation ticket when one exists. If a PR has no ticket, populate its Assignees field with the contributor doing the work, defaulting to the PR author. Verify the assignment. Link them in GitHub’s Development field and verify the link from both sides. A mention alone is insufficient. Use a closing keyword for a PR that completes the issue. For partial work, link a scoped implementation ticket and reference the broader issue without closing it. Recheck stacked PRs after retargeting to main.
- Add every issue and PR from HardOnTech/HardOnToys to [HardOnToys KANBAN](https://github.com/users/HardOnTech/projects/1). Keep its status in sync with the work and verify the board entry.
- When implementation starts, assign the ticket to the contributor who picked it up. Use their explicit claim or the author of the linked implementation PR to identify them. If ownership is unclear, leave assignments unchanged. Never infer ownership solely from who opened the issue or owns the repository. Preserve other assignees. Leave unstarted tickets unassigned unless requested.
- Update the board at each transition. Use Backlog for proposed work, Ready for selected work, In progress for implementation and draft PRs, In review for review-ready PRs and tickets awaiting review or verification, and Done for merged PRs and completed issues. Move work back to In progress when revisions begin.
- Label issues and PRs that cannot progress without the maintainer. Use `blocked/OpenQuestion` for an unanswered decision, `blocked/NeedsHardwareTest` for hands-on testing and `blocked/NeedsReleaseGoAhead` for a release waiting for explicit permission to publish. Apply each relevant label to the blocked items, including both the ticket and PR when both are waiting. Record the exact question, check or approval needed and what resumes afterward. Review these items in handoffs and remove each label promptly when resolved. Keep CI waits, technical investigation and ordinary review separate. Continue independent work.
- Color labels by the prefix before the first slash. All `blocked/` labels share vivid red (`#E00024`), `platform/` blue (`#0969DA`) and `toy/` purple (`#7900E6`). Reuse the prefix color for new labels. Give each new prefix a distinct color. Leave unprefixed labels unchanged.
- During project upkeep, archive Done issue cards more than three days after completion from HardOnToys KANBAN. Check the issue is closed and its latest completion is over 72 hours old. Keep recent, reopened and non-Done issues and all PR cards. Archive the board item only, preserving the GitHub issue.
- Track PRs and tickets independently. Keep a ticket open while acceptance criteria remain, even if a related PR merges. Verify assignees and board status after updates. Board updates do not authorize a merge.

## App headings in PRs and release notes

- Start a linked release discussion in Announcements when publishing each approved GitHub Release, including pre-releases. Verify the link after publication. Check for an existing announcement before retrying.

- Tag the exact tested commit for every release using `<app-folder>-<platform>-v<version>` (for example `handy2-looper-android-v1.2.0-beta.1` or `handy2-looper-web-v0.1.0-beta.1`). Git tags cover a repository commit. Use separate tags for independent platform versions, including when both ship from one commit. Never move a published tag. A merge alone must not publish a release.

- Start every PR description and release note with the app’s display name as a level-one heading, such as `# Handy2 Looper`. Reserve level one for app names. Put platform and version information below the heading.
- For changes spanning multiple apps, repeat the complete section for each app. Keep each app’s TL;DR, features, fixes, breaking changes and verification details under its own heading. Include the relevant PR links under each app in release notes. Keep the bracketed folder prefix in PR titles.

## Pull request titles and descriptions

- Before opening or updating a PR, fetch its actual base branch and review the complete commit range and resulting diff from the merge base. For stacked PRs, use the parent branch until retargeted. Recheck after each push or base change.
- Keep the scope prefix and summarize the main outcomes across the branch in the title. Update the description to cover every material change still in the diff. Remove superseded plans and reverted work. Explain why the changes matter and link relevant issues and dependencies.
- Follow the PR template. Write standalone release-note bullets under Features, Fixes and Breaking changes. Describe observable outcomes, identify affected users and give migration steps where needed. Write "None" for empty sections. Distinguish known issues from verified fixes.
- Keep implementation details, rollout prerequisites, safety and privacy considerations, test results and outstanding checks separate from the release notes. Be explicit about what remains untested.

## Feature parity and documentation

- Keep features in parity across all platforms of an app. Implement and test shared controls, defaults, behavior and safety fixes together. Check the other platforms before marking work complete. For a platform constraint, document the reason and supported alternative in the app comparison and link a follow-up issue. Never claim parity for unverified behavior.
- Present each product once in the root README with its linked app name as the heading and supported platforms immediately below it. Keep platform availability, setup links, screenshots and known differences current.

- Update affected documentation in the same PR as each feature or behavior change. Check repository, app and platform READMEs, user guides, offline help and release notes against the implemented controls and defaults.
- Keep measured position traces out of promotional screenshots. Show targets only and reserve measured traces for debugging.
- For every visual app change, embed screenshots of the updated interface directly in the PR description. Show each affected platform and verify that the images load. Screenshots are optional in release notes.
- Refresh affected screenshots, captions and alt text. Verify the rendered result. If a capture needs supervised hardware access, flag the stale image, link a follow-up ticket and state what remains unverified in the PR.

## UI and UX reviews

Use the [repository skills](.agents/README.md) for interface changes. Start with Impeccable for layout critique and UI UX Pro Max for interaction and accessibility research. Prefer the pinned copies when personal versions differ. Preserve one-thumb reach, both handed layouts and immediate access to Stop.

Use Playwright Interactive where supported or the Web project's Playwright scripts otherwise. Use synthetic recordings and simulated Bluetooth for automated interactions. Keep local permissions and hardware safeguards intact. Report which checks ran.

## Handy2 developer references

- Start Handyverse API work with the manufacturer's [agent documentation index](https://devs.handyfeeling.com/llms.txt). Follow the relevant API's instructions and OpenAPI specification for credentials, identifiers and supported operations.
- Use [Using the docs with agents](https://devs.handyfeeling.com/guides/using-docs-with-agents/) for read-only MCP access, downloadable references and update checks. Check protocol compatibility before applying cloud API guidance to local Bluetooth code.

## CI and documentation checks

- Keep Ubuntu and Windows required for Android CI. Hosted macOS builds are disabled pending [#16](https://github.com/HardOnTech/HardOnToys/issues/16). Continue supporting local builds on macOS.

- For changes limited to agent instructions, bundled skills under `.agents/skills/`, documentation or documentation images, review the diff, formatting, links and affected instructions. Skip full platform builds. Validate skill metadata without executing contributed scripts. Keep required job names intact so skipped checks allow merging.
- Changes to the path filter itself (`.github/workflows/docs-only.sh`) may use the lightweight checks alongside docs and bundled skills. Its built-in tests must pass first. Run them locally with `bash .github/workflows/docs-only.sh --test`.
- Run normal checks for app code, build scripts, other CI files and mixed changes outside that allowlist. Use a manual workflow run when full validation is needed.

## App structure

- Use `apps/<app-name>/<platform>/` for platform code, tests, build files and versioned release notes. Keep the product overview and shared safety, device and research documents at the app level.

## Repository conventions

- When the user establishes or revises a standing workflow convention, update this file in the same task through the normal PR process. Keep one-off exceptions and temporary task details out of these instructions.

## Once public

- Start changes on a separate branch based on the latest `main`. Keep follow-up edits on the existing PR branch.
- Enable automatic deletion of merged PR branches on GitHub. Verify remote cleanup after merging. For backlog cleanup, check the exact branch tip is integrated into `main` and no open PR uses it. Keep protected branches, unmerged work, local worktrees and branches with uncertain history.
- Submit changes through a pull request targeting `main`, including documentation. Do not push directly to `main`.
- Leave the PR open for review unless the user explicitly requests a merge.
