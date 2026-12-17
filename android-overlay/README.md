# Scribd2Text Android floating overlay

This is a small native Android companion for the Termux capture engine. It does not access Scribd app storage or hidden viewer APIs. It only asks the local Termux bridge to capture the visible screen using the existing Shizuku-based screenshot path.

## Current workflow

1. Start the local bridge in Termux with `python -m scribd2text.web`.
2. Open the document you are authorised to reproduce in Scribd and switch to full-screen.
3. Open Scribd2Text Overlay and grant **Display over other apps**.
4. Tap the floating S2T pill, then **Calibrate next-page button**. Tap the visible next-page control. The overlay records the raw screen coordinate and asks the Termux bridge to perform that same visible UI tap.
5. Tap **Extract current document**. The service checks that the display profile still matches calibration. If resolution or orientation changes, it asks for calibration again.
6. Use **Stop capture** at any time. Outputs are written to Termux's Scribd2Text output folder.

The capture loop targets a 1.5-second start-to-start cycle. OCR is deferred until the capture loop ends so OCR does not hold up page turns. If screenshot or tap commands themselves exceed 1.5 seconds, the run records a cycle overrun. Secure-screen blanking is not bypassed.

## Build

The GitHub Actions workflow builds a debug APK and uploads it as an artifact. The app expects the Termux Flask bridge at `127.0.0.1:8765` and Shizuku/rish to be configured in Termux.
