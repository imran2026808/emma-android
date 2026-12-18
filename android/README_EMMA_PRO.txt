Emma Pro Android Project (Video-Style Voice Hub + ML Kit Vision + Gemini API)
==============================================================================

What is inside this package:
1. Video-style Dark & Gold Voice Hub with animated circular Voice Orb, Trial/Pro banner, mode chips (Music, Study, Journal, Phone Actions), Today & Mood cards, and Bottom + Side Drawer navigation.
2. Offline Visual Scan powered by Google ML Kit (Text OCR + QR/Barcode scanning).
3. Smart Chat with Listen (TTS), Copy, Save to Memories, and Share actions.
4. Workspaces (Marketing, Documents, Website/Coding).
5. Full Settings & Onboarding: 5 languages (English, Urdu, Hindi, Spanish, Filipino), custom Assistant/User names, Google AI Studio Gemini API Key setup, License Key activation, and 11 ElevenLabs voice cue hooks.

Before building your APK:
- Place your 11 generated voice files in:
  android/app/src/main/res/raw/
  named: line_01.mp3 through line_11.mp3
- Place your Emma logo icon in:
  android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png (and ic_launcher_round.png)

Build steps:
1. Open the 'android' folder in Android Studio (or push to GitHub with Gradle build).
2. Let Gradle sync the ML Kit, CameraX, OkHttp, Gson, and Material libraries.
3. Click Build -> Build Bundle(s) / APK(s) -> Build APK(s).
4. Rename the built APK to 'emma-assistant.apk' and place it in your website folder next to 'index.html' and 'logo.png'.
