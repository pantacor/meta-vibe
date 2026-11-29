SUMMARY = "The kernel source of the image, as the kernel build used it"
DESCRIPTION = "The patched source of virtual/kernel and its final .config, as one \
tarball in the SDK's deploy folder, with a descriptor that pairs it with the SDK \
(same name and version). A tool builds a kernel that matches the device from it, \
with the SDK's compiler. Works for any kernel recipe that inherits kernel. \
See vibe/qemux86-64.md and classes/vibe-sdk-info.bbclass."
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/files/common-licenses/GPL-2.0-only;md5=801f80980d171dd6425610833a22dbe6"

inherit deploy vibe-sdk-info nopackages

PACKAGE_ARCH = "${MACHINE_ARCH}"
# the SDK this source belongs to
VIBE_SDK_IMAGE = "vibe-sdk-image"

# the kernel recipe's work-shared source and build folders
do_configure[noexec] = "1"
do_compile[noexec] = "1"
do_deploy[depends] += "virtual/kernel:do_shared_workdir xz-native:do_populate_sysroot"
do_deploy[vardepsexclude] += "DATETIME"
# next to the SDK installer, not with the images
do_deploy[sstate-outputdirs] = "${DEPLOY_DIR}/sdk"

python do_deploy () {
    import hashlib, json, os, subprocess
    src = d.getVar("STAGING_KERNEL_DIR")
    build = d.getVar("STAGING_KERNEL_BUILDDIR")
    kernel = d.getVar("PREFERRED_PROVIDER_virtual/kernel")
    with open(os.path.join(build, "include/config/kernel.release")) as f:
        release = f.read().strip()
    name = "%s-%s-%s" % (kernel, d.getVar("MACHINE"), release)
    out = d.getVar("DEPLOYDIR")
    tarball = os.path.join(out, name + ".tar.xz")

    # linux/ is the source, config the .config of the build; the config stays out
    # of linux/ because an out-of-tree build refuses a source folder with a .config
    work = d.getVar("WORKDIR") + "/kernel-source-tar"
    bb.utils.remove(work, True)
    os.makedirs(work)
    bb.utils.copyfile(os.path.join(build, ".config"), work + "/config")
    top = os.path.basename(src)
    cmd = ("tar --exclude=.git --exclude=%s/.config --sort=name --owner=0 --group=0 --numeric-owner "
           "--transform='s,^%s,linux,' -C '%s' -cf - '%s' -C '%s' config | xz -T0 -6 > '%s'"
           % (top, top, os.path.dirname(src), top, work, tarball))
    subprocess.check_call(["bash", "-c", "set -o pipefail; " + cmd])

    sha = hashlib.sha256()
    with open(tarball, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            sha.update(block)
    desc = {
        "name": d.getVar("VIBE_SDK_NAME"),
        "version": d.getVar("VIBE_SDK_VERSION"),
        "kind": "kernel-source",
        "file": os.path.basename(tarball),
        "sha256": sha.hexdigest(),
        "size": os.path.getsize(tarball),
        "description": "Kernel source and configuration of %s on %s" % (kernel, d.getVar("MACHINE")),
        "meta": {
            "machine": d.getVar("MACHINE"),
            "kernel": kernel,
            "kernel_release": release,
            "image": d.getVar("VIBE_SDK_IMAGE"),
            "build_id": d.getVar("DATETIME"),
        },
    }
    with open(os.path.join(out, d.getVar("VIBE_SDK_NAME") + ".kernel-source.json"), "w") as f:
        json.dump(desc, f, indent=2)
        f.write("\n")
}
addtask deploy after do_prepare_recipe_sysroot before do_build
