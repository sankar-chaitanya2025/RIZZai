# ⚡ RizzAI

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![API](https://img.shields.io/badge/API-26%2B-brightgreen)
![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Model](https://img.shields.io/badge/AI-Grok%203%20Mini-000000?logo=x&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)

> *Because "hey" is not a personality.*

An Android app that reads your chat screen, sends it to an AI, and gives you 3 actually-good replies — while you panic in real time.

---

## What This Thing Does

1. You're texting someone. She replies. Your brain stops working.
2. You tap the floating ⚡ button on your screen.
3. App silently screenshots your chat (she doesn't know, relax).
4. Grok AI reads it and gives you **3 replies**:
   - **[Playful]** — for when you want to be fun
   - **[Direct]** — for when you grew a spine
   - **[Chill]** — for when you're pretending to not care
5. You copy one. You paste it. You look like you have rizz.
6. She replies again. Repeat.

You're welcome.

---

## Tech Stack (for the nerds who will never use this)

| Thing | What it does |
|-------|-------------|
| Kotlin | The app is written in it |
| ML Kit OCR | Reads text off your screen on-device |
| Grok API (xAI) | The actual brain |
| Room Database | Remembers who you're talking to |
| EncryptedSharedPreferences | Hides your API key like your browser history |
| MediaProjection API | Takes the screenshot |
| Material Design 3 | Makes it look expensive |

---

## Setup (It's Not That Hard)

### Prerequisites
- Android Studio (free, just download it)
- An Android phone or emulator (API 26+)
- A Grok API key → get one free at [console.x.ai](https://console.x.ai)
- Someone to text (you're on your own for this one)

### Steps

```bash
# 1. Clone it
git clone https://github.com/sankar-chaitanya2025/RIZZai.git

# 2. Open in Android Studio
# File → Open → select the 'RIZZai' folder

# 3. Let Gradle sync (it downloads stuff, just wait)

# 4. Hit the green ▶ Run button

# 5. On first launch, grant overlay permission + paste your Grok API key
```

That's it. The app is now on your phone.

### First Time Use

1. Open any chat app (Instagram, WhatsApp, Tinder, whatever)
2. See the **floating ⚡ button** on the right side of your screen
3. Tap it when you need help
4. Pick a reply, copy it, paste it, send it
5. Act natural

---

## Permissions (Don't Freak Out)

| Permission | Why |
|-----------|-----|
| `SYSTEM_ALERT_WINDOW` | To show the floating button over other apps |
| `FOREGROUND_SERVICE` | To keep the button alive when you switch apps |
| `MEDIA_PROJECTION` | To take the screenshot (only when you tap) |
| `INTERNET` | To call the Grok API |

Nothing is stored on any server. Your conversations stay on your phone. We don't want to read your texts either.

---

## Project Structure

```
app/src/main/java/com/rizzai/app/
├── MainActivity.kt          # Home screen, permission handling
├── OnboardingActivity.kt    # 4-screen setup flow
├── OverlayService.kt        # The floating ⚡ button magic
├── FlowCoordinator.kt       # Orchestrates everything
├── OcrProcessor.kt          # ML Kit OCR
├── ChatParser.kt            # Figures out who said what
├── EdgeCaseHandler.kt       # Handles weird situations
├── PromptBuilder.kt         # Builds the AI prompt
├── GrokApiClient.kt         # Calls the Grok API
├── SuggestionsBottomSheet.kt # Shows the 3 replies
├── ProfileBottomSheet.kt    # Who are you talking to?
├── ManualPasteBottomSheet.kt # OCR failed? Paste manually
├── ProfileManagerActivity.kt # Manage your conversations
├── SettingsActivity.kt      # API key, style, etc.
└── db/                      # Room database layer
```

---

## Disclaimer

This app exists for entertainment and learning purposes. Actual rizz requires confidence, not an app. But until you find yours, here's a shortcut.

Built with Grok AI by xAI. Not affiliated with xAI in any way.

---

## License

MIT. Do whatever you want with it. Just don't blame me if she still doesn't text back.

---

*Made by someone who definitely needed this app.*
