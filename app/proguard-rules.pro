# Правила R8 для release-сборки «Мои вклады».

# Room: сохраняем имена классов, по которым база данных находит реализации DAO.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
