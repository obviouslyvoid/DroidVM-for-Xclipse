# AGENTS.md

Engineering reference and mandatory hardware safety rules for DroidVM for Xclipse. Read [docs/safety.md](docs/safety.md) before running any VM or GPU test on a connected Exynos device.

## 1. Hardware & pKVM Safety Rules

1. **Never import `udmabuf` into `sgpu`.**
   - `sgpu.ko` (`amdgpu_gem_prime_import`) reads `dma_buf->ops->get_flags` without a NULL check under kCFI. `udmabuf_ops` leaves `get_flags == NULL`, causing an immediate kernel panic / hard freeze.
   - Always enforce `udmabuf=false` on `crosvm --gpu` and `VKR_DISABLE_UDMABUF=1` on Xclipse (`sgpu`).
   - Exception (future Direct KMS only): `exynos-drm` (`/dev/dri/card1`) does not call `get_flags` and safely imports `udmabuf`, provided the fd is strictly isolated from `sgpu` (`/dev/dri/card0` / `virglrenderer`).
2. **Never `kill -9` a running `crosvm` under pKVM.**
   - `SIGKILL` on an active pKVM VM can cause a spinlock hard lockup and hardware `WATCHDOG RESET`. Always stop VMs via `crosvm stop` or `SIGTERM`.
3. **Display node mapping:**
   - `/dev/dri/card0` + `renderD128` is `sgpu` (render-only, no panel connectors).
   - `/dev/dri/card1` is `exynos-drm` (`DSI-1` panel). Never assume `card0` is the display.
4. **Samsung `SOFTDOG` (Direct KMS only):**
   - Never run a bare `stop` on the Android framework — `/dev/watchdog1` panics after 100 s if `system_server` stops kicking it without a dedicated feeder.
5. **Host RAM headroom under pKVM:**
   - Guest RAM is non-reclaimable under pKVM. Overcommitting RAM stalls host allocations and triggers a watchdog reset rather than clean OOM kills. Keep at least ~1.8 GiB free on 8 GiB devices.
6. **Public repositories:**
   - All forks under `github.com/obviouslyvoid` are public. Never commit tokens, private keys, device serials, or non-redistributable binaries.

## 2. Architectural Invariants

- **Primary 3D stack:** `virglrenderer` exposes selectable **Vulkan** (`context-types=venus,vulkan=true,egl=true,gles=true,udmabuf=false`, guest Mesa Zink for OpenGL over Vulkan) and **OpenGL** (`context-types=virgl2,vulkan=false,egl=true,gles=true,udmabuf=false`) modes on Xclipse, targeting stock aarch64 Linux ISOs with no custom guest kernels or guest `.deb` packages.
- **Root vs. ADB/Shizuku mode:** `/dev/kvm` and Direct KMS (`/dev/dri/card1`) require Root mode on Exynos; UI disables `crosvm` (on Xclipse) and `DisplayExporter.KMS` when ADB/Shizuku mode is selected.
- **pKVM GPU memory model:**
  - `KVM_SET_USER_MEMORY_REGION` on `VM_PFNMAP` faults (`-EFAULT`), removing a memslot after `KVM_RUN` fails (`-EPERM`), and `mmap(MAP_FIXED)` over a previously touched static memslot does not invalidate Stage-2 PTEs.
  - Solution (`CROSVM_PKVM_STATIC_BAR=1`): crosvm registers one static page-backed `memfd` for the `virtio-gpu-pci` BAR once before `KVM_RUN`. `virglrenderer` binds Venus SHM rings directly to `bar_hva + offset`, upgrades unbound `HOST_VISIBLE` `VkDeviceMemory` to `VK_EXT_external_memory_host` (`AMDGPU_GEM_USERPTR`) at `RESOURCE_MAP_BLOB` time, and mirrors already-bound allocations on `vkQueueSubmit`.
- **Unified Vulkan driver selection:**
  - Three modes per VM: RADV-Xclipse (bundled `usr/lib/vulkan.radeon.so`, default on Xclipse), System Vulkan (`libvulkan.so` → `vulkan.samsung.so`), and Custom (`.zip`/`.so` imported into app files).
  - Drives both `ANDROID_EMU_VK_LOADER_PATH` (Venus) and `CROSVM_DISPLAY_VULKAN_LIBRARY` (GPU display blit).
- **Soong build for `crosvm` + `virglrenderer`:**
  - Built via `crosvm-minimal-manifest` (`m crosvm_device_only`) for full upstream DroidVM feature parity without Cargo/NDK glue.

## 3. Repository & Branch Conventions

- Work directly on each fork's default branch:
  - `obviouslyvoid/DroidVM-for-Xclipse`: `master`
  - `obviouslyvoid/DroidVM-Daemon`, `obviouslyvoid/DroidVM-WebUI`: `main`
  - `obviouslyvoid/crosvm`, `obviouslyvoid/virglrenderer`, `obviouslyvoid/crosvm-minimal-manifest`, `obviouslyvoid/DroidVM-Prebuilts`: `droidvm`
- Keep an `upstream` remote pointing to `https://github.com/Droid-VM/<repo>.git` in each fork for pulling upstream changes.

## 4. Documentation & Writing Style

- **No diaries or session logs:** Do not write chronological notes ("on YYYY-MM-DD…", "Run A/B…") in docs or code comments. Keep documentation as current-state technical reference.
- **No conversational framing:** Never refer to "the user", "the owner", or "the agent" in documentation, comments, or commit messages. Write objectively about the system, hardware, and software.
- **No overstated claims:** Document only what is actually implemented and tested; explicitly mark untested or unimplemented paths.
- **Update in place:** When behavior or architecture changes, edit the relevant section directly rather than appending addenda.
- **Same-session documentation sync:** Any change to architecture, graphics/display pipelines, build flags, hardware workarounds, or user-facing options must be documented in `README.md`, `AGENTS.md`, or the relevant `docs/*.md` file in the same change set. Routine bug fixes that do not alter documented behavior or architectural invariants do not require doc updates.

## 5. Build & Device Notes

- **APK prerequisites:** Android SDK Platform 37, Build-Tools 34.0.0 (`aidl`), NDK, CMake 3.22.1, JDK 17+ (21 recommended), Node.js 24 (`npm ci --engine-strict`), Python 3.9+.
- **Soong `crosvm_device_only`:** Requires ~45–50 GB disk and >= 16 GB RAM (or swapfile for initial `soong_build` ninja generation). Build `crosvm/droidvm-shim` into `crosvm/hypervisor/src/gunyah/shim.bin` first.
- **ADB note:** On some KernelSU setups, `/system/bin/logcat` is shadowed by the KernelSU CLI; verify before relying on `adb logcat`, and prefer daemon/crosvm log files or `dmesg`.
