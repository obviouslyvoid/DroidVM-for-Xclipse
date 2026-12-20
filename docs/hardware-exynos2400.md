# Hardware Reference — Exynos 2400 / Xclipse 940 (`SM-S731B`)

Verified hardware facts from the reference device (Samsung Galaxy S25 FE, European `SM-S731B`, Exynos 2400, Xclipse 940, kernel `6.1.162-android14-11`, locked bootloader / verified boot `GREEN`, KernelSU via [Time My Galaxy](https://github.com/MocLG/Time-My-Galaxy)). Other Exynos / Xclipse models are untested.

## Kernel, CPU & KVM

- **Kernel:** `6.1.162-android14-11 #1 SMP PREEMPT`
- **Kernel cmdline:** `kvm-arm.mode=protected`, `kvm-arm.protected_modules=exynos-hypervisor`, `ttm.pages_limit=4194304`, `transparent_hugepage=never`, `sgpu.mcbp=0`, `arm64.nomte`
- **Kernel config:** `CONFIG_KVM=y`, `CONFIG_KVM_MMIO=y`, `CONFIG_KVM_VFIO=y`, `CONFIG_DRM_SGPU=m`, `CONFIG_DRM_SGPU_FORCE_WRITECOMBINE=y`, `CONFIG_UDMABUF=y`
- **CPU topology (10 cores, 4 clusters):**
  - `cpu0–3`: Cortex-A520 (400–1959 MHz, capacity 253)
  - `cpu4–6`: Cortex-A720 (672–2592 MHz, capacity 653)
  - `cpu7–8`: Cortex-A720 (672–2900 MHz, capacity 730)
  - `cpu9`: Cortex-X4 (672–3207 MHz, capacity 1024)
- **KVM capabilities (`/dev/kvm`):**
  - API v12, `KVM_CAP_ARM_VM_IPA_SIZE = 40`, `VGIC_V3`, `PSCI_0_2`, `PMU_V3`, `SVE`, `PTRAUTH_ADDRESS`, `PTRAUTH_GENERIC`
- **pKVM memory constraints (verified via `/dev/kvm` probes):**
  - `KVM_SET_USER_MEMORY_REGION` on `VM_PFNMAP` (`sgpu` `vkMapMemory` or DMA-BUF mmap) registers but faults on guest access (`KVM_RUN` → `-EFAULT`).
  - Removing a memslot after `KVM_RUN` (`memory_size = 0`) returns `-EPERM`.
  - Once a GPA inside a static memslot is faulted into Stage-2, `mmap(MAP_FIXED)` does not invalidate Stage-2 PTEs; the GPA remains bound to the first physical page for the lifetime of the VM.
  - Working model: a single static page-backed `memfd` attached at VM creation and imported into the host Vulkan driver via `VK_EXT_external_memory_host` (`AMDGPU_GEM_USERPTR`).

## DRM & GPU Nodes

| Node | Driver | Role |
|---|---|---|
| `/dev/dri/card0`, `/dev/dri/renderD128` | `sgpu` (`amdgpu` 3.42.0, device `0x73a0`, Samsung Xclipse 940, 252–1095 MHz) | Render node only (no panel connectors). Never import `udmabuf` here. |
| `/dev/dri/card1` | `exynos-drm` (`card1-DSI-1`, 1080×2340 @ 60/120 Hz) | Display panel. Safely imports `udmabuf` for zero-copy scanout if isolated from `sgpu`. |
| `/dev/udmabuf` | Linux `udmabuf` | Safe for `exynos-drm`; fatal if imported into `sgpu`. |

## Host Vulkan Drivers

| Driver | Vulkan API | Capabilities & Notes |
|---|---|---|
| RADV-Xclipse (`vulkan.radeon.so`, [JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse)) | 1.4.368 (227 ext) | Reports `AMD Radeon Graphics (RADV MAGELLAN CARL)`. Exposes `VK_EXT_external_memory_host`, `VK_KHR_external_fence_fd`, `VK_KHR_timeline_semaphore`, `nullDescriptor`. |
| System Samsung driver (`/vendor/lib64/hw/vulkan.samsung.so`) | 1.3.304 (165 ext) | Exposes `VK_EXT_external_memory_host`, `VK_KHR_timeline_semaphore`, `VK_KHR_dynamic_rendering`. Accessed via `libvulkan.so` (sphal) or `LD_LIBRARY_PATH=/vendor/lib64/hw:/vendor/lib64`. |
