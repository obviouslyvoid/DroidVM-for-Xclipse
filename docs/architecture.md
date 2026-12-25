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
Host crosvm (--hypervisor kvm, CROSVM_PKVM_STATIC_BAR=1, --gpu virglrenderer,context-types=virgl2:venus,udmabuf=false,pci-bar-size=...)
  ├─ virglrenderer (Venus, VKR_DISABLE_UDMABUF=1)
  │    ├─ blob_id == 0 (rings/reply SHM): bound directly to bar_hva + offset (zeroed on map)
  │    └─ HOST_VISIBLE VkDeviceMemory: upgraded to VK_EXT_external_memory_host (AMDGPU_GEM_USERPTR)
  │       at RESOURCE_MAP_BLOB if unbound. If already bound, copied to the GPU on vkQueueSubmit and
  │       back to the guest when a fence, semaphore or event completes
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

Registering one static page-backed `memfd` covering the entire `virtio-gpu-pci` BAR (`pci-bar-size`; in Vulkan mode on Xclipse 512 MiB by default, from 128 MiB to 1 GiB) once before `KVM_RUN` keeps every BAR offset permanently coherent in Stage-2 with zero dynamic memslot operations. `RESOURCE_MAP_BLOB` binds the resource directly to `bar_hva + offset` in `virglrenderer`, which is transparent to stock Linux `virtio_gpu`.

### Why Venus + Zink

- **VirGL2 (classic OpenGL):** Deprecated in upstream DroidVM with older GL capabilities.
- **GfxStream:** Requires custom guest Mesa packages inside every Linux VM.
- **Venus + Zink:** Shipped in stock Fedora and Debian Mesa, provides Vulkan and OpenGL (the versions depend on the guest's Mesa and the host driver), and runs over `VK_EXT_external_memory_host` without `udmabuf`.

## 2. Host Graphics Modes & Vulkan Driver Selection

On Xclipse devices (`sgpu` detected via `/sys/module/sgpu` or DRM `DRIVER=sgpu`), `virglrenderer` exposes two selectable modes per VM:

- **Vulkan (`context-types=virgl2:venus`, `vulkan=true,egl=true,gles=true,udmabuf=false`):** Exposes the Venus and `virgl2` capsets. Vulkan goes through Venus to the selected host Vulkan ICD; `virgl2` is exposed as well because the GBM stack in stock Fedora needs it. Guests can run OpenGL over Vulkan with Mesa Zink:
  1. **RADV-Xclipse (default):** Bundled `usr/lib/vulkan.radeon.so` from [JimVulkan/radv-xclipse](https://github.com/JimVulkan/radv-xclipse).
  2. **System Vulkan:** `libvulkan.so` (Android sphal bridge to `/vendor/lib64/hw/vulkan.samsung.so`).
  3. **Custom driver:** A `.zip` archive (unpacking `vulkan.*.so`) or raw `.so` imported into app-private storage (`vulkan-drivers/`), stored per VM in `gpu_custom_vulkan_path`.
- **OpenGL (`context-types=virgl2`, `vulkan=false,egl=true,gles=true,udmabuf=false`):** Routes OpenGL/GLES through host Android EGL/ANGLE (`VKR_DISABLE_UDMABUF=1` remains enforced).

Both `ANDROID_EMU_VK_LOADER_PATH` (Venus rendering) and `CROSVM_DISPLAY_VULKAN_LIBRARY` (GPU display blit) honor the selected Vulkan driver.

## 3. Direct KMS Scanout (`/dev/dri/card1`)

Direct KMS targets `exynos-drm` (`/dev/dri/card1`, one plane for the guest's image plus a spare plane for the mouse pointer when the display controller accepts it, `takeover=external`) and requires Root mode (disabled in UI when ADB/Shizuku mode is active):

- **Zero-copy 2D scanout:** `crosvm` creates an isolated display-only `udmabuf` (`scanout-udmabuf`) over 2D guest scanout pages, cleans/invalidates CPU dcache (`dc civac`) for Exynos DPU coherency, and imports it exclusively into `/dev/dri/card1` (never into `sgpu` / `virglrenderer`). This needs the panel's native portrait resolution (1080x2340 on the test phone); the CPU copies frames of any other size.
- **One UI suspend (`kms_stop_zygote`):** Optionally stops Android `zygote` / `system_server` to free RAM while feeding Samsung's `/dev/watchdog1` (`SOFTDOG`), keeping ADB USB gadget alive, handing off `wlan0` to a standalone `wpa_supplicant` (reading `/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml` and speaking directly over the UNIX control socket), and applying reversible Exynos 2400 cpufreq/GPU thermal-ladder tuning (`ExynosPerfSession`).
- **Hardware keys & rescue:** Holding Vol+ and Vol- for 5 seconds force-stops the VM (`crosvm stop`, then `SIGTERM`, never `SIGKILL`) without shutting the guest down, and restores the Android UI. Held while the VM is still starting, they cancel the start. `crosvm` is only executed after the process that restores Android has confirmed that it watches it, and the Android display services never start before `crosvm` has exited: SurfaceFlinger would crash without the panel, and Android answers repeated crashes with a reboot. Short Power presses toggle panel blanking (CRTC disable/enable); long Power presses (>= 700 ms) forward `KEY_POWER` to the guest.
- **Audio under `kms_stop_zygote`:** `virtio-snd` switches to playback-only (`backend=aaudio,capture=false,num_input_devices=0`) because AAudio capture blocks for a long time while `system_server` is stopped.

## 4. Planned Work

1. **3D speed:** Compare Venus + Zink with `virgl2` on the phone.
