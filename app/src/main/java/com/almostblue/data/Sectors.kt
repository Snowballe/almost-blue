package com.almostblue.data

import com.almostblue.domain.Orientation.E
import com.almostblue.domain.Orientation.N
import com.almostblue.domain.Orientation.NE
import com.almostblue.domain.Orientation.NW
import com.almostblue.domain.Orientation.S
import com.almostblue.domain.Orientation.SE
import com.almostblue.domain.Orientation.SW
import com.almostblue.domain.Orientation.W
import com.almostblue.domain.RockType.FAST
import com.almostblue.domain.RockType.FAST_RESERVED
import com.almostblue.domain.RockType.SLOW

/**
 * Topos saisis à la main (sites bretons) et sites nantais repris de Camptocamp.
 * Pas d'API secteurs, pas d'UI d'ajout. L'unicité des IDs est garantie par
 * SectorsTest (l'équivalent du sanity-check __DEV__ du TS).
 *
 * NOTE : pour ajouter un site avec des expositions multiples très différentes
 * (ex. falaise E + face W distantes), créer deux Sector distincts plutôt
 * qu'un seul avec plusieurs SubSectors opposés.
 */
val sectors: List<Sector> = listOf(
    Sector(
        id = "pointe-de-primel",
        name = "La Pointe de Primel",
        latitude = 48.716648,
        longitude = -3.817888,
        altitude = 15,
        notes = "Granit breton, cap continental. Accès à pied depuis le parking Primel-Trégastel. 3 grandes faces : Est, Ouest, Sud.",
        subSectors = listOf(
            // ⚠️ Orientations A–L estimées : les plans des topos 2003/2018 situent les secteurs sans indiquer
            // leur face, Oblyk ne donne que le site entier (E, SE, S, SW, W)
            SubSector("pointe-primel-defence-de-gerber", "Défence de Gerber", W, FAST),
            SubSector("pointe-primel-allons-z-enfants", "Allons Z'enfants", W, FAST),
            SubSector("pointe-primel-siesta-latina", "Siesta Latina", S, FAST),
            SubSector("pointe-primel-defonce-granitique", "Défonce granitique", S, FAST),
            SubSector("pointe-primel-corps-marrant", "Corps marrant", S, FAST),
            SubSector("pointe-primel-liqueur-de-chairs", "Liqueur de chairs", SW, FAST),
            SubSector("pointe-primel-mur-noir", "Le mur noir", W, FAST),
            SubSector("pointe-primel-le-nez", "Le nez", NW, FAST),
            SubSector("pointe-primel-dalle-orange", "La Dalle orange", E, FAST),
            SubSector("pointe-primel-dalles-grises", "Dalles grises", SE, FAST),
            SubSector("pointe-primel-se-kou-bomba", "Se Kou Bomba", SE, FAST),
            SubSector("pointe-primel-y-a-basta", "Y'a basta", S, FAST),
            // Secteurs ajoutés topo 2018 (M, N, O, P) — ⚠️ orientations estimées (même absence de source)
            SubSector("pointe-primel-dauphin", "Dauphin", S, FAST, notes = "Blocs. Orientation estimée."),
            SubSector("pointe-primel-la-comete", "La comète", SE, FAST, notes = "Blocs très techniques, souvent à l'abri du vent. Orientation estimée."),
            SubSector("pointe-primel-lsd", "LSD", W, FAST, notes = "Blocs athlétiques, secteur peu fréquenté. Orientation estimée."),
            SubSector("pointe-primel-la-petite-provence", "La petite provence", S, FAST, notes = "Ensoleillé, voies + nombreux blocs. Orientation estimée."),
        ),
    ),

    Sector(
        id = "ile-de-primel",
        name = "L'Île de Primel",
        latitude = 48.719260,
        longitude = -3.822000,
        altitude = 48,
        notes = "Île tidale, accès par le Gouffre (marée : 2e h descente → 3e h montée). Retour possible vers la Pointe par rappel (technique). Granit breton, ambiance marine.",
        subSectors = listOf(
            // Orientations écrites dans les topos 2003/2018 sauf mention ; « d'après plans » = flèches de relais
            // des plans de l'île 2003 p.19 et 2018 p.29, calibrées sur les secteurs 1, 4, 5, 8, 13
            SubSector("ile-primel-astragale", "Astragale", E, FAST),
            SubSector("ile-primel-saliere-de-la-sueur", "Salière de la sueur", E, FAST, notes = "Orientation estimée : plans contradictoires (E-NE en 2003, S en 2018)."),
            SubSector("ile-primel-peggy-1", "Peggy 1", NE, FAST, notes = "Secteur 3. Orientation d'après plans (E en 2003, NE en 2018)."),
            SubSector("ile-primel-peggy-2", "Peggy 2", E, FAST, notes = "Secteur 3a, au-dessus du secteur 1 (Astragale). Orientation d'après plans."),
            SubSector("ile-primel-dalles-grises", "Dalles grises", W, FAST),
            SubSector("ile-primel-cicciolina", "Cicciolina", S, FAST),
            SubSector("ile-primel-face-sud", "Face sud", S, FAST),
            SubSector("ile-primel-strip-pokes", "Strip Pokes", S, FAST),
            SubSector("ile-primel-dede-si-belle", "La Dédé si belle", SW, FAST),
            SubSector("ile-primel-maximus", "Maximus", SW, FAST, notes = "Page Dédé si belle du topo 2003 (Sud - Sud Ouest). Absent du topo 2018."),
            SubSector("ile-primel-grand-toit", "Grand toit", SW, FAST, notes = "Orientation d'après plans (S-SW en 2003, S en 2018)."),
            SubSector("ile-primel-saut-de-l-ange", "Saut de l'ange", W, FAST, notes = "Orientation d'après plans."),
            SubSector("ile-primel-mur-d-ocre", "Le mur d'ocre", W, FAST, notes = "Orientation estimée : sans flèche en 2003, le plan 2018 suggère S."),
            SubSector("ile-primel-ca-me-stimoule", "Ça me stimoule", SW, FAST),
            SubSector("ile-primel-ecuador-sud", "Ecuador face Sud", S, FAST),
            SubSector("ile-primel-ecuador-est", "Ecuador face Est", E, FAST),
        ),
    ),

    Sector(
        id = "pen-hir",
        name = "Pointe de Pen-Hir",
        latitude = 48.258449,
        longitude = -4.621312,
        altitude = 50,
        notes = "Quartzite (grès armoricain), ambiance marine engagée. Accès 90 % des voies en rappel - maîtriser la manœuvre. Attention marée et houle sur les secteurs bas.",
        subSectors = listOf(
            // ── Face W ─────────────────────────────────────────────────────
            SubSector("pen-hir-grande-falaise", "Grande falaise", W, FAST_RESERVED,
                notes = "Falaise principale, 40-70 m. Voies d'aventure (65 %). 90 % accès en rappel."),
            SubSector("pen-hir-dalle-de-paul", "Dalle de Paul", W, FAST_RESERVED),
            SubSector("pen-hir-dalle-blanche", "Dalle blanche", W, FAST_RESERVED),
            SubSector("pen-hir-dalle-noire-ys", "Dalle noire / Ys", W, FAST_RESERVED),
            SubSector("pen-hir-dalle-aux-obus", "Dalle aux obus", W, FAST_RESERVED),
            SubSector("pen-hir-cirque-courants-d-air", "Cirque des courants d'air", W, FAST_RESERVED),
            SubSector("pen-hir-arche-de-noe", "Arche de Noé", W, FAST_RESERVED),
            // ── Face NW ────────────────────────────────────────────────────
            SubSector("pen-hir-dalle-grise", "Dalle grise", NW, FAST_RESERVED),
            SubSector("pen-hir-gwen-ha-du", "Gwen ha du", NW, FAST_RESERVED),
            SubSector("pen-hir-dalle-des-pecheurs", "Dalle des pêcheurs", NW, FAST_RESERVED),
            // ── Face N ─────────────────────────────────────────────────────
            SubSector("pen-hir-menhir", "Menhir", N, FAST_RESERVED,
                notes = "Accès par rappels obligatoires (végétation fragile). Orientation multiple (N, E, O)."),
            SubSector("pen-hir-chateau-de-cartes", "Le château de cartes", N, FAST_RESERVED),
            SubSector("pen-hir-face-nord", "Face nord", N, SLOW),
            // ── Face NE ────────────────────────────────────────────────────
            SubSector("pen-hir-banquise", "Banquise", NE, FAST_RESERVED),
            // ── Face E ─────────────────────────────────────────────────────
            SubSector("pen-hir-crique", "La crique", E, FAST_RESERVED),
            SubSector("pen-hir-dalle-des-debutants", "Dalle des débutants", E, FAST_RESERVED,
                notes = "23 voies, 10-25 m, 3b-5b. Casque obligatoire (chutes de pierres fréquentes). Suivre sentiers balisés."),
            SubSector("pen-hir-grand-daouet", "Le grand Daouët", E, FAST_RESERVED,
                notes = "Pilier isolé. Descente en rappel, attention marée & oiseaux (nidification)."),
            // ── Face S ─────────────────────────────────────────────────────
            SubSector("pen-hir-quai-des-brumes", "Quai des brumes", S, FAST_RESERVED),
            // ── Face SW ────────────────────────────────────────────────────
            SubSector("pen-hir-batardes", "Les bâtardes", SW, FAST_RESERVED),
            SubSector("pen-hir-breche", "La brèche", SW, FAST_RESERVED, notes = "Descente en rappel, attention à la marée."),
            SubSector("pen-hir-grande-faille", "La grande faille", SW, FAST_RESERVED),
            SubSector("pen-hir-toons-land", "Toon's land", SW, FAST_RESERVED),
        ),
    ),

    Sector(
        id = "imperatrice-plougastel",
        name = "L'Impératrice",
        latitude = 48.388395,
        longitude = -4.376536,
        altitude = 80, // estimation — falaise dans les bois de Plougastel (~80 m NGF)
        notes = "Grès du Dévonien, Plougastel-Daoulas (29). Terrain privé - comportement respectueux " +
            "exigé (pas de feu, bivouac, camping). Accès depuis Brest : RN 165 dir. Quimper → " +
            "après le pont de l'Iroise, 2e sortie Plougastel → rond-point dir. 'Toull Ar Rohou'. " +
            "Parking 50 m après la patte d'oie, chemin d'accès 50 m plus bas. Topo CAF Brest 2003.",
        subSectors = listOf(
            SubSector("imperatrice-grand-toit", "Grand Toit", NW, FAST_RESERVED,
                notes = "35 m, 12 voies 4-8b. Les voies les plus dures du site."),
            SubSector("imperatrice-jy-va-ty", "J'y va t'y", NW, FAST_RESERVED,
                notes = "40 m, 11 voies 4-7b."),
            SubSector("imperatrice-fer-a-cheval", "Fer à Cheval", NW, FAST_RESERVED,
                notes = "35 m, 12 voies 4-6c+."),
            SubSector("imperatrice-trou-de-godille", "Trou de Godille", W, FAST_RESERVED,
                notes = "35 m, 4 voies 4-6a. Certains relais équipés."),
            SubSector("imperatrice-feuilles-mortes", "Feuilles Mortes", SW, FAST_RESERVED,
                notes = "20 m, 3 voies 5-5+. Relais ré-équipé au sommet."),
            SubSector("imperatrice-initiation", "Initiation", SE, FAST_RESERVED,
                notes = "20 m, 14 voies 3-7a (secteurs 1 & 2). Idéal débutants."),
            SubSector("imperatrice-arbre-foudroye", "Arbre Foudroyé", NW, FAST_RESERVED,
                notes = "8 m, 4 voies 4-6c. Accès par le sentier contournant l'Impératrice côté sud. Vue sur la rade de Brest."),
            SubSector("imperatrice-le-fennec", "Le Fennec", NE, FAST_RESERVED,
                notes = "12 m, 5 voies 6a-7a+. Dalle en léger dévers. Orientation NNE dans le topo → NE."),
        ),
    ),

    // ── Nantes ── Données : camptocamp.org, CC BY-SA (sites C2C 109678 et 109702).
    Sector(
        id = "pont-caffino",
        name = "Pont Caffino",
        latitude = 47.12446,
        longitude = -1.41792,
        altitude = 50,
        notes = "Gneiss, vallée de la Maine (Château-Thébaud). Une cinquantaine de voies du 3+ au 7a+ " +
            "en rive gauche, une quinzaine du 5c/6a au 8b/b+ sur la grande falaise d'en face. " +
            "Données : camptocamp.org, CC BY-SA.",
        subSectors = listOf(
            // Rive gauche de la Maine (côté NW du cours) : falaise taguée climbing:orientation=SE dans OSM,
            // « rocher rive gauche, site école » dans Data ES.
            SubSector("pont-caffino-rive-gauche", "Rive gauche (petite falaise)", SE, FAST,
                notes = "Petite falaise très découpée, secteur école à l'entrée. Orientation d'après OSM."),
            // Rive droite : falaise OSM de ~400 m dont le tracé donne une face vers ~300°, et Camptocamp liste NW.
            SubSector("pont-caffino-grande-falaise", "Grande falaise (rive droite)", NW, FAST,
                notes = "Près de 35 m, murs raides. Orientation d'après le tracé OSM de la falaise."),
        ),
    ),

    Sector(
        id = "roche-ballue",
        name = "La Roche Ballue",
        latitude = 47.18233,
        longitude = -1.61831,
        altitude = 20,
        notes = "Gneiss, ancienne carrière à Bouguenais. Données : camptocamp.org, CC BY-SA.",
        subSectors = listOf(
            // Camptocamp donne N et E pour le site sans les attribuer ; OSM ne cartographie pas la paroi.
            SubSector("roche-ballue-initiation", "Initiation", E, FAST,
                notes = "Secteur d'initiation. Orientation estimée."),
            SubSector("roche-ballue-dalle", "Dalle", N, FAST,
                notes = "Dalle positive sur micro-prises. Orientation estimée."),
        ),
    ),
)
