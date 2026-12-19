#!/usr/bin/env bash
# Publish VirtualMacy to GitHub using the gh CLI (works in Termux).
#   pkg install git gh && gh auth login
set -e
NAME="${1:-VirtualMacy}"
git init -b main 2>/dev/null || git init
git add -A
git commit -m "VirtualMacy: macOS VM manager for Android" || true
gh repo create "$NAME" --public --source=. --remote=origin --push \
  --description "Android app that creates and runs macOS VMs through QEMU in Termux"
echo "Published. The Actions tab will build the APK."
