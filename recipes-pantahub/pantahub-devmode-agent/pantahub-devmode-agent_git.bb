SUMMARY = "Pantahub devmode connector"
DESCRIPTION = "Connects a plain Linux system to Pantahub: registers it, keeps the \
link to the Hub and passes the Hub's devmode commands to vibe-ops, which \
does the work on the device."
HOMEPAGE = "https://github.com/pantacor/pantahub-devmode-mqtt-agent"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://src/${GO_IMPORT}/LICENSE;md5=b08c0159fca9e2c07a71a789e2f903de"

# The device side is vibe-ops (its own recipe); this connector talks to it
# over its unix socket. Works with systemd, sysvinit and busybox init; the
# recipe installs the unit or the init script the distro uses.

GO_IMPORT = "github.com/pantacor/pantahub-devmode-mqtt-agent"
GO_INSTALL = "${GO_IMPORT}/cmd/pantahub-devmode-agent"
# the dependencies are vendored in the repo
GOBUILDFLAGS:append = " -mod=vendor"
GO_EXTRA_LDFLAGS = "-X ${GO_IMPORT}/internal/config.Version=${PV}"

# Release build from git (the repository is private for now: give the fetcher
# GitHub credentials, for example with kas-container and NETRC_FILE=~/.netrc).
# wrynose's go class defines GO_SRCURI_DESTSUFFIX; scarthgap's does not, so give it the same value
GO_SRCURI_DESTSUFFIX ?= "${@os.path.join(os.path.basename(d.getVar('S')), 'src', d.getVar('GO_IMPORT')) + '/'}"
SRC_URI = "git://github.com/pantacor/pantahub-devmode-mqtt-agent.git;protocol=https;branch=main;destsuffix=${GO_SRCURI_DESTSUFFIX} \
    file://pantahub-devmode-agent.service \
    file://pantahub-devmode-agent.init \
"
SRCREV = "1f6f56ec31bf73cfb8318d90858a1cc309740770"
PV = "0.1.0+git"

# Development build from a local clone: set this in local.conf or a kas file,
# for example PANTAHUB_AGENT_LOCAL_SRC = "/home/me/pantahub-devmode-mqtt-agent".
# The git source is then not fetched.
PANTAHUB_AGENT_LOCAL_SRC ?= ""
python () {
    if d.getVar('PANTAHUB_AGENT_LOCAL_SRC'):
        d.setVar('SRC_URI', 'file://pantahub-devmode-agent.service file://pantahub-devmode-agent.init')
        d.setVar('PV', '0.1.0+local')
        d.setVar('SRCREV', '')
        d.appendVarFlag('do_unpack', 'file-checksums', ' ${PANTAHUB_AGENT_LOCAL_SRC}/:True')
}

python do_unpack:append() {
    import os, shutil
    src = d.getVar('PANTAHUB_AGENT_LOCAL_SRC')
    if src:
        dest = os.path.join(d.getVar('S'), 'src', d.getVar('GO_IMPORT'))
        shutil.rmtree(dest, ignore_errors=True)
        shutil.copytree(src, dest, ignore=shutil.ignore_patterns('.git'))
}

# The init script is for sysvinit and busybox init. With systemd as the init
# manager only the unit is installed, so systemd does not start the agent twice.
PANTAHUB_SYSV_INIT = "${@bb.utils.contains('VIRTUAL-RUNTIME_init_manager', 'systemd', 'false', 'true', d)}"

inherit go-mod systemd ${@'update-rc.d' if d.getVar('PANTAHUB_SYSV_INIT') == 'true' else ''}

# Settings of /etc/pantahub-devmode-agent/config.json
PANTAHUB_HOST ?= "api.pantahub.com"
PANTAHUB_PORT ?= "443"
PANTAHUB_LOGS_UPLOAD ?= "1"

# The devmode folders and services are vibe-ops' settings (VIBE_OPS_DIRS).
def pantahub_agent_config(d):
    import json
    return json.dumps({
        "hub": {"host": d.getVar("PANTAHUB_HOST"), "port": int(d.getVar("PANTAHUB_PORT"))},
        "state_dir": "/var/lib/pantahub-devmode-agent",
        "vibe_ops": {"socket": "/run/vibe-ops.sock"},
        "logs": {"upload": d.getVar("PANTAHUB_LOGS_UPLOAD") not in ("", "0")},
    }, indent=2) + "\n"

do_install:append() {
    install -d ${D}${sysconfdir}/pantahub-devmode-agent
    python3 -c 'import sys; open(sys.argv[1], "w").write(sys.argv[2])' \
        ${D}${sysconfdir}/pantahub-devmode-agent/config.json '${@pantahub_agent_config(d)}'
    install -d ${D}${localstatedir}/lib/pantahub-devmode-agent
    if ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'true', 'false', d)}; then
        install -d ${D}${systemd_system_unitdir}
        install -m 0644 ${VIBE_UNPACKDIR}/pantahub-devmode-agent.service ${D}${systemd_system_unitdir}/
    fi
    if ${PANTAHUB_SYSV_INIT}; then
        install -d ${D}${sysconfdir}/init.d
        install -m 0755 ${VIBE_UNPACKDIR}/pantahub-devmode-agent.init ${D}${sysconfdir}/init.d/pantahub-devmode-agent
    fi
}

CONFFILES:${PN} += "${sysconfdir}/pantahub-devmode-agent/config.json"
FILES:${PN} += "${sysconfdir}/pantahub-devmode-agent ${localstatedir}/lib/pantahub-devmode-agent"

SYSTEMD_SERVICE:${PN} = "pantahub-devmode-agent.service"
# Starts after `pantahub-devmode-agent register`, not at first boot.
SYSTEMD_AUTO_ENABLE = "enable"

# sysvinit and busybox init: start after vibe-ops (95) and stop before it.
INITSCRIPT_NAME = "pantahub-devmode-agent"
INITSCRIPT_PARAMS = "defaults 96 4"

RDEPENDS:${PN} += "ca-certificates vibe-ops-yocto"
# logger and killall for the init script
RDEPENDS:${PN}:append = " ${@'busybox' if d.getVar('PANTAHUB_SYSV_INIT') == 'true' else ''}"
