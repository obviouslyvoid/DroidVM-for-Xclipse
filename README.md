# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) focused on Samsung Exynos devices with Xclipse GPUs running Linux KVM (`/dev/kvm`).

Supported hypervisors:

- Linux KVM (`/dev/kvm`) — primary focus on Samsung Exynos / Xclipse
- Qualcomm Gunyah (`/dev/gunyah`)
- MediaTek GenieZone (`/dev/gzvm`)

Currently tested on the **Samsung Galaxy S25 FE** (`SM-S731B`, Exynos 2400, Xclipse 940, kernel 6.1.162). Other Exynos / Xclipse devices with `/dev/kvm` are welcome — open an issue or pull request if you test on another model.

## Resources

- [Repository](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)
- [Issues](https://github.com/obviouslyvoid/DroidVM-for-Xclipse/issues)
- [Documentation](docs/architecture.md)
- [Exynos / pKVM Safety Notes](docs/safety.md)

## Features

- **Xclipse GPU acceleration (Venus + Zink)**: run stock aarch64 Linux ISOs (such as Fedora and Debian) with Vulkan (Venus) and OpenGL (Zink) over upstream guest Mesa, without custom guest `.deb` packages or patched guest kernels
- **Selectable host Vulkan driver** for both Venus 3D rendering and Vulkan GPU display copy:
  - **RADV-Xclipse** ([JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse)) — bundled and selected by default on Xclipse
  - **System Vulkan** (`/vendor/lib64/hw/vulkan.samsung.so` via `libvulkan.so`)
  - **Custom driver import** — import a `.zip` driver package or `.so` directly from the VM Graphics tab
- **Exynos pKVM static PCI BAR**: backs `virtio-gpu-pci` with a single static `memfd` and `VK_EXT_external_memory_host`, keeping `udmabuf` disabled on `sgpu` to avoid Samsung's `sgpu.ko` `udmabuf` kernel freeze
- **Side-by-side install**: uses package ID `cn.classfun.droidvm.xclipse` so it installs alongside upstream DroidVM without conflicts
- **Multiple VM backend support**: [crosvm](https://crosvm.dev/) and [QEMU](https://www.qemu.org/)
- **UEFI boot** for Linux or Windows
- Built-in **Native Display**, **VNC**, and **WebRTC** graphical access
- **External display casting**: cast VM display to an external screen (USB Type-C, Miracast, etc.) via Android Presentation API, with the phone acting as a touchpad controller
- **Terminal console** with full ANSI/xterm emulation (via [Termux terminal libraries](https://github.com/termux/termux-app))
- Create and edit disk images in multiple formats: **raw**, **qcow2**, and more
- Disk operations: **resize**, **convert**, **clone**, **optimize**, and **delete**
- **Disk/CD-ROM download** and **LXC image import** support
- **Virtual bridge networks** with NAT, DHCP, STP, and IPv4/IPv6 support
- **Shared directories** between host and guest via VirtFS (9p)

## Requirements

- **Android 13** (API 33) or newer
- **Root access** (KernelSU, Magisk, APatch, or similar)
- A supported ARM64 device with hardware virtualization enabled by firmware and kernel:
  - Samsung: **Exynos** SoC with an **Xclipse** (`sgpu`) GPU and `/dev/kvm` available (tested on Exynos 2400 / Xclipse 940)
  - Qualcomm: **Snapdragon 8 Gen 3** (SM8650) or newer SoC with Gunyah enabled
  - MediaTek: **Dimensity 9000** or newer SoC with GenieZone enabled
  - Other ARM64 devices: booted with EL2 and Linux KVM enabled
- An available virtualization device node: `/dev/kvm`, `/dev/gunyah`, or `/dev/gzvm`

## Related Repositories

- [DroidVM-Daemon](https://github.com/obviouslyvoid/DroidVM-Daemon) (`daemon/` submodule)
- [DroidVM-WebUI](https://github.com/obviouslyvoid/DroidVM-WebUI) (`webui/` submodule)
- [DroidVM-Prebuilts](https://github.com/obviouslyvoid/DroidVM-Prebuilts) (`app/src/main/assets/prebuilts/` submodule)
- [crosvm](https://github.com/obviouslyvoid/crosvm) & [virglrenderer](https://github.com/obviouslyvoid/virglrenderer) (built via [crosvm-minimal-manifest](https://github.com/obviouslyvoid/crosvm-minimal-manifest))

## Building

### Prerequisites

- [Android Studio](https://developer.android.com/studio), or the Android SDK command-line tools, with:
  - SDK Platform 37
  - SDK Build-Tools 34.0.0: its `aidl` generates droidvmd's Binder and audio services, and no other version can stand in. The Android Gradle Plugin installs only its own default Build-Tools, so install this one with the SDK Manager (`sdkmanager "build-tools;34.0.0"`).
  - NDK and CMake 3.22.1 (the Android Gradle Plugin can install both on demand)
- JDK 17 or newer (CI uses JDK 21)
- [Node.js](https://nodejs.org/) 24 with npm 10 or newer, to build the WebUI that the APK embeds. The build runs `npm ci --engine-strict`, which rejects every other Node major version; `webui/.node-version` names the expected one.
- Python 3.9 or newer, to download and verify the pinned libwebsockets source

Gradle runs `node`, `npm` and `python3` (`npm.cmd` and `python` on Windows) from `PATH`. To use others, set the Gradle properties `webuiNode`, `webuiNpm` and `webuiPython`, for example `-PwebuiNode=/opt/node-24/bin/node`. The first build needs network access for the npm packages and the libwebsockets source.

The JVM unit tests need none of the native or WebUI tools:

```bash
./gradlew :app:testDebugUnitTest
```

### Steps

```bash
git clone https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git
cd DroidVM-for-Xclipse
git submodule update --init --recursive
./gradlew assembleDebug
```

The built APK will be located at `app/build/outputs/apk/debug/`. For rebuilding `crosvm` and `libvirglrenderer.so`, see [docs/build-guide.md](docs/build-guide.md).

## License

This project is licensed under the **GNU General Public License v3.0**. See [LICENSE.txt](LICENSE.txt) for details.
