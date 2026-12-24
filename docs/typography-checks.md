# Проверка типографики в UniGUI

## Что проверено

- [TypographyLayoutTest](../core/src/test/java/dev/sixik/unigui/impl/text/TypographyLayoutTest.java) сверяет границы фрагментов при измерении и записи команд. Минимальная ширина учитывает шрифты внутри слова и ширину самой иконки. Отдельные случаи покрывают широкую иконку с описанием, разные гарнитуры, явный размер, суррогатные пары и преобразование ß в SS.
- [TypographyScaleTest](../unigui-app/demo/src/test/java/dev/sixik/unigui/demo/snapshot/TypographyScaleTest.java) рисует Cuprum и Monospaced через Java2D. Проверяются положение цветного фрагмента на PNG и попадание указателя в позиции каретки в TextField и TextArea, включая табуляцию, пустую строку и смену шрифта. Масштабы по каждой оси составляют 1, 1,25, 1,5, 2, 3 и 4 физических пикселя на логический пиксель.
- [MixedTypographyTest](../Minecraft/common/src/test/java/dev/sixik/unigui/backend/minecraft_impl/MixedTypographyTest.java) проверяет подготовку сегментов смешанного рендерера в общих модулях Minecraft 1.20.1 и 26.3. У двух шрифтов разные размеры, на второй строке интервал начинается со второго глифа.
- В [1.7.10](../Minecraft/1.7.10/src/test/java/dev/sixik/unigui/gtnh/backend/GtnhTextLayoutTest.java) и [1.12.2](../Minecraft/1.12.2/src/test/java/dev/sixik/unigui/cleanroom/backend/CleanroomTextLayoutTest.java) проверяются границы между vanilla и SDF, отступы и округление с допуском в половину физического пикселя.

В поле ввода бэкенд с `usesGlyphAdvances() == true` разрешает вычисление позиций каретки за один проход. Бэкенды с собственным формированием строки по умолчанию сохраняют измерение префиксов. Оно также используется для строк с § и текста, изменённого при преобразовании регистра.

## Замеры JMH

Исходная версия core включает P6. Для Minecraft использован смешанный рендерер из `d5dd9f27`, у которого для вызова из теста открыт пакетный доступ к `renderCommand`. Сравнивались одинаковые нагрузки на одном JDK для каждой пары. Два отдельных запуска JVM, по три итерации прогрева и пять измерений по 500 мс, один поток, фиксированная куча 512 МиБ. В таблице указаны среднее и погрешность JMH по десяти измерениям.

| Операция | До, мкс | После, мкс | До → после, байт на операцию |
| --- | ---: | ---: | ---: |
| Изменение поля и запись команд, 256 символов | 347,565 ± 9,021 | 3,840 ± 0,118 | 1 430 418 → 12 432 |
| Перенос смешанного текста с иконкой, ширина 210 | 0,745 ± 0,014 | 0,670 ± 0,022 | 2 952 → 2 992 |
| Запись команд TextBlock с иконкой | 1,154 ± 0,036 | 1,167 ± 0,014 | 3 456 → 3 376 |
| Подготовка трёх сегментов Minecraft 1.20.1 | 1,230 ± 0,022 | 0,870 ± 0,054 | 7 924 → 6 552 |
| Подготовка трёх сегментов Minecraft 26.3 | 1,248 ± 0,108 | 0,884 ± 0,017 | 7 840 → 6 552 |

Поле чередует две строки, различающиеся последним символом. Измерение включает замену строки и запись команд без графического бэкенда. На этой нагрузке время сократилось примерно в 90 раз. Для повторной записи команд TextBlock изменение времени в пределах погрешности. При переносе расход памяти вырос на 40 байт на операцию.

Для 1.12.2 и 1.7.10 отдельно измерена раскладка строки «Карта путешественника 150 В корзину» с фиксированными метриками, тестовым атласом и подсчётом глифов. Получено 357,5 ± 7,7 и 363,9 ± 6,1 нс соответственно, аллокации ниже 0,001 байта на операцию. Для GTNH использовалась временная копия [TextLayoutBenchmark](../Minecraft/1.12.2/src/jmh/java/dev/sixik/unigui/cleanroom/backend/TextLayoutBenchmark.java) с заменой пакета и имени класса раскладки. Для этих реализаций приведён один замер, алгоритм раскладки не менялся.

Замеры отражают работу CPU. Вызовы графического драйвера, загрузка атласа и полный кадр Minecraft в них не входят. Клиент игры не запускался.

## Как повторить

В корне проекта запустите тесты и соберите [бенчмарк core](../core/src/jmh/java/dev/sixik/unigui/impl/widget/TypographyBenchmark.java). Для 1.7.10 и 1.12.2 после сборки общих JAR используйте собственные Gradle-обёртки этих каталогов на JDK 25.

```powershell
.\gradlew.bat --configure-on-demand :core:test :editor-kit:test :editor:test :demo:test :minecraft:1.20.1:common:test :minecraft:26.3:common:test
.\gradlew.bat --configure-on-demand :core:jmhJar :core:jar :editor:jar :editor-kit:jar :demo:jar
$jar = (Get-ChildItem core/build/libs/*-jmh.jar | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
java -jar $jar TypographyBenchmark -prof gc -f 2 -wi 3 -i 5 -w 500ms -r 500ms -jvmArgs '-Xms512m -Xmx512m -Djava.awt.headless=true'
```

Для [смешанного рендерера](../Minecraft/common/src/jmh/java/dev/sixik/unigui/backend/minecraft_impl/MixedTypographyBenchmark.java) можно воспользоваться задачами проекта.

```powershell
.\gradlew.bat --configure-on-demand :minecraft:1.20.1:common:sceneJmh --args="MixedTypographyBenchmark -prof gc -f 2 -wi 3 -i 5 -w 500ms -r 500ms"
.\gradlew.bat --configure-on-demand :minecraft:26.3:common:sceneJmh --args="MixedTypographyBenchmark -prof gc -f 2 -wi 3 -i 5 -w 500ms -r 500ms"
```

Для чисел в таблице применялся JMH 1.36 с Temurin 21.0.12.1 для core и старых бэкендов и Temurin 25.0.4.1 для обеих версий смешанного рендерера. Последний запускался напрямую через `org.openjdk.jmh.Main MixedTypographyBenchmark.prepare` с параметрами JVM из команды core и тестовым classpath соответствующего модуля. Задачи `sceneJmh` используют JMH 1.37 и версию Java модуля. Для сопоставимых результатов укажите одинаковые JDK, параметры JVM и версию JMH до и после изменения.
