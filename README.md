# meta-vibe

meta-vibe lets an AI assistant such as Claude work on a running Linux device.
Claude can look at the device, change files and services, build software with
the SDK made from the same image, and read the logs. The changes go into a
temporary overlay (devmode): you throw them away, or have Claude turn them
into a bitbake recipe. No reflashing in between.

The layer has two parts:

- **vibe-ops** runs on the device and does the work: devmode, files,
  services, commands, logs. It is a small C program and needs no cloud.
- **The Pantahub connector** connects the device to Pantahub, Pantacor's hosted
  device service. Claude reaches the device through Pantahub's MCP connector.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/meta-vibe-architecture-dark.svg">
  <img src="docs/meta-vibe-architecture-light.svg" alt="A chat in Claude reaches the MQTT server through the MCP connector, and the MQTT server reaches the device. Inside the device, the generic Pantahub connector passes devmode operations over /run/vibe-ops.sock to vibe-ops, which knows the image's OS.">
</picture>

Talk companion page: https://pantacor.github.io/meta-vibe/

The layer builds on Yocto wrynose (6.0, LTS) and on scarthgap (5.0, LTS). It is
tested on qemux86-64; for other machines, add the packages to your image as
shown in step 2.

## Before you start

- A Pantahub account. The devmode tools are on the test Hub for now: sign up
  at https://hub.stage.pantahub.com.
- Claude: claude.ai with custom connectors, or Claude Code.
- kas-container with Docker or Podman, and room for a Yocto build. The first
  build takes a few hours: the SDK carries many libraries.
- `pvr`, Pantahub's command line tool, built from the `main` branch of
  https://github.com/pantavisor/pvr until `pvr sdk` is in a release (Go 1.24
  or newer). A self-built `pvr` replaces itself with the last release on its
  first run unless `PVR_DISABLE_SELF_UPGRADE=true` is set:
  ```
  git clone https://github.com/pantavisor/pvr pvr-src
  (cd pvr-src && go build -o ~/bin/pvr ./cmd/pvr)
  export PVR_DISABLE_SELF_UPGRADE=true
  ```
- Access to this layer and to the two repositories the build fetches,
  https://github.com/pantacor/vibe-ops-yocto and
  https://github.com/pantacor/pantahub-devmode-mqtt-agent. They are private for
  now, so the build needs your GitHub credentials in `~/.netrc`
  (`machine github.com login <user> password <token>`); `NETRC_FILE` hands
  them to kas-container.

  ```
  git clone https://github.com/pantacor/meta-vibe
  cd meta-vibe
  export NETRC_FILE=~/.netrc
  ```

## Getting started

### 1. Add the Pantahub MCP connector to Claude

In claude.ai, open Customize, Connectors (https://claude.ai/customize/connectors), choose Add, then Add custom connector, enter
`https://api.stage.pantahub.com/mcp`, and sign in with your Pantahub account.
Or, with Claude Code:

```
claude mcp add --transport http pantahub https://api.stage.pantahub.com/mcp
```

Claude downloads the SDK from the Hub and uploads what it builds, so its
sandbox has to be allowed to reach the Hub. In claude.ai, go to Settings,
Capabilities, Allowed websites, press Manage and add `api.stage.pantahub.com`.

### 2. Build the image and publish its SDK

In the `meta-vibe` folder:

```
kas-container build kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml
export PVR_BASEURL=https://api.stage.pantahub.com
pvr login https://api.stage.pantahub.com/auth/auth_status
pvr sdk publish build/tmp-vibe-wrynose/deploy/images/qemux86-64/vibe-minimal-image-qemux86-64.sdk.json
```

To build on scarthgap instead, use `kas/release/scarthgap.yaml` in place of
`kas/release/wrynose.yaml`; its files are then under `build/tmp-vibe/`, not
`build/tmp-vibe-wrynose/`.

The build makes a small QEMU image and its SDK, the Yocto cross toolchain and
sysroot (`bitbake -c populate_sdk`), and the source of the device's kernel with
its configuration. `PVR_BASEURL` points pvr at the test Hub. `pvr sdk publish`
reads the image's file, uploads the SDK and the kernel source of that image to
your account, so Claude can fetch the ones that match your device (it also
builds a kernel from the source, see "Try a new kernel" in `vibe/qemux86-64.md`).
It checks every file first and stops, uploading nothing, if one is missing,
changed or from another build.

For your own image, add the layer to `bblayers.conf` and this to `local.conf`:

```
IMAGE_INSTALL:append = " vibe-ops-yocto pantahub-devmode-agent"
IMAGE_CLASSES:append = " vibe-sdk-info"
PANTAHUB_HOST = "api.stage.pantahub.com"
```

`vibe-sdk-info` records in the image which SDK belongs to it.

### 3. Boot the device and connect it

Start the QEMU image. It keeps the terminal:

```
kas-container --runtime-args "--network host" shell kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml \
    -c "runqemu /work/build/tmp-vibe-wrynose/deploy/images/qemux86-64/vibe-minimal-image-qemux86-64.rootfs.qemuboot.conf nographic slirp"
```

In a second terminal, log in as root (no password on this demo image) and
register the device with your account:

```
ssh -p 2222 root@localhost
pantahub-devmode-agent register --user <your Pantahub user name or email>
```

`register` asks for your password. The device then shows up in your account
with a generated name; ask Claude to list your devices to see it.

### 4. Ask Claude

Try a prompt like this:

```
On my device <device name>, serve a web page that shows Conway's Game of
Life, one generation per second. Copy a web server from the device's SDK,
write the game in C and build it with that SDK, run it as a service, and
check the page and the logs.
```

Claude starts devmode, copies lighttpd from the SDK, builds and starts the
program, and reads the logs. When you are done, ask Claude to throw the
changes away: the device runs the unchanged image again. To keep the work,
ask it to write a bitbake recipe for it.

## What Claude may change

Only devmode changes files, and only in the folders `VIBE_OPS_DIRS` names
(`/etc` and `/usr` by default). A reboot also returns the device to the
unchanged image; the changes are kept, and Claude can bring them back or
throw them away. Claude acts through your Pantahub account, and only on
your devices.

## Instructions for coding tools

An image can tell the coding tool how to work on it. The image carries
`/etc/vibe-ops/AGENTS.md`; vibe-ops shows it as `instructions` in `describe`,
the Pantahub agent puts it into the device's metadata, and the Hub gives it to
Claude when it asks about the device, with the order to read it first.

The file is made from fragments, Markdown files named in `VIBE_AGENTS`, in
list order. Each fragment becomes a `##` section titled with its first line,
when that is a heading, or else with its file name. This layer's own
`vibe/AGENTS.md` (what devmode is, never stop vibe-ops, discard or keep) comes
first; set `VIBE_AGENTS_DEFAULT = "0"` to leave it out. `@MACHINE@`,
`@DISTRO_VERSION@`, `@VIBE_OPS_DIRS@` and `@VIBE_KERNEL_SERIES@` in a fragment
are replaced by their values. For qemux86-64 the layer adds
`vibe/qemux86-64.md`, on building and loading a kernel module and on trying a
kernel built from the device's own kernel source.

A BSP layer adds its own board procedures in its `conf/layer.conf` (use the
layer's short name for `mybsp`, the machine for `myboard`):

```
VIBE_AGENTS_DIR_mybsp := "${LAYERDIR}/vibe"
VIBE_AGENTS:append:myboard = " ${VIBE_AGENTS_DIR_mybsp}/myboard.md"
```

`:=` is needed because `LAYERDIR` is only known while `layer.conf` is read.
Without `:myboard` the fragment is added for every machine. Write fragments for
the tool: short, direct steps with the exact commands, using `###` headings.
The details are in `classes/vibe-agents.bbclass`.

## What is in the layer

- `recipes-vibe-ops/vibe-ops-yocto`: vibe-ops, listening on
  `/run/vibe-ops.sock`. About 80 KB.
- `recipes-vibe-ops/images`: `vibe-minimal-image`, and `vibe-sdk-image`, the
  image the SDK is built from.
- `recipes-vibe-ops/packagegroups/packagegroup-vibe-sdk`: what the SDK
  carries, from graphics, audio and AI to networking, Python, Node.js, Rust
  and Go. Only packages from layers in your build are included.
- `classes/vibe-agents.bbclass` and `vibe/`: the instructions for coding
  tools, see above.
- `recipes-kernel/vibe-kernel-source`: the patched source and `.config` of the
  image's kernel as one tarball (about 140 MB), built together with the SDK
  for any kernel recipe that inherits `kernel`. `VIBE_KERNEL_SOURCE = "0"` leaves it out.
- `classes/vibe-sdk-info.bbclass`: records the SDK and the package list in
  the image, and an index of every package's files in the SDK, so Claude can
  find which package has the file it needs.
- `recipes-pantahub/pantahub-devmode-agent`: the Pantahub agent, a Go program
  of about 6 MB.
- `recipes-demo/pantahub-demo-site`: a demo web page.

## Without Pantahub

vibe-ops works on its own. On the device:

```
vibe-ops call describe
vibe-ops call begin
vibe-ops call put '{"path":"usr/share/hello.txt","text":"hello\n"}'
vibe-ops call end '{"mode":"discard"}'
```

The operations are described in `SPEC.md` of vibe-ops-yocto. Any other
program, for example a connector to another service, can use the same socket.

## Requirements on your own device

- systemd, sysvinit or BusyBox init.
- overlayfs in the kernel. To check on the device: `grep overlay /proc/filesystems`.
  With linux-yocto, turn it on in `local.conf`:

  ```
  KERNEL_FEATURES:append = " features/overlayfs/overlayfs.scc"
  ```

- Free space in `/var/lib` for the devmode changes (`IMAGE_ROOTFS_EXTRA_SPACE`
  can add it).
- Network access to the Hub.

## Configuration

Set these in `local.conf`:

| Variable | Default | Meaning |
|----------|---------|---------|
| `VIBE_OPS_DIRS` | `/etc /usr` | Folders devmode may change |
| `VIBE_CONNECTOR` | `pantahub-devmode-agent` | Agent installed in `vibe-minimal-image`; empty for none |
| `PANTAHUB_HOST` | `api.pantahub.com` | Hub the agent connects to |
| `PANTAHUB_LOGS_UPLOAD` | `1` | `0` keeps the device's logs off the Hub |
| `VIBE_AGENTS`, `VIBE_AGENTS_DEFAULT` | empty, `1` | Fragments of `/etc/vibe-ops/AGENTS.md`; `0` leaves out this layer's general one |
| `VIBE_SDK_NAME`, `VIBE_SDK_VERSION` | `<sdk image>-<machine>`, `<distro version>-<build time>` | Name and version of the SDK |

## More builds

These three builds use scarthgap and need only poky. Plain `core-image-base` with the two packages, with systemd or sysvinit, and
a demo with lighttpd:

```
kas-container build kas/qemux86-64-minimal-systemd.yaml
kas-container build kas/qemux86-64-minimal-sysvinit.yaml
kas-container build kas/qemux86-64-demo.yaml
```

To share downloads and sstate between builds:

```
DL_DIR=~/yocto/downloads SSTATE_DIR=~/yocto/sstate kas-container build ...
```

The recipes fetch vibe-ops and the agent from the `main` branch of their
repositories, at the commit in `SRCREV`. To build your own changes instead,
clone them into this folder and add `kas/local-agent.yaml`, which builds from
`vibe-ops-yocto-src/` and `agent-src/`. A change there rebuilds them.

```
git clone https://github.com/pantacor/vibe-ops-yocto vibe-ops-yocto-src
git clone https://github.com/pantacor/pantahub-devmode-mqtt-agent agent-src
kas-container build kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml:kas/local-agent.yaml
```

## Smaller agent

To shrink the Pantahub agent to about 2.5 MB, pack it with UPX. Add the
meta-virtualization layer (for `upx-native`) and, in your own layer,
`recipes-pantahub/pantahub-devmode-agent/pantahub-devmode-agent_%.bbappend`:

```
DEPENDS += "upx-native"

do_install:append() {
    upx --best --lzma ${D}${bindir}/pantahub-devmode-agent
}

# Yocto strips after do_install, which breaks a packed binary
INHIBIT_PACKAGE_STRIP = "1"
INHIBIT_PACKAGE_DEBUG_SPLIT = "1"
```

It then starts more slowly and unpacks in RAM. A compressed root file system
such as squashfs-xz gets it to about 2.2 MB without UPX.

## Dependencies

- On wrynose: bitbake, openembedded-core, meta-yocto (meta-poky) and
  meta-openembedded (meta-oe, meta-python, meta-networking, meta-multimedia).
  kas fetches them with `kas/release/wrynose.yaml`.
- On scarthgap: poky and meta-openembedded, plus meta-tensorflow-lite for
  TensorFlow Lite in the SDK (its main branch does not support wrynose yet);
  `kas/release/scarthgap.yaml` fetches them.

## Contributing

Pull requests to this repository are welcome. Maintainer: Pantacor.

## License

The layer and vibe-ops are MIT (see `COPYING.MIT`), the Pantahub agent is
Apache-2.0.
