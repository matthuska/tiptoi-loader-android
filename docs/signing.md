# Signing release builds

The standard for all of Matt's Android apps. It keeps a phone installing each new build as an
update of the last one.

Android only installs an update if it's signed with the same key as the installed app. A build
signed with any other key can only go on after an uninstall, which loses the app's data and
permissions. Lose the key and that happens to every phone.

## The standard

| What | Value |
|---|---|
| Keystore format | PKCS12 (one password for the file and the key) |
| File name | `<app>-release.p12`, e.g. `tiptoi-loader-release.p12`. Older `.jks` files may be PKCS12 too: `keytool -list` shows the type, and they can be renamed to `.p12` safely. |
| Key alias | the app's short name, e.g. `tiptoi-loader` |
| Key | RSA 4096, valid 100 years |
| Where it lives | Matt's laptop and his password manager. Never in a repo, never in a Claude container. |

GitHub repository secrets. Gradle reads environment variables with the same names:

| Secret | Contents |
|---|---|
| `KEYSTORE_BASE64` | the keystore file, base64-encoded |
| `KEYSTORE_PASSWORD` | the password (PKCS12 uses one password for the file and the key) |

The alias isn't a secret: it's written in the app's `build.gradle.kts`. It is the app's short name, e.g. `tiptoi-loader`.
An older key with another alias keeps it; only the build file says which. Don't replace an existing
key to match the standard: phones with the app installed would have to uninstall it.

## Creating a key (once per app, on the laptop)

```sh
# keytool comes with any JDK; without one: pixi exec --spec openjdk keytool ...
keytool -genkeypair -v -storetype PKCS12 -keystore <app>-release.p12 \
  -alias <app> -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=<app>"
```

Put the `.p12` file and its password in the password manager straight away.

## Storing it as secrets

```sh
R=matthuska/<repo>
base64 -w0 <app>-release.p12 > key.b64      # macOS: base64 -i <app>-release.p12 -o key.b64
gh secret set KEYSTORE_BASE64 -R $R < key.b64
gh secret set KEYSTORE_PASSWORD -R $R          # asks for the password
rm key.b64
```

The same can be done on the website: repo → Settings → Secrets and variables → Actions.

## How the build uses it

- The workflow decodes `KEYSTORE_BASE64` to a temporary file and passes its path to Gradle as
  `KEYSTORE_FILE`. `app/build.gradle.kts` uses the release key only when `KEYSTORE_FILE` and
  `KEYSTORE_PASSWORD` are set. Otherwise builds fall back to the debug key, so local and
  Claude-container builds keep working.
- The GitHub Actions workflow decodes the secret into `$RUNNER_TEMP`, builds, and deletes it.
  It never prints the values. GitHub also hides them in the logs.

## Installing updates without prompts

Signing makes updates possible. It doesn't remove Android's "Update this app?" question, which
appears whenever an APK is opened from the browser or a file manager. To avoid that, install and
update through Obtainium, pointed at the repo's GitHub releases. Once Obtainium has installed an
app, Android 12+ lets it install later updates in the background, as long as the app targets a
recent Android version.
