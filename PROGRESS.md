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
  - Published all 90 upstream APKs from 30 releases, alongside both rootfs ZIPs and the render bundle.
  - Verified SHA-256 against the upstream release metadata for all 93 uploaded files.
  - Verified anonymous downloads for the latest APKs, both rootfs ZIPs and the source ZIP.
  - Archive workflow 49097842285 completed successfully.
next:
  - Configure Vibe signing credentials.
  - Run the Android build and verify the in-app update flow.
blocker: Vibe signing credentials are pending.
---
