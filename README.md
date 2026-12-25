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
| Booting aarch64 Linux through UEFI | Working | Fedora 45 boots from its stock ISO, installs to a virtual disk and runs with its own kernel. Other distributions should boot the same way but have not been tested. A live ISO keeps its changes in RAM, so it is very slow in a small VM; an installed system does not have this problem. |
| 3D graphics: Vulkan (Venus) | Working | The guest's Vulkan calls are passed to the phone's GPU, and OpenGL applications run on top of Vulkan through Mesa's Zink driver. Performance has not been measured. The design is described in [Architecture](docs/architecture.md). |
| 3D graphics: OpenGL (`virgl2`) | Untested | An alternative to Vulkan mode in which virglrenderer translates the guest's OpenGL to Android's own OpenGL ES driver. It is selected in the VM's graphics settings. |
| Host Vulkan driver | Working | The bundled [RADV-Xclipse](https://github.com/JimVulkan/radv-xclipse) driver is the default on the GPUs it supports: Xclipse 530, 540, 550, 920, 940, 950 and 960. Only the 940 has been tested here. Other models use the system's Vulkan driver, and the RADV option is grayed out. Each VM can use the system's Vulkan driver or a custom `.zip`/`.so` instead, but neither has been tested. |
| Direct KMS display | Working | The VM draws directly to the phone's screen without copying frames through Android. This needs the screen's own resolution; frames of any other size are copied by the CPU. One UI can be shut down while the VM runs, which frees a large part of the RAM, and it starts again when the VM stops. A short press of the power button turns the screen off and on. Holding both volume buttons for 5 seconds force-stops the VM, which can lose unsaved data, so it is meant for a guest that no longer responds. |
| Display in the app | Working | Colors, sound and shutting down checked with Fedora 45. Every frame is copied by the CPU, so Direct KMS is the faster choice. |
| VNC and WebRTC displays | Untested | Inherited from upstream DroidVM and not yet checked on Xclipse. |
| Serial console | Working | Gives access to the guest's text console from the app, including boot messages. |
| Audio playback (`virtio-snd`) | Working | Plays through the phone's current audio output, and continues to work while One UI is shut down. |
| Microphone | Untested | Disabled while One UI is shut down, because Android's audio capture stops responding without its system services. |
| Wired network over the phone's Wi-Fi (`br-wifi`) | Working | The guest sees an Ethernet connection that shares the phone's Wi-Fi. While One UI is shut down, DroidVM keeps the phone connected by itself. If the network drops, the VM keeps running offline while DroidVM reconnects. |
| Wi-Fi card | Working | The guest gets its own Wi-Fi adapter and can scan for networks and join them from its normal settings. It uses the phone's radio, so the phone and the guest are always on the same network. Enterprise (802.1X) networks are not supported. |
| Battery | Working | A VM with a Battery peripheral sees the phone's charge level, power draw and temperature, and whether the charger is connected. Fedora needs no extra drivers for it. When the battery is nearly empty, the guest's desktop normally shuts the VM down cleanly, as it would on a laptop. |
| ADB / Shizuku mode (without root) | Partial | KVM and Direct KMS need root, so they are not available in this mode. The remaining backends, AVF and QEMU, have not been tested on Exynos. |
| Isolation of the VM from Android | Not supported | crosvm's sandbox is always off: its Android builds include no sandbox rules, the tested phone's kernel lacks the PID and user namespaces it needs, and Direct KMS does not work with it. VMs on KVM also run unprotected. A guest that exploits a bug in the emulated hardware could gain root access to the phone, so untrusted systems should not be run. |
| Windows guests, QEMU and hardware video (`virtio-media`) | Untested | Inherited from upstream DroidVM and not yet checked on Xclipse. |

## Requirements

- Android 13 (API 33) or newer
- Samsung Exynos device with an Xclipse (`sgpu`) GPU and a working `/dev/kvm`
- Root access, for `/dev/kvm` and Direct KMS:
  - Unlocked bootloader: KernelSU, Magisk or APatch
  - Locked bootloader (Samsung devices that shipped with One UI 8.0 or newer): an exploit such as [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy) may work
- On 8 GB phones, a VM with 3 GB of memory has been tested. Giving a VM much more can freeze or restart the phone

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
