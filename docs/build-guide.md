# Build Guide

## Host Prerequisites

### For `crosvm` + `virglrenderer` (96-project shallow Soong tree)
- ~30 GB free disk space (shallow `--depth 1` sync + `crosvm_device_only` outputs)
- `git`, `python3`, and Google's `repo` launcher (`~/.local/bin/repo`)
- Standard Linux build tools (`make`, `unzip`, `zip`, `xz`, `curl`)

### For `DroidVM` APK (`DroidVM` + `DroidVM-Daemon` + `DroidVM-WebUI`)
- **Android SDK** with:
  - `platforms;android-37`
  - `build-tools;34.0.0` (required specifically for `aidl` used by `droidvmd`)
  - NDK (e.g. `28.2.13676358`) and CMake `3.22.1`
- **JDK 17+** (JDK 21 recommended)
- **Node.js 24** with npm 10+ (`DroidVM-WebUI` enforces `npm ci --engine-strict`)
- **Python 3.9+** (for fetching pinned `libwebsockets` source during Gradle build)

## Workspace Setup

```bash
cd /data-fedora/droidvm-for-xclipse

# 1. Clone DroidVM app (with daemon, webui, prebuilts submodules)
git clone --recursive https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git

# 2. Sync the 96-project shallow Soong tree for crosvm + virglrenderer
mkdir -p crosvm-build && cd crosvm-build
repo init -u https://github.com/obviouslyvoid/crosvm-minimal-manifest.git -b droidvm -m crosvm-minimal.xml --depth 1
repo sync -c -j8
cd ..

# Convenience symlinks at workspace root
ln -sfn crosvm-build/external/crosvm crosvm
ln -sfn crosvm-build/external/virglrenderer virglrenderer
```

## Building `crosvm` + `libvirglrenderer.so`

```bash
cd /data-fedora/droidvm-for-xclipse/crosvm-build
source build/envsetup.sh
lunch aosp_arm64 trunk_staging eng
ALLOW_MISSING_DEPENDENCIES=true TARGET_BUILD_UNBUNDLED=true m crosvm_device_only -j$(nproc)
```

## Building the `DroidVM` APK

```bash
cd /data-fedora/droidvm-for-xclipse/DroidVM
./gradlew assembleDebug
# APK output: app/build/outputs/apk/debug/
```
