package nl.nanartravel.app.util

/** Dutch price notation: 1240 becomes "€ 12,40". */
fun formatEuro(cents: Int): String = "€ ${cents / 100},${(cents % 100).toString().padStart(2, '0')}"
