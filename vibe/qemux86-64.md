# Kernel modules and kernels on qemux86-64
The kernel is linux-yocto @VIBE_KERNEL_SERIES@. `uname -r` on the device gives its exact release. The SDK has the kernel's headers and build files in its sysroot, so you can build a module for it.

### Build a module
1. Install the SDK and source its environment (see "Working on this device").
2. Prepare the kernel tree once per SDK install. `HOSTCC` makes it use the SDK's own compiler for the build tools, so your machine needs no libelf headers:
   ```
   cd $SDKTARGETSYSROOT/usr/src/kernel
   make HOSTCC=x86_64-pokysdk-linux-gcc scripts prepare
   ```
3. Build your module, with a `Makefile` that contains `obj-m += <name>.o` (for `<name>.c`):
   ```
   make -C $SDKTARGETSYSROOT/usr/src/kernel HOSTCC=x86_64-pokysdk-linux-gcc M=$PWD modules
   ```
4. Check that it fits the device: the `vermagic` of `modinfo <name>.ko` has to start with the device's `uname -r`.

### Load it
1. Put `<name>.ko` on the device under `/usr/lib/modules/<uname -r>/extra/` with `apply_changes`.
2. With `exec`, run `depmod -a`, then `modprobe <name>`.
3. Check with `exec`: `lsmod`, and `dmesg | tail`.

To unload it: `modprobe -r <name>`. A reboot or `dev_end` with `discard` also removes it.

### Try a new kernel
QEMU boots the kernel from the build machine (`runqemu`), so the device cannot install one. It can start another one once, with `kexec`. This is a trial, not an install:
- A normal `reboot` starts the original kernel again.
- A kernel that hangs is reset by the watchdog (QEMU's i6300esb, fed by systemd). The device comes back on the original kernel, in about 40 seconds.
- To keep a kernel, change the kernel recipe and build a new image.

The SDK's kernel tree (`usr/src/kernel`) has headers and build files for modules but not the kernel's C files. The full source of this device's kernel, with the patches and the configuration of its build, is published next to the SDK as a `kernel-source` artifact with the SDK's name and version. Fetch it from the Pantahub registry, not from kernel.org, and build it out of tree with the SDK's compiler.

1. Get the kernel source:
   - `get_devmode_context` gives `kernel_source` (`name` and `version`, the same as `sdk`). If it is missing, `list_artifacts` with `kind` `kernel-source` shows what the account has; take the one with the SDK's name and version.
   - `get_artifact_link` with `kind` `kernel-source` and `name` `<name>@<version>` gives a `url` and the `sha256`. Download it from that url with `curl -L -o kernel-source.tar.xz "<url>"`, check it with `sha256sum kernel-source.tar.xz`, and unpack it into an empty folder:
   ```
   mkdir -p $SRC && tar -C $SRC -xf kernel-source.tar.xz
   ```
   `$SRC/linux` is the kernel source. `$SRC/config` is the configuration of the build, the same as the device's `/proc/config.gz`. `$SRC` and `$BUILD` below are empty folders outside the SDK.
2. Change the source, then give the kernel its own name, so `uname -r` shows which one runs, and build:
   ```
   unset LD_LIBRARY_PATH
   source <sdk folder>/environment-setup-core2-64-poky-linux
   mkdir -p $BUILD && cp $SRC/config $BUILD/.config
   sed -i 's/^CONFIG_LOCALVERSION=.*/CONFIG_LOCALVERSION="-mytest"/' $BUILD/.config
   make -C $SRC/linux HOSTCC=x86_64-pokysdk-linux-gcc O=$BUILD olddefconfig
   make -C $SRC/linux HOSTCC=x86_64-pokysdk-linux-gcc O=$BUILD -j$(nproc) bzImage
   ```
   The kernel is `$BUILD/arch/x86/boot/bzImage` (about 12 MB). To change the configuration, edit `$BUILD/.config` and run the `olddefconfig` line again.
3. Put it on the device with `apply_changes`, as `usr/lib/vibe/kernel/bzImage`.
4. With `exec`, load it with the device's command line, and check that it loaded:
   ```
   kexec -l /usr/lib/vibe/kernel/bzImage --reuse-cmdline
   cat /sys/kernel/kexec_loaded
   ```
   `kexec_loaded` has to be `1`.
5. Start it with `exec`: `kexec -e`. systemd stops the services and starts the new kernel. The connection drops and the call does not return: that is expected. Wait for the device to answer again (about 15 seconds); the device's connector reconnects like after a reboot.
6. Check with `exec`: `uname -r` and `uname -v` must show your `CONFIG_LOCALVERSION` and your build time. The devmode changes are gone, as after a reboot (the kernel file too), but the new kernel keeps running.

A normal `reboot` returns to the original kernel. To try the same kernel again, put it on the device and run steps 3 to 5 again. If the device does not answer, wait for the watchdog (a minute at most) before you decide it is lost.

### What you cannot change
- A kernel that stays: `/boot` is not a devmode folder and the image has no bootloader. That is a new image: change the kernel recipe or configuration and rebuild.
- A module needs the kernel options it uses. If `make` or `modprobe` says a symbol is missing, the option is off in this kernel: say so instead of working around it, or try a kernel with the option on, as above.
