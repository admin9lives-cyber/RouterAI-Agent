# RouterAI-Agent 0.5.0

Android app prototype with an **Offline First** architecture direction.

## Available in this build
- Local default-gateway discovery and checks of common router web-management ports.
- Vendor-neutral compatibility model: the app identifies available management interfaces and reports only capabilities actually detected.
- Architecture designed for protocol- and firmware-specific adapters rather than a hard-coded router brand.
- Local network-state display, including Wi-Fi connected without validated internet.
- Built-in rule-based diagnostic proposals for Wi-Fi, WAN, DNS, MTU, IPTV/multicast, SIP/VoIP, QUIC/HTTP3 and latency/loss. These rules run on-device and do not require internet.
- Optional cloud AI providers (Gemini, Groq, OpenRouter, Mistral and Cloudflare Workers AI). Cloud requests require internet and provider credentials.
- API keys encrypted with AES-GCM using Android Keystore.

## Important limitations
This is still an early prototype. AutoFix is diagnostic and read-only: it does not yet write router configuration. Automatic router identification beyond basic network discovery, authenticated configuration reading, protocol adapters for SSH/SNMP/UPnP/REST/NETCONF/TR-069, Wi-Fi SSID/password changes, multi-band detection/configuration, IPTV/SIP configuration, configuration backup and rollback are not yet implemented. The compatibility model is vendor-neutral, but it does not yet provide universal write access. Each adapter must verify the exact firmware/API and supported operations before exposing configuration controls. The app must not claim to have applied changes that it has only recommended.

Offline mode means local app functions continue to work when the phone remains connected to the router's Wi-Fi/LAN. Cloud AI and online documentation are unavailable without internet. Device/router APIs and Android permissions may limit what can be detected.

## Build
Codemagic workflow: `android-debug` (macOS M2 build instance, Java 17, Gradle 8.13). Artifact: `app/build/outputs/apk/debug/app-debug.apk`.
