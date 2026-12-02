# Votes SkySword 🗳️ (version sans installation d'APK)

Page web + appli gratuite **ntfy** (Play Store) : à utiliser si ton téléphone bloque l'installation d'APK.

1. **Activer la page (une fois)** : sur GitHub → *Settings* → *Pages* → *Build and deployment* :
   Source **Deploy from a branch**, branche **`ccr-276e238e-bpzx7n`**, dossier **`/docs`** → **Save**.
   Après 1 à 2 min la page est sur **https://scottpaul62.github.io/scottpaul62/**.
2. Ouvre cette page dans Chrome sur ton téléphone (ajoute-la à l'écran d'accueil : ⋮ → *Ajouter à l'écran d'accueil*).
3. Suis le bloc « Activer les alertes » : installe ntfy, abonne-toi au canal affiché, envoie la notif de test.
4. Touche **VOTER** : pseudo copié, site ouvert, alerte programmée pour l'heure où tu peux revoter.
   Quand la notification arrive, touche-la : le minuteur repart et le site s'ouvre directement.

Code source de la page : `web/` (Vite + TypeScript), version compilée : `docs/`.

---

# Vote Rappel 🗳️ (appli Android, APK)

Petite app Android qui t'alerte **dès que tu peux revoter** sur les 2 sites de vote du serveur Minecraft, pour ne jamais rater un vote.

- **Site N°1** (serveur-minecraft.com) : toutes les **1h30**
- **Site N°2** (serveur-prive.net) : toutes les **3h**
- Pseudo : **StevenO2LP** (copié automatiquement à chaque vote)

## Ce que fait l'app

- Quand un vote est dispo : **notification + l'écran s'allume** (pas de sonnerie de réveil, juste le son de notification normal).
- Touche la notification (ou **VOTER**) : le pseudo est copié, **le site de vote s'ouvre** et le minuteur repart.
- Pas voté ? L'app te **relance toutes les 10 min** (réglable) jusqu'à ce que tu votes.
- Une marge de 60 s est ajoutée au délai pour ne jamais arriver trop tôt.
- **↺ Raté** : le captcha a raté → le site redevient « prêt ».
- **⏱ Synchro** : recopie le minuteur affiché sur la page de vote du serveur (ex. `01:06:47`) si tu as voté ailleurs.
- **✎ Lien** : change le lien, le nom ou le délai d'un site.
- **Heures calmes** (option) : pas d'alerte la nuit, les alertes sont repoussées à la fin.
- Les alertes sont reprogrammées après un redémarrage du téléphone.

## Installation

1. Sur le téléphone, télécharge [`release/VoteRappel.apk`](release/VoteRappel.apk) (bouton « Download raw file » sur GitHub).
2. Ouvre le fichier → autorise « Installer des applis inconnues » pour ton navigateur → **Installer**.
3. Ouvre **Vote Rappel** → autorise les **notifications**.
4. Touche **Régler** sur le bandeau batterie → **Autoriser** (important sur Samsung pour ne jamais rater d'alerte).
5. Pour chaque site, touche **✎ Lien** et colle le **lien exact de la page de vote** du serveur
   (dans l'historique Chrome : appui long sur l'entrée → *Copier le lien*). Par défaut, c'est la page d'accueil du site.
6. Si un minuteur tourne déjà sur la page de vote, utilise **⏱ Synchro** pour le recopier.

## Compiler soi-même

```bash
echo "sdk.dir=/chemin/vers/android-sdk" > local.properties
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```
