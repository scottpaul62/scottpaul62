#!/usr/bin/env python3
"""Bot de rappel de votes SkySword.

Lancé toutes les 5 minutes par GitHub Actions :
  1. lit sur skysword.fr l'heure exacte du prochain vote de chaque site pour le pseudo ;
  2. programme chez ntfy une notification pile à cette heure (une seule fois) ;
  3. si un vote est dispo et pas encore fait, relance toutes les REMIND_MIN minutes.

Aucune dépendance : bibliothèque standard Python uniquement.
"""
import json
import os
import sys
import time
import urllib.request
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

PSEUDO = os.environ.get("PSEUDO", "StevenO2LP")
TOPIC = os.environ.get("NTFY_TOPIC", "skysword-steven-muv7gtdejszt")
NTFY = "https://ntfy.sh"
VOTE_PAGE = "https://skysword.fr/vote"
API = "https://skysword.fr/vote/user/"

# id du site sur skysword.fr -> (nom affiché, site de vote)
SITES = {
    "1": ("Site N°1 • 1H30", "serveur-prive.net"),
    "4": ("Site N°2 • 3H", "serveur-minecraft.com"),
}

REMIND_MIN = 20          # relance tant que le vote n'est pas fait
QUIET = (0, 8)           # pas d'alerte entre 0h et 8h (heure de Paris) ; None pour désactiver
TZ = ZoneInfo("Europe/Paris")
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131 Mobile Safari/537.36"
DRY = os.environ.get("DRY_RUN") == "1"


def http(url, data=None, headers=None):
    req = urllib.request.Request(url, data=data, headers={"User-Agent": UA, **(headers or {})})
    with urllib.request.urlopen(req, timeout=20) as r:
        return r.read().decode("utf-8")


def next_votes():
    """{id: timestamp_ms ou 0 si le vote est dispo}"""
    raw = http(API + PSEUDO, headers={"Accept": "application/json", "X-Requested-With": "XMLHttpRequest"})
    sites = json.loads(raw).get("sites") or {}
    if isinstance(sites, list):  # PHP renvoie une liste quand tout est vide
        sites = {}
    return {sid: int(sites.get(sid) or 0) for sid in SITES}


def ntfy_messages():
    """Messages du canal sur 24 h, y compris ceux programmés dans le futur."""
    raw = http(f"{NTFY}/{TOPIC}/json?poll=1&sched=1&since=24h")
    out = []
    for line in raw.splitlines():
        try:
            m = json.loads(line)
        except ValueError:
            continue
        if m.get("event") == "message":
            out.append(m)
    return out


def quiet_shift(ts):
    """Si ts (secondes) tombe pendant les heures calmes, renvoie la fin des heures calmes."""
    if not QUIET:
        return ts
    start, end = QUIET
    d = datetime.fromtimestamp(ts, TZ)
    inside = (start <= d.hour < end) if start < end else (d.hour >= start or d.hour < end)
    if not inside:
        return ts
    e = d.replace(hour=end, minute=0, second=0, microsecond=0)
    if e <= d:
        e += timedelta(days=1)
    return int(e.timestamp())


def publish(title, message, tags, priority, at=None):
    body = {
        "topic": TOPIC,
        "title": title,
        "message": message,
        "tags": tags,
        "priority": priority,
        "click": VOTE_PAGE,
        "actions": [{"action": "view", "label": "Voter", "url": VOTE_PAGE, "clear": True}],
    }
    if at:
        body["delay"] = str(at)
    print("  ->", "DRY " if DRY else "", json.dumps({k: body[k] for k in ("title", "tags")}, ensure_ascii=False),
          "at", datetime.fromtimestamp(at, TZ).strftime("%H:%M:%S") if at else "now")
    if not DRY:
        http(NTFY + "/", data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})


def main():
    now = int(time.time())
    votes = next_votes()
    msgs = ntfy_messages()
    print(f"{datetime.fromtimestamp(now, TZ):%d/%m %H:%M:%S} pseudo={PSEUDO} prochains votes={votes}")

    for sid, (name, host) in SITES.items():
        next_s = votes[sid] // 1000
        site_msgs = [m for m in msgs if f"site{sid}" in (m.get("tags") or [])]

        if next_s > now + 30:
            # Vote fait : une alerte pile à l'heure du prochain vote, programmée une seule fois.
            tag = f"t{next_s}"
            if any(tag in (m.get("tags") or []) for m in site_msgs):
                print(f"{name}: alerte déjà programmée")
                continue
            at = quiet_shift(next_s + 5)
            publish(f"🗳️ Vote dispo : {name}",
                    f"Tu peux revoter sur {host}. Touche pour ouvrir skysword.fr/vote ({PSEUDO}).",
                    ["ballot_box_with_ballot", f"site{sid}", tag], 5, at)
        else:
            # Vote dispo et pas fait : relance régulière (hors heures calmes).
            if quiet_shift(now) != now:
                print(f"{name}: dispo, heures calmes -> pas de relance")
                continue
            last = max((m.get("time", 0) for m in site_msgs if m.get("time", 0) <= now), default=0)
            if now - last < REMIND_MIN * 60:
                print(f"{name}: dispo, dernière alerte il y a {(now - last) // 60} min")
                continue
            publish(f"⏰ Toujours pas voté : {name}",
                    f"Ton vote sur {host} t'attend. Touche pour ouvrir skysword.fr/vote ({PSEUDO}).",
                    ["warning", f"site{sid}", "rappel"], 4)


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # on laisse une trace lisible dans les logs Actions
        print("ERREUR:", repr(e))
        sys.exit(1)
