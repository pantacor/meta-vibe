# Tells a device, and whoever works on it, which SDK matches it and what is in it.
#
# In the image (/etc/vibe-ops/):
#   sdk.json       the SDK that matches this image; vibe-ops reports it in describe
#   packages.json  the packages installed in this image, with their versions
# In the deploy folder, <image>-<machine>.sdk.json: the same as sdk.json plus the
# list of what to publish for this image, for `pvr sdk publish`.
# In the SDK sysroot, usr/share/vibe-sdk/packages.json: every package in the
# sysroot with its version, recipe, dependencies, install scripts and files, so a
# package can be copied onto a device that lacks it (see vibe_sdk_package_index).
#
# An image can name another image whose SDK it uses, built in the same run:
#   VIBE_SDK_IMAGE = "vibe-sdk-image"
#
# The SDK installer, and the kernel source of the image's kernel (recipe
# vibe-kernel-source: the kernel's patched source and .config as one tarball),
# are published together, with the version of the image, in one step:
#   pvr sdk publish tmp/deploy/images/<machine>/<image>-<machine>.sdk.json
# The image's descriptor lists <name>.sdk.json and <name>.kernel-source.json in
# tmp/deploy/sdk, each with the file's sha256. pvr stops before it uploads
# anything if a file is missing, differs from its sha256 or has another name or
# version than the image: an SDK from another run cannot be published with it.
# Set VIBE_KERNEL_SOURCE = "0" for no kernel source.

VIBE_KERNEL_SOURCE ?= "1"
VIBE_SDK_IMAGE ?= "${IMAGE_BASENAME}"
VIBE_SDK_NAME ?= "${VIBE_SDK_IMAGE}-${MACHINE}"
# the build time, so an image and the SDK built in the same run share one version
VIBE_SDK_VERSION ?= "${DISTRO_VERSION}-${DATETIME}"
VIBE_SDK_VERSION[vardepsexclude] += "DATETIME"

# vibe-ops reads sdk.json from here (its sdk_file default)
VIBE_INFO_DIR = "${sysconfdir}/vibe-ops"

def vibe_sdk_info_json(d, publish=False):
    import json, os
    # the installer's name as the SDK image's populate_sdk names it
    sdk = d.createCopy()
    sdk.setVar("IMAGE_BASENAME", d.getVar("VIBE_SDK_IMAGE"))
    info = {
        "name": d.getVar("VIBE_SDK_NAME"),
        "version": d.getVar("VIBE_SDK_VERSION"),
        "machine": d.getVar("MACHINE"),
        "target": d.getVar("TARGET_SYS"),
        "tune": d.getVar("TUNE_PKGARCH"),
        "libc": d.getVar("TCLIBC"),
        "distro": d.getVar("DISTRO"),
        "distro_version": d.getVar("DISTRO_VERSION"),
        "image": d.getVar("IMAGE_BASENAME"),
        "sdk_image": d.getVar("VIBE_SDK_IMAGE"),
        "build_id": d.getVar("DATETIME"),
        "file": sdk.getVar("TOOLCHAIN_OUTPUTNAME") + ".sh",
        "packages": os.path.join(d.getVar("VIBE_INFO_DIR"), "packages.json"),
        "sdk_packages": "usr/share/vibe-sdk/packages.json",
    }
    if d.getVar("VIBE_KERNEL_SOURCE") == "1":
        # published under the SDK's name and version, with kind kernel-source
        info["kernel_source"] = {"name": info["name"], "version": info["version"]}
        if publish:
            # relative to the image's deploy folder; pvr reads the sha256 from them
            rel = os.path.relpath(d.getVar("DEPLOY_DIR") + "/sdk", d.getVar("DEPLOY_DIR_IMAGE"))
            info["publish"] = [rel + "/" + info["name"] + ".sdk.json",
                               rel + "/" + info["name"] + ".kernel-source.json"]
    elif publish:
        rel = os.path.relpath(d.getVar("DEPLOY_DIR") + "/sdk", d.getVar("DEPLOY_DIR_IMAGE"))
        info["publish"] = [rel + "/" + info["name"] + ".sdk.json"]
    return json.dumps(info, indent=2) + "\n"

vibe_sdk_info_json[vardepsexclude] += "DATETIME"

python vibe_sdk_info_rootfs () {
    import json, os
    from oe.rootfs import image_list_installed_packages
    p = d.getVar("IMAGE_ROOTFS") + d.getVar("VIBE_INFO_DIR")
    os.makedirs(p, exist_ok=True)
    with open(os.path.join(p, "sdk.json"), "w") as f:
        f.write(vibe_sdk_info_json(d))
    pkgs = image_list_installed_packages(d)
    with open(os.path.join(p, "packages.json"), "w") as f:
        json.dump({n: pkgs[n].get("ver", "") for n in sorted(pkgs)}, f, indent=1)
        f.write("\n")
}
vibe_sdk_info_rootfs[vardepsexclude] += "DATETIME"

python vibe_sdk_info_deploy () {
    import os
    p = os.path.join(d.getVar("IMGDEPLOYDIR"), "%s-%s.sdk.json" % (d.getVar("IMAGE_BASENAME"), d.getVar("MACHINE")))
    with open(p, "w") as f:
        f.write(vibe_sdk_info_json(d, True))
}
vibe_sdk_info_deploy[vardepsexclude] += "DATETIME"

ROOTFS_POSTPROCESS_COMMAND += "vibe_sdk_info_rootfs; "
IMAGE_POSTPROCESS_COMMAND += "vibe_sdk_info_deploy; "

# Writes usr/share/vibe-sdk/packages.json into the SDK's target sysroot. The SDK
# drops the package database, so without it nobody can tell which files make up a
# package. Added to POPULATE_SDK_POST_TARGET_COMMAND by the images that want it.
python vibe_sdk_package_index () {
    import codecs, json, os
    from oe.sdk import sdk_list_installed_packages
    sysroot = d.getVar("SDK_OUTPUT") + d.getVar("SDKTARGETSYSROOT")
    pkgdata = d.getVar("PKGDATA_DIR")
    reverse = os.path.join(pkgdata, "runtime-reverse")

    # rdepends name packages as bitbake does (glibc); the index and the device's
    # package list use the installed names (libc6), so dependencies are mapped
    def installed_name(dep):
        path = os.path.join(pkgdata, "runtime", dep)
        if os.path.exists(path):
            with open(path) as f:
                for line in f:
                    if line.startswith("PKG:"):
                        return line.split(": ", 1)[1].strip()
            return dep
        # a virtual name: the first package that provides it
        rprov = os.path.join(pkgdata, "runtime-rprovides", dep)
        if os.path.isdir(rprov):
            for p in sorted(os.listdir(rprov)):
                return installed_name(p)
        return dep

    index = {}
    for name, info in sorted(sdk_list_installed_packages(d, True).items()):
        entry = {"version": info.get("ver", ""), "arch": info.get("arch", "")}
        path = os.path.join(reverse, name)
        if os.path.exists(path):
            data = {}
            with open(path) as f:
                for line in f:
                    key, sep, value = line.partition(": ")
                    if sep:
                        data[key.split(":")[0]] = value.rstrip("\n")
            entry["recipe"] = data.get("PN", "")
            entry["summary"] = data.get("SUMMARY", "")
            # names only: drop version constraints such as "(>= 1.2)"
            entry["rdepends"] = sorted(set(
                installed_name(dep) for dep in data.get("RDEPENDS", "").split()
                if not dep.startswith("(") and not dep.endswith(")")))
            # what an image install would add as well, e.g. a module the default config loads
            entry["rrecommends"] = sorted(set(
                installed_name(dep) for dep in data.get("RRECOMMENDS", "").split()
                if not dep.startswith("(") and not dep.endswith(")")))
            # the install scripts, which copying a package does not run
            entry["scripts"] = {s: codecs.decode(data[s], "unicode_escape")
                                for s in ("pkg_preinst", "pkg_postinst", "pkg_postinst_ontarget")
                                if data.get(s)}
            entry["files"] = sorted(json.loads(data.get("FILES_INFO", "{}")))
        index[name] = entry
    out = os.path.join(sysroot, "usr/share/vibe-sdk")
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "packages.json"), "w") as f:
        json.dump({"packages": index}, f, indent=1)
        f.write("\n")
}

# Next to the installer: <name>.sdk.json, for `pvr sdk publish <name>.sdk.json`.
# Written into SDKDEPLOYDIR, which the task's sstate copies to the SDK deploy folder.
python vibe_sdk_info_sdk_deploy () {
    import os
    import hashlib, json
    # the checks pvr makes before it uploads
    info = json.loads(vibe_sdk_info_json(d))
    installer = os.path.join(d.getVar("SDKDEPLOYDIR"), info["file"])
    sha = hashlib.sha256()
    with open(installer, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            sha.update(block)
    info["kind"] = "sdk"
    info["sha256"] = sha.hexdigest()
    info["size"] = os.path.getsize(installer)
    p = os.path.join(d.getVar("SDKDEPLOYDIR"), d.getVar("VIBE_SDK_NAME") + ".sdk.json")
    with open(p, "w") as f:
        json.dump(info, f, indent=2)
        f.write("\n")
}
vibe_sdk_info_sdk_deploy[vardepsexclude] += "DATETIME"
do_populate_sdk[postfuncs] =+ "vibe_sdk_info_sdk_deploy "
