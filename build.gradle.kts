// Верхнеуровневый файл сборки. Версии плагинов описаны в gradle/libs.versions.toml.
// Плагин Kotlin здесь объявлен с apply false: так AGP (со встроенной поддержкой Kotlin)
// узнаёт, какую версию Kotlin использовать.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}
