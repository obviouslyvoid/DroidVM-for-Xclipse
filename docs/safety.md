# Safety Rules — Exynos / Xclipse / pKVM

These rules prevent kernel panics, hard freezes, and loss of root during development and daily use on Samsung Exynos pKVM devices.

## 1. Never import `udmabuf` into `sgpu` (100% kernel freeze)

- **Root cause:** In Samsung's `sgpu.ko` (`amdgpu_gem_prime_import`), the driver reads `dma_buf->ops->get_flags` without a NULL check and executes a kCFI check against the NULL pointer, immediately faulting the kernel.
- `udmabuf_ops` in GKI 6.1 does not implement `get_flags`.
- **Mitigation:**
  - Always pass `udmabuf=false` to `crosvm --gpu` on Xclipse/Exynos.
  - Never set `VKR_DEBUG=udmabuf`.
  - In `virglrenderer`, explicitly refuse `udmabuf` import when Venus host-pointer pool mode is active.
  - Only `exynos-drm` (`/dev/dri/card1`) may import `udmabuf` (for Phase 2 direct KMS scanout), and those fds must never cross into `sgpu` or `virglrenderer`.

## 2. Never `kill -9` a running `crosvm` under pKVM

- Sending `SIGKILL` to a running `crosvm` process under `kvm-arm.mode=protected` can trigger a spinlock hard lockup across cores followed by a hardware `WATCHDOG RESET`.
- Always stop VMs cleanly with `crosvm stop <control-socket>` (or graceful `SIGTERM`).

## 3. Do not overcommit host RAM

- Under pKVM, guest RAM pages are non-reclaimable by the host kernel.
- If the host runs out of memory while a VM is active, the kernel may enter prolonged allocation stalls and trigger a hardware watchdog reset instead of cleanly OOM-killing a process.
- Leave comfortable host RAM headroom (at least ~1.8 GiB on 8 GiB devices) when sizing `--mem` + `venus-host-mb`.

## 4. Display node mapping

- `/dev/dri/card0` is `sgpu` (render-only).
- `/dev/dri/card1` is `exynos-drm` (panel).
- Never hardcode `card0` as a KMS scanout device.

## 5. Samsung `SOFTDOG` (Phase 2 Direct KMS only)

- If stopping Android's UI (`zygote` / `system_server`) for exclusive KMS scanout, Samsung's `/dev/watchdog1` (`SOFTDOG`) will panic the kernel after 100 s unless a feeder process kicks it until `system_server` resumes. Never run a bare `stop` without watchdog handling.
