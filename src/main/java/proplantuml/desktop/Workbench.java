package proplantuml.desktop;

import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.layout.*;
import proplantuml.session.History;
import proplantuml.storage.FilesLocal;
import proplantuml.storage.Catalog;
import proplantuml.storage.DiagramFile;
import proplantuml.storage.FilesLocal.Document;
import proplantuml.core.Source;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;
import proplantuml.engine.Presentation;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;

import static proplantuml.desktop.Painter.*;

public final class Workbench extends JPanel {
    public static final String DEMO="""
            @startuml
            start
            :Принять запрос;
            :Проверить идентификатор;
            if (Запрос корректен?) then (да)
              :Получить статус;
              :Вернуть 200;
            else (нет)
              :Вернуть 400;
            endif
            stop
            @enduml
            """;
    static final String BPMN="""
            @startuml
            allowmixing
            rectangle "Старт" as Begin <<start_none>>
            rectangle "Проверить заявку" as Check <<user_task>>
            rectangle "Одобрено?" as Gateway <<exclusive>>
            rectangle "Отправить ответ" as Reply <<send_task>>
            rectangle "Вернуть на доработку" as ReturnTask <<service_task>>
            rectangle "Завершение" as End <<end_none>>
            ' @proplantuml v1 pos Begin 50 120
            ' @proplantuml v1 pos Check 235 120
            ' @proplantuml v1 pos Gateway 445 120
            ' @proplantuml v1 pos Reply 690 120
            ' @proplantuml v1 pos ReturnTask 235 340
            ' @proplantuml v1 pos End 880 120
            Begin --> Check
            Check --> Gateway
            Gateway --> Reply : Да
            Gateway --> ReturnTask : Нет
            ReturnTask --> Check
            Reply --> End
            @enduml
            """;
    static final String K8S="""
            @startuml
            allowmixing
            rectangle "Ingress" as Entry <<ingress>>
            rectangle "Service" as Service <<service>>
            rectangle "Pod A" as A <<pod>>
            rectangle "Pod B" as B <<pod>>
            rectangle "Deployment" as Deploy <<deployment>>
            ' @proplantuml v1 pos Entry 100 200
            ' @proplantuml v1 pos Service 340 200
            ' @proplantuml v1 pos A 600 90
            ' @proplantuml v1 pos B 600 310
            ' @proplantuml v1 pos Deploy 870 200
            Entry --> Service : HTTPS
            Service --> A
            Service --> B
            Deploy ..> A
            Deploy ..> B
            @enduml
            """;
    static final String CLASSES="""
            @startuml
            allowmixing
            class "Заказ\\n- id : UUID\\n+ оплатить()" as Order
            class "Позиция\\n- количество : int\\n+ сумма()" as Item
            interface "Оплата\\n\\n+ провести()" as Payment
            class "Карта\\n- номер : String\\n+ провести()" as Card
            Order *-- Item
            Order ..> Payment
            Card ..|> Payment
            ' @proplantuml v1 pos Order 150 100
            ' @proplantuml v1 pos Item 510 100
            ' @proplantuml v1 pos Payment 150 375
            ' @proplantuml v1 pos Card 510 375
            @enduml
            """;
    private static final String INTEGRATION="""
            @startuml
            |Шина|
            start
            :Принять запрос;
            while (Нужен повтор?) is (да)
              :Повторить запрос;
            endwhile (нет)
            fork
              :Записать результат;
            fork again
              :Подготовить уведомление;
            end fork
            |Сервис уведомлений|
            :Принять событие;
            stop
            @enduml
            """;
    static final String SEQUENCE="""
            @startuml
            actor "Оператор" as User
            participant "Шина" as Bus
            participant "Сервис" as Service
            User -> Bus : Проверить статус
            Bus -> Service : GET /messages/42
            alt Успех
              Service --> Bus : 200 DELIVERED
              Bus --> User : Доставлено
            else Ошибка или таймаут
              Service --> Bus : 503 Unavailable
              Bus --> User : Повторите позже
            end
            @enduml
            """;
    static final String COMPONENT="""
            @startuml
            [Портал] as Portal
            [Шина] as Bus
            [Уведомления] as Notify
            Portal --> Bus : Запрос
            Bus --> Notify : Статус
            @enduml
            """;
    static final String BLANK="@startuml\nallowmixing\n@enduml\n";
    private Theme theme=ThemeSettings.initial();
    private Presentation presentation=Presentation.EMPTY,savedPresentation=Presentation.EMPTY;
    private final JCheckBox strict=new JCheckBox("Строгий PlantUML");
    private boolean projectFile;
    private final JFrame window;
    private final JButton themeSwitch=button("Тёмная тема",this::toggleTheme);
    private final JPanel top=new JPanel();
    private final JPanel historyBar=new JPanel();
    private final JPanel leftBar=strip(theme.surface,38),guideBar=strip(theme.surface,34),
            bar=strip(theme.surface,44),footer=strip(theme.surface,35);
    private final History history=new History();
    private final CodePane code=new CodePane(this::typed);
    private final JLabel status=label(""),position=label(""),zoom=label("100%"),file=label(""),mode=label("Activity");
    private final Tools tools=new Tools(code,this::commit,status,zoom);
    private final Board board=tools.board;
    private final Palette palette=new Palette(board,this::togglePalette);
    private final JPanel side=new JPanel();
    private final Inspector inspector=new Inspector(tools,()->panel(null));
    private final JButton styleButton=button("Стиль",()->panel(inspector.isVisible()?null:inspector));
    private final JButton shapes=button("Фигуры",this::togglePalette);
    private final JButton sourceToggle=button("Код",this::toggleSource);
    private final JPanel left=new JPanel(new BorderLayout());
    private final JSplitPane split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    private final JButton undo=toolbarButton("↶",()->history(true)),redo=toolbarButton("↷",()->history(false));
    private final JButton add=button("+ Действие",()->tools.add(Kind.ACTION,null)),
        decision=button("+ Условие",()->tools.add(Kind.IF,null));
    private final JToggleButton order=new JToggleButton("Порядок");
    private final javax.swing.Timer debounce=new javax.swing.Timer(150,e->parse());
    private final DiagramJobs worker=new DiagramJobs();
    private final ExecutorService io=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
    private Future<?> parsing,reviewJob;
    private Problem problem;
    private final ReviewPane review=new ReviewPane(this::review,this::jump);
    Workspace workspace;
    private final javax.swing.Timer backup=new javax.swing.Timer(60000,e->snapshot(false));
    private proplantuml.storage.Recovery recovery;
    void restore(DiagramFile.LanguageDocument snapshot){
        load(null,snapshot.document(),snapshot.presentation(),snapshot.project());
        saved=null;
        title();
    }

    private void forgetRecovery(){if(recovery!=null){recovery.clear();recovery=null;}}
    private Path copies;
    private long copied=-1;
    private int remaining;
    private String bindings="CDVGU";
    private final int modifier=GraphicsEnvironment.isHeadless()?InputEvent.CTRL_DOWN_MASK:Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    boolean disposablePage(){return !dirty()&&path==null&&(text.equals(DEMO)||text.equals(BLANK));}
    Board canvas(){return board;}
    String name(){return file.getText();}
    void activate(){title();applyTheme();}
    void language(){
        themeSwitch.setText(Language.tr(theme.dark?"Светлая тема":"Тёмная тема"));
        if(board.ready)commands(board.scene.model());
        review.language();palette.language();inspector.language();
    }
    void page(String source){
        load(null,new Document(source,"\n",false,null));
        if(!source.equals(DEMO)&&!source.equals(BLANK)){saved=null;title();}
    }
    void map(){board.ops.map=!board.ops.map;board.repaint();}
    void grid(){board.ops.grid=!board.ops.grid;tools.note(board.ops.grid?"Привязка включена · 24":"Привязка выключена");}
    void gestures(){
        JOptionPane.showMessageDialog(this,"Свободные фигуры и компоненты\n"
            +"Shift + рамка выделяет несколько фигур. Ctrl / ⌘ + щелчок меняет выбор.\n"
            +"Тяните правый нижний угол выделенной фигуры для изменения размера.\n"
            +"Alt / Option + перетаскивание между фигурами создаёт стрелку.\n"
            +"Ресурс Kubernetes на стрелке Activity становится действием.\n"
            +"Пункт «Соединить с…» позволяет выбрать цель без перетаскивания.\n"
            +"Alt / Option + перетаскивание линии добавляет или двигает точку. Alt + щелчок удаляет её.\n"
            +"Правый щелчок по фигуре, линии или фону открывает команды.\n"
            +"F11 переключает полный экран. Настройки сочетаний — в меню «Холст».\n"
            +"Проверка внизу окна показывает замечания. Выберите строку для перехода.");
    }
    void importItems(Workbench source){
        if(!source.board.ready||!board.ready)return;
        try{board.ops.take(source.board.ops);}catch(IllegalArgumentException e){tools.note(e.getMessage());}
    }
    String pageLabel(){
        return path==null?"Страница "+(workspace.pageIndex(this)+1):path.getFileName().toString();
    }
    void catalogFile(boolean save){
        if(busy)return;
        var target=choose(save,".ppcatalog");
        if(target==null)return;
        if(!save){
            fileJob(()->Catalog.decode(FilesLocal.open(target).text()),list->{
                workspace.catalogEntries=list;workspace.catalog("");
            });return;
        }
        var entries=new java.util.ArrayList<>(workspace.catalogEntries);
        try{
            for(var page:workspace.pages())if(page.board.ready){
                entries.addAll(Catalog.index(page.board.scene.model(),page.pageLabel()));
            }
        }catch(IllegalArgumentException ex){tools.note(ex.getMessage());return;}
        fileJob(()->{FilesLocal.save(target,Catalog.encode(entries),null);return true;},ok->{
            workspace.catalogEntries=java.util.List.copyOf(entries);tools.note("Справочник сохранён");
        });
    }
    void locate(Catalog.Entry entry){
        if(busy)return;
        Path input=choose(false,".puml");if(input==null)return;
        fileJob(()->{
            var doc=FilesLocal.open(input);
            var model=Parser.parse(new Source(0,doc.text()));
            if(model.all().stream().noneMatch(n->n.endpoint()&&n.a().equals(entry.id())))
                throw new IOException("В выбранной диаграмме нет такого алиаса");
            return doc;
        },doc->{
            if(!workspace.canAddPage()){tools.note("Закройте одну из шести вкладок");return;}
            workspace.addPage(BLANK);
            var other=workspace.current();
            other.focusAlias=entry.id();other.load(input,doc);
        });
    }
    private String focusAlias;
    void insertService(Catalog.Entry e){
        if(!board.ready)return;
        var m=board.scene.model();
        if(m.all().stream().anyMatch(n->n.endpoint()&&n.a().equals(e.id()))){tools.note("Такой алиас уже есть на странице");return;}
        try{
            boolean seq=m.profile()==Profile.SEQUENCE;
            String name=Changes.field(e.label(),"\\\"");
            int row=seq?m.roots().stream().filter(Node::endpoint).toList().getLast().line()+1:
                m.graph().stream().filter(Node::relation).mapToInt(Node::line).findFirst().orElse(m.endRow());
            String decl=seq?"participant \""+name+"\" as "+e.id():
                (m.profile()==Profile.ACTIVITY?Parser.DRAW:"")+Stencil.COMPONENT.declaration(name,e.id());
            commit(new Changes(m).insert(new Changes.Slot(row,"",false,""),decl));
        }catch(IllegalArgumentException ex){tools.note(ex.getMessage());}
    }
    void toolsLinks(){tools.links=alias->workspace.catalog(alias);}
    void template(){
        if(busy)return;
        var selected=choose(false,".puml");
        if(selected!=null)fileJob(()->FilesLocal.open(selected),doc->workspace.addPage(doc.text()));
    }
    void project(boolean save){
        if(busy)return;
        Path selected=choose(save,".pproject");
        if(selected==null)return;
        if(save){
            var pages=workspace.pages().stream().map(w->new DiagramFile.LanguageDocument(
                    new Document(w.text,"\n",false,null),w.presentation,w.projectFile)).toList();
            fileJob(()->{FilesLocal.save(selected,proplantuml.storage.Pages.encodeDiagrams(pages),null);return true;},
                ok->tools.note("Снимок проекта сохранён. Отдельные файлы не изменены."));
        }else fileJob(()->proplantuml.storage.Pages.openDiagrams(selected),workspace::openDiagrams);
    }
    void versions(){
        if(busy||committing)return;
        if(backup.isRunning()){
            if(JOptionPane.showConfirmDialog(this,"Остановить автосохранение копий для этой страницы?","Версии",2)==0){
                forgetRecovery();backup.stop();copies=null;tools.note("Автосохранение выключено");
            }
            return;
        }
        if(JOptionPane.showConfirmDialog(this,"Копии содержат полный открытый текст. Только для текущей страницы.\n"
            +"Выберите имя в защищённой локальной папке. Раз в минуту при изменениях\n"
            +"появится отдельный файл с датой. До 30 копий за сеанс, без автоудаления.\n"
            +"Приложение сохранит путь и контрольную сумму в профиле для восстановления после сбоя.","Включить локальные версии?",2)!=0)return;
        var selected=choose(true,".puml");
        if(selected==null)return;
        forgetRecovery();recovery=proplantuml.storage.Recovery.local();
        copies=selected;copied=-1;remaining=30;backup.start();snapshot(true);
    }
    void snapshot(boolean manual){
        if(busy||committing)return;
        if(copies==null){if(manual)versions();return;}
        if(!manual&&copied==revision)return;
        long base=revision;String source=text;Document doc=format;Path prefix=copies;
        var marker=recovery;
        var drawing=presentation;
        Path target=prefix.resolveSibling(prefix.getFileName()+"."+java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+".puml");
        busy=true;
        io.submit(()->{
            try{
                byte[] content=drawing.isEmpty()?doc.encode(source):DiagramFile.encode(doc,source,drawing);
                FilesLocal.save(target,content,null);
                boolean marked=marker.mark(target,content);
                SwingUtilities.invokeLater(()->{
                    busy=false;
                    if(copies!=prefix)return;
                    copied=base;
                    if(--remaining==0){backup.stop();copies=null;tools.note("30 версий сохранено. Автосохранение остановлено.");}
                    else if(!marked)tools.note("Версия сохранена. Автовосстановление недоступно, откройте копию вручную.");
                    else tools.note("Локальная версия сохранена · осталось "+remaining);
                });
            }catch(Exception ex){SwingUtilities.invokeLater(()->{
                busy=false;backup.stop();copies=null;tools.note("Запись версии не удалась. Автосохранение остановлено.");
            });}
        });
    }
    private void remap(String value){
        for(char key:bindings.toCharArray())board.getInputMap().remove(KeyStroke.getKeyStroke(key,modifier));
        bindings=value;
        for(int i=0;i<5;i++){
            char command="CDVGU".charAt(i);
            bind(board,modifier,bindings.charAt(i),()->board.ops.shortcut(command));
        }
    }
    static boolean validKeys(String value){
        return value.matches("[A-Z]{5}")&&value.chars().distinct().count()==5&&value.chars().noneMatch(k->"ZYNSOF".indexOf(k)>=0);
    }
    void keys(){
        String value=JOptionPane.showInputDialog(this,"Введите пять разных латинских букв для Ctrl / ⌘.\n"
            +"Копировать, дублировать, вставить, группировать, разгруппировать.\nЗаняты Z Y N S O F",bindings);
        if(value==null)return;
        value=value.toUpperCase(java.util.Locale.ROOT);
        if(validKeys(value))remap(value);else tools.note("Сочетания не изменены. Проверьте буквы.");
    }
    void settings(boolean save){
        if(busy)return;
        Path selected=choose(save,".ppsettings");if(selected==null)return;
        if(save){
            String prefs="ProPlantUML-settings-1\n"+bindings+"\n"+board.ops.grid+"\n"+board.ops.map+"\n"+
                String.join(",",review.enabled.stream().map(Enum::name).toList())+"\n"+
                String.join(",",palette.settings.favorites().stream().map(Stencil::key).toList())+"\n"+
                String.join(",",java.util.Arrays.stream(PaletteSettings.Tab.values()).filter(t->!palette.settings.visible(t)).map(Enum::name).toList())+"\n"+
                String.join(",",Inspector.PASTEL).substring(2)+"\n"+String.join(",",Inspector.INK).substring(2);
            fileJob(()->{FilesLocal.save(selected,prefs.getBytes(java.nio.charset.StandardCharsets.UTF_8),null);return true;},x->tools.note("Настройки сохранены"));
        }else fileJob(()->ProfileSettings.parse(FilesLocal.open(selected).text()),p->{
            workspace.colors(p.fill(),p.ink());remap(p.keys());board.ops.grid=p.grid();board.ops.map=p.map();
            review.enabled.clear();review.enabled.addAll(p.rules());review();
            palette.settings.replace(p.favorites());palette.hideTabs(p.hidden());board.repaint();
            tools.note("Настройки применены. Избранное и вкладки сохранены в профиле.");
        });
    }
    void jump(int row){
        if(!left.isVisible())toggleSource();
        code.requestFocusInWindow();code.showRow(row);
        if(tools.ready)board.reveal(row);
    }
    private void review(){
        if(worker.closed())return;
        if(reviewJob!=null)reviewJob.cancel(false);
        review.showReport(null);
        var scene=tools.ready?board.scene:null;
        var failure=problem;
        if(scene==null&&failure==null)return;
        long base=revision;var type=review.choice();String source=text;
        reviewJob=worker.submit(()->{
            var report=scene==null?Review.invalid(source,failure,type):Review.check(scene,type);
            SwingUtilities.invokeLater(()->{if(base==revision&&type==review.choice())review.showReport(report);});
        });
    }
    private String text="",saved="";
    private Path path;
    private Document format;
    private final DiagramEngine engine=new DiagramEngine();
    private long revision;
    private int errorLine=-1;
    private boolean busy,committing;
    private String search="";

    public Workbench(JFrame frame) {
        this(frame,null);
    }

    Workbench(JFrame frame,Workspace workspace) {
        super(new BorderLayout());
        window=frame;this.workspace=workspace;
        board.ops.associate=(from,to)->changePresentation(presentation.associate(board.scene.model(),from,to));
        board.ops.associations=this::editAssociations;
        board.ops.hasAssociation=node->presentation.links().stream().anyMatch(link->
                presentation.endpoint(board.scene.model(),link.from())==node ||
                presentation.endpoint(board.scene.model(),link.to())==node);
        debounce.setRepeats(false);
        setBackground(theme.paper);
        configureHeader();
        if(workspace==null)add(top,BorderLayout.NORTH);


        guideBar.add(label("  PlantUML"));
        var syntax=button("Синтаксис",()->showGuide(SyntaxGuide.QUICK));
        syntax.setFocusable(true);
        guideBar.add(syntax);
        var guides=button("Гайды ▾",()->{});
        guides.setFocusable(true);
        guides.addActionListener(e->showGuideMenu(guides));
        guideBar.add(guides);
        guideBar.add(Box.createHorizontalGlue());
        var assist=button("…",this::complete);
        assist.setToolTipText(Language.tr("Подсказки кода · Ctrl+Space"));
        assist.getAccessibleContext().setAccessibleName(assist.getToolTipText());
        leftBar.add(assist);
        leftBar.add(Box.createHorizontalGlue());
        Dimension toggleSize=new Dimension(themeSwitch.getFontMetrics(themeSwitch.getFont()).stringWidth("Светлая тема")+25,34);
        themeSwitch.setPreferredSize(toggleSize);themeSwitch.setMaximumSize(toggleSize);
        leftBar.add(themeSwitch);
        themeSwitch.setToolTipText("Переключить тему · Ctrl/Cmd + Shift + L");
        leftBar.add(button("Поиск",this::find));
        var sourceHeader=new JPanel(new BorderLayout());
        sourceHeader.add(guideBar,BorderLayout.NORTH);sourceHeader.add(leftBar,BorderLayout.SOUTH);
        left.add(sourceHeader,BorderLayout.NORTH);left.add(code.scroll());
        left.setMinimumSize(new Dimension(275,200));
        var right=new JPanel(new BorderLayout());

        order.setFocusable(false);order.setFont(font(12,Font.PLAIN));
        order.addActionListener(e->{updateOrder();board.reorder=order.isSelected();
            tools.note(board.reorder?"Перетащите блок на стрелку, чтобы изменить порядок шагов":"Перетаскивание меняет позицию");});
        order.setToolTipText("Перетащите блок на стрелку, чтобы изменить порядок шагов");
        bar.add(shapes);bar.add(styleButton);bar.add(Box.createHorizontalStrut(3));bar.add(sourceToggle);bar.add(Box.createHorizontalStrut(8));bar.add(add);bar.add(decision);bar.add(order);bar.add(Box.createHorizontalGlue());
        bar.add(button("Сброс",tools::reset));bar.add(button("−",()->board.zoom(1/1.2)));
        zoom.setMinimumSize(new Dimension(41,24));zoom.setPreferredSize(new Dimension(41,24));
        zoom.setMaximumSize(new Dimension(41,24));zoom.setHorizontalAlignment(SwingConstants.CENTER);
        bar.add(zoom);bar.add(button("+",()->board.zoom(1.2)));bar.add(button("Уместить",board::fit));
        right.add(bar,BorderLayout.NORTH);right.add(board);
        right.setMinimumSize(new Dimension(442,200));
        split.setUI(new BasicSplitPaneUI(){
            @Override public BasicSplitPaneDivider createDefaultDivider(){
                return new BasicSplitPaneDivider(this){
                    @Override public void paint(Graphics g){
                        g.setColor(theme.border);
                        g.fillRect(0,0,getWidth(),getHeight());
                        g.setColor(theme.muted);
                        for(int offset=-5;offset<=5;offset+=5)
                            g.fillOval(getWidth()/2-1,getHeight()/2+offset-1,2,2);
                    }
                };
            }
        });
        split.setLeftComponent(left);split.setRightComponent(right);
        split.setResizeWeight(.36);split.setContinuousLayout(true);split.setDividerSize(5);split.setBorder(null);
        add(split);side.setLayout(new BoxLayout(side,BoxLayout.X_AXIS));
        inspector.setVisible(false);side.add(palette);side.add(inspector);add(side,BorderLayout.EAST);
        styleButton.setToolTipText("Оформление и порядок наложения");
        tools.openStyle=()->panel(inspector);
        board.selectionChanged=()->{if(inspector.isVisible())inspector.refresh();};
        shapes.setToolTipText("Показать или скрыть библиотеку фигур");
        sourceToggle.setToolTipText("Показать или скрыть код PlantUML");
        board.addPropertyChangeListener("placing",e->palette.repaint());
        bar.addComponentListener(new ComponentAdapter(){
            public void componentResized(ComponentEvent e){compactBar();}
        });
        SwingUtilities.invokeLater(()->{
            if(getWidth()<1050 && left.isVisible())toggleSource();
            else split.setDividerLocation(.36);
            compactBar();
        });

        footer.setLayout(new BorderLayout(18,0));
        mode.setForeground(theme.accent);var checks=new JPanel(new FlowLayout(FlowLayout.LEFT,6,0));checks.setOpaque(false);
        checks.add(mode);
        strict.setName("strict-plantuml");
        strict.setText(Language.tr("Строгий PlantUML"));
        strict.setOpaque(false);
        strict.addActionListener(e->{
            if(strict.isSelected() && !presentation.isEmpty()){
                strict.setSelected(false);
                tools.note("Сначала сохраните отдельную копию PlantUML без ассоциаций");
                return;
            }
            board.documentMode=strict.isSelected()?DocumentMode.STRICT:DocumentMode.PROJECT;
            pending(false);
            parse();
        });
        checks.add(strict);checks.add(review.toggle);footer.add(checks,BorderLayout.WEST);
        status.setMinimumSize(new Dimension(80,22));status.setMaximumSize(new Dimension(1200,22));
        footer.add(status);footer.add(position,BorderLayout.EAST);
        var bottom=new JPanel(new BorderLayout());bottom.add(review);bottom.add(footer,BorderLayout.SOUTH);add(bottom,BorderLayout.SOUTH);
        status.addPropertyChangeListener("text",e->status.setToolTipText(status.getText()));
        status.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        status.addMouseListener(new MouseAdapter(){
            public void mouseClicked(MouseEvent e){if(errorLine>=0){if(!left.isVisible())toggleSource();code.requestFocusInWindow();code.showRow(errorLine);}}
        });
        code.addPropertyChangeListener("inputLimit",e->tools.note(
                "Правка отклонена · лимит 2 млн символов, 20 000 строк, 8192 символа в строке"));
        code.addCaretListener(e->{
            int row=code.row();
            position.setText("Стр. "+(row+1)+"   Стлб. "+(e.getDot()-code.offset(row)+1)+"     UTF-8 ");
            if(tools.ready && code.hasFocus()){
                board.selectRow(row);
            }
        });
        applyTheme();
        shortcuts();
        load(null,new Document(DEMO,"\n",false,null));
    }
    @Override public void doLayout(){
        super.doLayout();
        compactBar();
    }
    private void compactBar(){
        add.setVisible(bar.getWidth()>=752);decision.setVisible(bar.getWidth()>=752);
        order.setVisible(bar.getWidth()>=570 && board.scene!=null && board.scene.model().profile()==Profile.ACTIVITY);
    }
    private void togglePalette(){panel(palette.isVisible()?null:palette);}
    private void panel(JPanel current){
        palette.cancelDrag();board.cancel();palette.setVisible(current==palette);inspector.setVisible(current==inspector);
        side.setVisible(current!=null);board.styling=current==inspector;
        if(board.styling)inspector.refresh();
        if(current!=null && getWidth()<1050 && left.isVisible())toggleSource();
        updatePanels();revalidate();repaint();
    }
    private void toggleSource(){
        board.cancel();
        boolean show=!left.isVisible();
        if(show && getWidth()<1050)panel(null);
        left.setVisible(show);split.setDividerSize(show?5:0);
        split.setDividerLocation(show?.36:0);
        updatePanels();revalidate();repaint();
    }
    private void updatePanels(){
        for(var b:new JButton[]{shapes,styleButton,sourceToggle}){
            boolean on=b==shapes?palette.isVisible():b==styleButton?inspector.isVisible():left.isVisible();
            b.setOpaque(true);b.setBackground(on?theme.label:theme.surface);
            b.setForeground(on?theme.accent:theme.ink);
        }
    }
    void toggleTheme(){
        theme=theme==Theme.DARK?Theme.LIGHT:Theme.DARK;
        applyTheme();
        ThemeSettings.remember(theme);
    }
    private void applyTheme(){
        ThemeSettings.defaults(theme);if(workspace!=null&&workspace.current()==this)workspace.theme(theme);
        board.applyTheme(theme);
        setBackground(theme.paper);
        top.setBackground(theme.header);
        themeSwitch.setText(Language.tr(theme.dark?"Светлая тема":"Тёмная тема"));
        for(var row:new JPanel[]{guideBar,leftBar,bar,footer}){
            row.setBackground(theme.surface);
            for(Component c:row.getComponents())c.setForeground(theme.ink);
        }
        themeSwitch.setForeground(theme.accent);
        themeSwitch.setBackground(theme.label);
        themeSwitch.setOpaque(true);
        themeSwitch.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.accent,1,true),
                new EmptyBorder(4,7,4,7)));
        mode.setForeground(theme.accent);
        status.setForeground(errorLine>=0 || board.scene!=null && board.scene.overlap()?theme.warning:theme.wire);
        order.setContentAreaFilled(false);order.setOpaque(true);
        order.setBorder(new EmptyBorder(6,9,6,9));
        updateOrder();
        split.setBackground(theme.border);
        JScrollPane scroll=(JScrollPane)SwingUtilities.getAncestorOfClass(JScrollPane.class,code);
        scroll.getViewport().setBackground(theme.surface);
        scroll.getRowHeader().setBackground(theme.surface);
        for(JScrollBar scrollbar:new JScrollBar[]{scroll.getHorizontalScrollBar(),scroll.getVerticalScrollBar()}){
            scrollbar.setBackground(theme.surface);
            scrollbar.setForeground(theme.muted);
            scrollbar.updateUI();
        }
        review.apply(theme);code.apply(theme);palette.apply(theme);inspector.apply(theme);updatePanels();
        revalidate();repaint();
    }
    private void updateOrder(){
        order.setBackground(order.isSelected()?theme.label:theme.surface);
        order.setForeground(order.isSelected()?theme.accent:theme.ink);
    }
    private static Font font(int size,int weight){return new Font(Font.SANS_SERIF,weight,size);}
    private JLabel label(String s){
        JLabel l=new JLabel(s);l.putClientProperty("html.disable",true);
        l.setForeground(theme.ink);l.setFont(font(12,Font.BOLD));return l;
    }
    private static JPanel strip(Color c,int h){
        JPanel p=new JPanel();p.setLayout(new BoxLayout(p,BoxLayout.X_AXIS));p.setBackground(c);
        p.setBorder(new EmptyBorder(0,10,0,10));p.setPreferredSize(new Dimension(1,h));return p;
    }
    private JButton button(String name,Runnable onClick){
        var b=new JButton(name);b.setFocusable(false);b.setForeground(theme.ink);
        b.setFont(font(13,Font.PLAIN));b.setContentAreaFilled(false);b.setBorder(new EmptyBorder(8,9,8,9));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e->onClick.run());
        b.addMouseListener(new MouseAdapter(){
            public void mouseEntered(MouseEvent e){b.setForeground(theme.accent);}
            public void mouseExited(MouseEvent e){b.setForeground(b==themeSwitch || b==styleButton && inspector.isVisible() || b==shapes && palette.isVisible() || b==sourceToggle && left.isVisible()?theme.accent:theme.ink);}
        });
        return b;
    }
    private static void popup(JComponent anchor,String[] names,IntConsumer action){
        JPopupMenu menu=new JPopupMenu();
        for(int i=0;i<names.length;i++){
            int index=i;
            var item=new JMenuItem(Language.tr(names[i]));item.addActionListener(e->action.accept(index));menu.add(item);
        }
        menu.show(anchor,0,anchor.getHeight());
    }
    JPanel commandBar(){return top;}
    JPanel historyBar(){return historyBar;}

    static JButton toolbarButton(String name,Runnable action){
        var b=new JButton(name);
        b.setFont(font(13,Font.PLAIN));
        b.setContentAreaFilled(false);
        b.setBorder(new EmptyBorder(7,6,7,6));
        b.setForeground(Color.WHITE);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e->action.run());
        b.addMouseListener(new MouseAdapter(){
            @Override public void mouseEntered(MouseEvent e){b.setForeground(new Color(0x77E0CD));}
            @Override public void mouseExited(MouseEvent e){b.setForeground(Color.WHITE);}
        });
        return b;
    }

    private void configureHeader(){
        var h=top;
        h.setLayout(new BoxLayout(h,BoxLayout.X_AXIS));
        if(workspace==null){
            var brand=label("  ProPlantUML   ");brand.setForeground(Color.WHITE);brand.setFont(font(19,Font.BOLD));
            h.add(brand);
            var version=label("v0.11.0     ");version.setForeground(new Color(0x9EB9CC));h.add(version);
            file.setForeground(new Color(0xBBD1E0));h.add(file);h.add(Box.createHorizontalGlue());
            h.setPreferredSize(new Dimension(1,58));
        }else h.setOpaque(false);
        JButton create=toolbarButton("Создать ▾",()->{});
        create.addActionListener(e->popup(create,new String[]{"Свободная схема · UML","UML · классы","Activity · пустая","Activity · пример","Activity · дорожки","Sequence","Component","BPMN 2.0 · заявка","Kubernetes · сервис"},
                i->start(new String[]{BLANK,CLASSES,"@startuml\nstart\nstop\n@enduml\n",DEMO,INTEGRATION,SEQUENCE,COMPONENT,BPMN,K8S}[i])));
        JButton export=toolbarButton("Экспорт ▾",()->{});
        export.addActionListener(e->{
            var formats=java.util.Arrays.stream(Export.values()).filter(type->type!=Export.DIRECTIONS ||
                    board.scene!=null && board.scene.model().profile()==Profile.COMPONENT).toList();
            popup(export,formats.stream().map(type->type.label).toArray(String[]::new),i->export(formats.get(i)));
        });
        undo.setFont(font(20,Font.PLAIN));redo.setFont(font(20,Font.PLAIN));
        undo.setToolTipText("Отменить");redo.setToolTipText("Повторить");
        if(workspace==null){
            h.add(undo);h.add(redo);
        }else{
            historyBar.setOpaque(false);
            historyBar.setLayout(new BoxLayout(historyBar,BoxLayout.X_AXIS));
            historyBar.add(undo);historyBar.add(redo);
        }
        for(var b:new JButton[]{create,toolbarButton("Открыть",this::open),
                toolbarButton("Сохранить",()->save(false,null)),toolbarButton("Сохранить как…",()->save(true,null)),
                export,toolbarButton("?",this::help)})h.add(b);
    }

    private void bind(JComponent target,int mask,int key,Runnable action){
        KeyStroke stroke=KeyStroke.getKeyStroke(key,mask);
        String name=stroke.toString();
        target.getInputMap(target==this?WHEN_IN_FOCUSED_WINDOW:WHEN_FOCUSED).put(stroke,name);
        target.getActionMap().put(name,new AbstractAction(){public void actionPerformed(ActionEvent e){action.run();}});
    }
    private void shortcuts(){
        int cmd=GraphicsEnvironment.isHeadless()?InputEvent.CTRL_DOWN_MASK:Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(this,0,KeyEvent.VK_ESCAPE,board::cancel);
        bind(this,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_P,this::commandsDialog);
        bind(this,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_L,this::toggleTheme);
        bind(this,cmd,KeyEvent.VK_S,()->save(false,null));bind(this,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_S,()->save(true,null));
        bind(this,cmd,KeyEvent.VK_N,()->start("@startuml\nstart\nstop\n@enduml\n"));
        bind(this,cmd,KeyEvent.VK_O,this::open);bind(this,cmd,KeyEvent.VK_F,this::find);
        for(JComponent c:new JComponent[]{code,board}){
            bind(c,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_L,this::toggleTheme);
            bind(c,cmd,KeyEvent.VK_Z,()->history(true));bind(c,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_Z,()->history(false));
            bind(c,cmd,KeyEvent.VK_Y,()->history(false));
        }
        bind(code,cmd,KeyEvent.VK_V,code::paste);
        bind(code,InputEvent.CTRL_DOWN_MASK,KeyEvent.VK_SPACE,this::complete);
        bind(code,cmd,KeyEvent.VK_G,this::lineDialog);
        bind(code,cmd|InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_F,this::replaceDialog);
        for(char key:"ACDVGU".toCharArray())bind(board,cmd,key,()->board.ops.shortcut(key));
        bind(this,0,KeyEvent.VK_F11,()->{
            if(window!=null){
                var screen=window.getGraphicsConfiguration().getDevice();
                screen.setFullScreenWindow(screen.getFullScreenWindow()==window?null:window);
            }
        });
        bind(board,0,KeyEvent.VK_F2,()->tools.edit(board.selection));
        bind(board,0,KeyEvent.VK_DELETE,()->tools.delete(board.selection,0));
        bind(board,0,KeyEvent.VK_BACK_SPACE,()->tools.delete(board.selection,0));
        bind(board,0,KeyEvent.VK_INSERT,()->tools.add(Kind.ACTION,null));
        bind(board,InputEvent.SHIFT_DOWN_MASK,KeyEvent.VK_F10,()->tools.menu(board.selection,null,20,20));
    }
    private void showGuideMenu(JButton anchor){
        var menu=new JPopupMenu();
        menu.setBorder(BorderFactory.createLineBorder(theme.border));
        for(var guide:SyntaxGuide.values()){
            if(guide==SyntaxGuide.QUICK)continue;
            var item=new JMenuItem(guide.title);
            item.addActionListener(e->showGuide(guide));
            menu.add(item);
        }
        menu.show(anchor,0,anchor.getHeight());
    }

    private void showGuide(SyntaxGuide guide){
        var panel=new GuidePanel(guide,theme,Math.clamp(getWidth()-70,580,860));
        JOptionPane.showMessageDialog(this,panel,Language.tr(guide.title),JOptionPane.PLAIN_MESSAGE);
    }

    private void help(){
        JOptionPane.showMessageDialog(this,"Введите PlantUML слева. Справа нажмите на стрелку, чтобы добавить шаг.\n"
            +"«Фигуры» открывает библиотеку. Перетащите фигуру или нажмите на неё и на холст. Esc отменяет вставку.\n"
            +"Перетащите фигуры на вкладку «Избранное». В «Настройках» панели фигур можно скрыть разделы.\n"
            +"Для свободной расстановки выберите «Создать → Свободная схема · UML».\n"
            +"«Стиль» настраивает заливку, линии и текст. В списке уровней первый объект находится сверху.\n"
            +"Для связи выделите первую фигуру и перенесите связь на вторую.\n"
            +"Двойной щелчок или F2 меняет подпись. Delete удаляет выделенный блок.\n"
            +"Перетаскивание меняет позицию. Shift + перенос на стрелку меняет порядок.\n"
            +"Правый щелчок открывает команды для веток и циклов.\n"
            +"Светлая и тёмная темы — Ctrl или Cmd + Shift + L. PNG и SVG остаются светлыми.\n"
            +"Масштаб — Ctrl или Cmd + колесо. Панорама — потяните фон.\n"
            +"Если схема вне экрана, нажмите «Вернуться к модели» на холсте.\n\n"
            +"Activity: start, :действие;, if, else, endif, while, fork, stop.\n"
            +"Sequence и Component: простые объявления и связи. См. меню «Создать».\n"
            +"Сохранить · .puml с позициями для ProPlantUML. Другие редакторы строят схему заново.\n"
            +"Экспорт · SVG сохраняет вид схемы. Для чистого текста выберите PlantUML без координат.",
            "ProPlantUML 0.11.0 · Локальный редактор",JOptionPane.PLAIN_MESSAGE);
    }
    void commandsDialog(){
        var menu=new CommandSearch();
        menu.command("Уместить",board::fit);
        menu.command("Выделить все фигуры",()->board.ops.shortcut('A'));
        menu.command("Фигуры",this::togglePalette);
        menu.command("Стиль и уровни",()->panel(inspector));
        menu.command("Код",this::toggleSource);
        menu.command("Найти в коде",this::find);
        menu.command("Найти и заменить",this::replaceDialog);
        menu.command("Перейти к строке",this::lineDialog);
        menu.command("Подсказки кода · Ctrl+Space",this::complete);
        menu.command("Мини-карта",this::map);
        menu.command("Привязка к сетке",this::grid);
        menu.command("Сменить тему",this::toggleTheme);
        menu.command("Синтаксис",()->showGuide(SyntaxGuide.QUICK));
        menu.command("Открыть",this::open);
        menu.command("Сохранить",()->save(false,null));
        menu.command("Сохранить как…",()->save(true,null));
        if(workspace!=null){
            menu.command("Новая страница",()->workspace.addPage(null));
            for(var page:workspace.pages())
                menu.add(Language.tr("Вкладка")+" · "+workspace.tabs.caption(page),()->workspace.selectPage(page));
        }
        long base=revision;
        if(board.ready)for(var layer:board.scene.selectable()){
            int row=layer.key().row();
            menu.add((row+1)+"   "+layer.title(),()->{
                if(base==revision&&board.ready){
                    jump(row);
                    board.focusLayer(layer);
                    board.ops.pick(layer.node(),false);
                }
            });
        }
        menu.show(this,theme);
    }

    private void lineDialog(){
        String value=JOptionPane.showInputDialog(this,Language.tr("Перейти к строке"),code.row()+1);
        if(value==null)return;
        try{
            int line=Integer.parseInt(value.strip());
            if(line<1||line>code.getDocument().getDefaultRootElement().getElementCount())
                throw new NumberFormatException();
            jump(line-1);
        }catch(NumberFormatException ex){tools.note(Language.tr("Проверьте номер строки"));}
    }

    private void complete(){
        if(!left.isVisible())toggleSource();
        code.requestFocusInWindow();
        int caret=code.getCaretPosition();
        long base=revision;
        var result=CodeAssist.suggestions(text,caret);
        if(result.items().isEmpty()){tools.note(Language.tr("Совпадений нет"));return;}
        var menu=new CommandSearch();
        result.items().forEach((label,insertion)->menu.add(label,()->{
            if(base!=revision)return;
            code.select(result.start(),caret);
            history.boundary();
            code.replaceSelection(insertion);
            history.boundary();
            code.requestFocusInWindow();
        }));
        menu.show(this,theme,Language.tr("Подсказки кода · Ctrl+Space"));
    }

    private void replaceDialog(){
        if(!left.isVisible())toggleSource();
        var term=new JTextField(search,26);
        var value=new JTextField(26);
        var panel=new JPanel(new GridLayout(0,1,0,5));
        panel.add(new JLabel(Language.tr("Найти в коде")));panel.add(term);
        panel.add(new JLabel(Language.tr("Заменить на")));panel.add(value);
        String[] options=Language.tr(new String[]{"Заменить следующее","Заменить все","Отмена"});
        long base=revision;
        int choice=JOptionPane.showOptionDialog(this,panel,Language.tr("Найти и заменить"),
                JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,options,options[0]);
        if(choice<0||choice>1||revision!=base||term.getText().isEmpty())return;
        search=term.getText();
        int start=text.indexOf(search,code.getSelectionStart());
        if(start<0)start=text.indexOf(search);
        if(start<0){tools.note(Language.tr("Совпадений нет"));return;}
        try{
            String replacement=value.getText();
            int end=start+search.length();
            if(choice==1){
                var result=CodeAssist.replaceAll(text,search,replacement);
                if(JOptionPane.showConfirmDialog(this,Language.tr("Заменить все совпадения, включая комментарии?")+" "+result.count(),
                        Language.tr("Найти и заменить"),JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION||base!=revision)return;
                start=0;
                end=text.length();
                replacement=result.text();
            }
            history.boundary();
            code.select(start,end);
            code.replaceSelection(replacement);
            history.boundary();
            code.requestFocusInWindow();
        }catch(IllegalArgumentException ex){tools.note(ex.getMessage());}
    }

    private void find(){
        if(!left.isVisible())toggleSource();
        String s=JOptionPane.showInputDialog(this,Language.tr("Найти в коде"),search);
        if(s==null||s.isEmpty())return;
        search=s;
        int i=text.indexOf(s,code.getSelectionEnd());
        if(i<0)i=text.indexOf(s);
        if(i<0)tools.note("Совпадений нет");
        else{code.requestFocusInWindow();code.select(i,i+s.length());}
    }
    private void title(){
        String name=(dirty()?"●  ":"")+(path==null?"Без имени.puml":path.getFileName());
        if(name.regionMatches(true,0,"<html",0,5))name=" "+name;
        file.setText(workspace==null&&name.length()>36?name.substring(0,32)+"…":name);
        if(workspace!=null)workspace.title(this,file.getText());else if(window!=null)window.setTitle(name+" — ProPlantUML");
        undo.setEnabled(history.undoable());redo.setEnabled(history.redoable());
    }
    private boolean dirty(){return !text.equals(saved) || !presentation.equals(savedPresentation);}
    private void load(Path p,Document doc){
        load(p,doc,Presentation.EMPTY,false);
    }

    private void load(Path p,Document doc,Presentation restored,boolean project){
        presentation=savedPresentation=restored;
        projectFile=project;
        if(!presentation.isEmpty()){
            strict.setSelected(false);
            board.documentMode=DocumentMode.PROJECT;
        }
        if(workspace!=null)workspace.tabs.resetAlias(this);
        forgetRecovery();backup.stop();copies=null;history.clear();path=p;format=doc;saved=doc.text();text=saved;
        order.setSelected(false);updateOrder();board.reorder=false;
        pending(true);review.type.setSelectedItem(Review.Type.AUTO);code.update(text,0);title();parse();
    }
    private void typed(String value,int before,int after,Source.Edit edit){
        var source=new Source(revision,text);
        var next=presentation.rebase(source,value,java.util.List.of(edit),false);
        history.record(text,value,before,after,true,presentation,next);
        text=value;presentation=next;
        pending(false);title();debounce.restart();
    }
    private void history(boolean reverse){
        var change=history.step(text,reverse);
        if(change==null)return;
        text=change.text();presentation=change.presentation();
        if(!presentation.isEmpty() && board.documentMode==DocumentMode.STRICT){
            strict.setSelected(false);
            board.documentMode=DocumentMode.PROJECT;
        }
        pending(false);code.update(text,change.caret());title();parse();
    }
    private void pending(boolean reset){
        code.clearError();++revision;problem=null;review.showReport(null);committing=false;errorLine=-1;
        if(parsing!=null)parsing.cancel(false);
        debounce.stop();tools.ready=false;
        board.pending(reset?"Открытие…":"",reset);
        status.setForeground(theme.wire);status.setText(Language.tr("Обновление…"));
    }
    private void parse(){
        if(worker.closed())return;
        Source snapshot=new Source(revision,text);
        var documentMode=board.documentMode;
        parsing=worker.calculate(()->engine.analyze(snapshot,documentMode),scene->{
            if(engine.isCurrent(snapshot,revision,text))publish(scene,code.row());
        },ex->{
            if(!engine.isCurrent(snapshot,revision,text))return;
            String message="Не удалось построить схему";
            if(ex instanceof Problem p){
                problem=p;review();errorLine=p.row;code.markError(p.row);message="Строка "+(p.row+1)+" · "+p.getMessage();
            }
            status.setForeground(theme.warning);status.setText(message);
            board.pending(board.scene==null?"Проверьте исходный текст":"Предыдущая версия · правки отключены",false);
            code.highlight(text);
        });
    }
    private void commands(Model m){
        add.setText(Language.tr(switch(m.profile()){case ACTIVITY->"+ Действие";case SEQUENCE->"+ Участник";case COMPONENT->"+ Блок";}));
        decision.setText(Language.tr(m.profile()==Profile.ACTIVITY?"+ Условие":"+ Связь"));
    }
    private void publish(Scene scene,int row){
        var m=scene.model();
        mode.setText(switch(m.profile()){case ACTIVITY -> "Activity";case COMPONENT -> m.mixed()?"UML":"Component";case SEQUENCE -> "Sequence";});
        commands(m);
        code.highlight(text);
        Scene displayed=scene.withPresentation(presentation);
        tools.ready=true;problem=null;board.publish(displayed,row);review();compactBar();
        if(focusAlias!=null){
            m.all().stream().filter(n->n.endpoint()&&n.a().equals(focusAlias)).findFirst().ifPresent(n->jump(n.line()));
            focusAlias=null;
        }
        status.setForeground(scene.overlap()?theme.warning:theme.wire);
        tools.note(displayed.associations().size()<presentation.links().size()
                ?"Есть ассоциации без однозначной привязки · откройте «Ассоциации проекта»":scene.overlap()?"Фигуры перекрываются · порядок можно изменить в разделе «Стиль»":
                "Готово   ·   "+m.all().size()+" элементов   ·   Двойной щелчок для изменения");
    }
    private void commit(Changes.Plan plan){
        var before=board.scene;
        if(!tools.ready || !engine.isCurrent(plan.base(),revision,text)
                || !engine.belongsTo(before,plan) || plan.edits().isEmpty())return;
        int oldCaret=code.getCaretPosition();
        var documentMode=board.documentMode;
        var previousPresentation=presentation;
        committing=true;tools.ready=false;board.pending("",false);
        parsing=worker.calculate(()->{
            Scene scene=engine.prepare(before,plan,documentMode);
            String next=scene.model().source().text();
            return new Prepared(scene,previousPresentation.rebase(plan.base(),next,plan.edits(),true));
        },prepared->{
            if(!engine.isCurrent(plan.base(),revision,text))return;
            Model after=prepared.scene().model();
            String next=after.source().text();
            int caret=plan.focus()<0?Math.min(next.length(),oldCaret):
                    after.offset(Math.min(after.lines().size()-1,plan.focus()));
            history.record(text,next,oldCaret,caret,false,previousPresentation,prepared.presentation());
            presentation=prepared.presentation();
            committing=false;revision=after.source().revision();text=next;code.update(next,caret);
            title();publish(prepared.scene(),code.row());
        },ex->{
            if(!engine.isCurrent(plan.base(),revision,text))return;
            committing=false;tools.ready=true;board.publish(board.scene,code.row());
            tools.note(ex instanceof IllegalArgumentException?"Отменено · "+ex.getMessage():"Изменение отклонено");
        });
    }

    private record Prepared(Scene scene,Presentation presentation){}

    private void changePresentation(Presentation next){
        if(!board.ready || board.documentMode==DocumentMode.STRICT || presentation.equals(next))return;
        long base=revision;
        if(presentation.isEmpty() && !projectFile && !next.isEmpty() &&
                JOptionPane.showConfirmDialog(this,Language.tr("Ассоциация сохранится в отдельном файле проекта диаграммы (.ppdiagram). Продолжить?"),
                        Language.tr("Ассоциации проекта"),JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        if(!board.ready || base!=revision)return;
        int caret=code.getCaretPosition();
        history.record(text,text,caret,caret,false,presentation,next);
        presentation=next;
        pending(false);title();parse();
    }

    private void editAssociations(){
        if(!board.ready || presentation.isEmpty()){tools.note("В проекте пока нет ассоциаций");return;}
        var current=presentation;
        var model=board.scene.model();
        var choices=new JComboBox<String>();
        for(var link:current.links()){
            var from=current.endpoint(model,link.from());
            var to=current.endpoint(model,link.to());
            choices.addItem((from==null?"Уточнить начало":from.label())+" → "+(to==null?"Уточнить конец":to.label()));
        }
        String[] options=Language.tr(new String[]{"Уточнить привязку","Удалить","Закрыть"});
        int action=JOptionPane.showOptionDialog(this,choices,Language.tr("Ассоциации проекта"),
                JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,options,options[2]);
        if(action<0 || action>=2 || presentation!=current || !board.ready || model!=board.scene.model())return;
        var link=current.links().get(choices.getSelectedIndex());
        if(action==1){changePresentation(current.without(link));return;}
        int missing=current.endpoint(model,link.from())==null?link.from():
                current.endpoint(model,link.to())==null?link.to():-1;
        if(missing<0){tools.note("Оба объекта уже привязаны");return;}
        var anchor=current.anchors().stream().filter(a->a.id()==missing).findFirst().orElseThrow();
        record Choice(Node node){
            @Override public String toString(){return (node.line()+1)+" · "+node.label();}
        }
        var nodes=model.all().stream().filter(n->n.kind()==anchor.kind()).map(Choice::new).toArray(Choice[]::new);
        if(nodes.length==0){tools.note("На схеме нет объектов нужного типа");return;}
        var selected=(Choice)JOptionPane.showInputDialog(this,
                Language.tr(missing==link.from()?"Выберите начало":"Выберите конец"),
                Language.tr("Уточнить привязку"),JOptionPane.PLAIN_MESSAGE,null,nodes,nodes[0]);
        if(selected!=null && presentation==current && board.ready && model==board.scene.model())
            changePresentation(current.rebind(model,missing,selected.node));
    }

    private void start(String template){
        leave(()->{
            load(null,new Document(template,"\n",false,null));
            if(template.equals(BPMN)||template.equals(K8S)){
                panel(palette);
                palette.showGroup(template.equals(BPMN)?Stencil.Group.EVENTS:Stencil.Group.WORKLOAD);
            }
        });
    }
    void leave(Runnable done){
        if(busy || committing){tools.note("Дождитесь завершения операции");return;}
        if(!dirty()){done.run();return;}
        var question=new Object[]{label(file.getText()),Language.tr("Сохранить изменения?")};
        int result=JOptionPane.showOptionDialog(this,question,"ProPlantUML",JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE,null,Language.tr(new String[]{"Сохранить","Не сохранять","Отмена"}),Language.tr("Сохранить"));
        if(result==1)done.run();
        else if(result==0)save(false,done);
    }
    public void close(){leave(()->{shutdown();if(window!=null)window.dispose();});}
    void shutdown(){revision++;forgetRecovery();backup.stop();palette.cancelDrag();debounce.stop();worker.close();io.shutdown();}
    private Path choose(boolean saving,String extension){
        var dialog=new FileDialog(window,saving?"Сохранить":Language.tr("Открыть PlantUML"),saving?FileDialog.SAVE:FileDialog.LOAD);
        if(path!=null)dialog.setDirectory(path.getParent().toString());
        if(saving)dialog.setFile("diagram"+extension);
        dialog.setVisible(true);
        String name=dialog.getFile();String dir=dialog.getDirectory();dialog.dispose();
        if(name==null || dir==null)return null;
        if(saving && !name.toLowerCase(java.util.Locale.ROOT).endsWith(extension))name+=extension;
        return Path.of(dir,name);
    }
    private <T> void fileJob(Callable<T> work,Consumer<T> success){
        busy=true;tools.note("Выполняется операция с файлом…");
        io.submit(()->{
            try{
                T result=work.call();
                SwingUtilities.invokeLater(()->{busy=false;success.accept(result);});
            }catch(Exception e){
                SwingUtilities.invokeLater(()->{
                    busy=false;tools.note("Операция отменена");
                    JTextArea msg=new JTextArea(e instanceof IOException||e instanceof IllegalArgumentException?
                            e.getMessage():"Не удалось завершить операцию",4,38);
                    msg.setLineWrap(true);msg.setWrapStyleWord(true);msg.setEditable(false);
                    JOptionPane.showMessageDialog(this,msg,Language.tr("Ошибка файла"),JOptionPane.ERROR_MESSAGE);
                });
            }
        });
    }
    private void open(){
        leave(()->{
            Path selected=choose(false,".puml");
            if(selected==null)return;
            long base=revision;
            fileJob(()->DiagramFile.open(selected),data->{
                if(revision==base)load(selected,data.document(),data.presentation(),data.project());
                else tools.note("Документ изменился. Открытие отменено");
            });
        });
    }
    private void save(boolean copy,Runnable done) {
        if(busy || committing){tools.note("Дождитесь завершения операции");return;}
        boolean structured=projectFile||!presentation.isEmpty();
        boolean needsProjectCopy=structured&&!projectFile;
        Path target=copy||path==null||needsProjectCopy?choose(true,structured?".ppdiagram":".puml"):path;
        if(target==null)return;
        String snapshot=text;Document doc=format;boolean same=target.equals(path);
        var drawing=presentation;
        history.boundary();
        fileJob(()->{
            return DiagramFile.save(target,doc,snapshot,drawing,structured,same?doc.digest():null);
        },result->{
            format=result;saved=result.text();savedPresentation=drawing;projectFile=structured;path=target;title();
            tools.note(dirty()?"Записана предыдущая версия. Есть новые изменения":"Сохранено");
            if(done!=null && !dirty())done.run();
        });
    }
    enum Export {
        SVG("SVG · векторная схема",".svg"),
        PNG("PNG · 1×",".png"), PNG2("PNG · 2×",".png"),
        SOURCE("PlantUML с координатами",".puml"),
        DIRECTIONS("PlantUML с направлениями связей",".puml"),
        CLEAN("PlantUML без координат",".puml");
        final String label,extension;
        Export(String label,String extension){this.label=label;this.extension=extension;}
        byte[] bytes(Scene scene,Document doc) throws IOException {
            var model=scene.model();
            return switch(this){
                case SVG -> Svg.render(scene);
                case PNG,PNG2 -> Painter.png(scene,this==PNG?1:2);
                case DIRECTIONS -> doc.encode(scene.directionalSource());
                case SOURCE -> doc.encode(model.source().text());
                case CLEAN -> doc.encode(new Changes(model).clear(true).result(model.source().revision()));
            };
        }
    }
    private void export(Export type){
        if(busy||!tools.ready){tools.note("Дождитесь актуальной схемы");return;}
        Scene scene=board.scene;
        if(type.extension.equals(".puml") && !presentation.isEmpty() &&
                JOptionPane.showConfirmDialog(this,Language.tr("PlantUML не хранит ассоциации проекта. Экспортировать исходный текст?"),
                        Language.tr("Экспорт PlantUML"),JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        Path target=choose(true,type.extension);
        if(target==null)return;
        if(!tools.ready || board.scene!=scene){tools.note("Схема изменилась. Выберите экспорт снова");return;}
        if(target.equals(path)){tools.note("Для экспорта выберите другое имя");return;}
        Document doc=format;
        fileJob(()->{
            FilesLocal.save(target,type.bytes(scene,doc),null);return true;
        },ignored->tools.note("Экспорт завершён"));
    }
}
