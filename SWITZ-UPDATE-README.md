# SWITZ 4.2.4 — signed in-app updates

This patch adds an Update Center to the existing bundled Studio. It does not change drawing algorithms. It deliberately preserves the existing Android package ID `studio.swz.draw`, and leaves the old debug APK workflow untouched.

## One-time signing setup (repository owner)

The release workflow requires a stable private signing key. Generate it yourself on your trusted device, outside the Git repository. Do not paste the key or password into chat, source code, or a public repository. Keep a secure backup of the key and password. Loss of either can prevent future updates on the same installation.

In Termux, install Java and GitHub CLI if needed, and authenticate the official GitHub CLI to your own account:

```sh
pkg install openjdk-17 gh
# Only if not already authenticated:
gh auth login --hostname github.com --web
```

Generate the key ONCE. Use a strong password when prompted (PKCS12 uses the same store and key password). Choose your own certificate identity details. Never regenerate an existing key merely to publish a patch.

```sh
umask 077
mkdir -p "$HOME/.switz-signing"
key="$HOME/.switz-signing/switz.p12"
if [ ! -e "$key" ]; then
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias switz \
    -keyalg RSA -keysize 3072 -validity 10000
else
  echo 'Existing signing key preserved.'
fi
```

Only if key creation succeeded, set these repository Actions secrets (enter the same password privately at the second command):

```sh
key="$HOME/.switz-signing/switz.p12"
base64 -w 0 "$key" | gh secret set SWITZ_KEYSTORE_B64 --repo Junedkhjh/swz-auto-drawing
gh secret set SWITZ_SIGN_PASSWORD --repo Junedkhjh/swz-auto-drawing
```

The GitHub Actions environment uses the signing secret only for the release build. Do not add the key to your repository. Protect the repository and its Actions workflows: anyone who can run modified code with signing secrets can potentially misuse that key.

## Build and initial installation

Extract this patch into the repo root and commit its files. From GitHub Actions, manually run **SWITZ Signed Release** on main, not the old debug workflow. The signed workflow publishes two release assets: `switz.apk` and `update.json`. Version codes increase with the workflow run number. Keep the same release workflow and signing configuration in subsequent patches.

Download the signed `switz.apk` from Releases the first time. Try updating your existing installation normally; if Android reports a signing mismatch (the prior debug APKs used different debug signing certificates), back up all valuable projects and files before any uninstall. A one-time migration may be needed. An uninstall removes internal app data; externally saved images may survive. Do not uninstall before verifying your backups. After this first signed installation, subsequent releases built using the same key can update the installed app without uninstalling it.

## Future updates

1. Commit the new source patch and run **SWITZ Signed Release** on main. Keep the release signing Gradle config and increment the human-readable version name for each feature release.
2. In SWITZ, open **Updates** and tap **Check for updates**.
3. Choose **Download & install update**. The updater downloads only the expected project's HTTPS release assets, checks declared size, SHA-256, application ID, increasing version code and signer certificate. Android also enforces package signing during installation.
4. Confirm Android's own installer. The OS may require explicit source approval for SWITZ; never bypass this approval. Do not grant the drawing accessibility service any role in installation. Avoid updating while drawing; finish the project and turn off drawing accessibility before updating.

The Update Center is not a silent installer. Java/native fixes require a new signed APK; the workflow publishes full APKs, not delta patches. No remote JavaScript bridge is introduced. The update manifest is not itself separately signed; APK identity and signer checks plus Android signature verification are the trust boundary. Debug workflow builds are not compatible with the stable release key. The first actual signed build and Android installer flow still require testing on the phone.
