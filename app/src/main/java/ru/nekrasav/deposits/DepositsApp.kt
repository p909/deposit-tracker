package ru.nekrasav.deposits

import android.app.Application
import ru.nekrasav.deposits.data.AppContainer

/** Класс приложения: создаёт контейнер с базой данных, настройками и репозиториями. */
class DepositsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
