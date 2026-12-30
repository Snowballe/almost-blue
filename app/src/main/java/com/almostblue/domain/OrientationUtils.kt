package com.almostblue.domain

/** Port de spec/src/utils/orientationUtils.ts. */

/** Affichage court, notation des topos (« NW ») ; l'UI dessine la flèche à côté (OrientationLabel). */
val Orientation.label: String
    get() = name

/** Nom complet en français — pour les messages de notification. */
val Orientation.frenchName: String
    get() = when (this) {
        Orientation.N -> "Nord"
        Orientation.NE -> "Nord-Est"
        Orientation.E -> "Est"
        Orientation.SE -> "Sud-Est"
        Orientation.S -> "Sud"
        Orientation.SW -> "Sud-Ouest"
        Orientation.W -> "Ouest"
        Orientation.NW -> "Nord-Ouest"
    }
