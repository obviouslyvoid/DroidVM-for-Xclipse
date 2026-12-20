# AGENTS.md — DroidVM for Xclipse

Engineering guide and non-negotiable safety rules for working in this workspace. Read [docs/safety.md](docs/safety.md) before running any VM or GPU test on a connected Exynos device.

## 1. Non-Negotiable Hardware & pKVM Safety Rules

1. **NEVER import `udmabuf` into `sgpu` (Xclipse GPU).**
   - `sgpu.ko` (`amdgpu_gem_prime_import`) dereferences `dma_buf->ops->get_flags` without a NULL check under kCFI. `udmabuf_ops` has `get_flags == NULL`, causing an immediate kernel panic / hard freeze.
   - Always enforce `udmabuf=false` on crosvm `--gpu` when targeting Xclipse (`sgpu`).
   - Never set `VKR_DEBUG=udmabuf`. Refuse `udmabuf` import paths inside `virglrenderer` when host-pointer pool mode is active.
   - **Exception (Phase 2 KMS only):** `exynos-drm` (`/dev/dri/card1`) does *not* call `get_flags` and safely imports `udmabuf` for display scanout, **provided** that `udmabuf` fd is strictly isolated from `sgpu` (`/dev/dri/card0` / `virglrenderer`).
2. **NEVER `kill -9` a running `crosvm` under pKVM.**
   - `SIGKILL` on an active pKVM VM has triggered hardware watchdog resets (`WATCHDOG RESET`) and loss of root. Always stop VMs cleanly via `crosvm stop <socket>` (or `SIGTERM` with graceful teardown).
3. **Never assume `/dev/dri/card0` is the display panel.**
   - On Exynos 2400: `/dev/dri/card0` + `renderD128` is `sgpu` (render-only, no connectors); `/dev/dri/card1` is `exynos-drm` (`DSI-1` panel).
4. **Watchdog (`SOFTDOG`) rule if suspending Android UI (Phase 2 KMS):**
   - Never run a bare `stop` on Android framework on Samsung devices — `/dev/watchdog1` (`SOFTDOG`) panics after 100 s if `system_server` stops kicking it without a dedicated feeder.
5. **Respect host RAM under pKVM:**
   - Guest RAM is non-reclaimable under pKVM; overcommitting RAM causes allocation stalls and hardware watchdog resets rather than clean OOM kills. Keep at least ~1.8 GiB host headroom on 8 GiB devices.
6. **Public repositories:**
   - All forks under `github.com/obviouslyvoid` are **public**. Never commit personal tokens, private keys, device serial numbers, or proprietary/non-redistributable blobs.

## 2. Core Architectural Invariants

- **Primary 3D stack:** `virglrenderer` **Venus (Vulkan)** + guest **Zink (OpenGL over Vulkan)**, with 2D / UEFI GOP fallback. Do **not** require custom guest Mesa `.debs` or custom guest kernels — untouched Fedora 45 / Debian Testing aarch64 ISOs must work out of the box.
- **pKVM GPU memory model:**
  - `KVM_SET_USER_MEMORY_REGION` of `VM_PFNMAP` (`sgpu` `vkMapMemory` or DMA-BUF mmap) faults on guest access (`-EFAULT`), and dynamic memslot removal fails with `-EPERM`.
  - Solution: static page-backed `memfd` pool (`venus_host` / static PCI BAR) attached once at VM creation, imported into the host Vulkan driver via `VK_EXT_external_memory_host` (`AMDGPU_GEM_USERPTR`).
- **Unified host Vulkan driver selection:**
  - Three modes: **RADV-Xclipse** (bundled & default on Xclipse), **System Vulkan** (`libvulkan.so` / `vulkan.samsung.so`), and **Custom import** (`.zip` or `.so`).
  - The chosen driver must drive both **Venus** (`ANDROID_EMU_VK_LOADER_PATH`) and **GPU display copy/blit** (`CROSVM_DISPLAY_VULKAN_LIBRARY`).
- **No Cargo/NDK glue for crosvm:**
  - Build `crosvm` + `libvirglrenderer.so` using upstream's 96-project shallow AOSP Soong manifest (`crosvm-minimal-manifest`, `m crosvm_device_only`) for full upstream feature parity.

## 3. Repository & Branch Conventions

- Work directly on each fork's default branch (`master` for `DroidVM`, `main` for `DroidVM-Daemon` and `DroidVM-WebUI`, `droidvm` for `crosvm`, `virglrenderer`, `crosvm-minimal-manifest`, and `DroidVM-Prebuilts`, `main` for `DroidVM-for-Xclipse`).
- Keep an `upstream` remote pointing to `https://github.com/Droid-VM/<repo>.git` in every fork so rebasing or merging upstream DroidVM updates stays clean.
- Local layout:
  - `DroidVM/` — Android app (`daemon/`, `webui/`, `app/src/main/assets/prebuilts/` submodules)
  - `crosvm-minimal-manifest/` — Soong manifest pointing `crosvm` & `virglrenderer` to `obviouslyvoid` forks
  - `crosvm-build/` — `repo`-synced shallow Soong tree; `crosvm` and `virglrenderer` at workspace root are symlinks into `crosvm-build/external/{crosvm,virglrenderer}`

## 4. Documentation & Writing Style

- **No diaries or session logs:** Do not write chronological play-by-play notes ("on YYYY-MM-DD we tried…", "Run A/B/C…", "next we will…") in `README.md`, `AGENTS.md`, `docs/`, or code comments. Keep every document as clean, timeless, current-state technical documentation.
- **No conversational framing:** Never refer to "the user", "the owner", or "the agent" in documentation, comments, or commit messages. Write objectively about the system, hardware, and software.
- **Update in place:** When behavior or architecture changes, update the relevant section directly rather than appending historical addenda.

## 5. Host Build & Device Notes

- **DroidVM APK prerequisites:** Android SDK Platform 37, **Build-Tools 34.0.0** (specifically required for `aidl`), NDK, CMake 3.22.1, JDK 17+, **Node.js 24** (`DroidVM-WebUI` runs `npm ci --engine-strict`).
- **Soong `crosvm_device_only`:** `repo` launcher + `lunch aosp_arm64 trunk_staging eng && ALLOW_MISSING_DEPENDENCIES=true TARGET_BUILD_UNBUNDLED=true m crosvm_device_only`.
- **ADB debugging quirk:** On some KernelSU devices, `/system/bin/logcat` may be shadowed by the KernelSU CLI; verify before assuming `adb logcat` works, and prefer direct daemon/crosvm log files or `dmesg`.
