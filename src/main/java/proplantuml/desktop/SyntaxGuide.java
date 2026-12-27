package proplantuml.desktop;

import proplantuml.activity.Parser;
import proplantuml.core.Source;
import proplantuml.layout.Layout;
import proplantuml.layout.Scene;

/** Curated local examples, rendered by the same parser and painter as a document. */
enum SyntaxGuide {
    QUICK("Быстрый синтаксис", """
            • Начните файл строкой @startuml и завершите строкой @enduml.
            • Пишите по одной инструкции на строку. Обычный комментарий начинается с апострофа.
            • В схемах со связями сначала объявите фигуры с уникальными алиасами, например Bus, затем используйте алиасы в стрелках.
            • Для готового шаблона языка схемы откройте «Гайды». Редактор поддерживает часть PlantUML. Внешние подключения и активная разметка отключены.
            """, """
            @startuml
            [Портал] as Portal
            [Интеграционная шина] as Bus
            Portal --> Bus : Запрос статуса
            @enduml
            """),
    ACTIVITY("Activity Diagram", """
            • Пишите действия как :Текст; после start. Завершайте каждый путь через stop.
            • Ветвление задаётся if (Условие?) then (да), else (нет), endif. Подпишите оба выхода.
            • Для цикла используйте while (Условие?) is (да) и endwhile (нет), для двух параллельных веток — fork, fork again и end fork.
            • Строка |Исполнитель| задаёт дорожку. Переключайте дорожки между блоками верхнего уровня.
            • Перетащите Pod, Service, Ingress или Deployment на стрелку, чтобы добавить действие. В строгом режиме сохраняется обычная строка :Pod;.
            """, """
            @startuml
            |API|
            start
            :Принять заявку;
            if (Данные корректны?) then (да)
              :Сохранить заявку;
              :Запустить Pod; <<pod>>
            else (нет)
              :Вернуть ошибку;
            endif
            stop
            @enduml
            """),
    SEQUENCE("Sequence Diagram", """
            • Объявите участников до сообщений, например actor "Оператор" as User или participant "API" as API.
            • Используйте -> для вызова, --> для ответа и ->> для асинхронного сообщения. Подпись идёт после двоеточия.
            • Фрагменты alt, opt, loop и par закрывайте через end. Ветки alt и par разделяйте через else.
            • Порядок участников задаётся объявлениями, порядок сообщений — строками кода.
            """, Workbench.SEQUENCE),
    CLASS("Class Diagram", """
            • После allowmixing объявите class, abstract class или interface. У каждого объекта свой алиас.
            • Атрибуты и методы запишите внутри подписи через буквальное \\n. Например, class "Заказ\\n- id : UUID\\n+ оплатить()" as Order.
            • Для наследования используйте --|>, для реализации интерфейса — ..|>. Для композиции доступна связь *--, для агрегации — o--.
            """, Workbench.CLASSES),
    COMPONENT("Component Diagram", """
            • Компонент объявляется одной строкой. Например, [Интеграционная шина] as Bus.
            • Для направленной связи используйте -->, для зависимости — ..>. Подпишите протокол или назначение связи после двоеточия.
            • Перетаскивание записывает позицию в комментарий ProPlantUML. При открытии в другом редакторе раскладка может отличаться.
            """, Workbench.COMPONENT),
    STATE("State Machine Diagram", """
            • Добавьте allowmixing. Объявите состояния как state "Название" as Id.
            • Начало и завершение в этом редакторе задаются фигурами <<initial>> и <<final>>.
            • Подпишите события на стрелках. У начального узла один исходящий переход, у финального нет исходящих переходов.
            """, """
            @startuml
            allowmixing
            rectangle "Старт" as Begin <<initial>>
            state "Новая" as NewState
            state "Принята" as Accepted
            rectangle "Конец" as Finish <<final>>
            Begin --> NewState
            NewState --> Accepted : Принять заявку
            Accepted --> Finish : Закрыть
            @enduml
            """),
    USE_CASE("Use Case Diagram", """
            • Добавьте allowmixing, затем объявите акторов через actor и варианты использования через usecase.
            • Соедините актора и его вариант использования линией --. Назовите вариант по цели актора.
            • Для <<include>> используйте пунктирную стрелку к обязательному варианту. Для <<extend>> стрелка идёт от расширения к основному варианту.
            """, """
            @startuml
            allowmixing
            actor "Клиент" as Client
            usecase "Оформить заявку" as Apply
            usecase "Проверить данные" as Check
            Client -- Apply
            Apply ..> Check : <<include>>
            @enduml
            """),
    BPMN("BPMN 2.0", """
            • После allowmixing объявите события и задачи как rectangle с нужным стереотипом. Например, <<start_none>>, <<user_task>>, <<exclusive>> и <<end_none>>.
            • Связывайте шаги внутри пула через -->. Для обмена сообщениями между пулами используйте o..>.
            • Подпишите условия выхода из исключающего шлюза и проверьте, как каждый путь достигает завершения.
            • Профиль предназначен для рисования схем и локальной проверки отдельных правил BPMN.
            """, Workbench.BPMN),
    KUBERNETES("Kubernetes", """
            • После allowmixing используйте фигуры из вкладки K8s. Например, rectangle "Ingress" as Entry <<ingress>>.
            • Покажите маршрут трафика через Ingress, Service и Pod сплошными стрелками. Зависимости от Deployment можно показать пунктиром.
            • В Activity ресурс на стрелке становится шагом потока. Вне потока ресурс остаётся отдельной фигурой.
            • Для отдельной стрелки между действием и свободной фигурой выберите ассоциацию. Ассоциации хранятся в .ppdiagram.
            """, Workbench.K8S),
    C4("C4", """
            • Используйте allowmixing и фигуры из группы «C4 · Архитектура». Для контекста подходят <<c_person>>, <<c_system>> и <<c_external>>.
            • Выберите один уровень детализации. Для контейнеров и компонентов доступны <<c_container>> и <<c_component>>.
            • Укажите направление взаимодействия и его назначение на стрелке.
            """, """
            @startuml
            allowmixing
            rectangle "Клиент" as Client <<c_person>>
            rectangle "Портал заявок" as Portal <<c_system>>
            rectangle "Сервис уведомлений" as Notify <<c_external>>
            Client --> Portal : Подаёт заявку
            Portal --> Notify : Просит отправить уведомление
            @enduml
            """),
    ERD("ER Diagram", """
            • После allowmixing объявите сущности как rectangle со стереотипом <<er_table>>.
            • Поля можно перечислить в подписи через буквальное \\n. Обозначьте первичный ключ PK и внешний ключ FK.
            • Подпишите кратность связи, например 1 : N. Эти пометки описывают модель данных на схеме.
            """, """
            @startuml
            allowmixing
            rectangle "Клиент\\nPK id" as Client <<er_table>>
            rectangle "Заявка\\nPK id\\nFK client_id" as Request <<er_table>>
            Client -- Request : 1 : N
            @enduml
            """),
    DFD("Data Flow Diagram", """
            • Используйте allowmixing и фигуры <<dfd_source>>, <<dfd_process>> и <<dfd_store>>.
            • Поток данных рисуйте через -->. Подписывайте, какие данные передаются.
            • Связывайте источник и накопитель через процесс, когда данные обрабатываются перед записью.
            """, """
            @startuml
            allowmixing
            rectangle "Клиент" as Client <<dfd_source>>
            rectangle "Проверить заявку" as Check <<dfd_process>>
            rectangle "Заявки" as Store <<dfd_store>>
            Client --> Check : Данные заявки
            Check --> Store : Проверенная заявка
            @enduml
            """),
    DMN("DMN", """
            • После allowmixing обозначьте входные данные через <<dmn_input>>, решение — через <<dmn_decision>>.
            • Покажите зависимость решения от входных данных направленной связью. В примере два входа используются в одном решении.
            • Это схема требований к решению. Правила исполнения и таблицы решений можно описать отдельно.
            """, """
            @startuml
            allowmixing
            rectangle "Сумма заявки" as Amount <<dmn_input>>
            rectangle "Категория клиента" as Segment <<dmn_input>>
            rectangle "Допустимый лимит" as Limit <<dmn_decision>>
            Amount --> Limit
            Segment --> Limit
            @enduml
            """),
    FREE("Free Diagram", """
            • Используйте allowmixing, чтобы совмещать фигуры из разных вкладок палитры.
            • Добавляйте фигуру из палитры, чтобы редактор записал правильное объявление и стереотип. Фигуры объявляются до стрелок.
            • У каждой фигуры свой алиас. Например, rectangle "Внешний API" as ExternalAPI.
            • Добавьте комментарий pos, чтобы закрепить координаты, или просто перетащите блок на холсте.
            """, """
            @startuml
            allowmixing
            rectangle "Портал" as Portal
            rectangle "Интеграционная шина" as Bus <<esb>>
            rectangle "Топик заявок" as Topic <<topic>>
            Portal --> Bus : Отправить заявку
            Bus --> Topic : Опубликовать событие
            ' @proplantuml v1 pos Portal 130 160
            ' @proplantuml v1 pos Bus 410 160
            ' @proplantuml v1 pos Topic 690 160
            @enduml
            """);

    final String title;
    final String rules;
    final String source;

    SyntaxGuide(String title,String rules,String source){
        this.title=title;this.rules=rules.strip();this.source=source.stripTrailing();
    }

    Scene scene(){return Layout.create(Parser.parse(new Source(0,source)));}
}
