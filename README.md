# Votes SkySword 🗳️ — rappels automatiques pour StevenO2LP

Un robot lit **sur skysword.fr** l'heure exacte de ton prochain vote et t'envoie une notification sur ton téléphone **pile à ce moment-là**.

| Site | Délai | Site de vote |
|---|---|---|
| Site N°1 | 1H30 | serveur-prive.net |
| Site N°2 | 3H | serveur-minecraft.com |

## À faire une seule fois sur ton téléphone

1. Installe l'appli gratuite **ntfy** (Play Store).
2. Dans ntfy, touche **+** et abonne-toi au canal **`skysword-steven-muv7gtdejszt`**.
3. C'est tout.

Page d'état : **https://scottpaul62.github.io/scottpaul62/** (minuteurs actuels + bouton « Voter sur skysword.fr »).

## Fonctionnement

- Toutes les 5 min, GitHub Actions lance `bot/vote_bot.py` : il appelle `https://skysword.fr/vote/user/StevenO2LP`
  (le même minuteur que sur la page de vote) et programme une notification ntfy à l'heure exacte du prochain vote.
- Tant qu'un vote est dispo et pas fait, il relance **toutes les 20 min**.
- Pas d'alerte entre **0h et 8h** (heure de Paris), repoussées à 8h.
- La notification ouvre **https://skysword.fr/vote** : vote toujours par là, c'est ce qui valide ta récompense.

Réglages (pseudo, canal, relance, heures calmes) : en haut de `bot/vote_bot.py`.
Le robot peut être lancé à la main : onglet **Actions** → *Rappel votes SkySword* → **Run workflow**.

> GitHub met en pause les tâches planifiées d'un dépôt public après 60 jours sans activité sur le dépôt :
> si les alertes s'arrêtent, relance le workflow depuis l'onglet Actions.

## Contenu du dépôt

- `bot/` + `.github/workflows/vote-bot.yml` : le robot.
- `web/` : source de la page d'état ; `docs/` et la racine (`index.html`, `assets/`) : la version publiée.
- `app/`, `release/VoteRappel.apk` : ancienne appli Android (non installable sur ton téléphone, gardée au cas où).
