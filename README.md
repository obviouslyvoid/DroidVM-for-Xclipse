# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

An Android virtual machine manager forked from [DroidVM](https://github.com/Droid-VM/DroidVM) with first-class **Linux VM** support for **Samsung Exynos / Xclipse GPUs** running on **Linux KVM (`/dev/kvm`)**.

> **Tested Hardware:** Samsung Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162`, pKVM).
> Other Exynos / Xclipse devices with `/dev/kvm` are welcome — issues and pull requests with device probes, logs, or fixes are appreciated.

---

## Features

### Xclipse GPU & pKVM Support
- **Hardware-accelerated 3D on untouched Linux aarch64 ISOs:** Boot stock **Fedora Linux 45 aarch64** or **Debian Testing aarch64** ISOs with UEFI GOP, graphical desktop, Vulkan (**Venus**), and OpenGL (**Zink** over Vulkan) via stock upstream guest Mesa — no custom guest `.deb` packages or kernel modules required.
- **Static PCI BAR pKVM Venus Memory Model:**
  - Maps a single static page-backed `memfd` for the `virtio-gpu-pci` BAR once before `KVM_RUN` (avoiding pKVM `-EFAULT` on `VM_PFNMAP` and `-EPERM` on dynamic memslot removal).
  - Imports unbound `HOST_VISIBLE` allocations via `VK_EXT_external_memory_host` (`AMDGPU_GEM_USERPTR`, zero-copy) with automatic shadow-sync fallback if bound early.
  - Enforces `udmabuf=false` and `VKR_DISABLE_UDMABUF=1` on `sgpu` to prevent Samsung's `sgpu.ko` kCFI kernel freeze.
- **Selectable Host Vulkan Driver** (used for both Venus 3D rendering and Vulkan GPU display copy/blit):
  - **RADV-Xclipse** ([JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse), Vulkan 1.4) — bundled and default on Xclipse
  - **System Vulkan** (`/vendor/lib64/hw/vulkan.samsung.so` via `libvulkan.so`, Vulkan 1.3)
  - **Custom Driver Import** — import a `.zip` driver release or raw `.so` directly in the Graphics tab
- **Side-by-side install (`cn.classfun.droidvm.xclipse`):** Coexists cleanly with upstream DroidVM.
- **Safe pKVM shutdown:** Uses `crosvm stop` / `SIGTERM` rather than `SIGKILL` on Exynos pKVM devices.

### Core DroidVM Features
- **Multiple VM backends:** [crosvm](https://crosvm.dev/) and [QEMU](https://www.qemu.org/)
- **Hypervisors:** Linux KVM (`/dev/kvm`), Qualcomm Gunyah (`/dev/gunyah`), MediaTek GenieZone (`/dev/gzvm`)
- **UEFI boot** for Linux aarch64 guests
- **Display & input:** Native Android display with Vulkan GPU copy, built-in VNC & WebRTC servers, external display casting (USB-C / Miracast) with phone touchpad mode
- **Terminal console:** Full ANSI/xterm serial console (via Termux terminal libraries)
- **Storage management:** `raw` / `qcow2` creation, resize, convert, clone, optimize, CD-ROM / ISO boot, LXC image import
- **Networking & host sharing:** Virtual bridge networks (NAT, DHCP, STP, IPv4/IPv6) and VirtFS (9p) shared directories
- **Embedded WebUI** alongside the native Android UI

---

## Documentation & Related Repositories

Architecture, hardware facts, Exynos/pKVM safety rules, and full Soong build instructions live in the companion meta-repository:
- **[obviouslyvoid/DroidVM-for-Xclipse](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)**

Forked components:
- [obviouslyvoid/DroidVM-Daemon](https://github.com/obviouslyvoid/DroidVM-Daemon) (submodule `daemon/`)
- [obviouslyvoid/DroidVM-WebUI](https://github.com/obviouslyvoid/DroidVM-WebUI) (submodule `webui/`)
- [obviouslyvoid/DroidVM-Prebuilts](https://github.com/obviouslyvoid/DroidVM-Prebuilts) (submodule `app/src/main/assets/prebuilts/`)
- [obviouslyvoid/crosvm](https://github.com/obviouslyvoid/crosvm) & [obviouslyvoid/virglrenderer](https://github.com/obviouslyvoid/virglrenderer) (built via [obviouslyvoid/crosvm-minimal-manifest](https://github.com/obviouslyvoid/crosvm-minimal-manifest))

---

## Requirements

- **Android 13** (API 33) or newer
- **Root access** (KernelSU, Magisk, APatch, or similar)
- **Samsung Exynos / Xclipse device** with `/dev/kvm` available (or any upstream DroidVM-supported Gunyah / GenieZone / KVM device)

---

## Building the APK

### Prerequisites

- Android SDK with:
  - SDK Platform 37 (`platforms;android-37`)
  - SDK Build-Tools 34.0.0 (`build-tools;34.0.0` — specifically required for `aidl`)
  - NDK and CMake 3.22.1
- JDK 17 or newer (JDK 21 recommended)
- [Node.js](https://nodejs.org/) 24 with npm 10+ (for `webui/`, which runs `npm ci --engine-strict`)
- Python 3.9+

### Steps

```bash
git clone --recursive https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git
cd DroidVM
./gradlew assembleDebug
```

To pass custom Node/npm paths:

```bash
./gradlew assembleDebug -PwebuiNode=/path/to/node24/bin/node -PwebuiNpm=/path/to/node24/bin/npm
```

The built APK is output to `app/build/outputs/apk/debug/`.

---

## License

This project is licensed under the **GNU General Public License v3.0**. See [LICENSE.txt](LICENSE.txt) for details.
