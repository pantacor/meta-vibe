SUMMARY = "vibe-ops: the devmode ops daemon"
DESCRIPTION = "A small daemon that serves devmode ops (files, services, exec, logs) \
on a unix socket, changing the folders listed in VIBE_OPS_DIRS through overlays."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://LICENSE;md5=fb9d184bf48dcb7a21f6ee5293dfe9e3"

# Devmode needs overlayfs in the kernel (CONFIG_OVERLAY_FS). Works with systemd,
# sysvinit and busybox init; the recipe installs the unit or the init script the
# distro uses.

DEPENDS = "json-c"

# Release build from git (the repository is private for now: give the fetcher
# GitHub credentials, for example with kas-container and NETRC_FILE=~/.netrc).
SRC_URI = "git://github.com/pantacor/vibe-ops-yocto.git;protocol=https;branch=main;destsuffix=vibe-ops-yocto-src"
SRCREV = "aeef0a6fea0f559f713b4df1ad97ba25dacab67b"
PV = "0.1.0+git"
S = "${VIBE_UNPACKDIR}/vibe-ops-yocto-src"

# Development build from a local copy: set this in local.conf or a kas file
# (kas/local-agent.yaml sets it to vibe-ops-yocto-src/). The git source is then not fetched.
VIBE_OPS_LOCAL_SRC ?= ""
python () {
    src = d.getVar('VIBE_OPS_LOCAL_SRC')
    if src:
        d.setVar('SRC_URI', '')
        d.setVar('SRCREV', '')
        d.setVar('PV', '0.1.0+local')
        d.appendVarFlag('do_unpack', 'file-checksums', ' ' + src + '/:True')
}

python do_unpack:append() {
    import shutil
    src = d.getVar('VIBE_OPS_LOCAL_SRC')
    if src:
        shutil.rmtree(d.getVar('S'), ignore_errors=True)
        shutil.copytree(src, d.getVar('S'), ignore=shutil.ignore_patterns('.git'))
}

# The init script is for sysvinit and busybox init. With systemd as the init
# manager only the unit is installed, so systemd does not start the daemon twice.
VIBE_OPS_SYSV_INIT = "${@bb.utils.contains('VIRTUAL-RUNTIME_init_manager', 'systemd', 'false', 'true', d)}"

inherit pkgconfig systemd ${@'update-rc.d' if d.getVar('VIBE_OPS_SYSV_INIT') == 'true' else ''}

# The devmode folders in /etc/vibe-ops/config.json
VIBE_OPS_DIRS ?= "/etc /usr"

def vibe_ops_config(d):
    import json
    return json.dumps({"folders": (d.getVar("VIBE_OPS_DIRS") or "").split()}, indent=2) + "\n"

# make's built-in CC would win over the environment, so pass the cross compiler
EXTRA_OEMAKE = "'CC=${CC}' 'SBINDIR=${sbindir}' 'UNITDIR=${systemd_system_unitdir}'"

do_compile() {
    # a binary built on the host may sit in a local copy and would count as up to date
    oe_runmake clean
    oe_runmake
}

do_install() {
    oe_runmake install DESTDIR=${D}
    python3 -c 'import sys; open(sys.argv[1], "w").write(sys.argv[2])' \
        ${D}${sysconfdir}/vibe-ops/config.json '${@vibe_ops_config(d)}'
    if ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'true', 'false', d)}; then
        oe_runmake install-systemd DESTDIR=${D}
    fi
    if ${VIBE_OPS_SYSV_INIT}; then
        oe_runmake install-initd DESTDIR=${D}
    fi
    install -d ${D}${localstatedir}/lib/vibe-ops
}

CONFFILES:${PN} += "${sysconfdir}/vibe-ops/config.json"
FILES:${PN} += "${sysconfdir}/vibe-ops ${localstatedir}/lib/vibe-ops"

SYSTEMD_SERVICE:${PN} = "vibe-ops.service"
SYSTEMD_AUTO_ENABLE = "enable"

INITSCRIPT_NAME = "vibe-ops"
INITSCRIPT_PARAMS = "defaults 95 5"

# start-stop-daemon for the init script
RDEPENDS:${PN}:append = " ${@'busybox' if d.getVar('VIBE_OPS_SYSV_INIT') == 'true' else ''}"
