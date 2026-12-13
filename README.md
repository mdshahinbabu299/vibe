<div align="center">
  <img src="app/src/main/res/drawable-nodpi/vibe_launcher_art.png" alt="Vibe" width="96">
</div>

# Vibe

Vibe is an Android coding workspace with AI agents, a code editor, a browser and a built-in Linux terminal.

[Install Vibe](https://github.com/mdshahinbabu299/vibe/releases/latest) · [Linux packages](https://github.com/mdshahinbabu299/vibe/releases/tag/rootfs-v2) · [Source ZIP](https://github.com/mdshahinbabu299/vibe/archive/refs/heads/vibe.zip)

**Important — do not delete this repository.** Installed copies of Vibe use its releases for Linux setup and updates.

Vibe is distributed under the GNU General Public License v3.0 or later. See the [license](LICENSE) and [upstream notices](NOTICE.md).

## Publish an update

1. In **Actions → Vibe Release → Run workflow**, choose **build**, enter the new version and write one change per line. The workflow creates a signed draft in GitHub Releases.
2. Review the draft. It contains the ARM64, ARM64 chroot and x86_64 APKs and the source for that build.
3. Open the draft in GitHub Releases, mark it as the latest release and press **Publish release**. You can also run the workflow with **publish** and the same version. Vibe reads the latest release's version file. Keep the signing key backed up so existing Vibe installations can accept your next APK.

The repository's Actions secrets hold `VIBE_KEYSTORE_BASE64`, `VIBE_KEYSTORE_PASSWORD`, `VIBE_KEY_ALIAS` and `VIBE_KEY_PASSWORD`. The default release repository is the source repository. For a separate public download repository, set the Actions variable `VIBE_RELEASE_REPOSITORY` to its `owner/repo` and use the `VIBE_RELEASE_TOKEN` secret for access to that repository.

Run **Actions → Archive historical releases** to refresh the historical APKs and the Linux and render bundles. The existing upstream tags provide the original source for each archived release. Vibe's newly built releases use the `vibe-v` tag prefix.

## Check a release on a phone

- Install Vibe on a phone and open it. Android identifies it as `ai.vibeapp`.
- Open a fresh Vibe chat and check the app context and private files location.
- In Vibe, choose Full environment setup and verify it downloads from the owner repository, checks the SHA-256 and opens a working terminal.
- On an older Vibe build, use Settings → Updates after publishing a newer Vibe release. Check the new version, changelog and APK download, then install the signed update over the older build.
