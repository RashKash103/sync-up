# /// script
# requires-python = ">=3.10"
# dependencies = ["pyyaml", "pillow"]
# ///
"""Takes the documentation's screenshots in the sample world, with no internet.

    uv run docs/sample-data/capture.py [--only <shot>] [--page <slug>]

A patch's page names its shots in its front matter, under `capture:`, and uses them under
`shots:` or `screens:`:

    capture:
      glass-feed-on:
        settings: {sync_up_style: glass, sync_up_look_feed: true}
        open: https://www.reddit.com/r/SampleTrails/
        crop: [0, 0.1, 1, 0.55]        # left, top, right, bottom, as fractions of the screen
        dark: false
        tablet: false
    shots:
      sync_up_look_feed: {On: glass-feed-on.webp, Off: glass-feed-off.webp}

For each shot this force-stops the docs copy of Sync, writes the settings into its own settings
file, opens the address (a Reddit address, or Sync's `sync-settings://<screen>-<key>`), waits,
and keeps the crop in docs/site/shots/<name>.webp. The copy is com.laurencedawson.reddit_sync.docs,
patched with both bundles (see docs/sample-data/README.md), and every request it makes is answered
by docs/sample-data/proxy/sample_reddit.py, which this starts and stops itself.
"""

from __future__ import annotations

import argparse
import io
import os
import re
import socket
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

import yaml
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SHOTS = ROOT / "docs" / "site" / "shots"
PACKAGE = "com.laurencedawson.reddit_sync.docs"
PREFS = f"shared_prefs/{PACKAGE}_preferences.xml"
PROXY_PORT = 8080
INTENT = f"{PACKAGE}/com.laurencedawson.reddit_sync.ui.activities.IntentActivity"


def adb(*args: str, binary: bool = False, check: bool = False):
    result = subprocess.run(["adb", *args], capture_output=True, text=not binary, check=check)
    return result.stdout


def shell(command: str) -> str:
    return adb("shell", command)


# The shots each page asks for ----------------------------------------------------------------

def wanted(page: str | None) -> dict[str, dict]:
    shots: dict[str, dict] = {}
    files = sorted((ROOT / "docs" / "patches").glob("*.md"))
    files += sorted((ROOT / "docs" / "categories").glob("*.md"))
    for file in files:
        if page and file.stem != page:
            continue
        text = file.read_text(encoding="utf-8")
        if not text.startswith("---"):
            continue
        front = yaml.safe_load(text.split("---", 2)[1]) or {}
        for name, shot in (front.get("capture") or {}).items():
            shots[name] = {**shot, "page": file.stem}
        # `compare:` names a setting once, and is one shot per option: On and Off for a
        # switch, every choice for a list. The site pairs each with its option by the name.
        for key, base in (front.get("compare") or {}).items():
            row = SETTINGS.get(key)
            if row is None:
                raise SystemExit(f"{file.name} compares {key}, which is no setting")
            values = [True, False] if row["kind"] == "switch" else row.get("values") or []
            for value in values:
                settings = {**(base.get("settings") or {}), key: value}
                shots[compare_name(key, value)] = {**base, "settings": settings,
                                                   "page": file.stem}
    return shots


SETTINGS = {row["key"]: row for row in __import__("json").loads(
    (ROOT / "docs" / "settings-list.json").read_text(encoding="utf-8"))}


def compare_name(key: str, value) -> str:
    """The file a compared option is kept in, which the site works out the same way."""
    word = {True: "on", False: "off"}.get(value, str(value)) if isinstance(value, bool) else value
    return f"{key.removeprefix('sync_up_')}-{word}".replace("_", "-")


# Sync's settings, written while it is stopped ------------------------------------------------

#: Every key any shot sets, on any page. Each shot starts from the settings file with all of
#: them taken out, so one shot's settings are never left behind for the next.
TOUCHED: set[str] = set()

#: Keys whose absence means something to Sync, so the slate writes them rather than taking
#: them out: with no `show___onboarding` at all, Sync takes it for a first start and shows its
#: setup over every shot after the one that set it.
RESTING: dict = {"show___onboarding": False}

#: The account the copy is signed in as. Sync counts an account signed in where the app-wide
#: settings hold a refresh token, and hides what needs one otherwise (Join and Flairs over a
#: subreddit, voting, the inbox). Its settings stay in the app-wide file, since nothing ever
#: set up a file of the account's own, so every shot's settings are still read from there. The
#: proxy answers for the account: `/api/v1/me` names it and every token is accepted.
#: A shot with `signed_out: true` leaves both out.
SIGNED_IN: dict = {"username": "sample_reader", "refresh_token": "sample-refresh-token"}

#: Keys a shot may change through Sync's own screens rather than its settings, cleared before
#: every shot so the change is not carried into the next: the bars' lists, set in their sheet.
#: Sync's fingerprint locks are cleared as well, whatever any shot says: the emulator has no
#: fingerprint, so a lock left on by a trial shot closes Sync as it opens, and every shot after
#: it captures the home screen.
FORGOTTEN = ("sync_up_nav_", "biometric")


#: Settings files of ours any shot fills, by name. Each shot starts with every one of them
#: gone, and only the ones it names written afresh.
FILES: set[str] = set()


def element_for(root: ET.Element, key: str, value) -> None:
    if isinstance(value, list):
        kept = ET.SubElement(root, "set", name=key)
        for item in value:
            ET.SubElement(kept, "string").text = str(item)
    elif isinstance(value, bool):
        ET.SubElement(root, "boolean", name=key, value=str(value).lower())
    elif isinstance(value, int):
        ET.SubElement(root, "int", name=key, value=str(value))
    else:
        ET.SubElement(root, "string", name=key).text = str(value)


def put_file(path: str, root: ET.Element) -> None:
    data = b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + ET.tostring(root)
    staged = "/data/local/tmp/sync-docs-prefs.xml"
    subprocess.run(["adb", "shell", f"cat > {staged} && chmod 644 {staged}"], input=data,
                   check=True)
    shell(f"run-as {PACKAGE} cp {staged} {path}")
    shell(f"rm {staged}")


def write_settings(values: dict, files: dict | None = None, signed_in: bool = True) -> None:
    """Writes each value into the copy's own settings file, over a slate with every key any
    shot sets taken out. A boolean is written as one, a whole number as an int, a list as a
    set of strings, and anything else as text, as Sync stores each kind. `files` names other
    settings files to write whole, such as `sync_up_locks` for a PIN."""
    shell(f"am force-stop {PACKAGE}")
    current = adb("exec-out", "run-as", PACKAGE, "cat", PREFS)
    root = ET.fromstring(current) if current.strip() else ET.Element("map")
    for element in list(root):
        name = element.get("name") or ""
        if name in TOUCHED or name in SIGNED_IN or name.startswith(FORGOTTEN):
            root.remove(element)
    account = SIGNED_IN if signed_in else {}
    for key, value in {**account, **{k: v for k, v in RESTING.items() if k in TOUCHED},
                       **values}.items():
        for element in root.findall(f"*[@name='{key}']"):
            root.remove(element)
        element_for(root, key, value)
    put_file(PREFS, root)
    # Sync's caches, so nothing one shot fetched or drew is read back by the next: a comment
    # cached as filtered stays filtered, and the video player plays what it kept rather than
    # asking again. The account is in the settings, not here, so nothing of it is lost. A
    # translation is kept by us beside them and put back over the comment it was made from.
    shell(f"run-as {PACKAGE} sh -c 'rm -rf databases/db_reddit_sync databases/db_reddit_sync-* "
          f"databases/exoplayer_internal.db* cache/* files/sync-up-translated "
          f"shared_prefs/sync-up-translated.xml'")
    for name in FILES:
        shell(f"run-as {PACKAGE} rm -f shared_prefs/{name}.xml")
    for name, held in (files or {}).items():
        root = ET.Element("map")
        for key, value in held.items():
            element_for(root, key, value)
        put_file(f"shared_prefs/{name}.xml", root)


# The device ----------------------------------------------------------------------------------

def screen(dark: bool, tablet: bool) -> None:
    shell(f"cmd uimode night {'yes' if dark else 'no'}")
    if tablet:
        shell("wm size 2076x2152")
        shell("wm density 360")
    else:
        shell("wm size reset")
        shell("wm density reset")


def grab() -> Image.Image:
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True)))


def settle(most: float, least: float = 5) -> None:
    """Waits until the screen stops changing: three captures in a row that match, after at
    least `least` seconds and at most `most`. Three, so a blank screen that is still for a
    moment before the content arrives is not taken for a finished one. A screen that never
    stops (a playing video, a moving wave) simply takes the longest wait. The status bar is left
    out, since its clock and signal change on their own."""
    began = time.monotonic()
    time.sleep(least)
    before = None
    still = 0
    changes = []
    while time.monotonic() - began < most:
        now = grab().convert("L").resize((156, 246)).crop((0, 8, 156, 246))
        if before is not None:
            # Pixels that changed at all, so a small loading spinner counts as movement.
            changed = sum(1 for a, b in zip(now.getdata(), before.getdata()) if abs(a - b) > 8)
            changes.append(changed)
            still = still + 1 if changed < 12 else 0
            if still >= 2:
                print(f"  settled in {time.monotonic() - began:.1f}s")
                return
        before = now
        time.sleep(0.3)
    print(f"  never settled in {most:.0f}s: {changes[-6:]}")


def failed_to_load() -> bool:
    """Whether Sync is showing that a page failed to load."""
    shell("rm -f /sdcard/ui.xml")
    shell("uiautomator dump /sdcard/ui.xml")
    return "Error loading page" in shell("cat /sdcard/ui.xml")


def open_target(target: str) -> None:
    """Opens the shot's screen in a task of its own, cleared first: a force stop leaves the
    task behind, and opening into it brings back whatever the last shot left on top, such as
    the setup."""
    fresh = "-f 0x10008000"  # FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK
    if target == "feed":
        # Sync's own front page, opened as its icon opens it. A bare reddit.com address is not
        # one Sync claims, so Android hands it to the browser.
        launcher = shell("cmd package resolve-activity --brief -a android.intent.action.MAIN "
                         f"-c android.intent.category.LAUNCHER {PACKAGE}").strip().splitlines()[-1]
        shell(f"am start {fresh} -a android.intent.action.MAIN "
              f"-c android.intent.category.LAUNCHER -n {launcher}")
    elif target.startswith("sync-settings://"):
        shell(f"am start {fresh} -a android.intent.action.VIEW -d '{target}' -p {PACKAGE}")
    else:
        shell(f"am start {fresh} -a android.intent.action.VIEW -d '{target}' -n {INTENT}")


def step(command: str) -> None:
    """One of a shot's `then:` steps: a shell command, or `tap: <words>`, which taps the middle
    of whatever on the screen says exactly those words (or, failing that, starts with them),
    scrolling down to find it."""
    if not command.startswith("tap: "):
        shell(command)
        return
    words = command[5:]
    for attempt in range(8):
        if attempt:
            shell("input swipe 624 1400 624 800 400")
            time.sleep(1)
        shell("rm -f /sdcard/ui.xml")
        shell("uiautomator dump /sdcard/ui.xml")
        dump = shell("cat /sdcard/ui.xml")
        if "<hierarchy" in dump:
            nodes = list(ET.fromstring(dump[dump.index("<?xml") if "<?xml" in dump else 0:]
                         .encode()).iter("node"))
            for match in (lambda t: t == words, lambda t: t.startswith(words)):
                for node in nodes:
                    if match(node.get("text") or node.get("content-desc") or ""):
                        a, b, c, d = map(int, re.findall(r"\d+", node.get("bounds")))
                        shell(f"input tap {(a + c) // 2} {(b + d) // 2}")
                        return
    raise RuntimeError(f"nothing on the screen says {words!r}")


def take(shot: dict) -> Image.Image:
    settings = dict(shot.get("settings") or {})
    settings.setdefault("tablet_mode", bool(shot.get("tablet")))
    write_settings(settings, shot.get("files"), not shot.get("signed_out"))
    screen(bool(shot.get("dark")), bool(shot.get("tablet")))
    open_target(shot.get("open", "feed"))
    settle(float(shot.get("wait", 8)) + 4)
    for command in shot.get("then") or []:
        step(command)
        time.sleep(float(shot.get("between", 1.5)))
    if shot.get("then"):
        settle(6, least=0.5)
    front = adb("shell", "dumpsys activity activities | grep -m1 topResumedActivity")
    # `anywhere: true` is for a shot of Sync over something else, such as a video in a
    # small window over the home screen.
    if PACKAGE + "/" not in front and not shot.get("anywhere"):
        raise RuntimeError(f"something else is in front of Sync Docs: {front.strip()}")
    picture = grab()
    # Steps to put things back, such as letting go of a gesture held for the capture.
    for command in shot.get("after") or []:
        step(command)
    crop = shot.get("crop")
    if crop:
        w, h = picture.size
        picture = picture.crop((int(crop[0] * w), int(crop[1] * h), int(crop[2] * w),
                                int(crop[3] * h)))
    return picture


SCALES = ("animator_duration_scale", "transition_animation_scale", "window_animation_scale")


def record(shot: dict, out: Path) -> None:
    """A shot with `record:`: its steps recorded as a short silent video, with taps shown.

    The emulator draws only a few frames of a short animation and `screenrecord` keeps a dozen
    a second, so the animations are slowed `slowdown` times, the emulator's own recorder takes
    60 frames a second from the host, and the clip is sped back up to real time.
    """
    settings = dict(shot.get("settings") or {})
    settings.setdefault("tablet_mode", bool(shot.get("tablet")))
    write_settings(settings, shot.get("files"), not shot.get("signed_out"))
    screen(bool(shot.get("dark")), bool(shot.get("tablet")))
    open_target(shot.get("open", "feed"))
    time.sleep(float(shot.get("wait", 8)))
    # Steps that set the scene, before anything is recorded.
    for command in shot.get("then") or []:
        step(command)
        time.sleep(float(shot.get("between", 1.5)))
    # As a still asks: a recording of whatever else is in front is worse than none.
    front = adb("shell", "dumpsys activity activities | grep -m1 topResumedActivity")
    if PACKAGE + "/" not in front and not shot.get("anywhere"):
        raise RuntimeError(f"something else is in front of Sync Docs: {front.strip()}")
    spec = shot["record"]
    slowdown = int(spec.get("slowdown", 5))
    raw = out.with_suffix(".raw.webm")
    raw.unlink(missing_ok=True)
    shell("settings put system show_touches 1")
    for scale in SCALES:
        shell(f"settings put global {scale} {slowdown}")
    try:
        adb("emu", "screenrecord", "start", "--fps", "60", "--size", "720x1138",
            "--bit-rate", "16M", str(raw))
        time.sleep(1)
        for command in spec.get("steps") or []:
            step(command)
            time.sleep(float(spec.get("between", 1)) * slowdown)
        time.sleep(float(spec.get("seconds", 2)) * slowdown)
        adb("emu", "screenrecord", "stop")
        time.sleep(2)
    finally:
        for scale in SCALES:
            shell(f"settings put global {scale} 1")
        shell("settings put system show_touches 0")
    crop = shot.get("crop") or [0, 0, 1, 1]
    vf = (f"setpts=PTS/{slowdown},fps=30,crop=iw*{crop[2] - crop[0]}:ih*{crop[3] - crop[1]}:"
          f"iw*{crop[0]}:ih*{crop[1]},scale=trunc(iw/2)*2:trunc(ih/2)*2")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(raw), "-vf", vf, "-an",
                    "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "28", "-movflags",
                    "+faststart", str(out)], check=True)
    raw.unlink(missing_ok=True)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--only", help="take one shot, by name")
    parser.add_argument("--page", help="take one page's shots, by its file name")
    parser.add_argument("--spec", help="take the shots in this YAML file instead, as a page's "
                                       "capture: block, such as to reproduce a bug")
    parser.add_argument("--out", help="where to keep them, instead of docs/site/shots")
    args = parser.parse_args()
    every = wanted(None)
    TOUCHED.update(key for shot in every.values() for key in (shot.get("settings") or {}))
    TOUCHED.add("tablet_mode")
    FILES.update(name for shot in every.values() for name in (shot.get("files") or {}))
    shots = wanted(args.page)
    if args.spec:
        shots = {name: {**shot, "page": Path(args.spec).stem} for name, shot in
                 (yaml.safe_load(Path(args.spec).read_text(encoding="utf-8")) or {}).items()}
        TOUCHED.update(key for shot in shots.values() for key in (shot.get("settings") or {}))
    if args.only:
        shots = {k: v for k, v in shots.items() if k == args.only}
    if not shots:
        print("no shots to take")
        return 1
    if PACKAGE not in adb("shell", "pm list packages"):
        print(f"{PACKAGE} is not installed: see docs/sample-data/README.md")
        return 1

    # A proxy already answering is reused and left running, which is how a shot is worked out
    # by hand: start the proxy once, then try the shot as often as it takes.
    running = socket.socket().connect_ex(("127.0.0.1", PROXY_PORT)) == 0
    proxy = None if running else subprocess.Popen(
        ["uv", "run", "--with", "mitmproxy", "--with", "pillow", "--with", "pyyaml", "mitmdump",
         "-p", str(PROXY_PORT), "-s", str(ROOT / "docs/sample-data/proxy/sample_reddit.py"),
         "--set", "connection_strategy=lazy", "--set", "upstream_cert=false", "-q"],
        cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    shell(f"settings put global http_proxy 10.0.2.2:{PROXY_PORT}")
    shell("input keyevent WAKEUP")
    shell("svc power stayon true")
    time.sleep(4)
    # A warm-up: the first answers through a proxy just started are slow, so the feed is opened
    # once before anything is kept, and every picture it draws is drawn ahead.
    shell(f"am start -a android.intent.action.VIEW -d 'https://www.reddit.com/r/SampleTrails/' "
          f"-n {INTENT}")
    time.sleep(10)
    out = Path(args.out) if args.out else SHOTS
    out.mkdir(parents=True, exist_ok=True)
    try:
        failed = []
        for name, shot in shots.items():
            # One shot going wrong is reported and the rest are still taken.
            try:
                if shot.get("record"):
                    record(shot, out / f"{name}.mp4")
                    print(f"recorded {name} ({shot['page']})")
                    continue
                picture = take(shot)
                if failed_to_load():
                    # Sync now and then fails its first page after a cold start with its caches
                    # emptied; a second go loads it.
                    print(f"  {name}: the page failed to load, taking it again")
                    picture = take(shot)
                picture.save(out / f"{name}.webp", "WEBP", quality=78, method=6)
                print(f"took {name} ({shot['page']}) {picture.size[0]}x{picture.size[1]}")
            except Exception as error:
                failed.append(name)
                print(f"FAILED {name} ({shot['page']}): {error}")
        if failed:
            print(f"{len(failed)} failed: {', '.join(failed)}")
    finally:
        screen(False, False)
        shell(f"am force-stop {PACKAGE}")
        if proxy:
            # Every other app on the emulator goes back to the internet as it was.
            shell("settings put global http_proxy :0")
            proxy.terminate()
    return 0


if __name__ == "__main__":
    os.environ.setdefault("ANDROID_SERIAL", "emulator-5554")
    sys.exit(main())
