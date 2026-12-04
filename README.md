# DirectLink P2P

Android peer-to-peer communication prototype built with Kotlin and WebRTC. No accounts, central message database, signaling server, or TURN relay are used in this prototype.

## Version 0.1.0
- Android app skeleton (min Android 8.0 / API 26).
- WebRTC peer connection.
- Out-of-band QR offer/answer exchange.
- Direct text chat over a WebRTC data channel once connected.
- GitHub Actions debug APK build.

## Pairing
1. Install the debug APK on two Android phones.
2. On phone A, tap **Create connection** and display the offer QR.
3. On phone B, scan that QR with **Scan peer QR**. Phone B creates an answer and displays its QR.
4. On phone A, scan phone B's answer QR.
5. If the network permits a direct route, the data channel opens and text can be exchanged.

## Important network limitation
QR exchange replaces online signaling; it does not solve NAT traversal. Because this build intentionally has no STUN or TURN servers, it will generally work only when the phones can reach each other directly (for example, on the same reachable LAN or when a device has a public reachable address). Many mobile networks use carrier-grade NAT, which prevents direct inbound connections. Reliable cross-network internet connectivity cannot be promised under a strict no-server requirement. STUN can help discover routes without relaying traffic; TURN would relay traffic and is deliberately excluded.

## Build
Open in Android Studio with JDK 17 and Android Gradle Plugin 8.7.3, or run `gradle assembleDebug`.
The GitHub Actions workflow builds a debug APK on pushes to `main` and on manual dispatch. Download it from the workflow run's Artifacts section.

## Not implemented yet
This is an initial engineering prototype, not a finished calling app. Voice/video calling, camera preview, file transfer, incoming-call notifications, persistent background operation, QR identity verification, and production security hardening remain future work. Do not use it for sensitive communication yet.
