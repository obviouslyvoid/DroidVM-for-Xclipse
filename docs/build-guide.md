# Build Guide

## Prerequisites

### For `crosvm` + `libvirglrenderer.so` (Soong)
- **Disk space:** about 60 GB free (96-project shallow `--depth 1` sync + `crosvm_device_only` build outputs)
- **RAM:** >= 16 GB RAM (or a disk swapfile — initial `soong_build` ninja generation peaks around ~14 GB; subsequent incremental builds use ~2–3 GB)
- **Tools:** `git`, `python3`, `cargo` + `rustup` (`aarch64-unknown-none-softfloat` target for `droidvm-shim`), Google's `repo` launcher, `make`, `unzip`, `zip`, `xz`, `curl`

### For the Android APK (`DroidVM-for-Xclipse` + `daemon` + `webui`)
- Android SDK with:
  - `platforms;android-37`
  - `build-tools;34.0.0` (its `aidl` generates the daemon's Binder and audio services; no other version works)
  - NDK (e.g. `28.2.13676358`) and CMake `3.22.1`
- JDK 17+ (JDK 21 recommended)
- Node.js 24 with npm 10+ (`webui/` runs `npm ci --engine-strict`)
- Python 3.9+ (fetches the pinned `libwebsockets` source)

Gradle runs `node`, `npm` and `python3` from `PATH`.

## 1. Build `crosvm` and `libvirglrenderer.so`

```bash
mkdir -p crosvm-build && cd crosvm-build
repo init -u https://github.com/obviouslyvoid/crosvm-minimal-manifest.git -b droidvm -m crosvm-minimal.xml --depth 1 --no-repo-verify
repo sync -c -j8 --no-tags --no-clone-bundle

# Build droidvm-shim (embedded via include_bytes! in crosvm)
rustup target add aarch64-unknown-none-softfloat
(cd external/crosvm/droidvm-shim && cargo build --release --target aarch64-unknown-none-softfloat)
OBJCOPY=$(ls prebuilts/clang/host/linux-x86/clang-*/bin/llvm-objcopy | head -1)
"$OBJCOPY" -O binary \
  external/crosvm/droidvm-shim/target/aarch64-unknown-none-softfloat/release/droidvm-shim \
  external/crosvm/hypervisor/src/gunyah/shim.bin

# The manifest's boringssl does not let libdatachannel depend on libcrypto_static yet.
# In external/boringssl/Android.bp, add "//external/crosvm/third_party/libdatachannel" to libcrypto_static visibility
# and "com.android.virt" to its apex_available list.

source build/envsetup.sh
lunch aosp_arm64 trunk_staging eng
ALLOW_MISSING_DEPENDENCIES=true TARGET_BUILD_UNBUNDLED=true m crosvm_device_only -j4
```

Outputs:
- `out/soong/.intermediates/external/crosvm/crosvm_device_only/crosvm_device_only_bin/android_arm64_armv8-a/crosvm`
- `out/soong/.intermediates/external/virglrenderer/libvirglrenderer/android_arm64_armv8-a_shared/libvirglrenderer.so`

## 2. Build the Android APK

```bash
git clone --recursive https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git
cd DroidVM-for-Xclipse
./gradlew assembleDebug
```

To specify custom Node 24 paths:

```bash
./gradlew assembleDebug -PwebuiNode=/path/to/node24/bin/node -PwebuiNpm=/path/to/node24/bin/npm
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 3. Release

1. Raise `droidvm.versionName` and `droidvm.versionCode` in `gradle.properties`. Android refuses an update whose version code is lower than the installed one.
2. Push a tag equal to `droidvm.versionName` (for example `0.1.0`). A leading `v` is allowed. The `Release` workflow builds and publishes the APK, and fails if the tag and the version differ. It signs the APK with the release key from the repository secrets; without them it publishes a debug APK.
