"""
Turns minimal-tv-icons (https://github.com/Mortisshadow/minimal-tv-icons, MIT) into round icons for
Ridge's On colour style: app/src/main/assets/tvicons/<name>.png plus map.txt (package name to icon).

The pack's icons are 16:9 Apple TV tiles: an app's logo on a vertical gradient. Each logo is lifted off its
tile (pixels kept in proportion to how far they are from the tile's gradient), scaled to sit inside a circle,
and put back on the same gradient stretched to the circle, so wide logos (Prime's smile) aren't cut off.

Usage: tools/.venv/Scripts/python -I tools/tv_icons.py <folder of the pack's soft/1280x720 PNGs>
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

SRC = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'tvicons')
PX = 192
FILL = 0.66  # the logo's half-diagonal reaches about this share of the circle

# Pack icon name -> TV (and phone) package names. Only apps whose identity is certain are listed.
PACKAGES = {
    'stremio': ['com.stremio.one'],
    'disney': ['com.disney.disneyplus'],
    'amazon-prime': ['com.amazon.amazonvideo.livingroom', 'com.amazon.avod.thirdpartyclient'],
    'Youtube': ['com.google.android.youtube.tv', 'com.google.android.youtube'],
    'YoutubeKids': ['com.google.android.youtube.tvkids', 'com.google.android.apps.youtube.kids'],
    'YoutubeMusic': ['com.google.android.youtube.tvmusic', 'com.google.android.apps.youtube.music'],
    'bbc-iplayer': ['bbc.iplayer.android'],
    'Netflix': ['com.netflix.ninja', 'com.netflix.mediaclient'],
    'vlc': ['org.videolan.vlc'],
    'settings': ['com.android.tv.settings'],
    'Plex': ['com.plexapp.android'],
    'Jellyfin': ['org.jellyfin.androidtv'],
    'kodi': ['org.xbmc.kodi'],
    'spotify': ['com.spotify.tv.android'],
    'twitch': ['tv.twitch.android.app'],
    'crunchyroll': ['com.crunchyroll.crunchyroid'],
    'hbo-max': ['com.wbd.stream', 'com.hbo.hbonow'],
    'paramount': ['com.cbs.ott'],
    'emby': ['tv.emby.embyatv'],
    'tivimate': ['ar.tvplayer.tv'],
    'moonlight': ['com.limelight'],
    'cloudstream': ['com.lagradost.cloudstream3'],
    'ProtonVPN': ['ch.protonvpn.android'],
    'mullvad-vpn': ['net.mullvad.mullvadvpn'],
    'nord-vpn': ['com.nordvpn.android'],
    'adguard': ['com.adguard.android'],
    'localsend': ['org.localsend.localsend_app'],
}


def round_mask(n):
    m = Image.new('L', (n * 4, n * 4), 0)
    ImageDraw.Draw(m).ellipse((0, 0, n * 4 - 1, n * 4 - 1), fill=255)
    return m.resize((n, n), Image.LANCZOS)


def round_icon(path):
    t = np.asarray(Image.open(path).convert('RGB')).astype(np.float32)
    h, w, _ = t.shape
    col = (t[:, :8].mean(axis=1) + t[:, -8:].mean(axis=1)) / 2  # the tile's vertical gradient
    diff = np.sqrt(((t - col[:, None, :]) ** 2).sum(axis=2)) / 441
    alpha = np.clip((diff - 0.04) / 0.12, 0, 1)
    ys, xs = np.where(alpha > 0.5)
    y0, y1, x0, x1 = ys.min(), ys.max(), xs.min(), xs.max()
    cy, cx = (y0 + y1) / 2, (x0 + x1) / 2
    k = (PX * FILL / 2) / max(np.hypot(x1 - x0, y1 - y0) / 2, 1) * 1.25
    k = min(k, PX * 0.78 / max(x1 - x0, y1 - y0))
    logo = Image.fromarray(np.dstack([t, alpha * 255]).astype(np.uint8), 'RGBA').resize((round(w * k), round(h * k)), Image.LANCZOS)
    grad = Image.fromarray(np.repeat(col[:, None, :], 4, axis=1).astype(np.uint8), 'RGB').resize((PX, PX), Image.BILINEAR)
    base = grad.convert('RGBA')
    base.alpha_composite(logo, (round(PX / 2 - cx * k), round(PX / 2 - cy * k)))
    out = Image.new('RGBA', (PX, PX))
    out.paste(base, (0, 0), round_mask(PX))
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    lines = []
    for name, pkgs in PACKAGES.items():
        src = os.path.join(SRC, name + '.png')
        if not os.path.exists(src):
            print('missing', name)
            continue
        file = name.lower() + '.png'
        round_icon(src).save(os.path.join(OUT, file), optimize=True)
        lines += [f'{p} {file}' for p in pkgs]
    with open(os.path.join(OUT, 'map.txt'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    size = sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT))
    print(f'{len(PACKAGES)} icons, {len(lines)} packages, {size / 1e3:.0f} KB')


main()
