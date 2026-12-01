# টাকার হিসাব (Ma's money ledger)

A simple Bengali app: a list of who was given money, plus a big **যোগ করুন** button.
The add form has three fields (তারিখ, কার কাছে টাকা দিয়েছেন, কত টাকা দিয়েছেন), and each one has a 🎤 button for Bangla voice input.

- Data goes to MongoDB: database `mayer_hisab`, collection `taka_deya`
- Each document looks like `{ date, name, amount, amountText, createdAt }`
- The amount can be spoken as "৫০০", "৫ হাজার", "দেড় হাজার", "সাড়ে ৩ হাজার" or "২ লাখ ৫০ হাজার", and it's converted to a number for the total.

## Why it's a server + installable web app (not an APK)
- The MongoDB password must stay on a server. If it were inside an APK, anyone with the APK could extract it.
- Chrome on Android has built-in Bangla speech recognition (`bn-BD`), so the 🎤 buttons work with no extra setup.
- Once it's installed from Chrome, it gets its own icon on the home screen and opens full-screen like a normal app. You don't need the Play Store.

## Run locally
```bash
npm install
npm start          # http://localhost:3000
```
`.env` already holds the connection string. The mic needs **https** or **localhost**, so test it on your PC at localhost. Use the deployed https link on the phone.

## Deploy (free) on Render
1. Push this folder to a **private** GitHub repo. `.env` is gitignored, so the password won't be pushed.
2. On render.com, create a **New → Web Service** from that repo.
   - Build command: `npm install`
   - Start command: `npm start`
   - Environment variables: `MONGODB_URI` (your connection string), `DB_NAME=mayer_hisab`, `COLLECTION=taka_deya`
3. In MongoDB Atlas, go to **Network Access → Add IP → 0.0.0.0/0**, because Render's IP changes.
4. Note that the free Render tier sleeps after about 15 minutes idle, so the first open after that takes around 30–50 seconds. Railway or a small VPS avoids this.

## Install on Ma's phone
1. Open the Render link in **Google Chrome**.
2. Tap the ⋮ menu, then **Add to Home screen** (or **Install app**).
3. The first time she taps 🎤, tap **Allow** for the microphone.

## Android app (Kotlin, in `android/`)
This is a native Kotlin app with real Android screens: the list, the total, a big **যোগ করুন** button, and an add sheet with 🎤 on every field. The mic uses Google voice typing in Bangla (`bn-BD`). The app talks to this same Express server (`/api/entries`), and the MongoDB password stays on the server.

Code:
- `MainActivity.kt` handles the screens, the add form, voice input and delete.
- `Api.kt` handles the HTTP calls to the server.
- `Bangla.kt` handles Bangla digits, today's date and amount parsing ("দেড় হাজার" → 1500).
- `EntryAdapter.kt` draws the list rows.

**Build with GitHub Actions (no Android Studio needed):**
1. Push this whole folder to a GitHub repo, including the `.github/` folder.
2. Optional: under Settings → Secrets and variables → Actions → **Variables**, add `SERVER_URL` = your server link.
3. Go to **Actions → Build APK**, wait about 3–5 minutes, and download **ma-hisab-apk**. Unzip it to get `ma-hisab.apk`.

**Build with Android Studio:** open the `android` folder, then use Build → Build APK(s).

**Server link:**
- If it isn't baked in, the app asks for it the first time it opens. You can change it later by long-pressing the **টাকার হিসাব** title.
- For a quick test without Render, run `npm start` on your PC and enter `http://YOUR-PC-IP:3000`, for example `http://192.168.0.105:3000`. The phone must be on the same Wi-Fi. The native app doesn't need https for the mic.
- For daily use, deploy to Render and use that https link.

**On Ma's phone:** copy `ma-hisab.apk` over, tap it, allow "install unknown apps", then tap Install. The phone needs the **Google** app with Bangla voice typing.

## Alternative: web app only
If you want an actual `.apk` file to sideload, wrap the deployed URL with PWABuilder (pwabuilder.com) and choose **Android** (a Trusted Web Activity). It still runs on Chrome inside, so the Bangla mic keeps working. Don't use a plain WebView or Capacitor wrapper, because Android WebView doesn't support the speech API.

## Security
- Change the Atlas user password (`adminme` is weak and has been shared), then update `MONGODB_URI`.
- Anyone who has the link can see and add entries. Keep the link private, or add a PIN if needed.
