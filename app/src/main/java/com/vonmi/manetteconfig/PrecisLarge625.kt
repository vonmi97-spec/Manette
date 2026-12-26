package com.vonmi.manetteconfig

/*
 * 3.625 : la famille « Précis » baisse sa courbe de 10 points au milieu ; sur une courbe déjà douce, le début de la course ne sortait plus rien.
 * Corrigé là où ça se sentait (calculé sur les courbes, pas mesuré en jeu) :
 *   Horizon, Kingdom Come 2 : caméra lâchée, le stick gauche prenait la courbe d'escalade (rien avant 73 %) ou de crochetage (57 %) ; la règle reprend le déplacement normal ;
 *   F1 sous la pluie : volant 73 %, frein 73 %, accélérateur 64 % ; une seule courbe large par commande, plus douce que sur le sec ;
 *   Ghost of Tsushima (R2 de base) et The Witcher 3 (signe alternatif, R2) : 73 % ; elles répondent dans le premier quart de la course ;
 *   marche discrète avec L2 : 24 % ; elle répond dès 5 %.
 */
internal val MARCHE_DISCRETE = CourbeParPoints(0f to 0f, 0.1f to 0.05f, 0.3f to 0.14f, 0.5f to 0.24f, 0.7f to 0.41f, 0.88f to 0.70f, 1f to 1f)
internal val PLUIE_VOLANT = CourbeParPoints(0f to 0f, 0.25f to 0.07f, 0.5f to 0.21f, 0.75f to 0.47f, 0.9f to 0.77f, 1f to 1f)
internal val PLUIE_FREIN = CourbeParPoints(0f to 0f, 0.15f to 0.04f, 0.4f to 0.21f, 0.7f to 0.48f, 0.9f to 0.77f, 1f to 1f)
internal val PLUIE_ACCEL = CourbeParPoints(0f to 0f, 0.2f to 0.05f, 0.5f to 0.21f, 0.75f to 0.46f, 0.92f to 0.79f, 1f to 1f)

/** Techniques de marche discrète des packs : la courbe est posée telle quelle. */
internal val TECHNIQUES_DISCRETES = setOf("cp2077:tq_furtif", "swo:tq_furtif", "got:tq_furtif", "kcd2:tq_furtif", "horizon:tq_herbes", "wolong:tq_furtif", "banishers:tq_furtif")

/** Gâchettes R2 à tenir (postures, signe alternatif) : réponse rapide au lieu de la visée. */
internal val TECHNIQUES_R2_TENUE = setOf("got:tq_posture", "w3:tq_signealt")
internal const val COURSE_R2_TENUE = 25
