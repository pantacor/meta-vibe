# meta-vibe

meta-vibe lets an AI coding tool such as Claude work on a running Yocto
device. Claude looks at the device, changes files and services, builds
software with the SDK made from the same image, and reads the logs. Every
change goes into a temporary overlay (devmode): you throw it away, or have
Claude turn it into a bitbake recipe.

- **Talk slides:** https://pantacor.github.io/meta-vibe/talk/
- **Companion page** (every step, a recorded session): https://pantacor.github.io/meta-vibe/

Want to try it? [Four steps on a QEMU device](#try-it-on-a-qemu-device).

## The vibe loop

An AI coding tool is only as good as its loop: change, run, look, change
again. On embedded Linux that loop usually takes an image build and a flash.
meta-vibe runs it on the running device instead. You ask in a chat, in
claude.ai or Claude Code. The change lands on the device in devmode. The
result comes back: the page the device now serves, the logs of the new
service. Claude looks and asks again.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/vibe-loop-dark.svg">
  <img src="docs/vibe-loop-light.svg" width="880" alt="The vibe loop: ask (a prompt), change (in devmode), result (the page, the logs), look (and ask again), between a chat with Claude and the running device. No board on your desk, no build machine, no image build, no flashing.">
</picture>

No board on your desk, no build machine, no image build, no flashing. The
image and its SDK come from a build that ran once, at the vendor or in CI.

## How it works

Claude reaches the device through the vibe-bridge in Pantahub, Pantacor's
hosted device service. It has two ends: an MCP connector for Claude, and an
MQTT server for the device. On the device, the connector (a Go program,
`pantahub-devmode-agent`) opens the connection to the MQTT server itself.
Next to them, Pantahub keeps a registry with
the SDK and the kernel source of each image, so Claude builds with exactly the
compiler and libraries the device has.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/vibe-bridge-dark.svg">
  <img src="docs/vibe-bridge-light.svg" width="880" alt="The vibe loop through the vibe-bridge in Pantahub: an MCP connector for Claude, an MQTT server for the device, and a registry with the SDK and the kernel source. The connector on the device opens the connection to the MQTT server.">
</picture>

You add the MCP connector to Claude once (step 1 below), and the device joins
your Pantahub account with `pantahub-devmode-agent register` and a link you
open in the browser (step 3).

## Inside the device

meta-vibe puts two programs on the device. The connector is generic: it speaks
MQTT to the Hub, passes the devmode operations on, and knows nothing about the
OS. Below it, on `/run/vibe-ops.sock`, is vibe-ops, a small C program that
knows the image's OS: whether init is systemd, sysvinit or BusyBox, how
devmode puts an overlay on `/etc` and `/usr`, and how to change files, restart
services, run commands and read logs. It needs no cloud. Any other connector,
for another service, can use the same socket.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/vibe-inside-dark.svg">
  <img src="docs/vibe-inside-light.svg" width="880" alt="Inside the device: the generic connector speaks MQTT to the Hub and passes the devmode operations over /run/vibe-ops.sock to vibe-ops, which knows the image's OS (init, the devmode overlay, files, services, commands, logs). Any other connector can use the same socket.">
</picture>

## Making your image ready

Three steps for whoever makes the image, and one thing that happens by itself.

1. **Include meta-vibe.** Add the layer to your build, then in `local.conf`:

   ```
   IMAGE_INSTALL:append = " vibe-ops-yocto pantahub-devmode-agent"
   IMAGE_CLASSES:append = " vibe-sdk-info vibe-agents"
   ```

   `vibe-sdk-info` records in the image which SDK belongs to it.
   `vibe-agents` writes the instructions of step 2 into the image; without it
   there is no `/etc/vibe-ops/AGENTS.md`.

2. **Write the instructions.** Each layer can add Markdown fragments with
   `VIBE_AGENTS`; the image carries them as `/etc/vibe-ops/AGENTS.md`, which
   the coding tool reads first. See [Instructions for coding
   tools](#instructions-for-coding-tools).

   ```
   VIBE_AGENTS:append:myboard = " ${VIBE_AGENTS_DIR_mybsp}/myboard.md"
   ```

3. **Publish the SDK and the kernel source** of that build to the registry.
   One command uploads both; it checks every file first and uploads nothing
   from another build:

   ```
   pvr sdk publish <image>-<machine>.sdk.json
   ```

- **Maybe: your own vibe-ops.** If your OS needs more than systemd, sysvinit
  or BusyBox init and overlayfs, any program that offers the operations of
  vibe-ops'
  [SPEC.md](https://github.com/pantacor/vibe-ops-yocto/blob/main/SPEC.md) on
  `/run/vibe-ops.sock` works with the same connector.
- **Done for you: the device names its SDK.** `vibe-sdk-info` writes
  `/etc/vibe-ops/sdk.json` into the image, vibe-ops reports it in `describe`,
  and Claude fetches exactly that SDK:

  ```
  vibe-ops call describe
  ```

## Try it on a QEMU device

The layer builds on Yocto wrynose (6.0, LTS) and on scarthgap (5.0, LTS). It is
tested on qemux86-64. These four steps build a QEMU device, connect it to
Pantahub and hand it to Claude.

The companion page, https://pantacor.github.io/meta-vibe/, has every step
ready to copy. If a step fails, ask at https://community.pantavisor.io.

### Before you start

- A Pantahub account: sign up at https://hub.pantacor.com.
- Claude: claude.ai with custom connectors, or Claude Code.
- kas 4.x or newer (`pip install kas` provides `kas-container`), and Docker
  or Podman.
- Room for a full Yocto build, about 150 GB of free disk. The first build
  takes a few hours: the SDK
  carries many libraries. Its installer is large (about 735 MB), and
  `pvr sdk publish` uploads it to the Hub.
- `pvr` 062 or newer, Pantahub's command line tool. Download it from
  https://github.com/pantavisor/pvr/releases (`pvr.<version>.linux.amd64.tar.gz`,
  or `linux.arm64`, `darwin.arm64` and so on). The tarball holds the single
  `pvr` program:
  ```
  curl -LO https://github.com/pantavisor/pvr/releases/download/062/pvr.062.linux.amd64.tar.gz
  mkdir -p ~/bin
  tar -xzf pvr.062.linux.amd64.tar.gz -C ~/bin pvr
  export PATH=~/bin:$PATH
  ```
- This layer:
  ```
  git clone https://github.com/pantacor/meta-vibe
  cd meta-vibe
  ```

### 1. Add the Pantahub MCP connector to Claude

In claude.ai, open Customize, Connectors
(https://claude.ai/customize/connectors), choose Add, then Add custom
connector, enter `https://api.pantahub.com/mcp`, and sign in with your
Pantahub account. Or, with Claude Code:

```
claude mcp add --transport http pantahub https://api.pantahub.com/mcp
```

Claude downloads the SDK from the Hub and uploads what it builds, so its
sandbox has to be allowed to reach the Hub. In claude.ai, go to Settings,
Capabilities, Allowed websites, press Manage and add `api.pantahub.com`.

### 2. Build the image and publish its SDK

In the `meta-vibe` folder:

```
kas-container build kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml
pvr login
pvr sdk publish build/tmp-vibe-wrynose/deploy/images/qemux86-64/vibe-minimal-image-qemux86-64.sdk.json
```

The build makes a small QEMU image, its SDK (the Yocto cross toolchain and
sysroot) and the source of the device's kernel with its configuration.
`pvr sdk publish` uploads the SDK
and the kernel source of that image to your account, so Claude can fetch the
ones that match your device. It checks every file first and stops, uploading
nothing, if one is missing, changed or from another build. Claude can also
build a kernel from the source: see "Try a new kernel" in
`vibe/qemux86-64.md`.

To build on scarthgap instead, use `kas/release/scarthgap.yaml` in place of
`kas/release/wrynose.yaml`; its files are then under `build/tmp-vibe/`, not
`build/tmp-vibe-wrynose/`.

For your own image, follow [Making your image ready](#making-your-image-ready).

### 3. Boot the device and connect it

Start the QEMU image. It keeps the terminal:

```
kas-container --runtime-args "--network host" shell kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml \
    -c "runqemu /work/build/tmp-vibe-wrynose/deploy/images/qemux86-64/vibe-minimal-image-qemux86-64.rootfs.qemuboot.conf nographic slirp"
```

QEMU runs without KVM here, so booting takes a few minutes. The device is up
when the terminal shows a `login:` prompt.

In a second terminal, log in as root (no password on this demo image) and
register the device with your account:

```
ssh -p 2222 root@localhost
pantahub-devmode-agent register --nick <a name for the device>
```

`register` prints a link, `https://hub.pantacor.com/claim?id=...&challenge=...`.
Open it, log in (two-factor login works there) and claim the device. The
command waits and prints `claimed: the device now belongs to <you>` and
`nick: <name>`; ask Claude to list your devices to see it.

- `--no-wait` prints the link and returns at once.
- `pantahub-devmode-agent rename <nick>` renames a claimed device later.
- `--user <name>` logs in with your password instead of the link, for
  accounts without two-factor login.
- The config key `hub.web` sets the web address the link uses (by default
  https://hub.pantacor.com for api.pantahub.com).

runqemu forwards ssh to localhost:2222 and the device's web server to
localhost:8888. If one of these ports is taken, it quietly picks the next
free one: check the QEMU output for `hostfwd=tcp:127.0.0.1:NNNN-:22` and use
that port. To stop QEMU, press Ctrl-A, then X, in its terminal.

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

## Reference

### Instructions for coding tools

An image can tell the coding tool how to work on it. The image carries
`/etc/vibe-ops/AGENTS.md`. vibe-ops shows it as `instructions` in `describe`,
the connector puts it into the device's metadata, and the Hub gives it to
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

### Requirements on your own device

- systemd, sysvinit or BusyBox init.
- overlayfs in the kernel. To check on the device: `grep overlay /proc/filesystems`.
  With linux-yocto, turn it on in `local.conf`:

  ```
  KERNEL_FEATURES:append = " features/overlayfs/overlayfs.scc"
  ```

- Free space in `/var/lib` for the devmode changes (`IMAGE_ROOTFS_EXTRA_SPACE`
  can add it).
- Network access to the Hub.

### Configuration

Set these in `local.conf`:

| Variable | Default | Meaning |
|----------|---------|---------|
| `VIBE_OPS_DIRS` | `/etc /usr` | Folders devmode may change |
| `VIBE_CONNECTOR` | `pantahub-devmode-agent` | Connector installed in `vibe-minimal-image`; empty for none |
| `PANTAHUB_HOST` | `api.pantahub.com` | Hub the connector connects to |
| `PANTAHUB_LOGS_UPLOAD` | `1` | `0` keeps the device's logs off the Hub |
| `VIBE_AGENTS`, `VIBE_AGENTS_DEFAULT` | empty, `1` | Fragments of `/etc/vibe-ops/AGENTS.md`; `0` leaves out this layer's general one |
| `VIBE_SDK_NAME`, `VIBE_SDK_VERSION` | `<sdk image>-<machine>`, `<distro version>-<build time>` | Name and version of the SDK |

### What is in the layer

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
- `recipes-pantahub/pantahub-devmode-agent`: the Pantahub connector
  ([pantahub-devmode-mqtt-agent](https://github.com/pantacor/pantahub-devmode-mqtt-agent)),
  a Go program of about 6 MB.
- `recipes-demo/pantahub-demo-site`: a demo web page.

### Without Pantahub

vibe-ops works on its own. On the device:

```
vibe-ops call describe
vibe-ops call begin
vibe-ops call put '{"path":"usr/share/hello.txt","text":"hello\n"}'
vibe-ops call end '{"mode":"discard"}'
```

The operations are described in
[SPEC.md](https://github.com/pantacor/vibe-ops-yocto/blob/main/SPEC.md) of
vibe-ops-yocto. Any other program, for example a connector to another
service, can use the same socket.

### More builds

These builds are optional. They use scarthgap and need only poky. Plain
`core-image-base` with the two packages, with systemd or sysvinit, and a demo
with lighttpd:

```
kas-container build kas/qemux86-64-minimal-systemd.yaml
kas-container build kas/qemux86-64-minimal-sysvinit.yaml
kas-container build kas/qemux86-64-demo.yaml
```

They build no SDK. For the demo image, add `kas/sdk.yaml` to build its SDK
(it lands in `build/tmp-demo/deploy/sdk/`):

```
kas-container build kas/qemux86-64-demo.yaml:kas/sdk.yaml
```

To share downloads and sstate between builds:

```
DL_DIR=~/yocto/downloads SSTATE_DIR=~/yocto/sstate kas-container build ...
```

The recipes fetch vibe-ops and the connector from the `main` branch of their
repositories, at the commit in `SRCREV`. To build your own changes instead,
clone them into this folder and add `kas/local-agent.yaml`, which builds from
`vibe-ops-yocto-src/` and `agent-src/`. A change there rebuilds them.

```
git clone https://github.com/pantacor/vibe-ops-yocto vibe-ops-yocto-src
git clone https://github.com/pantacor/pantahub-devmode-mqtt-agent agent-src
kas-container build kas/qemux86-64-vibe.yaml:kas/release/wrynose.yaml:kas/local-agent.yaml
```

### Smaller connector

To shrink the connector to about 2.5 MB, pack it with UPX. Add the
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

### Dependencies

- On wrynose: bitbake, openembedded-core, meta-yocto (meta-poky) and
  meta-openembedded (meta-oe, meta-python, meta-networking, meta-multimedia).
  kas fetches them with `kas/release/wrynose.yaml`.
- On scarthgap: poky and meta-openembedded, plus meta-tensorflow-lite for
  TensorFlow Lite in the SDK (its main branch does not support wrynose yet);
  `kas/release/scarthgap.yaml` fetches them.

## Contributing

Pull requests to this repository are welcome. Maintainer: Pantacor.

- The talk: the slides at https://pantacor.github.io/meta-vibe/talk/ and the
  companion page with every step at https://pantacor.github.io/meta-vibe/.
- Questions and discussion: https://community.pantavisor.io
- Bugs: GitHub issues on this repository.

## License

The layer and vibe-ops are MIT (see `COPYING.MIT`), the Pantahub connector is
Apache-2.0.
