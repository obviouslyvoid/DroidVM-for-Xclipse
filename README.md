# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) focused on first-class **Linux VM** support on **Samsung Exynos / Xclipse GPUs** with **Linux KVM (`/dev/kvm`)**.

> **Tested Hardware:** Samsung Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162`, pKVM).
> Other Exynos / Xclipse devices with `/dev/kvm` are welcome — issues and pull requests with device probes, logs, or patches are appreciated.

## What This Fork Adds

- **Xclipse GPU acceleration (Venus + Zink):** Runs untouched aarch64 Linux ISOs (such as Fedora Linux 45 aarch64 and Debian Testing aarch64) with Vulkan (**Venus**) and OpenGL (**Zink**) via stock upstream guest Mesa — no custom guest `.deb` packages required.
- **Safe Exynos / pKVM memory model:** Uses a static page-backed `venus_host` pool imported via `VK_EXT_external_memory_host` (`AMDGPU_GEM_USERPTR`) and enforces `udmabuf=false` for `sgpu` (avoiding the Samsung `sgpu.ko` `dma_buf->ops->get_flags` kCFI kernel freeze).
- **Selectable host Vulkan driver** (used for both Venus 3D rendering and GPU display copy/blit):
  - **RADV-Xclipse** ([JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse)) — bundled and default on Xclipse
  - **System Vulkan** (`/vendor/lib64/hw/vulkan.samsung.so` via `libvulkan.so`)
  - **Custom driver import** — import a `.zip` driver package or raw `.so` in the UI
- **Phase 2 targets:** Working crosvm minijail/seccomp sandbox on Exynos (`sgpu` ioctls) and Direct KMS scanout on `exynos-drm` (`/dev/dri/card1`) with isolated `udmabuf` zero-copy.

## Documentation & Related Repositories

Full architecture, hardware facts, safety rules, and Soong build instructions live in the companion meta-repository:
- **[obviouslyvoid/DroidVM-for-Xclipse](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)**

Core forked components:
- [obviouslyvoid/DroidVM-Daemon](https://github.com/obviouslyvoid/DroidVM-Daemon) (submodule `daemon/`)
- [obviouslyvoid/DroidVM-WebUI](https://github.com/obviouslyvoid/DroidVM-WebUI) (submodule `webui/`)
- [obviouslyvoid/DroidVM-Prebuilts](https://github.com/obviouslyvoid/DroidVM-Prebuilts) (submodule `app/src/main/assets/prebuilts/`)
- [obviouslyvoid/crosvm](https://github.com/obviouslyvoid/crosvm) & [obviouslyvoid/virglrenderer](https://github.com/obviouslyvoid/virglrenderer) (built via [obviouslyvoid/crosvm-minimal-manifest](https://github.com/obviouslyvoid/crosvm-minimal-manifest))

## Requirements

- **Android 13** (API 33) or newer
- **Root access** (KernelSU, Magisk, APatch, or similar)
- **Exynos / Xclipse device** with `/dev/kvm` available (or any upstream DroidVM-supported Gunyah / GenieZone / KVM device)

## Building the APK

### Prerequisites

- Android SDK with:
  - SDK Platform 37 (`platforms;android-37`)
  - SDK Build-Tools 34.0.0 (`build-tools;34.0.0` — specifically required for `aidl`)
  - NDK and CMake 3.22.1
- JDK 17 or newer (JDK 21 recommended)
- Node.js 24 with npm 10+ (for `webui/`, which runs `npm ci --engine-strict`)
- Python 3.9+

### Steps

```bash
git clone --recursive https://github.com/obviouslyvoid/DroidVM.git
cd DroidVM
./gradlew assembleDebug
```

To pass custom tool paths:

```bash
./gradlew assembleDebug -PwebuiNode=/path/to/node24/bin/node -PwebuiNpm=/path/to/node24/bin/npm
```

## License

Licensed under the **GNU General Public License v3.0**. See [LICENSE.txt](LICENSE.txt) for details.
