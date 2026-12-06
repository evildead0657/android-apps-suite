# Krishna Android Suite (Realme 13 5G / ARM64)

Single organized private repository for building, verifying, and releasing all Android APKs via **GitHub Actions** into **GitHub Releases**.

## Included APKs (in Releases `v1.0.0`)
1. **CallerCompass-v1.0.0.apk** — Native Android Kotlin Caller-ID app (offline Indian number normalization, contacts lookup, local spam marker).
2. **OmniPost-v1.0.0.apk** — Android WebView app for OmniPost (`Local http://127.0.0.1:7979` + `Custom Cloud Domain` switcher, media file picker, WhatsApp/share intent launcher).
3. **Jarvis-v1.0.0.apk** — Android WebView app for Jarvis (`Local http://127.0.0.1:7777` + `Custom Cloud Domain` switcher + microphone access).
4. **XRayMirror-v1.0.0.apk** — Android WebView app for X-Ray Mirror AR (`Local http://127.0.0.1:7878` + `Custom Cloud Domain` switcher + camera access).
5. **MoneyPrinter-v1.0.0.apk** — Android WebView app for MoneyPrinterTurbo WebUI (`Local http://127.0.0.1:8501` + `Custom Cloud Domain` switcher + video downloads).
6. **LocalSend-1.19.0-android-arm64v8.apk** — Official open-source AirDrop alternative (`arm64-v8a`).
7. **AppFlowy-0.15.1-android.apk** — Official open-source Notion alternative.

## Switching Local Termux vs Cloud Domain inside WebView APKs
Tap **Server** in the top bar (or the top-right `⚙` button if hidden) to switch between your **Local Termux Server** and your **Custom Cloud Domain (`https://...`)** anytime without rebuilding the APK.
