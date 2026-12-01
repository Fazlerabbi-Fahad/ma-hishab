package com.fahad.mahisab

data class Entry(
    val id: String,
    val date: String,
    val name: String,
    val amount: Double?,
    val amountText: String
) {
    /** What to show on the right side of the card. */
    fun displayAmount(): String = if (amount != null) Bangla.taka(amount) else amountText
}
