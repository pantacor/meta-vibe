SUMMARY = "Minimal image with vibe-ops-yocto and a connector"
DESCRIPTION = "Boots and takes devmode changes through vibe-ops, nothing more; the \
connector (VIBE_CONNECTOR) links it to a cloud. \
Its SDK is the one of vibe-sdk-image, built in the same run: everything else \
comes from that SDK, copied from its sysroot or built with it."
LICENSE = "MIT"

inherit core-image

# vibe-ops does the work on the device; the connector links it to a cloud.
# Set VIBE_CONNECTOR to an empty string for a device without a cloud connector.
VIBE_CONNECTOR ?= "pantahub-devmode-agent"
IMAGE_INSTALL = "packagegroup-core-boot vibe-ops-yocto ${VIBE_CONNECTOR} ca-certificates ${CORE_IMAGE_EXTRA_INSTALL}"
IMAGE_LINGUAS = ""

# the device reports the SDK of vibe-sdk-image as its own
VIBE_SDK_IMAGE = "vibe-sdk-image"

# qemux86-64 has no bootloader: kexec starts a kernel built in the SDK, and
# systemd feeds the watchdog (i6300esb in QEMU) so a hung kernel is reset.
IMAGE_INSTALL:append:qemux86-64 = " kexec-tools"

vibe_watchdog_conf () {
    install -d ${IMAGE_ROOTFS}${sysconfdir}/systemd/system.conf.d
    printf '[Manager]\nRuntimeWatchdogSec=30s\nRebootWatchdogSec=2min\n' > ${IMAGE_ROOTFS}${sysconfdir}/systemd/system.conf.d/vibe-watchdog.conf
}
ROOTFS_POSTPROCESS_COMMAND:append:qemux86-64 = "${@bb.utils.contains('VIRTUAL-RUNTIME_init_manager', 'systemd', ' vibe_watchdog_conf;', '', d)}"
