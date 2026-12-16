# Run in PowerShell on Windows 10/11 to build standalone JEELWindowsReceiver.exe
python -m pip install -r requirements.txt
pyinstaller --onefile --name JEELWindowsReceiver `
  --add-data "..\common\jeel_protocol.py;." `
  --add-data "..\..\web-controller;web-controller" `
  jeel_windows_receiver.py
Write-Host "Built dist\JEELWindowsReceiver.exe"
