package proplantuml.desktop;

import java.util.*;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;

/** Translation is restricted to fixed controls. Never translate diagram text. */
final class Language {
    static boolean english;
    private static final Map<String,String> words=new HashMap<>();
    static {
        for(String line:"""
            Подсказки кода · Ctrl+Space¦Code completion · Ctrl+Space
            Найти и заменить¦Find and replace
            Перейти к строке¦Go to line
            Проверьте номер строки¦Check the line number
            Заменить на¦Replace with
            Заменить следующее¦Replace next
            Заменить все¦Replace all
            Заменить все совпадения, включая комментарии?¦Replace all matches, including comments?
            Совпадений нет¦No matches
            Выделить фигуры этого типа¦Select shapes of this type
            Выделить все фигуры¦Select all shapes
            Выделено фигур¦Selected shapes
            Выберите несколько фигур¦Select multiple shapes
            Разложить по сетке¦Arrange in grid
            Потяните маркер к другой фигуре для создания связи¦Drag the handle to another shape to connect
            Поиск команд и объектов…¦Search commands and objects…
            Вкладка¦Tab
            Сменить тему¦Switch theme
            ↑ ↓  Выбор     Enter  Выполнить     Esc  Закрыть¦↑ ↓  Select     Enter  Run     Esc  Close
            Открепить¦Unpin
            Закрепить¦Pin
            Название вкладки…¦Tab name…
            Имя только для вкладки. Очистите для сброса.¦Tab title only. Clear to reset.
            До 80 символов в одну строку¦Up to 80 characters on one line
            Переместить влево¦Move left
            Переместить вправо¦Move right
            Закрыть остальные незакреплённые¦Close other unpinned tabs
            Перетащите блок на стрелку, чтобы изменить порядок шагов¦Drag a block onto an arrow to reorder steps
            Центр фигуры¦Shape center
            Размер фигуры¦Shape size
            Применить¦Apply
            Проверьте числа¦Check the numeric values
            Открыть справочник…¦Open directory…
            Сохранить справочник как…¦Save directory as…
            Связанные диаграммы…¦Linked diagrams…
            Избранное¦Favorites
            Все¦All
            Общие¦General
            Бизнес¦Business
            ИТ¦IT
            Настройки¦Settings
            Поиск фигур…¦Search shapes…
            Перетащите для сортировки или на схему¦Drag to reorder or insert
            Перетащите на схему или в «Избранное»¦Drag to the canvas or Favorites
            Стиль и уровни¦Style and layers
            Заливка¦Fill
            Фон подписи¦Label background
            Линия¦Line
            Тип линии¦Line style
            Сплошная¦Solid
            Штриховая¦Dashed
            Точечная¦Dotted
            Штрихпунктир¦Dash-dot
            Толщина¦Width
            Текст¦Text
            Размер шрифта¦Font size
            Сбросить оформление¦Reset style
            Порядок наложения¦Stacking order
            На передний план¦Bring to front
            На задний план¦Send to back
            Выше¦Bring forward
            Ниже¦Send backward
            Выберите фигуру или линию¦Select a shape or connector
            Выровнять и распределить¦Align and distribute
            По левому краю¦Align left
            По верхнему краю¦Align top
            Центры по вертикали¦Center vertically
            Центры по горизонтали¦Center horizontally
            Равные интервалы по X¦Distribute horizontally
            Равные интервалы по Y¦Distribute vertically
            Добавить участника¦Add participant
            Добавить связь¦Add link
            Вставить действие¦Insert action
            Вставить условие¦Insert decision
            Вставить цикл¦Insert loop
            Параллельные ветки¦Parallel paths
            Завершить путь¦Finish path
            Свернуть до первой фигуры¦Collapse to first shape
            Убрать рамку и разделители…¦Remove frame and dividers…
            Обрамить · alt¦Wrap in alt
            Обрамить · opt¦Wrap in opt
            Обрамить · loop¦Wrap in loop
            Обрамить · par¦Wrap in par
            Проверка…¦Checking…
            Проверяем…¦Checking…
            У задачи нет входящего потока. Проверьте связь -->.¦No incoming flow for this task. Check the --> connector.
            У задачи нет исходящего потока. Проверьте связь -->.¦No outgoing flow for this task. Check the --> connector.
            Удалите лишний end или откройте фрагмент.¦Remove the extra end or open a fragment first.
            Добавьте else или используйте opt для одного сценария.¦Add an else branch or use opt for a single scenario.
            Закройте фрагмент оператором end.¦Close the fragment with end.
            Перед действиями добавьте start.¦Add start before the first action.
            Завершите путь оператором stop.¦Finish the path with stop.
            Укажите исполнителя через |Роль| перед действием.¦Assign an owner using |Role| before the action.
            Подпишите оба выхода, например (да) и (нет).¦Label both exits, for example (yes) and (no).
            Различите условия выхода по веткам.¦Use different exit conditions.
            Проверьте пустую ветку или добавьте действие.¦Check the empty branch or add an action.
            Возможен бесконечный цикл. Укажите изменяемое условие выхода.¦Possible infinite loop. Use an exit condition that can change.
            Добавьте действие в каждую параллельную ветку.¦Add an action to each parallel branch.
            Подпишите условие фрагмента.¦Label the fragment condition.
            Повторяется условие ветки. Уточните различие сценариев.¦Repeated guard. Clarify how the scenarios differ.
            Пустая ветка. Добавьте сообщение или удалите ветку.¦Empty branch. Add a message or remove this branch.
            Проверьте повторный ответ на один вызов в параллельных ветках.¦Check whether parallel branches reply twice to the same call.
            Добавьте параллельную ветку через else.¦Add a parallel branch with else.
            Алиасы отличаются только регистром. Уточните имя участника.¦Aliases differ only in case. Check participant names.
            Тип линии не совпадает с сообщением. Выберите автоматический стиль.¦Line style and message type disagree. Use the automatic style.
            Подпишите сообщение или укажите операцию.¦Name the message or operation.
            HTTP-метод на ответе. Для запроса используйте ->.¦HTTP method on a reply. Use -> for a request.
            Ответ без открытого вызова. Проверьте направление и тип стрелки.¦Reply without a pending call. Check arrow type and direction.
            Проверьте 201 Created для этого метода. Для чтения обычно 200.¦Check 201 Created for this method. Reads typically return 200.
            Для HTTP-ответа используйте обратную стрелку -->.¦Use a reverse --> arrow for an HTTP reply.
            Проверьте асинхронность HTTP-вызова. Синхронный обозначается ->.¦Check whether this HTTP call is asynchronous. Use -> for a synchronous call.
            Участник не используется. Добавьте сообщение или удалите участника.¦Unused participant. Add a message or remove the participant.
            Если нужно подтверждение события, покажите обратное сообщение.¦If the event needs acknowledgement, show a return message.
            Не найден ответ. Добавьте обратное --> или укажите ->> для отправки без ожидания.¦Missing reply. Add a reverse --> or use ->> for a one-way message.
            Уточните сценарий ошибки, например ответ 4xx или 5xx.¦Show the failure scenario, such as a 4xx or 5xx response.
            Укажите таймаут внешнего вызова и действие при его истечении.¦Specify a timeout and what happens when the call times out.
            Цикл наследования. Удалите замыкающее обобщение или замените его ассоциацией.¦Inheritance cycle. Remove the closing generalization or use an association.
            Для реализации интерфейса классом используйте ..|>.¦Use ..|> for a class implementing an interface.
            Проверьте цель реализации. Для наследования класса используйте --|>.¦Check the realization target. Use --|> for class inheritance.
            Цикл include. Уберите зависимость от самого себя.¦Include cycle. Remove the circular dependency.
            Свяжите include/extend только между вариантами использования.¦Use include/extend between use cases only.
            Покажите зависимость пунктиром ..>.¦Use a dashed dependency ..>.
            Похоже, Message Flow внутри пула. Используйте поток управления -->.¦Message flow appears to stay inside a pool. Use sequence flow -->.
            Перенесите Message Flow со шлюза на участника, событие или задачу.¦Move message flow from the gateway to a participant, event or task.
            Совпадают подписи исходящих потоков. Проверьте условия.¦Duplicate outgoing labels. Check the conditions.
            После событийного шлюза укажите ожидающее событие или задачу получения.¦After an event-based gateway use a catching event or a receive task.
            Поток выходит за границу пула. Проверьте пул и замените межпуловую связь на o..>.¦Flow appears to cross a pool boundary. Check the pool and use o..> between pools.
            Укажите направление потока через -->.¦Show flow direction using -->.
            Отдельная группа. Проверьте, нужна ли связь с основной схемой.¦Separate group. Check whether a link to the main diagram is needed.
            Удалите исходящий переход из конечного состояния.¦Remove the outgoing transition from the final state.
            У начального псевдосостояния должен быть один выход и ни одного входа.¦An initial pseudostate needs one outgoing and no incoming transitions.
            Проверьте выбор. Покажите варианты исходящих переходов.¦Check this choice. Show the outgoing alternatives.
            Подпишите условия выхода или укажите поток по умолчанию.¦Label exit conditions or mark the default flow.
            Событийный шлюз требует минимум два исходящих потока.¦An event-based gateway requires at least two outgoing flows.
            У старта нет продолжения. Добавьте исходящий поток.¦Start has no continuation. Add an outgoing flow.
            Завершение без входящего потока. Подключите предшествующий шаг.¦End has no incoming flow. Connect the preceding step.
            Уберите входящий поток управления у старта.¦Remove the incoming sequence flow from the start event.
            Уберите исходящий поток управления у завершения.¦Remove the outgoing sequence flow from the end event.
            Не найден путь от старта к завершению. Проверьте направление потоков.¦No path from start to end. Check the flow directions.
            Проверьте шлюз. Добавьте разветвление или объединение потоков.¦Check the gateway. Add a split or a merge.
            Уберите входящий поток управления у граничного события.¦Remove incoming sequence flow from the boundary event.
            Поместите граничное событие на контур задачи.¦Place the boundary event on the task outline.
            Для чтения увеличьте размер шрифта до 11 или больше.¦Increase the font size to at least 11 for readability.
            Сократите подпись или вынесите детали в комментарий.¦Shorten the label or move details to a comment.
            Похожее название уже есть. Проверьте регистр и дублирование объектов.¦Similar name found. Check capitalization and duplicate objects.
            Проверьте отличие стиля от первого объекта такого типа.¦Check why this style differs from the first object of the same type.
            Достигнут лимит проверки пересечений.¦The intersection check reached its operation limit.
            Прямая¦Straight
            Ортогональная¦Orthogonal
            Кривая¦Curve
            Обход препятствий¦Avoid obstacles
            Сверху¦Top
            Справа¦Right
            Снизу¦Bottom
            Слева¦Left
            Нет¦None
            Стрелка¦Arrow
            Открытая¦Open
            Треугольник¦Triangle
            Ромб¦Diamond
            Закрашенный ромб¦Filled diamond
            Выход¦Source
            Вход¦Target
            Начало¦Start
            Конец¦End
            Подпись у начала¦Start label
            Подпись у конца¦End label
            Сбросить изгиб¦Reset bends
            Связь · середина редактируется двойным щелчком¦Connector · double-click to edit center text
            Справочник · поиск по имени, алиасу или странице¦Directory · search by name, alias or page
            Перейти¦Go to
            Вставить сервис¦Insert service
            Восстановление¦Recovery
            Восстановить¦Restore
            Позже¦Later
            Забыть пути¦Forget paths
            После незавершённого сеанса остались локальные версии.¦Local snapshots were found after an interrupted session.
            Восстановить их в отдельных вкладках? Исходные файлы сохранятся.¦Restore them in separate tabs? Original files will be preserved.
            Комментарий к объекту¦Object comment
            Сохранить изменения?¦Save changes?
            Не сохранять¦Discard
            Отмена¦Cancel
            Найти в коде¦Find in source
            Редактирование¦Edit
            Компонент¦Component
            Участник¦Participant
            Класс¦Class
            Подпись¦Label
            Название¦Name
            Алиас¦Alias
            Атрибуты¦Attributes
            Операции¦Operations
            Условие¦Condition
            Первый выход¦First exit
            Второй выход¦Second exit
            Вопрос¦Question
            Откуда¦From
            Куда¦To
            Пунктирная линия¦Dashed line
            Подтвердите изменения¦Confirm changes
            Добавить связь¦Add link
            Обрамить¦Wrap
            Связь¦Link
            Условие или название¦Condition or name
            Компоненты¦Components
            Сохранено¦Saved
            Открыть PlantUML¦Open PlantUML
            Обновление…¦Updating…
            Открытие…¦Opening…
            Проверьте исходный текст¦Check the source
            Совпадений нет¦No matches
            Готово¦Ready
            Экспорт завершён¦Export complete
            Ошибка файла¦File error
            Выполняется операция с файлом…¦File operation in progress…
            Операция отменена¦Operation canceled
            Недопустимый формат настроек¦Invalid settings format
            Сначала исправьте исходный текст¦Fix the source first
            Начните с @startuml¦Start with @startuml
            Добавьте @enduml¦Add @enduml
            Добавьте stop для незавершённого пути¦Add stop to the unfinished path
            Укажите объявленные алиасы¦Use declared aliases
            Пустая подпись¦Empty label
            Условие не закрыто через endif¦Close the condition with endif
            Отсутствует endwhile¦Missing endwhile
            Ожидается fork again¦Expected fork again
            Директивы и активные вставки отключены¦Directives and active content are disabled
            Ветка else допустима внутри alt или par.¦Only alt and par allow else branches.
            Используйте объявления с алиасами перед связями¦Declare participants with aliases before connectors
            Для ответа используйте -->¦Use --> for replies
            Недостижимый шаг после завершения¦Unreachable step after termination
            Действие записывается как :Текст;¦Write an action as :Text;
            Лишний оператор или граница блока¦Unexpected statement or block boundary
            Проверьте параметры геометрии¦Check geometry parameters
            Проверьте параметры оформления¦Check style parameters
            + Страница|+ Page
            Новая страница|New page
            Закрыть вкладку|Close tab
            Прокрутить вкладки влево|Scroll tabs left
            Прокрутить вкладки вправо|Scroll tabs right
            Закрыть|Close
            Проект ▾|Project ▾
            Холст ▾|Canvas ▾
            Открыть страницы проекта…|Open project pages…
            Сохранить все страницы как…|Save all pages as…
            Из шаблона / восстановить копию…|From template / restore snapshot…
            Справочник объектов и связи…|Object directory and links…
            Вставить фигуры из вкладки…|Insert shapes from tab…
            Локальные версии…|Local versions…
            Снимок сейчас|Save snapshot
            Мини-карта|Minimap
            Привязка к сетке|Snap to grid
            Горячие клавиши…|Shortcuts…
            Общая палитра…|Shared colors…
            Экспорт настроек…|Export settings…
            Импорт настроек…|Import settings…
            Жесты и команды|Gestures and commands
            Создать ▾|New ▾
            Открыть|Open
            Сохранить|Save
            Сохранить как…|Save as…
            Экспорт ▾|Export ▾
            Тёмная тема|Dark mode
            Светлая тема|Light mode
            Поиск|Find
            Фигуры|Shapes
            Стиль|Style
            Код|Source
            Синтаксис|Syntax
            Гайды ▾|Guides ▾
            Быстрый синтаксис|Quick syntax
            Диаграмма из примера|Rendered example
            Код примера|Example code
            Сброс|Reset
            Уместить|Fit
            Порядок|Order
            + Участник|+ Participant
            + Действие|+ Action
            + Блок|+ Block
            + Условие|+ Decision
            + Связь|+ Link
            Вернуться к модели|Return to model
            Правила…|Rules…
            Пример исправления|Fix example
            Авто|Auto
            Деятельность|Activity
            Последовательность|Sequence
            Классы|Classes
            Компоненты|Components
            Состояния|States
            Варианты использования|Use cases
            Общие правила|General rules
            Синтаксис и нотация|Syntax and notation
            Парность запросов и ответов|Match requests and replies
            Ждать ответ на асинхронный вызов|Expect asynchronous replies
            Обработка ошибок|Error handling
            Таймауты|Timeouts
            Исполнители|Owners
            Оформление|Formatting
            Пересечения|Intersections
            Связность|Connectivity
            Названия|Names
            Альтернативы|Alternatives
            Свободная схема · UML|Free canvas · UML
            UML · классы|UML · classes
            Activity · пустая|Activity · blank
            Activity · пример|Activity · example
            Activity · дорожки|Activity · lanes
            BPMN 2.0 · заявка|BPMN 2.0 · request
            Kubernetes · сервис|Kubernetes · service
            Копировать|Copy
            Вставить|Paste
            Дублировать|Duplicate
            Сгруппировать|Group
            Разгруппировать|Ungroup
            Скопировать стиль|Copy style
            Применить стиль|Apply style
            Повернуть на 90°|Rotate 90°
            Закрепить положение|Lock position
            Разблокировать|Unlock
            Комментарий…|Comment…
            Маршрут и наконечники…|Route and arrowheads…
            Изменить подпись|Edit label
            Удалить…|Delete…
            Сбросить позицию|Reset position
            Стиль и уровни…|Style and layers…
            Скрыть мини-карту|Hide minimap
            Привязать к сетке|Snap to grid
            Отключить привязку|Disable snapping
            Строгий PlantUML|Strict PlantUML
            Соединить с…|Connect to…
            Выберите цель связи|Choose a connection target
            Создать связь|Create connection
            Создать ассоциацию|Create association
            Создать ассоциацию или встроить ресурс в поток|Create an association or insert the resource into the flow
            Встроить ресурс в поток|Insert resource into the flow
            Изменить порядок выполнения|Change execution order
            Переход уже существует|The transition already exists
            Ассоциации проекта|Project associations
            Ассоциации проекта…|Project associations…
            Уточнить привязку|Resolve endpoint
            Выберите начало|Choose source
            Выберите конец|Choose destination
            В проекте пока нет ассоциаций|The project has no associations
            Есть ассоциации без однозначной привязки · откройте «Ассоциации проекта»|Some associations need an endpoint. Open Project associations
            Выберите допустимую цель на схеме|Choose a valid target on the diagram
            На схеме нет доступных целей|No compatible targets in this diagram
            Отпустите на доступном объекте|Release over a compatible node
            Выберите цель в той же ветви и дорожке|Choose a target in the same branch and swimlane
            Строгий PlantUML рассчитывает расположение автоматически|Strict PlantUML calculates placement automatically
            Обойти фигуры и уменьшить пересечения|Avoid shapes and reduce crossings
            """.lines().toList()){
            int bar=line.indexOf('¦');if(bar<0)bar=line.indexOf('|');words.put(line.substring(0,bar),line.substring(bar+1));
        }
    }
    static String[] tr(String[] items){return Arrays.stream(items).map(Language::tr).toArray(String[]::new);}
    static String tr(String s){return english?words.getOrDefault(s,s):s;}
    static String hint(String value){
        if(!english)return value;
        for(String prefix:List.of("Синтаксис. ","Защита. ","Ограничение редактора. "))
            if(value.startsWith(prefix))return tr(value.substring(prefix.length()));
        if(value.startsWith("Перекрытие со строкой "))return "Overlaps line "+value.replaceAll("[^0-9]","")+". Move the shapes apart.";
        if(value.startsWith("Линия проходит через объект строки "))return "Connector crosses a shape on line "+value.replaceAll("[^0-9]","")+". Reroute the connector.";
        if(value.startsWith("По структуре — "))return "Check the selected diagram type. It differs from the detected structure.";
        return tr(value);
    }
    static String readable(Enum<?> key){
        String name=key.name().replace('_',' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0))+name.substring(1);
    }
    static void update(Container root){
        for(Component c:root.getComponents()){
            if(c instanceof AbstractButton b&&b.getText()!=null){
                String original=(String)b.getClientProperty("ru");
                if(original==null&&words.containsKey(b.getText())){original=b.getText();b.putClientProperty("ru",original);}
                if(original!=null)b.setText(tr(original));
            }
            if(c instanceof Container nested)update(nested);
        }
    }
}
