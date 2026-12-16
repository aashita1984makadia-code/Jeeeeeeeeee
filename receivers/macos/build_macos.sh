#!/usr/bin/env bash
set -euo pipefail
python3 -m pip install -r requirements.txt
pyinstaller --onefile --windowed --name JEELMacReceiver \
  --add-data "../common/jeel_protocol.py:." \
  --add-data "../../web-controller:web-controller" \
  jeel_macos_receiver.py
echo "Built dist/JEELMacReceiver.app"
