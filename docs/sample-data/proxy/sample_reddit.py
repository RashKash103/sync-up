"""Answers Sync as Reddit would, from the sample world, and never reaches the internet.

    uv run --with mitmproxy --with pillow --with pyyaml mitmdump -p 8080 \
        -s docs/sample-data/proxy/sample_reddit.py \
        --set connection_strategy=lazy --set upstream_cert=false

The world is docs/sample-data/world/world.yml: invented subreddits, users, posts, and comments.
Every request is answered here: what the world covers, with JSON shaped as Reddit's, and
everything else with a 404 that is logged, so a screen that asks for something new says so.
`connection_strategy=lazy` and `upstream_cert=false` keep mitmproxy from opening a connection to
the real host, even to copy its certificate.

Pictures are drawn rather than stored: an address such as
`https://i.redd.it/sample-mountains-11-1600x1200.png` names a scene, a seed, and a size, and the
same address always draws the same picture.
"""

from __future__ import annotations

import io
import json
import logging
import random
import re
import time
from pathlib import Path

import yaml
from mitmproxy import http
from PIL import Image, ImageDraw, ImageFilter

WORLD = Path(__file__).resolve().parents[1] / "world" / "world.yml"
#: Every request nothing here answered, one per line, for a capture run to report.
UNANSWERED = Path(__file__).resolve().parents[1] / "build" / "unanswered.log"
NOW = time.time()


def world() -> dict:
    return yaml.safe_load(WORLD.read_text(encoding="utf-8"))


# Pictures ------------------------------------------------------------------------------------

def picture_url(spec: dict, width: int = 1600, height: int = 1200,
                host: str = "i.redd.it") -> str:
    return f"https://{host}/sample-{spec['scene']}-{spec['seed']}-{width}x{height}.png"


def _sky(draw: ImageDraw.ImageDraw, w: int, h: int, top: tuple, bottom: tuple) -> None:
    for y in range(h):
        t = y / max(h - 1, 1)
        draw.line([(0, y), (w, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))


def draw_scene(scene: str, seed: int, w: int, h: int) -> bytes:
    rng = random.Random(seed * 7919 + hash(scene) % 1000)
    image = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(image)
    if scene == "mountains":
        _sky(d, w, h, (rng.randint(40, 90), rng.randint(70, 120), 170), (250, 190, 140))
        d.ellipse([w * .62, h * .18, w * .72, h * .18 + w * .1], fill=(255, 236, 190))
        for layer, shade in enumerate([(70, 80, 110), (50, 62, 88), (34, 44, 62)]):
            base = h * (.55 + layer * .13)
            points = [(0, h)]
            x = 0
            while x < w:
                points.append((x, base - rng.uniform(.05, .3) * h * (1 - layer * .2)))
                x += rng.uniform(.08, .2) * w
            points += [(w, base), (w, h)]
            d.polygon(points, fill=shade)
    elif scene == "bread":
        _sky(d, w, h, (92, 64, 44), (58, 38, 26))
        cx, cy, r = w / 2, h * .55, min(w, h) * .34
        d.ellipse([cx - r * 1.2, cy - r * .8, cx + r * 1.2, cy + r * .8], fill=(196, 132, 68))
        d.ellipse([cx - r * 1.05, cy - r * .7, cx + r * 1.05, cy + r * .62], fill=(222, 166, 96))
        for _ in range(4):
            x = cx + rng.uniform(-.6, .6) * r
            d.arc([x - r * .5, cy - r * .6, x + r * .5, cy + r * .2], 200, 340,
                  fill=(245, 214, 160), width=max(4, int(r * .05)))
    elif scene == "garden":
        _sky(d, w, h, (170, 210, 235), (235, 245, 220))
        d.rectangle([0, h * .7, w, h], fill=(110, 78, 52))
        for _ in range(9):
            x = rng.uniform(.05, .95) * w
            top = h * rng.uniform(.25, .55)
            d.line([(x, h * .7), (x, top)], fill=(70, 120, 50), width=max(3, w // 160))
            for _ in range(5):
                lx, ly = x + rng.uniform(-.06, .06) * w, rng.uniform(top, h * .68)
                d.ellipse([lx - w * .03, ly - h * .02, lx + w * .03, ly + h * .02],
                          fill=(rng.randint(60, 110), rng.randint(140, 190), 60))
            if rng.random() < .6:
                d.ellipse([x - w * .025, top - w * .025, x + w * .025, top + w * .025],
                          fill=(220, rng.randint(40, 90), 50))
    else:  # circuit
        _sky(d, w, h, (16, 72, 58), (10, 44, 36))
        for _ in range(40):
            x, y = rng.uniform(0, w), rng.uniform(0, h)
            x2 = x + rng.choice([-1, 1]) * rng.uniform(.05, .25) * w
            d.line([(x, y), (x2, y)], fill=(200, 170, 80), width=max(2, w // 300))
            d.line([(x2, y), (x2, y + rng.uniform(-.2, .2) * h)], fill=(200, 170, 80),
                   width=max(2, w // 300))
        for _ in range(6):
            x, y = rng.uniform(.1, .8) * w, rng.uniform(.1, .8) * h
            d.rectangle([x, y, x + w * .12, y + h * .1], fill=(28, 28, 32))
    image = image.filter(ImageFilter.GaussianBlur(radius=max(1, w // 800)))
    out = io.BytesIO()
    image.save(out, "PNG", optimize=True)
    return out.getvalue()


_drawn: dict[str, bytes] = {}


def serve_picture(flow: http.HTTPFlow) -> bool:
    match = re.search(r"/sample-([a-z]+)-(\d+)-(\d+)x(\d+)\.png", flow.request.path)
    if not match:
        return False
    key = match.group(0)
    if key not in _drawn:
        scene, seed, w, h = match.group(1), int(match.group(2)), int(match.group(3)), int(
            match.group(4))
        _drawn[key] = draw_scene(scene, seed, min(w, 2400), min(h, 2400))
    flow.response = http.Response.make(200, _drawn[key], {"Content-Type": "image/png",
                                                          "Cache-Control": "max-age=86400"})
    return True


def serve_avatar(flow: http.HTTPFlow, color: str) -> bool:
    image = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(image)
    d.ellipse([0, 0, 255, 255], fill=color)
    d.ellipse([88, 60, 168, 140], fill="white")
    d.ellipse([56, 150, 200, 280], fill="white")
    out = io.BytesIO()
    image.save(out, "PNG")
    flow.response = http.Response.make(200, out.getvalue(), {"Content-Type": "image/png"})
    return True


# Reddit's shapes ----------------------------------------------------------------------------

def created(hours: float) -> float:
    return float(int(NOW - hours * 3600))


def subreddit_data(name: str, sub: dict) -> dict:
    return {
        "display_name": name, "display_name_prefixed": f"r/{name}", "name": f"t5_{name.lower()}",
        "id": name.lower(), "title": sub["title"], "public_description": sub["description"],
        "description": sub["description"], "subscribers": sub["subscribers"],
        "active_user_count": None, "accounts_active": None, "over18": False,
        "subreddit_type": "public", "url": f"/r/{name}/", "created_utc": created(24 * 2000),
        "key_color": sub["color"], "primary_color": sub["color"], "banner_background_color": sub["color"],
        "icon_img": picture_url(sub["icon"], 256, 256, "styles.redditmedia.com"),
        "community_icon": picture_url(sub["icon"], 256, 256, "styles.redditmedia.com"),
        "banner_img": picture_url(sub["banner"], 1600, 400, "styles.redditmedia.com"),
        "banner_background_image": picture_url(sub["banner"], 1600, 400, "styles.redditmedia.com"),
        "mobile_banner_image": picture_url(sub["banner"], 1600, 400, "styles.redditmedia.com"),
        "user_is_subscriber": False, "user_is_moderator": False, "user_has_favorited": False,
        "suggested_comment_sort": None, "lang": "en", "wiki_enabled": False,
        "submission_type": "any", "allow_images": True, "allow_videos": True,
        "spoilers_enabled": True, "link_flair_enabled": True, "user_flair_enabled_in_sr": False,
    }


def post_data(post: dict, worlds: dict) -> dict:
    sub = post["subreddit"]
    pid = post["id"]
    permalink = f"/r/{sub}/comments/{pid}/{re.sub(r'[^a-z0-9]+', '_', post['title'].lower())[:40].strip('_')}/"
    data = {
        "id": pid, "name": f"t3_{pid}", "title": post["title"], "author": post["author"],
        "author_fullname": f"t2_{post['author']}", "subreddit": sub,
        "subreddit_name_prefixed": f"r/{sub}", "subreddit_id": f"t5_{sub.lower()}",
        "subreddit_type": "public", "subreddit_subscribers": worlds["subreddits"][sub]["subscribers"],
        "score": post["score"], "ups": post["score"], "downs": 0, "upvote_ratio": 0.97,
        "num_comments": count_comments(post.get("comments", [])), "created_utc": created(post["hours"]),
        "created": created(post["hours"]), "permalink": permalink, "edited": False,
        "over_18": False, "spoiler": False, "stickied": False, "locked": False, "archived": False,
        "hidden": False, "saved": False, "clicked": False, "visited": False, "likes": None,
        "is_video": False, "is_gallery": False, "is_self": False, "is_original_content": False,
        "is_meta": False, "is_crosspostable": True, "pinned": False, "quarantine": False,
        "distinguished": None, "gilded": 0, "total_awards_received": 0, "all_awardings": [],
        "awarders": [], "media": None, "secure_media": None, "media_embed": {},
        "secure_media_embed": {}, "selftext": "", "selftext_html": None,
        "link_flair_text": post.get("flair"), "link_flair_type": "text",
        "link_flair_richtext": [], "link_flair_background_color": "",
        "link_flair_text_color": "dark", "author_flair_text": None, "author_flair_richtext": [],
        "author_flair_type": "text", "author_premium": False, "num_crossposts": 0,
        "suggested_sort": None, "thumbnail_height": None, "thumbnail_width": None,
        "send_replies": True, "contest_mode": False, "whitelist_status": "all_ads",
    }
    if "picture" in post:
        url = picture_url(post["picture"])
        data.update({
            "url": url, "url_overridden_by_dest": url, "domain": "i.redd.it", "post_hint": "image",
            "thumbnail": picture_url(post["picture"], 140, 105),
            "thumbnail_width": 140, "thumbnail_height": 105,
            "preview": {"enabled": True, "images": [{
                "id": pid, "variants": {},
                "source": {"url": url, "width": 1600, "height": 1200},
                "resolutions": [{"url": picture_url(post["picture"], w, w * 3 // 4),
                                 "width": w, "height": w * 3 // 4} for w in (108, 216, 320, 640, 960)],
            }]},
        })
    elif "link" in post:
        domain = re.sub(r"^https?://([^/]+).*$", r"\1", post["link"])
        data.update({"url": post["link"], "url_overridden_by_dest": post["link"],
                     "domain": domain, "post_hint": "link", "thumbnail": "default"})
    else:
        data.update({"url": f"https://www.reddit.com{permalink}", "domain": f"self.{sub}",
                     "is_self": True, "selftext": post.get("text", ""), "thumbnail": "self",
                     "post_hint": "self"})
    return data


def count_comments(comments: list) -> int:
    return sum(1 + count_comments(c.get("replies", [])) for c in comments)


def comment_data(comment: dict, post: dict, parent: str, depth: int) -> dict:
    replies = [comment_data(r, post, f"t1_{comment['id']}", depth + 1)
               for r in comment.get("replies", [])]
    return {"kind": "t1", "data": {
        "id": comment["id"], "name": f"t1_{comment['id']}", "author": comment["author"],
        "author_fullname": f"t2_{comment['author']}", "body": comment["body"],
        "body_html": None, "score": comment["score"], "ups": comment["score"], "downs": 0,
        "created_utc": created(comment["hours"]), "created": created(comment["hours"]),
        "parent_id": parent, "link_id": f"t3_{post['id']}", "subreddit": post["subreddit"],
        "subreddit_id": f"t5_{post['subreddit'].lower()}", "depth": depth,
        "permalink": f"/r/{post['subreddit']}/comments/{post['id']}/_/{comment['id']}/",
        "score_hidden": False, "stickied": False, "edited": False, "likes": None,
        "saved": False, "collapsed": False, "is_submitter": comment["author"] == post["author"],
        "distinguished": None, "gilded": 0, "all_awardings": [], "total_awards_received": 0,
        "author_flair_text": None, "author_flair_richtext": [], "author_flair_type": "text",
        "send_replies": True, "controversiality": 0,
        "replies": listing(replies) if replies else "",
    }}


def walk(comments: list):
    for comment in comments:
        yield comment
        yield from walk(comment.get("replies", []))


def user_comment(comment: dict, post: dict) -> dict:
    """A comment as a profile lists it: with the post it was left on."""
    child = comment_data({**comment, "replies": []}, post, f"t3_{post['id']}", 0)
    child["data"].update({"link_title": post["title"], "link_author": post["author"],
                          "link_permalink": f"https://www.reddit.com/r/{post['subreddit']}/comments/{post['id']}/",
                          "subreddit_name_prefixed": f"r/{post['subreddit']}",
                          "num_comments": count_comments(post.get("comments", []))})
    return child


def listing(children: list, after: str | None = None) -> dict:
    return {"kind": "Listing", "data": {"after": after, "before": None, "dist": len(children),
                                        "modhash": "", "geo_filter": "", "children": children}}


def posts_listing(worlds: dict, subreddit: str | None) -> dict:
    posts = [p for p in worlds["posts"] if subreddit in (None, p["subreddit"])]
    return listing([{"kind": "t3", "data": post_data(p, worlds)} for p in posts])


def user_data(name: str, user: dict) -> dict:
    return {"name": name, "id": name, "link_karma": user["karma"] // 3,
            "comment_karma": user["karma"] - user["karma"] // 3, "total_karma": user["karma"],
            "created_utc": created(24 * user["age_days"]), "is_gold": False, "is_mod": False,
            "has_verified_email": True, "icon_img": "", "is_employee": False,
            "subreddit": {"display_name_prefixed": f"u/{name}", "public_description": "",
                          "banner_img": "", "icon_img": "", "title": name}}


# Answering ----------------------------------------------------------------------------------

def answer(flow: http.HTTPFlow, body, status: int = 200) -> None:
    flow.response = http.Response.make(status, json.dumps(body).encode(),
                                       {"Content-Type": "application/json; charset=UTF-8"})


SORTS = r"(?:hot|new|top|rising|controversial|best)"


def answer_reddit(flow: http.HTTPFlow) -> bool:
    worlds = world()
    path = flow.request.path.split("?")[0].rstrip("/")
    path = re.sub(r"\.json$", "", path)
    subs = worlds["subreddits"]
    # Reddit names a subreddit in any case; the world names each once.
    by_lower = {name.lower(): name for name in subs}

    # What a tap in a recording does to the world: voting, saving, and hiding are taken and
    # forgotten, so the next run starts from the same world.
    if path in ("/api/vote", "/api/save", "/api/unsave", "/api/hide", "/api/unhide",
                "/api/read_message", "/api/subscribe"):
        answer(flow, {})
        return True
    if path == "/api/v1/access_token":
        answer(flow, {"access_token": "sample-token", "token_type": "bearer",
                      "expires_in": 86400, "scope": "*"})
        return True
    if re.fullmatch(rf"(?:/{SORTS})?|/r/(?:frontpage|all|popular)(?:/{SORTS})?", path, re.I):
        answer(flow, posts_listing(worlds, None))
        return True
    match = re.fullmatch(rf"/r/([^/]+)(?:/{SORTS})?", path, re.I)
    if match and match.group(1).lower() in by_lower:
        answer(flow, posts_listing(worlds, by_lower[match.group(1).lower()]))
        return True
    match = re.fullmatch(r"/r/([^/]+)/about", path, re.I)
    if match:
        name = by_lower.get(match.group(1).lower())
        if name:
            answer(flow, {"kind": "t5", "data": subreddit_data(name, subs[name])})
            return True
    if path in ("/subreddits/default", "/subreddits/popular", "/subreddits/mine/subscriber"):
        answer(flow, listing([{"kind": "t5", "data": subreddit_data(n, s)} for n, s in subs.items()]))
        return True
    match = re.fullmatch(r"(?:/r/[^/]+)?/comments/([a-z0-9]+)(?:/[^/]*)?(?:/[a-z0-9]+)?", path, re.I)
    if match:
        post = next((p for p in worlds["posts"] if p["id"] == match.group(1)), None)
        if post:
            answer(flow, [listing([{"kind": "t3", "data": post_data(post, worlds)}]),
                          listing([comment_data(c, post, f"t3_{post['id']}", 0)
                                   for c in post.get("comments", [])])])
            return True
    match = re.fullmatch(r"/(?:user|u)/([^/]+)/(overview|submitted|comments)", path, re.I)
    if match and match.group(1) in worlds["users"]:
        name, what = match.group(1), match.group(2).lower()
        children = []
        if what in ("overview", "submitted"):
            children += [{"kind": "t3", "data": post_data(p, worlds)}
                         for p in worlds["posts"] if p["author"] == name]
        if what in ("overview", "comments"):
            children += [user_comment(c, p) for p in worlds["posts"]
                         for c in walk(p.get("comments", [])) if c["author"] == name]
        children.sort(key=lambda child: -child["data"]["created_utc"])
        answer(flow, listing(children))
        return True
    match = re.fullmatch(r"/(?:user|u)/([^/]+)/about", path, re.I)
    if match and match.group(1) in worlds["users"]:
        answer(flow, {"kind": "t2", "data": user_data(match.group(1), worlds["users"][match.group(1)])})
        return True
    return False


def request(flow: http.HTTPFlow) -> None:
    host = flow.request.pretty_host
    handled = False
    if host in ("oauth.reddit.com", "www.reddit.com", "reddit.com", "api.reddit.com"):
        handled = answer_reddit(flow)
    elif host in ("i.redd.it", "preview.redd.it", "styles.redditmedia.com", "b.thumbs.redditmedia.com"):
        handled = serve_picture(flow)
    elif host == "www.redditstatic.com" and flow.request.path.endswith(".png"):
        # Reddit's stock avatar, drawn as a plain circle in the color its name gives.
        color = re.search(r"_([0-9A-Fa-f]{6})\.png$", flow.request.path)
        handled = serve_avatar(flow, "#" + (color.group(1) if color else "FF8717"))
    elif host in ("arctic-shift.photon-reddit.com", "web.archive.org", "archive.org"):
        # The archives the undelete patches ask hold nothing about a world that never was.
        answer(flow, {"data": []})
        handled = True
    elif host in ("example.com", "example.org", "www.example.com"):
        # A website a sample comment links to, with the picture a preview shows.
        seed = sum(map(ord, flow.request.path)) % 97
        page = (f'<html><head><title>Sample page</title><meta property="og:image" '
                f'content="{picture_url({"scene": "mountains", "seed": seed}, 1200, 630)}">'
                f'</head><body>A sample page.</body></html>')
        flow.response = http.Response.make(200, page.encode(), {"Content-Type": "text/html"})
        handled = True
    elif host == "reddit.statuspage.io":
        answer(flow, {"incidents": []})
        handled = True
    if not handled:
        answer(flow, {"message": "Not Found", "error": 404}, status=404)
    line = f"{flow.response.status_code} {flow.request.method} {host}{flow.request.path[:200]}"
    # mitmproxy prints the root logger's records, not a named logger's.
    logging.log(logging.INFO if handled else logging.WARNING, line)
    if not handled:
        UNANSWERED.parent.mkdir(parents=True, exist_ok=True)
        with UNANSWERED.open("a", encoding="utf-8") as out:
            out.write(line + "\n")
