# DroidVM for Xclipse

![DroidVM Logo](app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp)

> [!WARNING]
> This fork is unfinished. 3D works, but its speed hasn't been measured yet.

A fork of [DroidVM](https://github.com/Droid-VM/DroidVM) for Samsung Exynos devices with Xclipse GPUs running Linux KVM (`/dev/kvm`).

The only phone it has been tested on is the Galaxy S25 FE (`SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162`). Other Xclipse phones with `/dev/kvm` might work. It installs next to the original DroidVM and doesn't replace it.

## Resources

- [Repository](https://github.com/obviouslyvoid/DroidVM-for-Xclipse)
- [Issues](https://github.com/obviouslyvoid/DroidVM-for-Xclipse/issues)
- [Architecture](docs/architecture.md)
- [Hardware Reference (Exynos 2400 / Xclipse 940)](docs/hardware-exynos2400.md)
- [Exynos / pKVM Safety Notes](docs/safety.md)
- [Build Guide](docs/build-guide.md)

## Status

| Feature | Status | Notes |
|---|---|---|
| Booting Linux VMs (UEFI, aarch64) | Working | Fedora 45 boots and installs from its normal ISO, without a custom kernel. Debian and other distros haven't been tested. Live ISOs are very slow in a VM with little RAM: use them only to install, then remove the ISO and start from the disk. |
| 3D graphics: Vulkan (Venus) | Works, speed not measured yet | OpenGL apps can run on top of it through Zink. See [Architecture](docs/architecture.md) for how it works. |
| 3D graphics: OpenGL (`virgl2`) | WIP | Choose `OpenGL` in the VM's graphics settings. Uses Android's own OpenGL driver. |
| Vulkan driver: bundled RADV-Xclipse | Working | The default. |
| Vulkan driver: Samsung's own or a custom `.zip`/`.so` | Untested | Set separately for each VM. |
| Serial console | Working | Same as upstream DroidVM. |
| Native display (VM in a window), VNC, WebRTC | Untested | These come from upstream DroidVM. |
| Direct KMS (VM draws straight to the screen) | Working | Needs root. Can shut down One UI while the VM runs to free RAM. Hold both volume buttons for 5 s to stop the VM and get back to Android. |
| Power button in Direct KMS | Working | A short press turns the screen off or on. |
| Audio playback | Working | Also works while One UI is shut down. |
| Microphone | Untested | Turned off while One UI is shut down, because Android's audio input hangs without it. |
| Wi-Fi in VMs | Working | Add a `br-wifi` network card in the VM's settings. The VM sees it as a wired connection. While One UI is shut down, DroidVM connects to the phone's saved Wi-Fi networks itself. |
| ADB / Shizuku mode (no root) | Partial | KVM and Direct KMS need root, so they're turned off in this mode. AVF and QEMU are untested on Exynos. |
| crosvm sandbox | Not supported | Keep Sandbox off. It has no rules for the Xclipse GPU driver yet. |
| Windows VMs, QEMU, video acceleration (VPU) | Untested | These come from upstream DroidVM. |

## Requirements

- Android 13 (API 33) or newer
- Root, for `/dev/kvm` and Direct KMS. With an unlocked bootloader, use KernelSU, Magisk or APatch. On locked Samsung phones that shipped with One UI 8.0 or newer, an exploit such as [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy) can work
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
