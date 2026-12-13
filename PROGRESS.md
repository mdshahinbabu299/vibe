---
branch: feat/vibe
milestone: M1
ci_run_id: none
retry: 0/5
status: pending
completed:
  - Preserved upstream Git history in a separate local mirror.
  - Changed the Android identity, launcher logo, Chat context, and release endpoints in the working copy.
  - Verified the ARM64 rootfs SHA-256.
  - Added manually triggered workflows for archiving original releases and publishing signed Vibe updates.
  - Validated XML, shell syntax and version metadata ordering locally.
  - Published all three upstream v2.0.9-beta.5 APKs and verified anonymous downloads from the owner repository.
next:
  - Verify the x86_64 rootfs and archive the published upstream APKs.
  - Configure Vibe signing credentials and finish the release archive.
  - Run the Android build and verify the in-app update flow.
blocker: Vibe signing credentials are pending.
---
