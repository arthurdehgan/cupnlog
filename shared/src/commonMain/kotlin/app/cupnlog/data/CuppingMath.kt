package app.cupnlog.data

/**
 * Cupping brew maths, based on the SCA cupping protocol:
 * 8.25 g of coffee per 150 ml of water, i.e. 0.055 g per ml (55 g per litre).
 * Every displayed amount in the UI comes from here; do not recompute inline.
 */
object CuppingMath {

    /** Grams of coffee per ml of water, from the SCA ratio 8.25 g / 150 ml. */
    const val GRAMS_PER_ML: Double = 8.25 / 150.0 // = 0.055

    /** Total water needed: number of cups x cup size. */
    fun waterTotalMl(cupSizeMl: Int, cupCount: Int): Int = cupSizeMl * cupCount

    /** Coffee dose per cup, rounded to two decimals. */
    fun coffeePerCupG(cupSizeMl: Int): Double = round2(cupSizeMl * GRAMS_PER_ML)

    /** Total coffee to grind for the whole session, rounded to two decimals. */
    fun coffeeTotalG(cupSizeMl: Int, cupCount: Int): Double =
        round2(cupSizeMl * cupCount * GRAMS_PER_ML)

    /**
     * Round to two decimals, half up, e.g. 8.25 g stays 8.25 g. Exact on the
     * binary value of the input (see [roundToHundredths]) — the same results
     * the old BigDecimal implementation produced on Android.
     */
    fun round2(value: Double): Double = roundToHundredths(value) / 100.0

    fun formatGrams(grams: Double): String = formatFixed2(grams) + " g"

    fun formatWaterMl(ml: Int): String =
        if (ml >= 1000) formatFixed2(ml / 1000.0) + " L ($ml ml)" else "$ml ml"

    /** 93 seconds -> "1:33". Negative values are clamped to zero. */
    fun formatClock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val seconds = (s % 60).toInt()
        val padded = if (seconds < 10) "0$seconds" else seconds.toString()
        return "${s / 60}:$padded"
    }
}
