# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) for Samsung Exynos devices with Xclipse GPUs running Linux KVM (`/dev/kvm`).

Tested on the Samsung Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel 6.1.162). Other Exynos / Xclipse devices with `/dev/kvm` are untested.

## Resources

- [Repository](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)
- [Issues](https://github.com/obviouslyvoid/DroidVM-for-Xclipse/issues)
- [Architecture](docs/architecture.md)
- [Hardware Reference (Exynos 2400 / Xclipse 940)](docs/hardware-exynos2400.md)
- [Exynos / pKVM Safety Notes](docs/safety.md)
- [Build Guide](docs/build-guide.md)

## Scope

Targets aarch64 Linux guests (such as stock Fedora and Debian ISOs) on `/dev/kvm` with `crosvm`:

- UEFI boot for aarch64 Linux guests
- Xclipse 3D acceleration (Venus + Zink): `virglrenderer` Venus (Vulkan) and upstream guest Mesa Zink (OpenGL over Vulkan), using a static `virtio-gpu-pci` BAR `memfd` and `VK_EXT_external_memory_host` without custom guest kernels or custom guest Mesa packages
- Selectable host Vulkan driver (used for both Venus rendering and Vulkan GPU display copy):
  - RADV-Xclipse ([JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse)) — bundled and default on Xclipse
  - System Vulkan (`/vendor/lib64/hw/vulkan.samsung.so` via `libvulkan.so`)
  - Custom driver — import a `.zip` driver package or `.so` per VM
- Exynos `sgpu` / pKVM safety guards: enforces `udmabuf=false` and `VKR_DISABLE_UDMABUF=1` (avoiding Samsung's `sgpu.ko` `udmabuf` kernel freeze) and uses `SIGTERM` instead of `SIGKILL` for VM teardown
- Side-by-side install: package ID `cn.classfun.droidvm.xclipse` installs alongside upstream DroidVM
- Core VM management inherited from DroidVM: Native Display, VNC, ANSI/xterm serial console, `raw`/`qcow2` disk management, ISO boot, virtual networking, and embedded WebUI

Not yet tested or supported on Xclipse:

- Crosvm sandbox (minijail/seccomp policies for `sgpu` are not wired yet — keep Sandbox disabled)
- Direct KMS scanout on `exynos-drm` (`/dev/dri/card1`)
- Windows guests, QEMU backend, and virtio-media / VPU (inherited from upstream DroidVM, untested on Xclipse)

## Requirements

- Android 13 (API 33) or newer
- Root access — via KernelSU, Magisk, or APatch on devices with an unlocked bootloader, or kernel-exploit root such as [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy) on locked-bootloader Samsung devices shipping with One UI 8.0+ (verified boot state `GREEN`)
- Samsung Exynos device with an Xclipse (`sgpu`) GPU and working `/dev/kvm`

## Related Repositories

- [DroidVM-Daemon](https://github.com/obviouslyvoid/DroidVM-Daemon) (`daemon/` submodule)
- [DroidVM-WebUI](https://github.com/obviouslyvoid/DroidVM-WebUI) (`webui/` submodule)
- [DroidVM-Prebuilts](https://github.com/obviouslyvoid/DroidVM-Prebuilts) (`app/src/main/assets/prebuilts/` submodule)
- [crosvm](https://github.com/obviouslyvoid/crosvm) and [virglrenderer](https://github.com/obviouslyvoid/virglrenderer) (built via [crosvm-minimal-manifest](https://github.com/obviouslyvoid/crosvm-minimal-manifest))

## Building

### Prerequisites

- Android SDK with:
  - SDK Platform 37 (`platforms;android-37`)
  - SDK Build-Tools 34.0.0 (`build-tools;34.0.0`): its `aidl` generates `droidvmd`'s Binder and audio services, and no other version can stand in
  - NDK and CMake 3.22.1
- JDK 17 or newer (JDK 21 recommended)
- [Node.js](https://nodejs.org/) 24 with npm 10 or newer (`webui/` runs `npm ci --engine-strict`)
- Python 3.9 or newer (for fetching the pinned `libwebsockets` source)

Gradle runs `node`, `npm`, and `python3` from `PATH`. To override them, pass `-PwebuiNode=...` and `-PwebuiNpm=...`.

### Steps

```bash
git clone --recursive https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git
cd DroidVM-for-Xclipse
./gradlew assembleDebug
```

The built APK is written to `app/build/outputs/apk/debug/`. To rebuild `crosvm` and `libvirglrenderer.so`, see [docs/build-guide.md](docs/build-guide.md).

## License

This project is licensed under the GNU General Public License v3.0. See [LICENSE.txt](LICENSE.txt) for details.
