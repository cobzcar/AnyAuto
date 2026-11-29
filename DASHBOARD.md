# Dashboard AnyAuto : guide des réglages

Ce guide regroupe tous les réglages de taille, de position et d'apparence du dashboard.
Chaque modification enregistrée sur GitHub relance la compilation, et l'APK (directement, sans
zip) arrive dans **[Releases](https://github.com/cobzcar/AnyAuto/releases)** :
`AnyAuto-main.apk` pour la branche `main`, `AnyAuto-dashboard.apk` pour la branche
`dashboard`. Chaque build remplace le précédent. (Une modification des fichiers `.md` seuls
ne relance pas la compilation.)

**Pour modifier un fichier** : sur GitHub, ouvre le fichier, clique sur ✏️, change la valeur,
puis **Commit changes**.

**Pour voir le résultat sans aller dans la voiture** : dans AnyAuto, ouvre les réglages du
dashboard, puis **Aperçu sur le téléphone**. Le dashboard s'affiche en paysage, sans la
carte. Retour pour fermer.

> La plupart des tailles sont des **parts de la hauteur de la carte** (`0.25f` = 25 %). Elles
> gardent donc les mêmes proportions sur n'importe quel écran. Garde le `f` à la fin des
> nombres à virgule.

---

## 1. Disposition générale

Fichier : `src/com/mag/anyauto/DashboardActivity.java`, méthode `onCreate`.

| Quoi | Ligne à chercher | Valeur |
|---|---|---|
| Largeur de la carte (gauche) | `LayoutParams(0, ..., 56f)` | 56 parts |
| Largeur de la colonne de droite | `LayoutParams(0, ..., 42f)` | 42 parts |
| Largeur du lecteur musique | `cellAcross(27.3f)` | 27,3 parts |
| Largeur du compteur | `cellAcross(14.7f)` | 14,7 parts |
| Arrondi des cartes | `return dp(26);` (méthode `radius()`) | 26 dp |

Les « parts » se partagent la place : augmenter l'une réduit les autres.

## 2. Carte (Google Maps / Waze)

Fichier : `DashboardActivity.java`

| Quoi | Ligne | Valeur | Effet |
|---|---|---|---|
| Taille des indications et des boutons | `MAP_SCALE = 0.85f` | 0.85 | plus petit (0.75) = indications plus petites, plus de carte ; 1 = taille normale |

Évite de descendre trop bas : les indications deviendraient difficiles à lire en roulant.

## 3. Carte horloge + météo

### Heure et date

Fichier : `DashboardActivity.java`, méthode `clockCard()`, dans le bloc `v.post(() -> { ... })`.

| Quoi | Ligne | Valeur |
|---|---|---|
| Taille de l'heure | `px(timeText, h * 0.25f)` | 25 % de la hauteur |
| Taille AM/PM (format 12 h) | `px(ampmText, h * 0.08f)` | 8 % |
| Taille du jour | `px(dayText, h * 0.105f)` | 10,5 % |
| Taille de la date | `px(dateText, h * 0.105f)` | 10,5 % |
| Marge à gauche | `int side = Math.round(h * 0.075f)` | 7,5 % |
| Marge au-dessus de l'heure | `time.setPadding(side, Math.round(h * 0.09f), ...)` | 9 % |
| Marge sous la date | `date.setPadding(side, 0, 0, Math.round(h * 0.085f))` | 8,5 % |
| Espace entre le jour et la date | `dayLp.topMargin = dp(2)` | 2 dp |
| Format de la date | `"d MMMM"` dans `updateClockText()` | « 28 novembre » (`"d MMM"` = « 28 nov. ») |

**Changer la police de l'heure ou de la date** (sans toucher au code) :
1. Renomme ton fichier de police `clock_time.ttf` (pour l'heure) ou `clock_date.ttf` (pour le
   jour et la date). Minuscules et `_` seulement, `.ttf` ou `.otf`.
2. Dépose-le dans le dossier `res/font` de la branche `dashboard` (**Add file → Upload files**).
3. Pour revenir à la police d'origine, supprime le fichier.

Si une nouvelle police paraît plus grande et déborde sur le logo, baisse un peu les tailles
ci-dessus.

**Ombre sous les textes** : `tv.setShadowLayer(6f, 0f, 3f, 0xAA000000)` dans
`applySoftShadow`, présent dans `DashboardActivity.java` (heure et date) et dans
`WeatherCard.java` (météo). Dans l'ordre : flou, décalage horizontal, décalage vertical,
couleur (`AA` = opacité, de `00` à `FF`).

### Horloge (logo MG)

Fichier : `DashboardActivity.java`

| Quoi | Ligne | Valeur | Effet |
|---|---|---|---|
| Taille de l'horloge | `FACE_HEIGHT = 0.97f` | 97 % de la hauteur | les repères, la goutte et les aiguilles suivent |
| Largeur maximum | `(r - l) * 0.50f` (dans `clockCard()`) | la moitié de la carte | |
| Transparence des aiguilles | `HANDS_ALPHA = 150` | 0 (invisibles) à 255 (opaques) | |
| Épaisseur aiguille des heures | `HOUR_WIDTH = 0.060f` | part de la largeur du logo | |
| Épaisseur aiguille des minutes | `MINUTE_WIDTH = 0.042f` | | |
| Trou au pivot | `HOLE = 0.32f` | part de l'épaisseur des minutes | 0 = pas de trou |
| Longueur aiguille des heures | `hand(cv, cx, cy, hr * 30f, 0, a * 0.25f)` | 0.25 | |
| Longueur aiguille des minutes | `hand(cv, cx, cy, min * 6f, 0, a * 0.36f)` | 0.36 | |

### Goutte des secondes (effet gooey)

Fichier : `DashboardActivity.java`, classe `CustomHandsClock`

| Quoi | Ligne | Valeur |
|---|---|---|
| Taille des repères de 12, 3, 6 et 9 h | `BIG = 0.032f` | |
| Taille des autres repères | `SMALL = 0.018f` | |
| Taille de la goutte | `DROP_R = 0.034f` | |
| Couleur des repères | `MARK = 0x66FFFFFF` | blanc, `66` = transparence |
| Couleur de la goutte | `DROP = 0xFF4DA3FF` | bleu |
| Distance à laquelle la goutte s'étire | `r1 + r2 * 4f` (dans `bridge`) | plus grand = s'étire de plus loin |

Le trajet de la goutte et la position des repères ont été mesurés sur l'image du logo
(`TRACK` et `MARKS`). Si tu changes d'image de logo, ces deux listes sont à refaire.

### Météo

Fichier : `src/com/mag/anyauto/WeatherCard.java`

| Quoi | Ligne | Valeur | Effet |
|---|---|---|---|
| Taille de la température | `TEMP_SIZE = 0.22f` | 22 % de la hauteur | 0.18 plus petit, 0.25 plus grand |
| Hauteur du « ° » | `DEGREE_RAISE = 0.45f` | | plus grand = plus haut |
| Taille du « ° » | `RelativeSizeSpan(0.62f)` | 62 % du chiffre | |
| Taille de « Nuageux » | `h * 0.095f` (dans `fit`) | 9,5 % | |
| Taille de l'icône | `h * 0.29f` (dans `fit`) | 29 % | |
| Hauteur de « Nuageux » | `CONDITION_LIFT = 0.055f` | | plus grand = plus haut |
| Hauteur de l'icône | `ICON_LIFT = 0.025f` | | plus grand = plus haut |
| Marges | `int side = Math.round(h * 0.065f)` | 6,5 % | |

La météo est en direct : Open-Meteo, à ta position GPS, mise à jour toutes les 30 minutes.

### Images

Dossier : `res/drawable-nodpi/`

| Fichier | Rôle |
|---|---|
| `clock_bg.jpg` | fond de la carte horloge + météo (recadré pour remplir la carte) |
| `clock_face.png` | logo MG de l'horloge, sans les points (le code les redessine) |
| `unit_km.png` | « km » après la distance parcourue |

Pour changer une image, remplace le fichier en gardant **exactement le même nom**.

## 4. Compteur de vitesse

Fichier : `src/com/mag/anyauto/DashViews.java`, classe `SpeedGauge`

| Quoi | Ligne | Valeur |
|---|---|---|
| Vitesse où tous les blocs sont allumés | `MAX = 180f` | 180 km/h |
| Nombre de blocs | `BLOCKS = 20` | |
| Début et longueur de l'arc | `START = 128f, SWEEP = 224f` | en degrés |
| Épaisseur de l'arc | `band = s * 0.12f` | |
| Espace entre les blocs | `gap = 1.8f` | en degrés |
| Force de la lueur | `s * 0.035f` (BlurMaskFilter) | |
| Intensité de la lueur | `0x99000000` (ligne `GLOW =`) | `99` = opacité |
| Taille des chiffres de vitesse | `p.setTextSize(s * 0.30f)` | |
| Taille de « km/h » | `p.setTextSize(s * 0.10f)` | |
| Taille de la distance parcourue | `Math.min(w * 0.19f, h * 0.13f)` | |
| Position de la distance | `h - h * 0.07f` | plus grand = plus haut |

La couleur rouge (blocs, chiffres) est `ACCENT = 0xFFD7263D` dans
`src/com/mag/anyauto/Dash.java`.

Police des chiffres : `res/font/technology.ttf`. Pour en changer, remplace le fichier en
gardant le nom `technology.ttf`.

## 5. Lecteur musique

Fichier : `src/com/mag/anyauto/MusicCard.java`

- Pochette plein cadre, vague, puis titre et interprète en bas.
- Pas de boutons : la barre média de la voiture, en bas de l'écran, les a déjà. Le code des
  boutons (classe `Btn`) est gardé, pour pouvoir les remettre un jour.

## 6. À savoir

- **Branches** : `main` et `dashboard` contiennent le même dashboard (fusionnées le
  29/11/2026). Modifie de préférence `main`, celle de la page d'accueil.
- **Une erreur de compilation ?** L'onglet Actions affiche une croix rouge et aucun nouvel
  APK n'arrive dans Releases. Annule ta dernière
  modification (ou demande-moi de regarder).
- **Pièges connus** : dans une colonne de textes (date, météo), un texte sans sa propre
  largeur prend celle du texte voisin et se fait couper (« Nuag », « 28 nov »). C'est déjà
  corrigé avec `wrap()` et `WRAP_CONTENT`.
