# APKForge v2

> Build Android apps from your Android phone — no PC required.

APKForge v2 is a fully native Android application that lets you write, generate, and build Android apps entirely from your phone. It combines an AI code assistant, a multi-file code editor, GitHub integration, and cloud APK compilation into one seamless workflow.

## Features

| Feature | Description |
|---|---|
| **AI App Generator** | Describe an app in plain English → get complete Kotlin source files |
| **Multi-File Editor** | File tree, monospace editor, paste multi-file AI output |
| **AI Coding Assistant** | Fix build errors, review code, refactor — with your actual project files |
| **Multiple AI Providers** | OpenRouter (free models), Gemini, Groq — live model lists |
| **GitHub OAuth** | Device Flow authentication — no client secret or PAT required |
| **Cloud APK Builder** | Builds via GitHub Actions — debug and release APKs |
| **Build Logs** | Full console output, error extraction, AI auto-fix on failure |
| **APK Manager** | Download, install, verify signature (cryptographic), share, delete |
| **Templates** | 12 starter app templates across categories |
| **Backup & Restore** | Auto-backup before every AI change, restore any version |

## Setup

### 1. Connect GitHub

Go to **Settings → GitHub** and choose one of:

- **OAuth (Recommended):** Create a free GitHub OAuth App at `github.com/settings/developers`. Use `urn:ietf:wg:oauth:2.0:oob` as the callback URL. Enter your Client ID in APKForge — no Client Secret needed. Device Flow handles the rest.
- **Personal Token:** Generate a PAT at `github.com/settings/tokens` with `repo` and `workflow` scopes.

### 2. Configure AI

Go to **Settings → AI Provider** and pick:

- **OpenRouter** — Free models available. Get an API key at `openrouter.ai`
- **Gemini** — Free quota at `aistudio.google.com`
- **Groq** — Free quota at `console.groq.com`

### 3. Build an App

1. Create a project (Projects tab → +)
2. Open **AI Studio** and use **Generate** mode — describe your app
3. Apply the generated files to your project
4. Open **Build** and tap **Build APK**
5. GitHub Actions compiles it in the cloud; APKForge downloads and shows the Install button

## Architecture

```
app/
└── src/main/java/com/apkforge/v2/
    ├── data/
    │   ├── db/           Room database (AppDatabase, DAOs)
    │   ├── model/        Entities (Project, SourceFile, Build, ApkRecord, …)
    │   └── repository/   ProjectRepository, PreferencesRepository, SecureStore
    ├── domain/
    │   ├── ai/           AI providers (OpenRouter, Gemini, Groq) + prompts
    │   ├── build/        ProjectAssembler, ApkVerifier, LogParser
    │   └── github/       GitHubAuth (Device Flow), GitHubClient (REST API)
    └── ui/
        ├── home/         Dashboard
        ├── projects/     Project list + management
        ├── editor/       Multi-file code editor
        ├── aistudio/     AI chat / generate / review
        ├── buildconsole/ Build pipeline + logs
        ├── apkmanager/   APK list + install + verify
        ├── templates/    Starter templates
        └── settings/     GitHub + AI + build config
```

**Tech stack:** Kotlin · Jetpack Compose · Material 3 · Room · DataStore · OkHttp · Android Keystore · GitHub Actions

## Security

- API keys and GitHub tokens are encrypted with AES-256-GCM via Android Keystore
- Keys are **never** logged or stored in plain text
- Network calls use HTTPS only (see `network_security_config.xml`)
- APK signature verification uses Android's own `PackageManager` — no shell commands

## Building APKForge Itself

```bash
./gradlew assembleDebug
```

Requires Android SDK, JDK 17. The GitHub Actions workflow (`.github/workflows/build.yml`) handles CI automatically.

---

*APKForge v2 — Built for builders on the go.*
