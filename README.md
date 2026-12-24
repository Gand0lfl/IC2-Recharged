# IC2-Recharged

Неофициальный проект под Minecraft 1.21.1, NeoForge 21.1.268 и Java 21.
Вкладка «IndustrialCraft² Recharged» содержит механизмы, материалы, инструменты и аккумуляторы. Значок вкладки — генератор.
[План переноса](docs/plan.md) · [Инвентаризация](docs/inventory.md). [Материалы и генерация мира](docs/materials.md). [Базовые механизмы](docs/machines.md).

## Запуск из PowerShell

Из корня репозитория выполните нужную команду.

```powershell
.\neoforge\dev.cmd build
.\neoforge\dev.cmd runClient
.\neoforge\dev.cmd runServer
.\neoforge\dev.cmd runData
.\neoforge\dev.cmd runGameTestServer
```

Сборка создаёт JAR в neoforge/build/libs. Рабочий каталог игры — neoforge/run.
При первом запуске нужен интернет. Сервер требует отдельного принятия EULA.
Скрипт использует .tools/java21, при его отсутствии — JAVA_HOME или Java из PATH.
На другой машине установите JDK 21. На Linux и macOS используйте ./gradlew из neoforge.

## IntelliJ IDEA

Откройте каталог neoforge как Gradle-проект. В Project SDK и Gradle JVM выберите
JDK 21 из D:\Projects\IC2\.tools\java21. Используйте Gradle Wrapper.
После синхронизации можно запускать задачу runClient из окна Gradle.

## Структура

- neoforge/src/main/java/dev/ic2recharged/IC2Port.java — точка входа.
- neoforge/src/main/templates/META-INF/neoforge.mods.toml — метаданные.
- neoforge/gradle.properties — версии и идентификатор мода.
- neoforge/src/main/resources — ресурсы. Для генератора данных используется src/generated/resources внутри neoforge.

## Ресурсы

Сборка использует [ресурсы проекта](neoforge/src/main/resources/assets/ic2recharged).
Отдельный JAR Forge для сборки не требуется. Изображения и звук в наборе совпадают
с ресурсами [IndustrialCraft² 2.8.222-ex112](https://www.curseforge.com/minecraft/mc-mods/industrial-craft/files/3838713).
Текстуры Classic лежат отдельно в `textures/profiles/classic`.

Для проверки пяти состояний аккумулятора в тестовом мире с командами выдайте
себе частично заряженный предмет. Подставьте 0, 2500, 5000, 7500 или 10000 EU.

```mcfunction
/give @s ic2recharged:re_battery[ic2recharged:eu=5000.0d]
/playsound ic2recharged:tools.battery_use master @s
```

Имена звуков для проверки перечислены в [sounds.json](neoforge/src/main/resources/assets/ic2recharged/sounds.json).
Рабочие звуки подключены к шести базовым механизмам.

[Шаблон NeoForge](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle).
