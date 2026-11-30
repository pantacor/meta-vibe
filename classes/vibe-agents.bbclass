# Instructions for coding tools, written into the image as /etc/vibe-ops/AGENTS.md.
#
# vibe-ops shows the file as `instructions` in describe, the Pantahub connector
# puts it into device-meta, and the Hub hands it to the coding tool that works
# on the device. Use it for what a tool cannot know from the device: how this
# board builds and loads a kernel module, which folders matter, what must
# never be stopped.
#
# VIBE_AGENTS is a space separated list of fragments, as absolute paths to
# Markdown files. The file is the fragments in list order. Each one becomes a
# section: its first line, when it is a heading ("# Kernel modules"), is the
# section's title and is taken out of the text; a fragment without one is
# titled with its file name without the extension. Write the rest of a
# fragment with "###" headings, so it nests under its section. An empty list
# gives no file.
#
# This class adds layer vibe's own fragment, vibe/AGENTS.md (what devmode is on
# this image and how to work in it), first. Leave it out with
#   VIBE_AGENTS_DEFAULT = "0"
#
# In a fragment, @NAME@ is replaced by the value of NAME when NAME is in
# VIBE_AGENTS_VARS (MACHINE, DISTRO_VERSION, VIBE_OPS_DIRS, ...). A name that is
# not listed is left as written.
#
# How a BSP layer adds its own fragment. In the layer's conf/layer.conf (the
# same lines work on scarthgap and wrynose; use the layer's own short name in
# place of mybsp):
#
#   VIBE_AGENTS_DIR_mybsp := "${LAYERDIR}/vibe"
#   VIBE_AGENTS:append:myboard = " ${VIBE_AGENTS_DIR_mybsp}/myboard.md"
#
# `:=` is needed because LAYERDIR is only known while layer.conf is read; the
# fragment's path is then fixed for the build. Without `:myboard` the fragment
# is added for every machine. Any other place can append the same way, for
# example local.conf with an absolute path:
#
#   VIBE_AGENTS:append = " /home/me/notes/AGENTS.md"
#
# The image is rebuilt when a fragment changes.

VIBE_AGENTS ?= ""
VIBE_AGENTS_DEFAULT ?= "1"
VIBE_AGENTS_FILE ?= "${sysconfdir}/vibe-ops/AGENTS.md"
VIBE_AGENTS_VARS ?= "MACHINE DISTRO_VERSION VIBE_OPS_DIRS VIBE_KERNEL_SERIES"

def vibe_agents_list(d):
    files = []
    if d.getVar("VIBE_AGENTS_DEFAULT") != "0":
        files.append(d.getVar("VIBE_AGENTS_DIR_vibe") + "/AGENTS.md")
    for f in (d.getVar("VIBE_AGENTS") or "").split():
        if f not in files:
            files.append(f)
    return files

def vibe_agents_checksums(d):
    return " ".join("%s:True" % f for f in vibe_agents_list(d))

python vibe_agents_rootfs () {
    import os, re
    files = vibe_agents_list(d)
    if not files:
        return
    names = (d.getVar("VIBE_AGENTS_VARS") or "").split()
    def value(m):
        name = m.group(1)
        v = d.getVar(name) if name in names else None
        return m.group(0) if v is None else v
    sections = []
    for f in files:
        if not os.path.isabs(f) or not os.path.isfile(f):
            bb.fatal("VIBE_AGENTS: %s is not an absolute path to a file" % f)
        with open(f, encoding="utf-8") as fh:
            lines = fh.read().splitlines()
        title = os.path.splitext(os.path.basename(f))[0]
        if lines and re.match(r"#+\s+\S", lines[0]):
            title = re.sub(r"^#+\s+", "", lines[0]).strip()
            lines = lines[1:]
        body = re.sub(r"@([A-Za-z0-9_]+)@", value, "\n".join(lines)).strip("\n")
        sections.append("## %s\n\n%s\n" % (title, body))
    path = d.getVar("IMAGE_ROOTFS") + d.getVar("VIBE_AGENTS_FILE")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(sections))
}
vibe_agents_rootfs[vardeps] += "VIBE_AGENTS VIBE_AGENTS_DEFAULT VIBE_AGENTS_VARS VIBE_AGENTS_FILE ${VIBE_AGENTS_VARS}"

ROOTFS_POSTPROCESS_COMMAND += "vibe_agents_rootfs; "
# a changed fragment rebuilds the rootfs
do_rootfs[file-checksums] += "${@vibe_agents_checksums(d)}"
