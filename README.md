# VirtualMacy

Android app that creates, customizes and runs macOS virtual machines. The app
is the UI; the actual emulation is QEMU running inside Termux.

- Kotlin + Jetpack Compose UI (create/edit/start/stop VMs, 1-12 cores, RAM, disk)
- C++ JNI layer (host info and fast offset-based log tailing)
- Presets from macOS High Sierra (10.13) up to Tahoe (26), newest first (`Presets.kt`)
- Live logs: QEMU output, setup output and an in-app event log (copyable)

## How it works

1. **Prepare** runs `setup.sh` in Termux: installs `qemu-system-x86-64`, fetches the
   OpenCore boot image (OSX-KVM), downloads Apple's recovery image with `macrecovery`,
   converts it and creates a qcow2 disk.
2. **Start** generates a QEMU command (software emulation, `-accel tcg,thread=multi`)
   and runs it in Termux. Display is VNC on `127.0.0.1:<port>`.
3. **Display** opens a VNC viewer (install one, e.g. bVNC or RealVNC).

## Setup

1. Install Termux from F-Droid or GitHub releases (not Play Store).
2. In Termux:
   ```
   mkdir -p ~/.termux
   echo 'allow-external-apps=true' >> ~/.termux/termux.properties
   termux-setup-storage
   ```
   then fully restart Termux.
3. Install the VirtualMacy APK, grant "all files access", create a Mac, tap Prepare, then Start.

## Honest limits

- Android phones are ARM, macOS is x86. QEMU emulates in software, so expect it to be
  very slow. More cores help only partly. This is a "does it boot" project, not a daily driver.
- macOS 14 to 26 are experimental under emulation; Monterey and Big Sur are the safest bets.
- Recovery board IDs live in `Presets.kt`. Sonoma, Sequoia and Tahoe share a board ID, so
  Apple serves whatever its current latest is. Verify IDs against the OpenCore
  `macrecovery` README and edit if a download fails.
- macOS is downloaded by you, from Apple, on your device. Apple's license only permits macOS
  on Apple hardware; you are responsible for complying with it.

## Build

Android Studio, or `gradle :app:assembleDebug` (JDK 17, NDK, CMake 3.22.1).
GitHub Actions builds the APK on every push.

## Publish from Termux

```
pkg install git gh
gh auth login
bash publish.sh VirtualMacy
```
