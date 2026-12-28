# Releasing

release-please keeps a release PR open with the next version and the changelog. Merging it builds, tests and publishes everything (`.github/workflows/release.yml`). Never push a tag or create a release by hand.

Each release thanks its contributors by @mention in the GitHub release notes, except the owner and bots.

## When something is stuck

- **A release failed halfway:** fix the cause, then run Actions → Release → Run workflow with the tag (`vX.Y.Z`).
- **The tagged code itself is broken:** no retry helps. Delete the draft release, merge a fix, and ship the next version.
- **The release PR or the cask PR keeps waiting for `CI` or `PR title`:** click "Approve workflows to run" on that PR.
- **A release shows up twice as a draft:** delete the one without packages.
- **The Homebrew cask job fails at "Copy the cask to abuhamza/homebrew-tap":** `brew install` still gives the old version. The secret `HOMEBREW_TAP_DEPLOY_KEY` holds the private half of the deploy key `time-warriors-release-workflow` in that repository. Fix it, then re-run the failed job.
