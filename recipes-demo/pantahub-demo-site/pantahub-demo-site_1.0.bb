SUMMARY = "Demo page for lighttpd to try Pantahub devmode"
DESCRIPTION = "A page under /usr/share/demo-site and a lighttpd setting that serves it, \
so there is something to edit and restart through devmode."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = "file://index.html file://docroot.conf"
S = "${VIBE_UNPACKDIR}"

inherit allarch

RDEPENDS:${PN} = "lighttpd"

do_install() {
    install -d ${D}${datadir}/demo-site ${D}${sysconfdir}/lighttpd.d
    install -m 0644 ${VIBE_UNPACKDIR}/index.html ${D}${datadir}/demo-site/index.html
    install -m 0644 ${VIBE_UNPACKDIR}/docroot.conf ${D}${sysconfdir}/lighttpd.d/docroot.conf
}

FILES:${PN} = "${datadir}/demo-site ${sysconfdir}/lighttpd.d/docroot.conf"
