package ru.nekrasav.deposits.domain.model

/** Валюта вклада. В базе хранится кодом (RUB, USD, CNY, EUR). */
enum class Currency(val symbol: String) {
    RUB("₽"),
    USD("$"),
    CNY("¥"),
    EUR("€"),
}
