SUMMARY = "The SDK for vibe-minimal-image"
DESCRIPTION = "vibe-minimal-image plus packagegroup-vibe-sdk. Build it with \
-c populate_sdk in the same run as vibe-minimal-image: its SDK then has the same \
toolchain and the same package versions as the device, and its sysroot holds every \
package of the group, with an index of their files."
LICENSE = "MIT"

require vibe-minimal-image.bb

IMAGE_INSTALL:append = " packagegroup-vibe-sdk"

VIBE_SDK_IMAGE = "vibe-sdk-image"

# headers and libraries, no debug symbols: those would double the size
SDKIMAGE_FEATURES = "dev-pkgs"

# compilers for more than C and C++
TOOLCHAIN_HOST_TASK:append = " nativesdk-cmake nativesdk-meson nativesdk-ninja \
    packagegroup-rust-cross-canadian-${MACHINE} packagegroup-go-cross-canadian-${MACHINE}"
TOOLCHAIN_TARGET_TASK:append = " ${@bb.utils.contains('TOOLCHAIN_HOST_TASK', 'rust', 'libstd-rs', '', d)}"

# libelf headers for the host: building the kernel's objtool needs them
TOOLCHAIN_HOST_TASK:append = " nativesdk-elfutils-dev"
# the device's kernel source and build files, usr/src/kernel in the sysroot, to build modules
TOOLCHAIN_TARGET_TASK:append = " kernel-devsrc"

# the index of the packages in the sysroot, see vibe-sdk-info.bbclass
POPULATE_SDK_POST_TARGET_COMMAND:append = " vibe_sdk_package_index;"
# a change to the index function has to rebuild the SDK
do_populate_sdk[vardeps] += "vibe_sdk_package_index"

# the kernel's source and .config, published with the SDK (see vibe-kernel-source)
do_populate_sdk[depends] += "${@'vibe-kernel-source:do_deploy' if d.getVar('VIBE_KERNEL_SOURCE') == '1' else ''}"
