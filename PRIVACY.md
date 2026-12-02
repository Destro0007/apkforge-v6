# APKForge — Privacy Policy (draft)

_Last updated: [DATE]. Contact: [YOUR CONTACT EMAIL]. Review this draft and fill in the brackets before publishing it at a public URL._

APKForge runs on your device. We (the developer) operate **no servers** and receive **no data** from the app. There are no analytics, advertising or crash-reporting libraries in the app.

## What stays on your device
- Your projects, source files, build history and downloaded APKs.
- Your GitHub token and AI provider keys (OpenRouter, Gemini, Groq). These are stored encrypted using the Android Keystore and are excluded from Android cloud backup and device transfer.

## What the app sends, and to whom — only when you use the feature
| Feature | Data sent | Recipient |
|---|---|---|
| AI app generation, fixing, explaining | Your prompt and the project files needed for the request | The AI provider you chose (OpenRouter, Google Gemini or Groq), under your own API key and their privacy terms |
| Cloud build | Your project source files; your GitHub token for authentication | GitHub (api.github.com), into a repository in your own account. Builds run on GitHub Actions |
| Voice input (optional) | Audio from the microphone | Android's built-in speech recognizer, handled by your device's speech service (typically Google). APKForge never receives the audio |

Do not put secrets or personal data into prompts or project files: they are sent to the services above.

## Permissions
- **Internet** — AI and GitHub requests.
- **Microphone** — optional voice input, asked at the time you use it.
- **Notifications** — alert when a build finishes.
- **Install packages** — lets you install APKs you built.

## Your control
Delete a project or the app's data at any time from the app or Android settings; uninstalling removes everything stored on the device. Revoke the GitHub token at github.com/settings/tokens and AI keys at each provider. Content already sent to GitHub or an AI provider is governed by that provider and must be removed there.

## Children
APKForge is not directed at children under 13.

## Changes
Updates to this policy will be posted at the same URL with a new date.
