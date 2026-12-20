# Architecture

## 1. Graphics Stack

Target: stock aarch64 Linux ISOs (e.g. Fedora, Debian) using upstream Linux `virtio_gpu` and upstream Mesa without custom guest kernels or custom guest Mesa packages.

```text
Linux Guest (aarch64)
  ├─ Vulkan apps / Wayland / Xwayland ──► Mesa Venus (virtio Vulkan ICD)
  ├─ OpenGL apps ───────────────────────► Mesa Zink (OpenGL over Vulkan) ──► Mesa Venus
  └─ Early boot / UEFI GOP / 2D ────────► virtio-gpu 2D
            │
            ▼ (virtio-gpu-pci, single static page-backed BAR memfd)
Host crosvm (--hypervisor kvm, CROSVM_PKVM_STATIC_BAR=1, --gpu virglrenderer,context-types=venus,udmabuf=false,pci-bar-size=...)
  ├─ virglrenderer (Venus, VKR_DISABLE_UDMABUF=1)
  │    ├─ blob_id == 0 (rings/reply SHM): bound directly to bar_hva + offset (zeroed on map)
  │    └─ HOST_VISIBLE VkDeviceMemory: upgraded to VK_EXT_external_memory_host (AMDGPU_GEM_USERPTR)
  │       at RESOURCE_MAP_BLOB if unbound, or shadow-synced on vkQueueSubmit if already bound
  ├─ Display Blit / GPU Copy (CROSVM_DISPLAY_VULKAN_LIBRARY)
  └─ Host Vulkan Driver:
       ├─ RADV-Xclipse (bundled default: usr/lib/vulkan.radeon.so)
       ├─ System Vulkan (libvulkan.so -> vulkan.samsung.so)
       └─ Custom Driver (.zip / .so imported per VM)
            │
            ▼
       /dev/dri/renderD128 (sgpu, zero udmabuf)
```

### Why Static PCI BAR + `VK_EXT_external_memory_host`

On Exynos 2400 pKVM (`kvm-arm.mode=protected`):
1. `KVM_SET_USER_MEMORY_REGION` on `VM_PFNMAP` (`sgpu` `vkMapMemory` or DMA-BUF mmap) faults on guest access (`-EFAULT`).
2. Removing a KVM memslot after `KVM_RUN` fails with `-EPERM`.
3. `mmap(MAP_FIXED)` over a previously touched static memslot does not invalidate Stage-2 PTEs.
4. Importing `udmabuf` into `sgpu` causes a kernel kCFI panic.

Registering one static page-backed `memfd` covering the entire `virtio-gpu-pci` BAR (`pci-bar-size`, default 512 MiB) once before `KVM_RUN` keeps every BAR offset permanently coherent in Stage-2 with zero dynamic memslot operations. `RESOURCE_MAP_BLOB` binds the resource directly to `bar_hva + offset` in `virglrenderer`, which is transparent to stock Linux `virtio_gpu`.

### Why Venus + Zink

- **VirGL2 (classic OpenGL):** Deprecated in upstream DroidVM with older GL capabilities.
- **GfxStream:** Requires custom guest Mesa packages inside every Linux VM.
- **Venus + Zink:** Shipped in stock Fedora and Debian Mesa, exposes Vulkan 1.3/1.4 and OpenGL 4.6, and runs over `VK_EXT_external_memory_host` without `udmabuf`.

## 2. Host Vulkan Driver Selection

On Xclipse devices (`sgpu` detected via `/sys/module/sgpu` or DRM `DRIVER=sgpu`), per-VM graphics settings expose three Vulkan driver modes:

1. **RADV-Xclipse (default):** Bundled `usr/lib/vulkan.radeon.so` from [JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse).
2. **System Vulkan:** `libvulkan.so` (Android sphal bridge to `/vendor/lib64/hw/vulkan.samsung.so`).
3. **Custom driver:** A `.zip` archive (unpacking `vulkan.*.so`) or raw `.so` imported into app-private storage (`vulkan-drivers/`), stored per VM in `gpu_custom_vulkan_path`.

Both `ANDROID_EMU_VK_LOADER_PATH` (Venus rendering) and `CROSVM_DISPLAY_VULKAN_LIBRARY` (GPU display blit) honor the selected driver.

## 3. Planned Work

1. **Crosvm Sandbox:** Capture minijail/seccomp failures on Exynos (`sgpu` ioctls, namespaces, SELinux) and add matching seccomp allowlists.
2. **Direct KMS Scanout (`/dev/dri/card1`):** Detect `exynos-drm` panel connectors, use isolated `udmabuf` zero-copy scanout (never touching `sgpu`), and handle Samsung `SOFTDOG` if suspending Android UI.
