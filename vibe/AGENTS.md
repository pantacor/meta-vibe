# Working on this device
This is a Yocto image (@MACHINE@, Yocto @DISTRO_VERSION@) that you change in devmode. Devmode puts a writable layer over some folders. Nothing else on the device changes, and a reboot or `dev_end` with `discard` brings the unchanged image back.

### Where you may change files
- Only these folders take changes: @VIBE_OPS_DIRS@. Put files nowhere else. `/boot`, `/var` and `/home` are not devmode folders.
- Change files with `apply_changes` (`put`, `bundle`) and run programs with `exec`. Start with `dev_begin`.

### Use the SDK the device reports
- `get_devmode_context` gives `sdk`: the SDK built from the same run as this image. Fetch it with `get_sdk_link`. Do not use a different SDK or a compiler from your own machine: the sysroot, the libraries and the kernel have to match this image.
- Install the SDK with `env -u LD_LIBRARY_PATH sh <installer> -y -d <dir>`, then `. <dir>/environment-setup-*` before every build.
- Copy a package from the SDK only when the device does not have it. Never copy the C library or the dynamic loader.

### Never stop these
- Never stop, restart or disable `vibe-ops`. It is what you work through.
- Never stop, restart or disable the Pantahub connector (`pantahub-devmode-agent`). It is how you reach the device. If you stop either, you lose the device until someone restarts it by hand.

### Finish
- To throw your changes away, call `dev_end` with `discard`.
- To keep them, write a bitbake recipe (or add the package to `IMAGE_INSTALL`) for what you built, so the next image has it. Devmode changes do not survive a new image.
