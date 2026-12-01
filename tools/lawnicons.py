"""
Packs Lawnicons (https://github.com/LawnchairLauncher/lawnicons, Apache 2.0) into one compact asset
that Ridge draws itself: app/src/main/assets/lawnicons.txt.

Usage: python -I tools/lawnicons.py <unpacked lawnicons-develop folder>

Format, one record per line:
  P <package> <icon>                which icon an app uses (its most common one in Lawnicons' appfilter)
  I <icon>                          starts an icon (drawn on a 192 x 192 grid)
  s<width> <cap><join> <path data>  a stroked shape (cap and join: r round, b butt, s square, m miter, v bevel)
  f <path data>                     a filled shape
Icons with transforms or inline styles are left out; Ridge falls back to its own glyph for those.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

SRC = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'lawnicons.txt')
NS = '{http://www.w3.org/2000/svg}'
CAP = {'round': 'r', 'butt': 'b', 'square': 's'}
JOIN = {'round': 'r', 'miter': 'm', 'bevel': 'v'}
# TV editions of apps whose phone editions Lawnicons covers.
TV_ALIASES = {
    'com.amazon.amazonvideo.livingroom': 'amazon_prime_video',
    'com.netflix.ninja': 'netflix',
    'tv.wuaki.apptv': 'rakuten',
    'com.google.android.youtube.tvkids': 'youtube_kids',
    'com.google.android.youtube.tvmusic': 'youtube_music',
    'com.spotify.tv.android': 'spotify',
    'com.android.tv.settings': 'generic_settings',
    'com.apple.atve.androidtv.appletv': 'apple_tv',
    'com.hbo.hbonow': 'hbo_max',
    'com.wbd.stream': 'hbo_max',
    'com.crunchyroll.crunchyroid': 'crunchyroll',
    'tv.pluto.android': 'pluto_tv',
    'tv.twitch.android.app': 'twitch',
}
INHERIT = ('fill', 'stroke', 'stroke-width', 'stroke-linecap', 'stroke-linejoin')


class Skip(Exception):
    pass


def num(v):
    return float(v or 0)


def fmt(x):
    return ('%.2f' % x).rstrip('0').rstrip('.')


def shape_path(el):
    tag = el.tag.replace(NS, '')
    a = el.attrib
    if tag == 'path':
        return a['d']
    if tag in ('circle', 'ellipse'):
        cx, cy = num(a.get('cx')), num(a.get('cy'))
        rx = num(a.get('r') or a.get('rx'))
        ry = num(a.get('r') or a.get('ry'))
        return f'M{fmt(cx - rx)} {fmt(cy)}a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(2 * rx)} 0a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(-2 * rx)} 0z'
    if tag == 'rect':
        x, y, w, h = num(a.get('x')), num(a.get('y')), num(a['width']), num(a['height'])
        rx = a.get('rx'); ry = a.get('ry')
        rx = num(rx if rx is not None else ry); ry = num(ry if ry is not None else rx)
        rx = min(rx, w / 2); ry = min(ry, h / 2)
        if rx == 0:
            return f'M{fmt(x)} {fmt(y)}h{fmt(w)}v{fmt(h)}h{fmt(-w)}z'
        return (f'M{fmt(x + rx)} {fmt(y)}h{fmt(w - 2 * rx)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(ry)}'
                f'v{fmt(h - 2 * ry)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(ry)}h{fmt(-(w - 2 * rx))}'
                f'a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(-ry)}v{fmt(-(h - 2 * ry))}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(-ry)}z')
    raise Skip(tag)


def walk(el, style, out):
    if 'transform' in el.attrib or 'style' in el.attrib or 'stroke-dasharray' in el.attrib:
        raise Skip('transform/style')
    style = dict(style, **{k: el.attrib[k] for k in INHERIT if k in el.attrib})
    tag = el.tag.replace(NS, '')
    if tag in ('svg', 'g'):
        for child in el:
            walk(child, style, out)
        return
    if tag in ('defs', 'title', 'desc'):
        return
    d = ' '.join(shape_path(el).split())
    stroke = style.get('stroke', 'none') not in ('none', '')
    fill = style.get('fill', '#000') not in ('none', '')
    if fill:
        out.append(f'f {d}')
    if stroke:
        w = num(style.get('stroke-width', '1'))
        out.append(f"s{fmt(w)} {CAP.get(style.get('stroke-linecap'), 'b')}{JOIN.get(style.get('stroke-linejoin'), 'm')} {d}")


def main():
    svgs = os.path.join(SRC, 'svgs')
    icons, skipped = {}, 0
    for f in sorted(os.listdir(svgs)):
        if not f.endswith('.svg'):
            continue
        root = ET.parse(os.path.join(svgs, f)).getroot()
        if root.get('viewBox') not in (None, '0 0 192 192') or root.get('width', '192') != '192':
            skipped += 1
            continue
        try:
            lines = []
            walk(root, {}, lines)
            if lines:
                icons[f[:-4]] = lines
        except Skip:
            skipped += 1
    votes = {}
    text = open(os.path.join(SRC, 'app', 'assets', 'appfilter.xml'), encoding='utf-8').read()
    for m in re.finditer(r'<item[^>]*component="ComponentInfo\{([^}]+)\}"[^>]*drawable="([^"]+)"', text):
        comp, name = m.group(1), m.group(2)
        if name in icons and '/' in comp:
            pkg = votes.setdefault(comp.split('/')[0], {})
            pkg[name] = pkg.get(name, 0) + 1
    packages = {pkg: max(v, key=v.get) for pkg, v in votes.items()}
    packages.update({pkg: name for pkg, name in TV_ALIASES.items() if name in icons})
    used = set(packages.values())
    comps = [f'P {pkg} {name}' for pkg, name in sorted(packages.items())]
    with open(OUT, 'w', encoding='utf-8', newline='\n') as o:
        o.write('\n'.join(comps) + '\n')
        for name in sorted(used):
            o.write(f'I {name}\n' + '\n'.join(icons[name]) + '\n')
    print(f'{len(used)} icons, {len(comps)} packages, {skipped} left out -> {os.path.getsize(OUT) / 1e6:.1f} MB')


main()
