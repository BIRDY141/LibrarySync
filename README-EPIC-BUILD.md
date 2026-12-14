# Building this with the Epic secret

The Epic sign-in needs one thing that is not in this source: the client secret for the Epic
application. The app ships no Epic secret, and nothing in this zip contains one.

## 1. Create the private repository

GitHub, New repository, name it whatever you like (for example `Library-Sync-private`), choose
**Private**, no template, no README. Do not reuse the public repository.

## 2. Upload this source

Unzip this archive and put the contents of `Library-Sync/` at the root of the new repository, then
commit and push. The workflow must end up at `.github/workflows/android-build.yml` in that
repository, on the branch you build from (`feat/ubisoft-achievements` is the branch this zip was
made from).

If you prefer the command line:

```
git init
git add .
git commit -m "Library-Sync with Epic build workflow"
git branch -M feat/ubisoft-achievements
git remote add origin git@github.com:<your-account>/<your-private-repo>.git
git push -u origin feat/ubisoft-achievements
```

## 3. Add the secret

Repository, Settings, Secrets and variables, Actions, New repository secret:

- Name: `EPIC_CLIENT_SECRET`
- Secret: your Epic client secret

Nothing else goes in. The client id is Epic's public launcher identifier and is already in the code.

## 4. Run the build

Actions, "Build Android APK", Run workflow, branch `feat/ubisoft-achievements`.

The first step checks that `EPIC_CLIENT_SECRET` exists and stops the run with a clear error if it
does not, so a build without a secret is never produced.

## 5. Download the APK

When the run finishes, open it and download the artifact `librarysync-debug-apk`. Inside is
`androidApp-debug.apk`. It is signed with the same debug key as the builds you already install, so
it updates over them.

## What the app does with it

- The build reads `EPIC_CLIENT_SECRET` from the environment and writes it into a generated Kotlin
  file under `build/`, which is compiled in. Nothing is committed.
- If the build had no secret, the app falls back to a secret entered once in Settings, which is
  stored encrypted on the device and removed when you unlink Epic.
- `shared/src/commonMain/kotlin/com/example/librarysync/data/EpicClientSecret.kt` line 12 is an
  empty placeholder for the case where you would rather paste the secret into your own fork. Leave
  it empty and use the repository secret instead.

## Never

Do not commit a filled-in `EpicClientSecret.kt`, do not paste the secret into a chat, and do not
push this repository public.
