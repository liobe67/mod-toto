# PNJ Escouade – Fabric 26.3

## Compiler
1. Installer le JDK 25.
2. Dans ce dossier : `gradlew.bat build` (Windows) ou `./gradlew build` (Linux/Mac).
3. Le mod est dans `build/libs/pnj-1.1.0.jar`.

## Installer
- Fabric Loader 0.20.1 ou plus récent + Fabric API 26.3 + `pnj-1.1.0.jar` dans `mods/`.
- Voix : télécharger `vosk-model-small-fr-0.22` sur https://alphacephei.com/vosk/models,
  le décompresser et renommer le dossier en `.minecraft/config/pnj/model-fr`
  (ce dossier doit contenir directement `am`, `conf`, etc.).

## Jouer
- **N** : menu (nombre, forme, joueur désigné, cible, mode). **V** : micro.
- Le menu prépare ; les PNJ ne bougent qu'à la voix.

| Phrase | Effet |
|---|---|
| « en formation » / « en rang » | se rangent |
| « suivez-moi » | suivent le joueur désigné en formation |
| « imitez-moi » | copient ses mouvements |
| « baladez-vous » / « repos » | mode passif |
| « attaquez » / « au combat » | PvP |
| « allez » / « en avant » | lance le mode choisi dans le menu |
| « stop » / « halte » | s'arrêtent et se relèvent |
| « accroupissez-vous » / « debout » | s'accroupissent / se relèvent |
| « sautez » | sautent, chacun avec son temps de réaction |
| « tout droit » | avancent dans la direction où tu regardes |

Skins : liste `SKINS` dans `Squad.java`. Les skins nécessitent une connexion Internet.
