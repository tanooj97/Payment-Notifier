# Payment Notifier — Fabric 26.2

**Made by Tanooj** — client-side payment notifications for Minecraft Java 26.2 (Donut SMP message format).

## What it does

- Detects incoming server lines such as `IRONMAN8964 paid you $ 25M`.
- Ignores lines such as `IRONMAN8964 was paid $ 18 by 709_GGATR0LL_COM` and unrelated server messages.
- Adds a local timestamped chat-history line for every detected incoming payment, including payments below the popup minimum. Timestamps are **not** shown in the HUD popup.
- Popup minimum is **25M inclusive**. Payments below 25M are recorded in chat but do not create a popup.
- Categorizes qualifying payments using the requested amount steps:
  - `Blackjack`: 101M, 201M, ... 901M; and 1.1B, 2.1B, ... 5.1B.
  - `Arrow`: 52M, 62M, ... 92M; 102M, 202M, ... 902M; and 1.2B, 2.2B, ... 5.2B.
  - `Paper`: all other payments at or above 25M.
- Displays shortened amounts (`1M`, `200M`, `1.1B`).
- Displays up to five compact, transparent notifications at the upper-left, matching the supplied reference GIF: 28px player head, white username, green amount/category, no panel or background.
- Newest notification is at the top. A sixth incoming qualifying payment removes the oldest visible entry.
- Notifications remain visible for 6.5 seconds.
- Uses the sender's live Minecraft skin head when the sender is in the current player list; otherwise displays a small pixel-art fallback face.
- Mod metadata includes the name `Payment Notifier`, author `Tanooj`, and the supplied neon-green icon.

## Build requirements

- Minecraft Java 26.2
- Java 25
- Fabric Loader 0.19.5
- Fabric API 0.161.2+26.2
- Fabric Loom 1.18.2
- Gradle 9.7.1

## Build a JAR on Windows

1. Install a JDK 25 (not Java 21).
2. Install Gradle 9.7.1, or use the GitHub Actions workflow included in `.github/workflows/build.yml`.
3. Open PowerShell in this project folder.
4. Run:

   ```powershell
   gradle build
   ```

5. The mod JAR will be created in `build\libs\payment-notifier-1.0.0.jar`.

## Easiest build: GitHub Actions

1. Create a repository at https://github.com/new.
2. Extract this ZIP on your PC.
3. Upload the **contents** of the `payment-notifier` folder to the repository root. Make sure the hidden `.github` folder is included.
4. Open the repository's **Actions** tab.
5. Select **Build Payment Notifier** and click **Run workflow**.
6. When the run finishes successfully, open it and download the artifact named `Payment-Notifier-Minecraft-26.2`.
7. Extract the downloaded artifact. Put `payment-notifier-1.0.0.jar` in your Minecraft instance's `mods` folder.
8. Make sure that instance is running Minecraft 26.2 with Fabric Loader and Fabric API 0.161.2+26.2 installed.

## Testing note

This project has been prepared for the 26.2 Fabric toolchain, but it has **not been compiled or tested in a live Donut SMP session in this environment**. The first GitHub Actions build is the compilation check. After installing, test with an actual incoming payment. If Donut SMP changes its chat wording, the message parser may need updating.
