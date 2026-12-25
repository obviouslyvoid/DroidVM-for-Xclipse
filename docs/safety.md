# Safety Rules — Exynos / Xclipse / pKVM

Breaking these rules can crash or freeze the phone, or cause root to be lost.

## 1. Never import `udmabuf` into `sgpu`

- **Root cause:** In Samsung's `sgpu.ko` (`amdgpu_gem_prime_import`), the driver reads `dma_buf->ops->get_flags` without a NULL check and executes a kCFI check against the NULL pointer, immediately faulting the kernel.
- `udmabuf_ops` in GKI 6.1 does not implement `get_flags`.
- **Mitigation:**
  - Always pass `udmabuf=false` to `crosvm --gpu` on Xclipse (`sgpu`).
  - Never set `VKR_DEBUG=udmabuf`.
  - In `virglrenderer`, `VKR_DISABLE_UDMABUF=1` and `CROSVM_PKVM_STATIC_BAR=1` explicitly refuse `udmabuf` imports.
  - Only `exynos-drm` (`/dev/dri/card1`) may import `udmabuf` (used by Direct KMS scanout), and those fds must never cross into `sgpu` or `virglrenderer`.

## 2. Never `kill -9` a running `crosvm` under pKVM

- Sending `SIGKILL` to a running `crosvm` process under `kvm-arm.mode=protected` can trigger a spinlock hard lockup across cores followed by a hardware `WATCHDOG RESET`.
- Always stop VMs via `crosvm stop <control-socket>` or `SIGTERM`.

## 3. Do not overcommit host RAM

- Under pKVM, guest RAM pages are non-reclaimable by the host kernel.
- Running out of host RAM while a VM is active can trigger prolonged allocation stalls and a hardware watchdog reset instead of a clean OOM kill.
- Guest RAM (`--mem`) and the static PCI BAR (`pci-bar-size`) both come out of host RAM. The tested setup on an 8 GiB device is `--mem 3072` with a 512 MiB BAR, which leaves about 1.3-1.7 GiB in `MemAvailable` while the VM runs. How low it can safely go has not been measured. The app asks before it starts a VM whose guest RAM and BAR together are a larger share of the phone's memory than in that setup; the web UI and automatic starts do not.
- Do not protect `crosvm` from lmkd (`oom_score_adj=-1000`) while One UI is running: lmkd then kills the home screen every few seconds until the VM stops. DroidVM only does it while Direct KMS has the Android UI suspended. If it happens, stop the VM over adb (section 2).

## 4. Display node mapping

- `/dev/dri/card0` is `sgpu` (render-only).
- `/dev/dri/card1` is `exynos-drm` (panel).
- Never hardcode `card0` as a KMS scanout device.

## 5. Samsung `SOFTDOG` (Direct KMS only)

- If stopping the Android framework (`zygote` / `system_server`) for exclusive KMS scanout, Samsung's `/dev/watchdog1` (`SOFTDOG`) panics the kernel after 100 s unless a feeder process kicks it until `system_server` resumes. Never run a bare `stop` without watchdog handling.
