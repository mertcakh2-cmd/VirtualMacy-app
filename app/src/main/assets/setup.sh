#!/data/data/com.termux/files/usr/bin/bash
# VirtualMacy one-time VM preparation. Runs inside Termux.
# Usage: setup.sh <vm-id> <board-id> <disk-gb>
ID="$1"; BOARD="$2"; DISK_GB="$3"
LOGDIR="/sdcard/VirtualMacy/$ID"
mkdir -p "$LOGDIR"
LOG="$LOGDIR/setup.log"
: > "$LOG"
exec > >(tee -a "$LOG") 2>&1

step() { echo "[$(date +%T)] == $*"; }
fail() { echo "[$(date +%T)] !! $*"; echo "SETUP FAILED"; exit 1; }

VM="$HOME/virtualmacy/$ID"
mkdir -p "$VM" "$HOME/virtualmacy/_tools"
cd "$HOME/virtualmacy/_tools" || fail "cannot enter tools dir"

step "Installing packages"
pkg update -y || fail "pkg update failed"
pkg install -y git python wget qemu-utils || fail "base packages failed"
pkg install -y qemu-system-x86-64 || pkg install -y qemu-system-x86-64-headless || fail "qemu-system-x86-64 not available for this device"
command -v qemu-system-x86_64 >/dev/null || fail "qemu-system-x86_64 not found after install"
qemu-system-x86_64 --version | head -n1

step "Fetching OpenCore boot image (OSX-KVM)"
if [ ! -d OSX-KVM ]; then
  git clone --depth 1 https://github.com/kholia/OSX-KVM.git || fail "OSX-KVM clone failed"
fi
cp -f OSX-KVM/OpenCore/OpenCore.qcow2 "$VM/OpenCore.qcow2" || fail "OpenCore.qcow2 missing"

step "Fetching macrecovery"
if [ ! -d OpenCorePkg ]; then
  git clone --depth 1 --filter=blob:none --sparse https://github.com/acidanthera/OpenCorePkg.git || fail "OpenCorePkg clone failed"
  (cd OpenCorePkg && git sparse-checkout set Utilities/macrecovery) || fail "sparse checkout failed"
fi

step "Downloading macOS recovery image from Apple (board $BOARD)"
cd "$VM" || fail "cannot enter VM dir"
rm -rf com.apple.recovery.boot
python3 "$HOME/virtualmacy/_tools/OpenCorePkg/Utilities/macrecovery/macrecovery.py" \
  -b "$BOARD" -m 00000000000000000 download || fail "recovery download failed"
[ -f com.apple.recovery.boot/BaseSystem.dmg ] || fail "BaseSystem.dmg not produced"

step "Converting BaseSystem.dmg -> BaseSystem.img"
qemu-img convert -f dmg -O raw com.apple.recovery.boot/BaseSystem.dmg BaseSystem.img \
  || fail "dmg conversion failed"
rm -rf com.apple.recovery.boot

if [ ! -f disk.qcow2 ]; then
  step "Creating ${DISK_GB}G virtual disk"
  qemu-img create -f qcow2 disk.qcow2 "${DISK_GB}G" || fail "disk creation failed"
fi

step "Done. VM is ready: start it from VirtualMacy."
echo "SETUP COMPLETE"
