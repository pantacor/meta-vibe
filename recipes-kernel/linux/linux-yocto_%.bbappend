# qemux86-64 boots the kernel from the build machine (runqemu -kernel), so a
# device cannot install one. kexec lets the running kernel start another one
# once, and the watchdog QEMU emulates resets a kernel that hangs.
# See vibe/qemux86-64.md.
FILESEXTRAPATHS:prepend := "${THISDIR}/linux-yocto:"
SRC_URI:append:qemux86-64 = " file://vibe-kexec.cfg"
