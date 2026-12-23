# Releasing on Google Play

## Only you can do these
1. **Developer account.** play.google.com/console, a one-time fee, and your identity papers. For Bangladesh Google lists a government photo ID and proof of address.
2. **The label "অভ্র" stays: decided by the owner, December 2026.** It is the name of someone else's keyboard, and it is on the space bar and in the screenshots. Ask its owners (OmicronLab) for leave in writing, and keep the answer: Google may ask for it if someone complains. If it ever has to go, "ফনেটিক" is a small change in the two `strings.xml` files, `KeyboardView.kt` and `ThemeCard.kt`.
3. **Put the website on the web.** It holds the privacy policy Google asks for.
   - `site/details.json` holds your name as on Google Play, an email anyone may see, the date the policy starts, and the site's address. Check that the address is the one Vercel gave.
   - Vercel builds it at every push to the main branch: preset Other, build command `python3 scripts/site.py release`, output `build/site`. It refuses while a detail is empty.
   - GitHub Pages is ready as a second way: Settings, Pages, Source "GitHub Actions", then Actions, "website", Run workflow. Change the address first.
   - In Play Console, the website is `https://obboy.vercel.app/` and the privacy policy is `https://obboy.vercel.app/privacy.html`.
   - When the app is public, set `on_google_play` to `true` and push: "Coming to Google Play" becomes a link.
4. **Create the app** in Play Console: name and texts from `listing.md`, app, free. An app published as free can never become a paid one. The ID `com.obboy.keyboard` can never change after the first upload.
5. **Answer the forms** with `declarations.md`.
6. **Upload the `.aab`** to Internal testing first, and install it on your own phone from there. Remove the copy you installed by hand first: it has another signature. Its learnt words and themes go with it.
7. **Closed test.** A personal account made after 13 November 2023 needs at least 12 people opted in for 14 days in a row before Google lets you ask for production. Invite 15 to 18, as some will leave.
8. **Ask for production access**, then publish.

## The upload key
The key signs what you send to Google. Google keeps the key that signs what people install (Play App Signing).
- It is **never** in this repository. Keep `obboy-upload.jks` and `signing.properties` together in two safe places.
- Lost it? Play Console, App integrity, ask for an upload key reset. It takes time, but the app is not lost.

Make it once, on your own computer (it asks for a password; write that down too):
```
keytool -genkeypair -v -keystore obboy-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```
`signing.properties`, beside the key:
```
keystore=obboy-upload.jks
alias=upload
password=...
```

## Building
1. Raise `versionCode` in `android/app/build.gradle.kts`. Every upload needs a higher one.
2. `./check.sh`
3. `cd android && OBBOY_SIGNING=/safe/place/signing.properties ./gradlew bundleRelease`
4. `python3 scripts/check_apk.py android/app/build/outputs/bundle/release/app-release.aab`
5. Upload `app-release.aab`. Google takes the file that explains crash reports out of it by itself.

## Signing without building
If somebody else built the bundle, you can sign it on your own computer, and the key never leaves it. Java (a JDK, for example from adoptium.net) brings both `keytool` and `jarsigner`. In the folder with the key and the unsigned `obboy.aab`:
```
jarsigner -keystore obboy-upload.jks obboy.aab upload
```
It asks for the password and ends with "jar signed." The warnings about a self-signed certificate and a missing timestamp are normal for Google Play. Check it with:
```
jarsigner -verify obboy.aab
```
Tried with a throwaway key; not tried with an upload to Google.
