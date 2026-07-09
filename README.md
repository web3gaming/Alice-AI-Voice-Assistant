# Alice — Android AI Voice Assistant

Alice is an Android voice assistant written in Kotlin. It streams your microphone
to the Google Gemini Live API over WebSocket for real-time, spoken conversation,
and can act on what you say: open/close apps, place calls, send texts and
WhatsApp messages, and navigate your phone through Android's Accessibility API.

## Features

- Real-time voice chat over Gemini Live (native audio, bidirectional streaming)
- 8 selectable voices
- Three personality modes: warm companion, professional, assistant
- Phone actions by voice: open/close apps, call, SMS, WhatsApp
- Prime contacts for quick voice-dialing
- Incoming call announcement
- Floating orb overlay, triggered by a double power-button press
- Accessibility-service-driven navigation (tap, type, scroll, back, home)

## Project layout

```
app/src/main/java/com/alice/assistant/
├── ai/          Gemini Live client, audio capture/playback, command parsing
├── model/       Data classes
├── service/     Accessibility, call monitoring, overlay, receivers
├── ui/main/     Chat screen, orb animation, adapters
├── ui/settings/ Settings screen
└── viewmodel/   Phone-action execution
```

## Building

### GitHub Actions (recommended)

Push to `main` or run the "Build Alice APK" workflow manually — it produces
signed debug and release APKs as downloadable artifacts. No secrets required;
the Gemini key is entered at runtime in the app's Settings screen.

### Locally

1. Copy `local.properties.example` to `local.properties` and optionally set `GEMINI_API_KEY`
2. `gradle wrapper --gradle-version 8.2`
3. `./gradlew assembleRelease`

## Setup on device

1. Install the APK
2. Open Settings, paste in a Gemini API key from [aistudio.google.com/app/apikey](https://aistudio.google.com/app/apikey)
3. Set your name, pick a voice and personality mode
4. Grant the permissions you actually want to use — the core voice chat only
   needs microphone access; phone-control features need Accessibility
   Service, Contacts, Call, and SMS permissions on top of that
5. Add prime contacts for quick voice-dialing if you'd like

## License

MIT — see [LICENSE](LICENSE).
