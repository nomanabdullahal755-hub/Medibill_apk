package com.example.medibill.data.model

enum class DiscountType {
    AMOUNT,
    PERCENT
}

enum class PaymentMethod(val displayEn: String, val displayBn: String) {
    CASH("Cash", "নগদ"),
    BKASH("bKash", "বিকাশ"),
    NAGAD("Nagad", "নগদ (Nagad)"),
    CARD("Card", "কার্ড"),
    NOT_RECORDED("Not recorded", "উল্লেখ নেই")
}

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "English"),
    BN("bn", "বাংলা")
}

enum class PosPaperWidth(val mm: Int, val dots: Int) {
    MM_58(58, 384),
    MM_80(80, 576)
}

object DefaultUnits {
    val builtIn: List<String> = listOf(
        "Piece",
        "Tablet",
        "Capsule",
        "Strip",
        "Box",
        "Bottle",
        "Pack",
        "Tube",
        "Vial",
        "Sachet"
    )
}
