# Repository agent instructions

## Versioning and releases

- Use Semantic Versioning (`MAJOR.MINOR.PATCH`) for user-facing stable releases.
- Keep the next stable version in `appVersionName` in `gradle.properties`. Before a stable release, bump this value and create a matching `vMAJOR.MINOR.PATCH` tag on a commit already merged to `main`.
- `versionCode` is an internal increasing integer derived from the full Git commit history. Mainline release builds use a full checkout so it increases from release to release. Do not put the commit count in `versionName` or use a shallow checkout for release builds.
- Pushes to any branch run tests, lint, a debug build, and upload a SHA-named Actions artifact. Pull requests targeting `main` run the same checks. Pushes to `main` additionally publish a signed SemVer prerelease; stable tags publish stable Releases.
- Preserve upgrade compatibility with the certificate used by release `2.1.121`. Release signing material belongs only in the repository's Actions secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); never commit keystores or passwords.

## Graphify

- **graphify** (`~/.Codex/skills/graphify/SKILL.md`) handles knowledge-graph requests. Trigger: `/graphify`.
- When the user types `/graphify`, follow the installed graphify skill before other work.

@RTK.md
