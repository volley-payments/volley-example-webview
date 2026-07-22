# Volley WebView Example

Minimal native reference apps showing how to embed the Volley **"Pay by bank"**
hosted checkout in a mobile WebView, bridge messages between the page and native
code, and hand off to the customer's bank app.

There are two independent implementations of the same flow:

| Project     | Platform | Language / UI      | WebView                |
| ----------- | -------- | ------------------ | ---------------------- |
| [`ios/`](ios)         | iOS      | Swift / SwiftUI    | `WKWebView`            |
| [`android/`](android) | Android  | Kotlin / Compose   | `android.webkit.WebView` |

## The flow

1. The user taps **Pay by bank**. The app opens the Volley hosted checkout page
   inside a WebView (a sheet on iOS, a full-screen composable on Android).
2. The page talks to native code over a single message channel. Each message is
   a `type`-tagged JSON payload:
   - `{ "type": "redirect", "url": "..." }` — the app opens `url` **natively**
     (not in the WebView) so control passes to the customer's bank app or its
     consent tab. A WebView can't hand off to the bank app itself.
   - `{ "type": "complete", "status": "...", "bank": "...", "paymentId": "..." }`
     — the payment reached a terminal state; the app shows the result and closes
     the WebView after a short delay.
3. After authorising in the bank, the user returns to the app and the checkout
   page reports the final status.

> **Note:** treat the `complete` message as a UI hint only — always confirm the
> payment server-side before fulfilling.

## Message bridge

Both apps expose one channel from the page to native:

- **iOS** - `WKScriptMessageHandler` registered as `volleyWebview`; the page
  calls `window.webkit.messageHandlers.volleyWebview.postMessage(...)`.
- **Android** - a `@JavascriptInterface` named `VolleyWebview`; the page calls
  `window.VolleyWebview.onMessage(jsonString)`.

## Bank return handling

- **iOS** registers the `volleysdkexample` URL scheme (see `Info.plist`).
- **Android** uses a verified **App Link** back to
  `https://volley-merchant-demo.fly.dev/return`. `MainActivity` runs as
  `singleTask` so the return brings the existing activity (with its open,
  polling WebView) to the front rather than starting a new one.

## Running

### iOS
Open `ios/WebviewExample.xcodeproj` in Xcode and run on a simulator or device.
WebView inspection is enabled in DEBUG builds (`web.isInspectable = true`).

### Android
Open `android/` in Android Studio and run.

- `minSdk` 24, `targetSdk` / `compileSdk` 36
- Package: `nz.volley.webviewexample`
- WebView debugging is enabled via `chrome://inspect`.

## Configuration

The checkout URL is hard-coded in each app - swap it for your own hosted page:

- iOS: `hostedPageURL` in `ios/WebviewExample/ContentView.swift`
- Android: `HOSTED_PAGE_URL` in
  `android/app/src/main/java/nz/volley/webviewexample/MainActivity.kt`

These are example/demo projects and are not intended for production use as-is.
