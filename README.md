# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

> [!WARNING]
> **Work in Progress:** This fork is under active development and is not feature-complete. 3D performance is still being worked on, and Wi-Fi handoff is untested.

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) for Samsung Exynos devices with Xclipse GPUs running Linux KVM (`/dev/kvm`).

Tested on the Samsung Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162`). Other Exynos / Xclipse devices with `/dev/kvm` are untested.

## Resources

- [Repository](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)
- [Issues](https://github.com/obviouslyvoid/DroidVM-for-Xclipse/issues)
- [Architecture](docs/architecture.md)
- [Hardware Reference (Exynos 2400 / Xclipse 940)](docs/hardware-exynos2400.md)
- [Exynos / pKVM Safety Notes](docs/safety.md)
- [Build Guide](docs/build-guide.md)

## Feature Status

| Feature | Status | Notes |
|---|---|---|
| UEFI aarch64 Linux boot (`/dev/kvm`, pKVM) | Working | Boots stock aarch64 Linux ISOs (Fedora, Debian) without custom guest kernels. GDM appearance currently lags ~20–35 s after `gdm.service` starts (under investigation). |
| 3D Graphics — Vulkan (Venus + Mesa Zink) | WIP / Slow | Runs over static `virtio-gpu-pci` BAR + `VK_EXT_external_memory_host` with selectable host ICD (RADV-Xclipse, System Vulkan, Custom). Exposes `virgl2` alongside Venus for stock guest GBM. Not yet benchmarked. |
| 3D Graphics — OpenGL (`virgl2`) | WIP | Selectable in VM Graphics settings (`OpenGL` mode, `udmabuf=false`). Runs via host Android EGL/ANGLE. |
| Host Vulkan Driver Selection | Working | Bundled RADV-Xclipse (`vulkan.radeon.so`, default), System Vulkan (`libvulkan.so`), or per-VM Custom `.zip`/`.so`. |
| Native Display / VNC / WebRTC / Serial Console | Working | Inherited from upstream DroidVM; side-by-side package ID `cn.classfun.droidvm.xclipse`. |
| Direct KMS Scanout (`/dev/dri/card1`) | WIP | Atomic zero-copy scanout on `exynos-drm` with optional One UI suspend (`kms_stop_zygote`), `SOFTDOG` feeder, and Vol+/Vol- 5 s rescue combo. Requires Root mode. |
| Direct KMS Power-Button Screen Blanking | Working | A short Power press turns the panel off or on by disabling or enabling the CRTC. |
| Audio playback (`virtio-snd` / AAudio) | Working | Under `kms_stop_zygote`, mic capture is disabled (`capture=false`) because AAudio capture blocks without `system_server`. |
| Virtual Networking / Wi-Fi (`br-wifi` / handoff) | Untested | Requires attaching a `br-wifi` NIC in VM settings; the guest sees it as a wired connection. During One UI suspend, a standalone `wpa_supplicant` takes over Wi-Fi using the networks saved in `WifiConfigStore.xml`. |
| ADB / Shizuku Non-Root Mode | Partial | Merged from upstream. Root-only options (`crosvm` KVM on Xclipse and Direct KMS) are disabled when ADB/Shizuku mode is active; AVF/QEMU paths are untested on Exynos. |
| Crosvm Sandbox (minijail / seccomp) | Not Supported | Seccomp policies for `sgpu` are not wired yet — keep Sandbox disabled. |
| Windows Guests, QEMU, virtio-media / VPU | Untested | Inherited from upstream DroidVM; untested on Exynos / Xclipse. |

## Requirements

- Android 13 (API 33) or newer
- Root access — via KernelSU, Magisk, or APatch on unlocked-bootloader devices, or kernel-exploit root such as [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy) on locked-bootloader Samsung devices shipping with One UI 8.0+ (required for `/dev/kvm` and Direct KMS)
- Samsung Exynos device with an Xclipse (`sgpu`) GPU and working `/dev/kvm`

## Related Repositories

- [DroidVM-Daemon](https://github.com/obviouslyvoid/DroidVM-Daemon) (`daemon/` submodule)
- [DroidVM-WebUI](https://github.com/obviouslyvoid/DroidVM-WebUI) (`webui/` submodule)
- [DroidVM-Prebuilts](https://github.com/obviouslyvoid/DroidVM-Prebuilts) (`app/src/main/assets/prebuilts/` submodule)
- [crosvm](https://github.com/obviouslyvoid/crosvm) and [virglrenderer](https://github.com/obviouslyvoid/virglrenderer) (built via [crosvm-minimal-manifest](https://github.com/obviouslyvoid/crosvm-minimal-manifest))

## Building

Install the prerequisites listed in the [Build Guide](docs/build-guide.md#prerequisites) first.

```bash
git clone --recursive https://github.com/obviouslyvoid/DroidVM-for-Xclipse.git
cd DroidVM-for-Xclipse
./gradlew assembleDebug
```

The built APK is written to `app/build/outputs/apk/debug/`. To rebuild `crosvm` and `libvirglrenderer.so`, see [docs/build-guide.md](docs/build-guide.md).

## License

This project is licensed under the GNU General Public License v3.0. See [LICENSE.txt](LICENSE.txt) for details.
