# UI and UX review skills

Open the repository root in a trusted Codex session. Start a new session after pulling these files if discovery has already run. No global installation is needed. If a skill is missing or duplicated, open its linked SKILL.md directly and use that copy.

## Review a change

1. Ask [Impeccable](skills/impeccable/SKILL.md) to critique an existing screen at its actual size. For [#71](https://github.com/HardOnTech/HardOnToys/issues/71), compare the 384 × 750 Settings view with a short landscape view. Check thumb reach and access to Stop. The optional CLI launcher can download a checksum-verified engine on first use. Review it before running. The written references work offline.
2. Use [UI UX Pro Max](skills/ui-ux-pro-max/SKILL.md) for specific questions about touch targets, contrast and focus. From the repository root, run the following with Python 3 on Linux, macOS or Git Bash on Windows. Substitute `py -3` or `uv run --no-project python` if needed.

   ```bash
   python3 -B .agents/skills/ui-ux-pro-max/scripts/search.py "touch target" --domain ux
   ```

3. Use [Playwright Interactive](skills/playwright-interactive/SKILL.md) only if the host provides its JavaScript REPL and dependencies. Keep sandbox protections enabled. If unavailable, follow the [Web test guide](../apps/handy2-looper/web/README.md#build-and-test) with Node.js and the project's browser dependencies. From the Web directory run `npm test` followed by `node tests/browser.mjs`. Use the simulator or mocked Bluetooth. Avoid real device pairing and personal recordings.

## Sources and updates

These are upstream snapshots with their own licenses. They are developer tools and stay outside app packages.

| Skill | Pinned source | License and attribution |
| --- | --- | --- |
| impeccable | [pbakaus/impeccable @ 6e7765487e0753ba4ac7fd9cd8af6b6086e7d78a](https://github.com/pbakaus/impeccable/tree/6e7765487e0753ba4ac7fd9cd8af6b6086e7d78a/.agents/skills/impeccable) | [Apache-2.0](skills/impeccable/LICENSE) · [Notice](skills/impeccable/NOTICE.md) |
| ui-ux-pro-max | [nextlevelbuilder/ui-ux-pro-max-skill @ 6232af2d96dd32274d7fbbac67c3ae3f3fffc71d](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill/tree/6232af2d96dd32274d7fbbac67c3ae3f3fffc71d/.claude/skills/ui-ux-pro-max) | [MIT](skills/ui-ux-pro-max/LICENSE) |
| playwright-interactive | [openai/skills @ 49f948faa9258a0c61caceaf225e179651397431](https://github.com/openai/skills/tree/49f948faa9258a0c61caceaf225e179651397431/skills/.curated/playwright-interactive) | [Apache-2.0](skills/playwright-interactive/LICENSE.txt) · [Notice](skills/playwright-interactive/NOTICE.txt) |

Update one snapshot at a time through a PR. Copy the complete linked directory at the new commit. Include the root LICENSE for Impeccable and UI UX Pro Max and the root NOTICE.md for Impeccable. Keep executable modes and original bytes. Review changes in scripts, external downloads and permissions, update the pin above and repeat the relevant smoke checks.
