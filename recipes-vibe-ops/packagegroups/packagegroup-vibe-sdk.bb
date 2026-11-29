SUMMARY = "Packages for the SDK image"
DESCRIPTION = "Libraries, tools and frameworks the SDK of vibe-sdk-image carries, so \
that a developer, or an AI coding tool, can build against them and copy them onto a \
device that runs the much smaller vibe-minimal-image. A group only lists packages \
from layers that are in the build; poky alone gives a smaller set."
LICENSE = "MIT"

# the graphics and video packages depend on the machine
PACKAGE_ARCH = "${MACHINE_ARCH}"

inherit packagegroup

PACKAGES = "\
    ${PN} \
    ${PN}-base \
    ${PN}-graphics \
    ${PN}-video \
    ${PN}-audio \
    ${PN}-ai \
    ${PN}-iot \
    ${PN}-networking \
    ${PN}-bluetooth \
    ${PN}-web \
    ${PN}-languages \
"

# the packages of a layer, when that layer is in the build
def vibe_if_layer(layer, pkgs, d):
    return pkgs if layer in (d.getVar("BBFILE_COLLECTIONS") or "").split() else ""

RDEPENDS:${PN} = "\
    ${PN}-base \
    ${PN}-graphics \
    ${PN}-video \
    ${PN}-audio \
    ${PN}-ai \
    ${PN}-iot \
    ${PN}-networking \
    ${PN}-bluetooth \
    ${PN}-web \
    ${PN}-languages \
"

RDEPENDS:${PN}-base = "\
    bash coreutils findutils grep sed gawk util-linux procps psmisc file less \
    openssl curl ca-certificates zlib xz zstd bzip2 libarchive \
    sqlite3 json-c libevent libuv libxml2 boost glib-2.0 dbus \
    i2c-tools usbutils pciutils strace gdbserver \
    ${@vibe_if_layer('openembedded-layer', 'cjson jansson nlohmann-json msgpack-c poco tbb libgpiod libgpiod-tools can-utils libsocketcan', d)} \
"

RDEPENDS:${PN}-graphics = "\
    libdrm mesa-megadriver libegl-mesa libgles2-mesa libgbm \
    wayland weston vulkan-loader \
    libsdl2 cairo pango freetype fontconfig libpng jpeg libwebp \
    gtk+3 \
    ${@vibe_if_layer('openembedded-layer', 'glfw lvgl', d)} \
"

RDEPENDS:${PN}-video = "\
    ffmpeg x264 \
    gstreamer1.0 gstreamer1.0-plugins-base-meta gstreamer1.0-plugins-good-meta \
    gstreamer1.0-plugins-bad-meta gstreamer1.0-libav gstreamer1.0-rtsp-server \
    ${@vibe_if_layer('openembedded-layer', 'v4l-utils libvpx', d)} \
    ${@vibe_if_layer('multimedia-layer', 'libcamera', d)} \
"

# pipewire when meta-multimedia is there, pulseaudio otherwise
RDEPENDS:${PN}-audio = "\
    alsa-lib alsa-utils libsndfile1 speexdsp flac libogg libvorbis \
    ${@vibe_if_layer('openembedded-layer', 'libopus', d)} \
    ${@vibe_if_layer('multimedia-layer', 'pipewire wireplumber', d) or 'pulseaudio-server'} \
"

# TensorFlow Lite only on ARM and RISC-V: its cpuinfo copy does not link for x86
RDEPENDS:${PN}-ai = "\
    python3-numpy \
    ${@vibe_if_layer('openembedded-layer', 'opencv', d)} \
    ${@vibe_if_layer('meta-tensorflow-lite', 'libtensorflow-lite libtensorflow-lite-c python3-tensorflow-lite tensorflow-lite-benchmark', d) if d.getVar('TARGET_ARCH') in ('aarch64', 'arm', 'riscv64', 'riscv32') else ''} \
    ${@vibe_if_layer('meta-onnxruntime', 'onnxruntime', d)} \
"

RDEPENDS:${PN}-iot = "\
    ${@vibe_if_layer('openembedded-layer', 'paho-mqtt-c paho-mqtt-cpp zeromq protobuf grpc libmodbus libwebsockets capnproto-compiler capnproto-dev capnproto-staticdev', d)} \
    ${@vibe_if_layer('networking-layer', 'mosquitto mosquitto-clients libcoap open62541 mbedtls', d)} \
    ${@vibe_if_layer('meta-python', 'python3-paho-mqtt python3-pyzmq python3-protobuf python3-grpcio python3-pyserial', d)} \
"

# NetworkManager when meta-networking is there, ConnMan otherwise: they conflict
RDEPENDS:${PN}-networking = "\
    ${@vibe_if_layer('networking-layer', 'networkmanager', d) or 'connman'} \
    iproute2 iptables ethtool libnl libmnl wpa-supplicant ofono avahi-daemon \
    libmicrohttpd libsoup \
    ${@vibe_if_layer('openembedded-layer', 'hostapd modemmanager libqmi iperf3', d)} \
    ${@vibe_if_layer('networking-layer', 'dnsmasq nftables tcpdump wireguard-tools openvpn chrony net-snmp', d)} \
"

RDEPENDS:${PN}-bluetooth = "\
    bluez5 python3-dbus \
    ${@vibe_if_layer('meta-python', 'python3-bleak python3-pybluez', d)} \
"

RDEPENDS:${PN}-web = "\
    lighttpd lighttpd-module-cgi lighttpd-module-proxy lighttpd-module-wstunnel \
    lighttpd-module-deflate lighttpd-module-auth lighttpd-module-openssl lighttpd-module-status \
    python3-requests \
    ${@vibe_if_layer('meta-python', 'python3-flask python3-aiohttp python3-pillow', d)} \
"

RDEPENDS:${PN}-languages = "\
    python3 python3-pip python3-modules \
    ${@vibe_if_layer('openembedded-layer', 'nodejs nodejs-npm', d)} \
"
