#!/usr/bin/env bash
set -euo pipefail
python3 -m pip install --user -r requirements.txt
echo "Granting non-root uinput access (requires sudo; re-login afterwards)..."
sudo groupadd -f input
sudo usermod -aG input "$USER"
echo 'KERNEL=="uinput", MODE="0660", GROUP="input", OPTIONS+="static_node=uinput"' | sudo tee /etc/udev/rules.d/99-jeel-uinput.rules >/dev/null
sudo udevadm control --reload-rules && sudo udevadm trigger
echo "Ready! Run: python3 jeel_linux_receiver.py"
