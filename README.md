# IC2-Recharged

Неофициальный проект под Minecraft 1.21.1, NeoForge 21.1.268 и Java 21.
В творческой вкладке «Ингредиенты» доступны четыре типа аккумуляторов в пустом и заряженном виде.
[План переноса](docs/plan.md) · [Инвентаризация](docs/inventory.md). Рецепты и машины пока отсутствуют.

## Запуск из PowerShell

Из корня репозитория выполните нужную команду.

```powershell
.\neoforge\dev.cmd build
.\neoforge\dev.cmd runClient
.\neoforge\dev.cmd runServer
.\neoforge\dev.cmd runData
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

- neoforge/src/main/java/dev/ic2recharged/ic2recharged.java — точка входа.
- neoforge/src/main/templates/META-INF/neoforge.mods.toml — метаданные.
- neoforge/gradle.properties — версии и идентификатор мода.
- neoforge/src/main/resources — ресурсы. Для генератора данных используется src/generated/resources внутри neoforge.

[Шаблон NeoForge](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle).
[Оригинал для Forge 1.12.2](https://www.curseforge.com/minecraft/mc-mods/industrial-craft/files/3838713)
положите в корень под именем industrialcraft-2-2.8.222-ex112.jar. Сборка берёт из него четыре текстуры для личного использования. Без архива модели останутся без текстур. Не помещайте оригинал в run/mods и не распространяйте сборку с его ресурсами.
