# Локальный макрос ProPlantUML для тестирования

Стенд запускает синтетическую страницу с диалогом макроса. Можно вставить диаграмму, изменить PlantUML, добавить лист, сохранить изображение и снова открыть исходник. Страница показывает PNG выбранного листа и хранит опубликованные версии. Повторный запуск с тем же каталогом сохраняет историю. Тестовый HTML-редактор предоставляет текстовый ввод. Общие правила рендера, сериализация и хранилище отделены от UI.

## Запуск из архива

Требуется Java 21. Из распакованного архива запустите команду и откройте [локальную страницу](http://127.0.0.1:8092/).

```sh
java -Djava.awt.headless=true -cp 'lib/*' proplantuml.sandbox.MacroHost data 8092 public
```

Каталог `data` хранит ревизии локальной синтетической страницы. Для второго экземпляра используйте отдельный каталог и другой порт. Не указывайте общий рабочий каталог двух процессов. Стенд работает на loopback и предоставляет роль тестового автора. В нём отсутствуют вход пользователя и модель прав конкретного Confluence. Используйте синтетические данные.

## Сборка из исходников Desktop + Confluence

Подготовьте зависимости командой `mvn -f adapters/confluence-common/pom.xml dependency:resolve`, затем выполните команды ниже. Для браузерного теста задайте `PROPLANTUML_TEST_CHROME`, если Chrome установлен в нестандартный каталог.

```sh
sh adapters/confluence-common/build.sh
sh adapters/confluence-sandbox/build.sh
sh adapters/confluence-sandbox/run.sh
node adapters/confluence-sandbox/test.mjs
```

Пакет не предназначен для установки через Confluence. Облачный адаптер Forge подключает сохранение к конфигурации макроса, Data Center предоставляет собственный адаптер макроса и хранилища. Оба используют общий тип документа, формат ревизий и рендерер. [Forge Custom configuration](https://developer.atlassian.com/platform/forge/add-custom-configuration-to-a-macro/) · [Data Center Macro Module](https://developer.atlassian.com/server/confluence/macro-module/)
