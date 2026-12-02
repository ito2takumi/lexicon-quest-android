package io.github.ito2takumi.lexiconquest.pronunciation

/**
 * Mapping between Azure's IPA phonemes and CMUdict's ARPAbet (SPEC 7.3).
 * Confirmed on a real device: R -> ɹ, IY -> i, ER (stressed) -> ɝ.
 */
object Phonemes {
    /** ARPAbet base symbol (no stress digit) -> the IPA symbol Azure is expected to return */
    val ARPABET_TO_AZURE: Map<String, String> = linkedMapOf(
        "AA" to "ɑ", "AE" to "æ", "AH" to "ʌ", "AO" to "ɔ", "AW" to "aʊ", "AY" to "aɪ",
        "EH" to "ɛ", "ER" to "ɝ", "EY" to "eɪ", "IH" to "ɪ", "IY" to "i", "OW" to "oʊ",
        "OY" to "ɔɪ", "UH" to "ʊ", "UW" to "u",
        "B" to "b", "CH" to "tʃ", "D" to "d", "DH" to "ð", "F" to "f", "G" to "ɡ",
        "HH" to "h", "JH" to "dʒ", "K" to "k", "L" to "l", "M" to "m", "N" to "n",
        "NG" to "ŋ", "P" to "p", "R" to "ɹ", "S" to "s", "SH" to "ʃ", "T" to "t",
        "TH" to "θ", "V" to "v", "W" to "w", "Y" to "j", "Z" to "z", "ZH" to "ʒ",
    )

    /** Other symbols Azure may use for the same phoneme */
    private val VARIANTS: Map<String, String> = mapOf(
        "ə" to "AH", "ɚ" to "ER", "ɜ" to "ER", "r" to "R", "g" to "G",
    )

    private val AZURE_TO_ARPABET: Map<String, String> =
        ARPABET_TO_AZURE.entries.associate { (k, v) -> v to k } + VARIANTS

    /** Azure's phoneme -> ARPAbet base symbol, or null if it is not in the table */
    fun toArpabet(azure: String): String? =
        AZURE_TO_ARPABET[azure.trim().replace("ː", "")]
}
