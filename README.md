# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

Hardware-accelerated Linux VMs on Samsung Exynos devices with Xclipse GPUs, powered by Linux KVM (`/dev/kvm`).

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) that adds Vulkan (Venus) and OpenGL acceleration on Xclipse, plus zero-copy Direct KMS scanout to the phone's display. Boots stock aarch64 images without a custom guest kernel, and installs side by side with upstream DroidVM.

> [!WARNING]
> **Work in progress.** DroidVM needs root, can crash or restart the phone, and can cause data loss. Back up anything important first. See the [safety notes](docs/safety.md).
>
> DroidVM comes with **ABSOLUTELY NO WARRANTY**, to the extent permitted by applicable law. Use it at your own risk.

Tested on the Samsung Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162`). Other Xclipse devices with `/dev/kvm` are untested.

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
| UEFI aarch64 Linux boot (KVM on a pKVM host) | Working | Fedora 45 boots and installs from its stock ISO. Other distros are untested. Live ISOs are very slow in a VM with little RAM: install, then remove the ISO and boot from disk. |
| 3D graphics: Vulkan (Venus) | Working | OpenGL apps can run on it through Mesa Zink. Not benchmarked. See [Architecture](docs/architecture.md). |
| 3D graphics: OpenGL (`virgl2`) | Untested | Select `OpenGL` in the VM's graphics settings. Rendered by virglrenderer on Android's EGL/OpenGL ES driver. |
| Host Vulkan driver: bundled RADV-Xclipse | Working | Default. |
| Host Vulkan driver: system or custom `.zip`/`.so` | Untested | Selected per VM. |
| Serial console | Working | Inherited from upstream DroidVM. |
| Native display, VNC, WebRTC | Untested | Inherited from upstream DroidVM. |
| Direct KMS scanout | Working | The VM takes over the panel with zero-copy scanout on `exynos-drm`. Can shut down One UI to free RAM. Holding both volume buttons for 5 s force-stops the VM and returns to Android; shut down from inside the VM when possible to avoid data loss. |
| Direct KMS screen blanking | Working | A short press of the power button turns the panel off or on. |
| Audio playback (`virtio-snd`) | Working | Also works while One UI is shut down. |
| Microphone | Untested | Turned off while One UI is shut down, because AAudio capture blocks without `system_server`. |
| Networking over Wi-Fi (`br-wifi`) | Working | Add a `br-wifi` NIC in the VM's settings; the guest sees a wired connection. While One UI is shut down, DroidVM keeps the phone on the Wi-Fi network it was using. If that network drops, the VM keeps running offline and DroidVM reconnects. |
| ADB / Shizuku mode (no root) | Partial | KVM and Direct KMS need root and are unavailable. AVF and QEMU are untested on Exynos. |
| crosvm sandbox | Not supported | Always off. Device emulation isn't isolated from the host, so don't run untrusted guests. |
| Protected VMs | Not supported | VMs on KVM always run unprotected. |
| Windows guests, QEMU, VPU (`virtio-media`) | Untested | Inherited from upstream DroidVM. |

## Requirements

- Android 13 (API 33) or newer
- Samsung Exynos device with an Xclipse (`sgpu`) GPU and a working `/dev/kvm`
- Root access, for `/dev/kvm` and Direct KMS:
  - Unlocked bootloader: KernelSU, Magisk or APatch
  - Locked bootloader (Samsung devices that shipped with One UI 8.0 or newer): an exploit such as [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy) may work
- On 8 GiB devices, about 1.8 GiB of host RAM left free when sizing the VM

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

DroidVM's own code is licensed under the GNU General Public License, version 3 or later, and comes with no warranty. See [LICENSE.txt](LICENSE.txt) and [LICENSING.md](LICENSING.md). Bundled components such as crosvm and virglrenderer keep their own licenses.
