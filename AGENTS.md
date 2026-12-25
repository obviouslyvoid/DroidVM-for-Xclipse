# DroidVM for Xclipse

Fork of [Droid-VM/DroidVM](https://github.com/Droid-VM/DroidVM) for Samsung Exynos phones with Xclipse GPUs (pKVM). See [docs/architecture.md](docs/architecture.md) for how it works.

## Layout

- This repo is the Android app. Submodules: `daemon/` (C++), `webui/` (Vue), `app/src/main/assets/prebuilts/`.
- `crosvm` and `virglrenderer` are separate forks, built per [docs/build-guide.md](docs/build-guide.md).
- To ship a `crosvm`/`virglrenderer` change: build it, update the prebuilts repo, then bump the submodule here.
- Default branches: app `master`; daemon and webui `main`; all others `droidvm`.

## Device safety

Breaking these can hard-reset the phone. Read [docs/safety.md](docs/safety.md) before testing on a device.

- Never import `udmabuf` into `sgpu` (`card0`/`renderD128`). Only `exynos-drm` (`card1`) may use it.
- Never SIGKILL `crosvm`. Use `crosvm stop` or SIGTERM.
- Never stop the Android framework without feeding `/dev/watchdog1`.
- Do not overcommit host RAM: 3 GiB of guest RAM is the tested size on 8 GiB devices, and the minimum free host RAM has not been measured (`docs/safety.md`).

## Checks

- `for f in scripts/ci/check_*.py; do python3 "$f"; done`
- `./gradlew :app:testDebugUnitTest`
- In `webui/`: `npm run check`

New UI strings need every locale. Commit with `git commit -s`.

## Conventions

- All forks are public: no secrets, device serials or non-redistributable binaries.
- Docs and comments describe current behavior, without dated notes. Mark something untested only if it is.
