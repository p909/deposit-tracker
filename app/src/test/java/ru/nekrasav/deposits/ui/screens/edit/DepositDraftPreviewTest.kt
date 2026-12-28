package ru.nekrasav.deposits.ui.screens.edit

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nekrasav.deposits.domain.model.AccountType

/**
 * Превью в форме считается на каждый ввод символа прямо в композиции:
 * исключение в [DepositDraft.preview] роняет приложение при заполнении суммы/ставки.
 */
class DepositDraftPreviewTest {

    /** Срок в форме идёт ниже суммы и ставки: пользователь вводит сумму и ставку раньше срока. */
    @Test
    fun `превью вклада без срока возвращает null, а не падает`() {
        val draft = DepositDraft(
            name = "Вклад",
            amount = "100000",
            rate = "16",
            accountType = AccountType.DEPOSIT,
            // term пуст — срок ещё не введён.
        )
        assertNull(draft.preview())
    }

    @Test
    fun `превью вклада со сроком считается`() {
        val draft = DepositDraft(
            name = "Вклад",
            amount = "100000",
            rate = "16",
            accountType = AccountType.DEPOSIT,
            term = "12",
        )
        assertNotNull(draft.preview())
    }

    /** Накопительному счёту срок не нужен — превью считается и без него. */
    @Test
    fun `превью накопительного счёта без срока считается`() {
        val draft = DepositDraft(
            name = "Накопительный",
            amount = "50000",
            rate = "12",
            accountType = AccountType.SAVINGS,
        )
        assertNotNull(draft.preview())
    }
}
