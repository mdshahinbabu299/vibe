# Vibe

Vibe is an independent Android distribution based on AntiGem. Preserve upstream history and license notices.

1. Keep Android and the native Linux runtime separate from upstream with a distinct launcher identity, package ID, providers and local service ports.
2. Keep the Linux archives, release APKs and updater metadata in GitHub Releases owned by mdshahinbabu299. Verify rootfs downloads against their existing SHA-256 values.
3. Archive the historical upstream APKs. Build and sign the ARM64, chroot and x86_64 Vibe variants in GitHub Actions, then publish them and their update metadata from an explicit workflow action.
