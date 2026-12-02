"""
Builds the Ridge Setup downloads for a GitHub release into dist/:
  Ridge-Setup-Windows.zip    Ridge Setup.bat + ridge-setup.ps1
  Ridge-Setup-Mac-Linux.zip  Ridge Setup.command + ridge-setup.sh (marked executable)
Usage: python -I tools/setup/package.py
"""
import os
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
DIST = os.path.join(HERE, '..', '..', 'dist')
FOLDER = 'Ridge Setup'


def pack(name, files):
    os.makedirs(DIST, exist_ok=True)
    path = os.path.join(DIST, name)
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for f, executable in files:
            info = zipfile.ZipInfo(f'{FOLDER}/{f}')
            info.compress_type = zipfile.ZIP_DEFLATED
            info.create_system = 3  # Unix, so the permissions below are honoured
            info.external_attr = (0o100755 if executable else 0o100644) << 16
            z.writestr(info, open(os.path.join(HERE, f), 'rb').read())
    print(name, os.path.getsize(path), 'bytes')


pack('Ridge-Setup-Windows.zip', [('Ridge Setup.bat', False), ('ridge-setup.ps1', False)])
pack('Ridge-Setup-Mac-Linux.zip', [('Ridge Setup.command', True), ('ridge-setup.sh', True)])
