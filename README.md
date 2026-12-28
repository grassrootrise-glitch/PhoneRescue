# PhoneRescue Pro — Android recovery-engine starter

## What is included
- Root status probe: checks whether `su` is available and whether root is actually granted.
- Raw-image signature carver: reads a user-selected raw disk image sequentially and extracts candidate JPEG, PNG, PDF, ZIP and MP4 data into the app's private files area.
- No writes are made to the selected source image.
- Android Storage Access Framework is used for choosing the image.
- Honest warnings about encryption, TRIM, fragmentation and limitations.

## Compatibility
- `minSdk 28` so the app can run on a wider range of devices.
- `targetSdk 36`, `compileSdk 36`. This source is configured for Android 15 and later, including Android 15/16/17 where platform compatibility permits. Actual installation and behavior must be tested on physical devices.

## Get an installable APK without installing Android Studio

This project includes a GitHub Actions cloud build. You need a free GitHub account and internet access.

1. Download the PhoneRescue project ZIP and extract it on your computer.
2. Sign in to GitHub and create a **new empty repository** named `PhoneRescue`.
3. Upload the **contents inside** the extracted `PhoneRescue_Recovery_Engine` folder to the repository's main page. Make sure the `.github` folder is included. If GitHub's web uploader hides it, use the `Add file` → `Upload files` option and drag the `.github` folder too, or upload the project using GitHub Desktop.
4. Open the repository's **Actions** tab. If GitHub asks to enable workflows, approve it.
5. Select **Build PhoneRescue APK** and press **Run workflow** (or wait for the first push build to finish).
6. When the run shows a green check mark, open that run and find **Artifacts** near the bottom.
7. Download `PhoneRescue-debug-APK.zip` and extract it. Inside is `app-debug.apk`.
8. Transfer `app-debug.apk` to your Android phone, open it, and allow installation from that source if Android asks. Only install APKs you built from source you trust.

The cloud workflow builds a **debug APK** for testing. It is not a Play Store release and is not a production-signed release. GitHub may change its interface, so button labels can vary slightly.

## Build locally (optional)
1. Install Android Studio and JDK 17.
2. Install Android SDK Platform 36 and Build Tools using SDK Manager.
3. Open this folder in Android Studio and wait for Gradle sync.
4. Select Build → Build Bundle(s) / APK(s) → Build APK(s).
5. Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## How to use raw-image carving
1. Create a raw image of an SD card using a trusted, read-only imaging workflow on a PC. Do not write recovered files back to that card.
2. Transfer the image to the Android phone or attach the card/image using a reader.
3. In PhoneRescue, select **Carve files from a raw SD-card image**.
4. Choose the image file and wait for scanning.
5. Carved candidate files are stored under the app's private external-files directory `Android/data/com.phonerescue.app/files/PhoneRescueRecovered`.
6. Verify recovered files. Signature carving can produce false positives and incomplete files.

## Critical limitations — please read
- **Internal Android storage:** Modern Android uses file-based encryption (FBE), metadata encryption on many devices, and flash storage TRIM/discard. A raw `/data` partition image is generally encrypted and does not yield user photos/documents through simple file carving. Root does not bypass encryption by itself.
- **Rooted devices:** This starter only detects root status. It intentionally does not issue raw partition reads or write to block devices. Device-specific partition access, encryption state and safe acquisition need expert validation. A root prompt is not proof that deleted content is recoverable.
- **SD cards:** Carving may work on unencrypted, non-overwritten media images. Fragmented files, exFAT/other filesystem metadata, TRIM, encryption and controller behavior limit results. This carver is a simple contiguous-signature prototype, not a full filesystem recovery suite.
- MediaStore scan, trash inspection, contacts/SMS restoration, WhatsApp backup decryption and archive parsing are not implemented in this recovery-engine prototype.
- This app does not bypass screen locks, account protection, or app sandboxing. Only analyze devices and data you own or have permission to recover.

## Current status
This is an Android source prototype with an automated cloud build workflow. The APK has not yet been built or tested in this workspace or on physical Android 15/16/17 devices. A successful GitHub build confirms compilation, not that deleted files can be recovered. Test carefully with non-critical sample data first.
