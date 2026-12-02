# Release Signing

`.github/workflows/release.yml` requires `KEYSTORE_BASE64` and keystore credentials to sign release APKs consistently across updates.

## Required GitHub Actions Secrets

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded PKCS12 keystore (single line) |
| `KEYSTORE_PASSWORD` | Store password of the keystore |
| `KEY_PASSWORD` | Key password of the alias |
| `KEY_ALIAS` | Key alias inside the keystore (default: `sipster`) |

## Generate Keystore (once)

```bash
keytool -genkeypair -v \
  -keystore release.keystore -storetype PKCS12 \
  -alias sipster -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass 'YOUR_PASSWORD' -keypass 'YOUR_PASSWORD' \
  -dname "CN=nhAsif, O=SIPster, OU=Release, C=BD"

base64 -w0 release.keystore > keystore.b64
```

Upload secrets with GitHub CLI:

```bash
gh secret set KEYSTORE_BASE64   < keystore.b64
gh secret set KEYSTORE_PASSWORD --body 'YOUR_PASSWORD'
gh secret set KEY_PASSWORD      --body 'YOUR_PASSWORD'
gh secret set KEY_ALIAS         --body 'sipster'
```

## Local Signed Release Build

```bash
SIPSTER_KEYSTORE=release.keystore \
SIPSTER_STORE_PASSWORD='YOUR_PASSWORD' \
SIPSTER_KEY_ALIAS=sipster \
SIPSTER_KEY_PASSWORD='YOUR_PASSWORD' \
  ./scripts/release.sh v1.0.0 --build-only
```
