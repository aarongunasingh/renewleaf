"""Builds app/src/main/assets/brands.json from Simple Icons SVGs (CC0).

Usage: python tools/build_brands.py <folder with simple-icons svg files> <simple-icons.json>
"""
import json, math, re, sys
from pathlib import Path

svg_dir, meta = Path(sys.argv[1]), json.loads(Path(sys.argv[2]).read_text(encoding="utf-8"))
meta = meta if isinstance(meta, list) else meta["icons"]
BLACK, WHITE = ["#323232", "#000000"], ["#FFFFFF", "#F0F0F0"]

def capsule(x, y0, y1, r):
    return f"M{x-r} {y0+r}a{r} {r} 0 0 1 {2*r} 0V{y1-r}a{r} {r} 0 0 1 {-2*r} 0z"

def bar(x0, y0, x1, y1, r):
    """A round-ended stroke from one point to another."""
    n = math.hypot(x1 - x0, y1 - y0); dx, dy = (y1 - y0) / n * r, -(x1 - x0) / n * r
    return f"M{x0-dx:.2f} {y0-dy:.2f}A{r} {r} 0 0 1 {x0+dx:.2f} {y0+dy:.2f}L{x1+dx:.2f} {y1+dy:.2f}A{r} {r} 0 0 1 {x1-dx:.2f} {y1-dy:.2f}z"

def glyph(slug):
    return re.search(r'<path d="([^"]+)"', (svg_dir / f"{slug}.svg").read_text(encoding="utf-8")).group(1)

# The reference draws Notion's box with a plain N, so only the box comes from the official glyph.
subpaths = re.findall(r"[Mm][^Mm]+", glyph("notion"))
notion_box = subpaths[0] + subpaths[1] + subpaths[3]
def arc(p0, c, p1, w, n=14):
    """A round-ended stroke of width w along a quadratic curve."""
    left, right = [], []
    for i in range(n + 1):
        t = i / n
        x, y = ((1-t)**2*a + 2*t*(1-t)*b + t*t*d for a, b, d in zip(p0, c, p1))
        dx, dy = (2*(1-t)*(b-a) + 2*t*(d-b) for a, b, d in zip(p0, c, p1))
        k = w / 2 / math.hypot(dx, dy)
        left.append(f"{x+dy*k:.2f} {y-dx*k:.2f}"); right.append(f"{x-dy*k:.2f} {y+dx*k:.2f}")
    cap = f"A{w/2} {w/2} 0 0 1 "
    return "M" + "L".join(left) + cap + "L".join(reversed(right)) + cap + left[0] + "z"

def diamond(x, y, w=9.8, h=6.03):
    return f"M{x-w/2:.2f} {y}L{x} {y-h/2:.2f}L{x+w/2:.2f} {y}L{x} {y+h/2:.2f}z"
# key, name, background gradient, layers, glyph size as a fraction of the tile, viewport
brands = [
    ("notion", "Notion", WHITE, [["#000000", notion_box], ["#000000", bar(10.3, 18.7, 10.3, 11.0, 1.3)], ["#000000", bar(10.3, 11.0, 16.9, 18.0, 1.3)], ["#000000", bar(16.9, 18.0, 16.9, 10.4, 1.3)]], .80, 24, 24),
    ("googleone", "Google One", WHITE, [
        ["#FA2D42", "M5.35 10.9a1.95 1.95 0 0 1 .25 -2.75L11.4 3.3a1.95 1.95 0 0 1 2.5 3L8.1 11.15a1.95 1.95 0 0 1 -2.75 -.25z"],
        ["#0A84FF", capsule(13.3, 2.9, 21.2, 1.95)], ["#30D158", capsule(13.3, 2.9, 15.8, 1.95)], ["#FFCC00", capsule(13.3, 2.9, 9.9, 1.95)]], .92, 24, 24),
    ("spotify", "Spotify", BLACK, [
        ["#1ED760", "M2.05 12a9.9 9.9 0 1 0 19.8 0a9.9 9.9 0 1 0 -19.8 0z"], ["#000000", arc((5.4, 8.2), (12.1, 5.25), (18.8, 9.9), 1.75)],
        ["#000000", arc((6.1, 11.75), (11.95, 9.53), (17.8, 13.2), 1.45)], ["#000000", arc((6.9, 15.2), (11.8, 13.45), (16.7, 16.7), 1.2)]], 1, 24, 24),
    ("figma", "Figma", BLACK, [
        ["#F24E1E", "M0 9.5A9.5 9.5 0 0 1 9.5 0H19V19H9.5A9.5 9.5 0 0 1 0 9.5z"], ["#FF7262", "M19 0H28.5A9.5 9.5 0 0 1 28.5 19H19z"],
        ["#A259FF", "M0 28.5A9.5 9.5 0 0 1 9.5 19H19V38H9.5A9.5 9.5 0 0 1 0 28.5z"], ["#1ABCFE", "M19 28.5A9.5 9.5 0 0 1 38 28.5A9.5 9.5 0 0 1 19 28.5z"],
        ["#0ACF83", "M0 47.5A9.5 9.5 0 0 1 9.5 38H19V47.5A9.5 9.5 0 0 1 0 47.5z"]], .76, 38, 57),
    ("dropbox", "Dropbox", ["#3E8DFF", "#0061FE"], [["#FFFFFF", "".join(diamond(*c) for c in ((7.0, 6.03), (16.8, 6.03), (7.0, 12.05), (16.8, 12.05), (11.9, 18.5)))]], 1, 24, 24),
    ("gym", "Gym", ["#74A988", "#5F9475"], [
        ["#FFFFFF", capsule(5.4, 9.0, 15.0, .9)], ["#FFFFFF", capsule(8.4, 7.6, 16.4, 1.3)], ["#FFFFFF", "M10.4 10.8H13.6V13.2H10.4z"],
        ["#FFFFFF", capsule(15.6, 7.6, 16.4, 1.3)], ["#FFFFFF", capsule(18.6, 9.0, 15.0, .9)]], 1, 24, 24),
    ("netflix", "Netflix", BLACK, [["#B3000F", "M0 0H36V153H0z M64 0H100V153H64z"], ["#F90B16", "M0 0H36L100 153H64z"]], .686, 100, 153),
]
# slug: (display name, background override, glyph colour override)
simple = {
    "youtube": ("YouTube", WHITE, "#FF0000"), "youtubemusic": ("YouTube Music", WHITE, "#FF0000"), "applemusic": ("Apple Music", None, None),
    "appletv": ("Apple TV", BLACK, None), "icloud": ("iCloud", WHITE, "#3693F3"), "github": ("GitHub", BLACK, None), "githubcopilot": ("GitHub Copilot", BLACK, None),
    "claude": ("Claude", None, None), "googlegemini": ("Google Gemini", WHITE, "#4285F4"), "cursor": ("Cursor", BLACK, None), "perplexity": ("Perplexity", None, None),
    "1password": ("1Password", None, None), "bitwarden": ("Bitwarden", None, None), "nordvpn": ("NordVPN", None, None), "expressvpn": ("ExpressVPN", None, None),
    "protonmail": ("Proton", None, None), "discord": ("Discord", None, None), "twitch": ("Twitch", None, None), "patreon": ("Patreon", BLACK, None),
    "duolingo": ("Duolingo", None, "#FFFFFF"), "headspace": ("Headspace", WHITE, "#F47D31"), "strava": ("Strava", None, None), "peloton": ("Peloton", BLACK, "#FFFFFF"),
    "playstation": ("PlayStation Plus", None, None), "hbomax": ("HBO Max", BLACK, None), "paramountplus": ("Paramount+", None, None), "crunchyroll": ("Crunchyroll", None, None),
    "audible": ("Audible", None, None), "medium": ("Medium", BLACK, None), "substack": ("Substack", None, None), "newyorktimes": ("New York Times", WHITE, "#000000"),
    "grammarly": ("Grammarly", None, None), "evernote": ("Evernote", WHITE, "#00A82D"), "todoist": ("Todoist", None, None), "obsidian": ("Obsidian", None, None),
    "linear": ("Linear", None, None), "vercel": ("Vercel", BLACK, None), "cloudflare": ("Cloudflare", WHITE, "#F38020"), "zoom": ("Zoom", None, None),
    "soundcloud": ("SoundCloud", None, None), "tidal": ("Tidal", BLACK, None), "deezer": ("Deezer", None, None), "x": ("X", BLACK, None), "uber": ("Uber One", BLACK, None),
    "doordash": ("DashPass", None, None), "instacart": ("Instacart+", None, None), "squarespace": ("Squarespace", BLACK, None), "shopify": ("Shopify", None, None),
    "telegram": ("Telegram", None, None), "snapchat": ("Snapchat+", None, "#000000"), "plex": ("Plex", BLACK, "#EBAF00"), "lastpass": ("LastPass", None, None),
    "dashlane": ("Dashlane", None, None), "backblaze": ("Backblaze", None, None),
}
colour = {re.sub(r"[^a-z0-9]", "", i["title"].lower().replace("+", "plus")): i["hex"] for i in meta}

def lighten(hex_, k=.18):
    return "#" + "".join(f"{round(int(hex_[i:i+2],16)+(255-int(hex_[i:i+2],16))*k):02X}" for i in (0, 2, 4))

for slug, (name, bg, fg) in sorted(simple.items(), key=lambda x: x[1][0].lower()):
    if not (svg_dir / f"{slug}.svg").exists(): print("skipped, no glyph:", slug); continue
    h = colour.get(slug, "444444")
    light = (int(h[:2],16)*.299 + int(h[2:4],16)*.587 + int(h[4:],16)*.114) > 186
    brands.append((slug, name, bg or [lighten(h), "#" + h], [[fg or ("#111111" if light else "#FFFFFF"), glyph(slug)]], .62, 24, 24))

out = [dict(key=k, name=n, bg=b, layers=l, size=s, w=w, h=h) for k, n, b, l, s, w, h in brands]
Path("app/src/main/assets/brands.json").write_text(json.dumps(out, separators=(",", ":")), encoding="utf-8")
print(len(out), "brands,", Path("app/src/main/assets/brands.json").stat().st_size // 1024, "KB")
