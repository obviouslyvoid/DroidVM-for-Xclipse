# Architecture — DroidVM for Xclipse

## 1. Graphics Stack (Phase 1)

Target: **untouched aarch64 Linux ISOs** (Fedora 45, Debian Testing, etc.) with stock upstream Linux `virtio_gpu` kernel driver and stock upstream Mesa.

```text
Untouched Linux Guest (Fedora / Debian aarch64)
  ├─ Vulkan apps / Wayland / Xwayland ──► Mesa Venus (virtio Vulkan ICD)
  ├─ OpenGL apps ───────────────────────► Mesa Zink (OpenGL over Vulkan) ──► Mesa Venus
  └─ Early boot / UEFI GOP / 2D ────────► virtio-gpu 2D / simplefb
            │
            ▼ (virtio-gpu-pci, static host-backed BAR / venus_host memfd pool)
Host crosvm (--hypervisor kvm, --pre-alloc venus-host-mb=..., --gpu virglrenderer,context-types=venus,udmabuf=false,...)
  ├─ virglrenderer (Venus)
  │    └─ HOST_VISIBLE allocations imported from static memfd pool via VK_EXT_external_memory_host (AMDGPU_GEM_USERPTR)
  ├─ Display Blit / GPU Copy (CROSVM_DISPLAY_VULKAN_LIBRARY)
  └─ Host Vulkan Driver (user-selectable):
       ├─ RADV-Xclipse (bundled default: vulkan.radeon.so)
       ├─ System Vulkan (libvulkan.so -> vulkan.samsung.so)
       └─ Custom Imported Driver (.zip / .so)
            │
            ▼
       /dev/dri/renderD128 (sgpu — Xclipse 940, zero udmabuf)
```

### Why Venus + Zink instead of VirGL2 or GfxStream?

- **VirGL2 (classic OpenGL):** Deprecated in upstream DroidVM, lower performance and older GL feature set.
- **GfxStream:** Requires building and installing custom guest Mesa `.deb` packages inside every Linux VM, breaking untouched ISOs.
- **Venus + Zink:** Shipped out of the box in Fedora and Debian Mesa, supports modern Vulkan 1.3/1.4 + OpenGL 4.6, and works over `VK_EXT_external_memory_host` without `udmabuf`.

## 2. Host Vulkan Driver Selection

In `DroidVM-WebUI` and `DroidVM-Daemon`, Xclipse devices expose a unified **Vulkan Driver** selector:

1. **RADV-Xclipse (Default on Xclipse):** Bundled pinned `vulkan.radeon.so` from [JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse).
2. **System Vulkan:** Uses `libvulkan.so` (Android sphal bridge to `/vendor/lib64/hw/vulkan.samsung.so`).
3. **Custom Driver:** User imports a driver archive (`.zip`, e.g. a newer `radv-xclipse` release) or raw `.so` in the UI, stored under app data and selectable per-VM or globally.

The selected driver is passed to **both**:
- `ANDROID_EMU_VK_LOADER_PATH` (for `virglrenderer` Venus 3D rendering)
- `CROSVM_DISPLAY_VULKAN_LIBRARY` (for crosvm's Vulkan GPU display copy/blit)

## 3. Phase 2 Roadmap

1. **Crosvm Sandbox:** Capture exact minijail/seccomp failures (`SIGSYS` / namespace / SELinux) on Exynos + KernelSU, add `sgpu`/`amdgpu` ioctl allowlists to crosvm's seccomp policies, and verify toggleable sandboxed execution.
2. **Direct KMS Scanout (`/dev/dri/card1`):** Wire `exynos-drm` panel detection, strictly isolated `udmabuf` zero-copy scanout (never touching `sgpu`), and safe Samsung `SOFTDOG` handling.
