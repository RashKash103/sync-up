# /// script
# requires-python = ">=3.10"
# ///
"""
Fails where a setting that looks private is not registered in PrivateSettings.

Sync's Backup writes out every key in its settings files, and a backup is handed to whoever is
helping. A secret of ours kept there travels with it: the translation keys did, and a reader's
DeepL key was found in plain text in an ordinary backup. So every key of ours whose name says it
is a key, a password, a certificate, an address or a server is registered in PrivateSettings,
which keeps it in a file of our own and drops it from every backup.

This reads the extension's sources, finds every `sync_up_*` key whose name looks private, and
checks that each one is registered. A name that looks private and is not — a switch saying a
certificate is wanted, a row that is pressed — is listed below with the reason.

    uv run test/check_private_settings.py
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCES = ROOT / "extensions/syncforreddit/src/main/java/app/morphe/extension/syncforreddit"
REGISTRY = SOURCES / "settings/PrivateSettings.java"

# What a private setting tends to be called.
LOOKS_PRIVATE = re.compile(
    r"(key|password|passphrase|secret|token|salt|certificate|cert_pw\||cert\||"
    r"_instance|_own|address|endpoint|bucket|client_id|user_agent|redirect_uri|_user|"
    r"_chosen|rimgo_last|_pin|_certified)$"
)

# Looks private, is not. Each with why.
NOT_PRIVATE = {
    "sync_up_redirect_imgur_rimgo_instances": "the row the instances are listed on, never a value",
    "sync_up_translate_deepl_usage": "a row showing the allowance left, never a value",
    "sync_up_pin_start": "a switch saying whether a PIN is asked at start",
    "sync_up_redirect_imgur_proxy_certified": "a mark holding 1 or nothing, never an address",
    "sync_up_instagram_was_certified": "a switch, kept in sync_up_servers with the address",
    "sync_up_x_was_certified": "a switch, kept in sync_up_servers with the address",
}

# A mirror's keys are its prefix plus a suffix, so they are composed rather than written whole.
MIRROR_PREFIXES = ["sync_up_instagram", "sync_up_x"]
MIRROR_SITE = SOURCES / "mirror/MirrorSite.java"


def keys_in_sources() -> set[str]:
    found: set[str] = set()
    for source in SOURCES.rglob("*.java"):
        if source == REGISTRY:
            continue
        for literal in re.findall(r'"(sync_up_[A-Za-z0-9_|]+)"', source.read_text()):
            found.add(literal)
    suffixes = re.findall(r'keyPrefix\(\) \+ "(_[a-z_]+)"', MIRROR_SITE.read_text())
    for prefix in MIRROR_PREFIXES:
        for suffix in suffixes:
            found.add(prefix + suffix)
    return found


def registered() -> list[str]:
    text = REGISTRY.read_text()
    block = text[text.index("static {"):text.index("private static volatile boolean swept")]
    keys = re.findall(r'"(sync_up_[A-Za-z0-9_|]+)"', block)
    sites = re.search(r'for \(String site : new String\[\]\{([^}]*)\}', block)
    parts = re.search(r'for \(String part : new String\[\]\{([^}]*)\}', block)
    if sites and parts:
        for site in re.findall(r'"([^"]+)"', sites.group(1)):
            for part in re.findall(r'"([^"]+)"', parts.group(1)):
                keys.append(site + part)
    return keys


def is_registered(key: str, registry: list[str]) -> bool:
    return any(key.startswith(r) if r.endswith("|") else key == r for r in registry)


def main() -> int:
    registry = registered()
    missing = sorted(
        key for key in keys_in_sources()
        if LOOKS_PRIVATE.search(key) and key not in NOT_PRIVATE
        and not is_registered(key, registry)
    )
    stale = sorted(key for key in NOT_PRIVATE if key in registry)
    if missing or stale:
        for key in missing:
            print(f"NOT REGISTERED: {key} looks private and is not in PrivateSettings")
        for key in stale:
            print(f"CONTRADICTION: {key} is both registered and listed as not private")
        return 1
    print(f"ok: {len(registry)} private keys registered, nothing unregistered looks private")
    return 0


if __name__ == "__main__":
    sys.exit(main())
