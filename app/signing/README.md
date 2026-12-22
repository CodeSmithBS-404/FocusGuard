# FocusGuard Permanent Dev Signing Keystore

`focusguard-dev.jks` is the **single persistent signing keystore** (SHA-256: `30:16:79:C0:87:C1:71:75:58:41:23:27:F5:97:3D:AE:69:53:A7:65:C1:66:D3:79:A2:C9:ED:3C:2C:40:66:2E`) kept strictly for this private repository so every GitHub Actions APK installs as an **in-place update** with zero uninstalls and zero data loss.

### Securing for Public Release (Optional GitHub Secrets Override)
Both `app/build.gradle.kts` and `.github/workflows/build-apk.yml` automatically override this keystore when these repository secrets are present:
- `ANDROID_KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
