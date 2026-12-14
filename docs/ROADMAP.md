# PMEX roadmap

## 0.3.1 — functional text MVP
- [x] Kotlin protocol module, pinned source revision and MIT license notice.
- [x] Disable protocol debug logging by default.
- [x] Use stable encrypted install ID and actual Android device metadata.
- [x] Phone/code auth flow, account registration and password challenge path.
- [x] Load chat list.
- [x] Load message history.
- [x] Send text and handle incoming message pushes.
- [x] AES-GCM session storage and encrypted account metadata.
- [x] No persistent plaintext conversation cache.
- [x] Screenshot protection, backup disabled, minimal manifest.
- [x] CI runs tests, lint, APK metadata and signature checks.
- [x] CI publishes the raw APK and checksum to GitHub Releases.
- [ ] Verify login and messaging against a real test account.
- [ ] Test Android Keystore on API 26+ devices.
- [ ] Independent security and APK review.

## 0.3.2 — auth/UI correction
- [x] Correct SMS request and code-verification opcodes for the documented WebSocket flow.
- [x] Parse LOGIN and REGISTER token branches.
- [x] Add registration fields required by the current protocol documentation.
- [x] Add MAX-like navigation, blue system theme and protection card in Settings.
- [ ] Verify actual SMS delivery and first account registration on a physical Android device; CAPTCHA may still be required by the server.

## 0.3.3 — interactive CAPTCHA
- [x] Request CAPTCHA session after MAX rejects AUTH_REQUEST.
- [x] Render official VK ID CAPTCHA widget and return the user-completed token.
- [x] Retry AUTH_REQUEST with captchaToken; do not persist or log CAPTCHA tokens.
- [ ] Verify CAPTCHA completion and SMS delivery on a physical Android device.

## Next
- [ ] Reactions and read receipts.
- [ ] Encrypted local cache with key rotation and explicit expiry settings.
- [ ] Media upload/download with encrypted temporary storage.
- [ ] Push notification research; no push token or Firebase integration until server-side flow is verified.
- [ ] Pagination, search, group details and profile.
- [ ] App startup, reconnect and lifecycle tests.
