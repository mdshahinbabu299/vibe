---
branch: vibe
milestone: M3
ci_run_id: 49122442830
retry: 0/5
status: green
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
  - Built and signed the ARM64, chroot and x86_64 Vibe 1.0.0 APKs in workflow 49102712675.
  - Verified the Vibe label, ai.vibeapp application ID and common signing certificate in workflow 49103397433.
  - Published Vibe 1.0.0 as the latest release and verified its APK download and public updater metadata.
  - Rebranded the project homepage and the phone environment settings as Vibe.
  - Switched the GitHub default branch to vibe. The contributor endpoint lists only the repository owner's account for this branch.
  - Built and published the three Vibe 1.0.1 APKs and verified the signing certificate matches Vibe 1.0.0.
  - Verified the public update feed reports version 1.0.1 and version code 1001.
  - Published Vibe 1.0.2 with the branded runtime status and first-message context.
  - Verified the package ID and the signing certificate against the previous Vibe release in build 49109600556.
  - Published Vibe 1.0.3 with first-party release, safety and issue links.
  - Removed the historical import workflow and the development checkout's upstream Git remote.
next:
  - Test first-run Linux setup and a future in-app update on a physical phone.
blocker: none
---
