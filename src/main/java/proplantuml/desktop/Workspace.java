package proplantuml.desktop;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import proplantuml.storage.Catalog;


/** Independent editors. Pages can only reference open tabs by an exact alias. */
public final class Workspace extends JPanel {
    private final JFrame frame;
    private final List<Workbench> pages=new ArrayList<>();
    private final CardLayout cards=new CardLayout();
    private final JPanel documents=new JPanel(cards);
    private final JPanel header=new JPanel(new BorderLayout(8,0));
    private final JPanel brand=new JPanel(new FlowLayout(FlowLayout.LEFT,6,0));
    private final JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
    private final JPanel editorActions=new JPanel(new BorderLayout());
    private final JPanel historyActions=new JPanel(new BorderLayout());
    final DocumentTabs tabs=new DocumentTabs(this,this::selectPage,page->closePage(page,false),()->addPage(null));
    private Workbench active;
    private int pageId;
    void theme(Theme t){
        setBackground(t.surface);
        header.setBackground(t.header);
        tabs.applyTheme(t,active);
    }

    @Override public void doLayout(){
        int fixed=actions.getPreferredSize().width+historyActions.getPreferredSize().width;
        brand.setVisible(getWidth()>=fixed+brand.getPreferredSize().width+180);
        super.doLayout();
    }

    private final java.util.Set<Workbench> pinned=new java.util.HashSet<>();

    boolean pinned(Workbench page){return pinned.contains(page);}

    void pin(Workbench page){
        if(!pages.contains(page))return;
        if(!pinned.remove(page))pinned.add(page);
        move(page,pinned(page)?pinned.size()-1:pinned.size());
        tabs.rename(page,page.name());
    }

    void move(Workbench page,int target){
        if(!pages.contains(page))return;
        int index=pinned(page)?Math.clamp(target,0,pinned.size()-1):
                Math.clamp(target,pinned.size(),pages.size()-1);
        pages.remove(page);
        pages.add(index,page);
        tabs.move(page,index);
    }

    void closeOthers(Workbench keep){
        selectPage(keep);
        var others=pages();
        others.removeIf(page->page==keep||pinned(page));
        closeNext(others);
    }

    private void closeNext(List<Workbench> remaining){
        if(remaining.isEmpty())return;
        var page=remaining.removeFirst();
        if(!pages.contains(page)||pinned(page))closeNext(remaining);
        else closePage(page,false,()->closeNext(remaining));
    }

    void selectPage(Workbench page){
        if(!pages.contains(page))return;
        if(page!=active){
            active=page;
            cards.show(documents,page.getName());
            historyActions.removeAll();historyActions.add(page.historyBar());
            editorActions.removeAll();editorActions.add(page.commandBar());
            Language.update(page.commandBar());
            page.activate();
        }
        tabs.reveal(page);
        header.revalidate();header.repaint();
    }
    private void colors(){
        var fill=new JTextField(String.join(",",Inspector.PASTEL).substring(2),45);
        var ink=new JTextField(String.join(",",Inspector.INK).substring(2),45);
        var panel=new JPanel(new GridLayout(0,1));
        panel.add(new JLabel("Заливка · семь цветов #RRGGBB через запятую"));panel.add(fill);
        panel.add(new JLabel("Текст и линии"));panel.add(ink);
        if(JOptionPane.showConfirmDialog(this,panel,"Общая палитра открытых страниц",2)!=0)return;
        try{colors(fill.getText(),ink.getText());}catch(IllegalArgumentException ex){JOptionPane.showMessageDialog(this,"Проверьте семь цветов в каждой строке");}
    }
    void colors(String fill,String ink){
        ProfileSettings.checkColors(fill);ProfileSettings.checkColors(ink);
        System.arraycopy(fill.split(","),0,Inspector.PASTEL,1,7);
        System.arraycopy(ink.split(","),0,Inspector.INK,1,7);
        current().activate();
    }
    private static final int LIMIT=6;
    public Workspace(JFrame frame){
        super(new BorderLayout());this.frame=frame;
        JButton project=Workbench.toolbarButton("Проект ▾",()->{});
        project.addActionListener(e->menu(project,new String[]{
            "Открыть страницы проекта…","Сохранить все страницы как…","Из шаблона / восстановить копию…",
            "Справочник объектов и связи…","Открыть справочник…","Сохранить справочник как…","Вставить фигуры из вкладки…","Локальные версии…","Снимок сейчас"},
            new Runnable[]{()->current().project(false),()->current().project(true),()->current().template(),
                ()->catalog(""),()->current().catalogFile(false),()->current().catalogFile(true),this::library,()->current().versions(),()->current().snapshot(true)}));
        JButton canvas=Workbench.toolbarButton("Холст ▾",()->{});
        canvas.addActionListener(e->menu(canvas,new String[]{
            "Поиск команд и объектов…","Мини-карта","Привязка к сетке","Горячие клавиши…","Общая палитра…","Экспорт настроек…","Импорт настроек…","Жесты и команды"},
            new Runnable[]{()->current().commandsDialog(),()->current().map(),()->current().grid(),()->current().keys(),this::colors,()->current().settings(true),
                ()->current().settings(false),()->current().gestures()}));
        JButton language=Workbench.toolbarButton("RU / EN",()->{});
        language.addActionListener(e->{
            Language.english=!Language.english;Language.update(this);
            tabs.language();
            for(var page:pages()){page.language();title(page,page.name());}
            revalidate();
        });
        header.setBorder(BorderFactory.createEmptyBorder(0,8,0,8));
        header.setPreferredSize(new Dimension(1,58));
        var title=new JLabel("ProPlantUML");
        title.setFont(new Font(Font.SANS_SERIF,Font.BOLD,19));title.setForeground(Color.WHITE);
        var version=new JLabel("v0.11.0");
        version.setForeground(new Color(0x9EB9CC));
        brand.add(title);brand.add(version);brand.setOpaque(false);
        var brandCenter=new JPanel(new GridBagLayout());
        brandCenter.setOpaque(false);brandCenter.add(brand);
        historyActions.setOpaque(false);brandCenter.add(historyActions);
        // Keep the command group at its natural width, leaving the remainder to the file tabs.
        actions.setOpaque(false);editorActions.setOpaque(false);
        actions.add(project);actions.add(canvas);actions.add(language);actions.add(editorActions);
        var actionsCenter=new JPanel(new GridBagLayout());
        actionsCenter.setOpaque(false);actionsCenter.add(actions);
        header.add(brandCenter,BorderLayout.WEST);
        header.add(tabs,BorderLayout.CENTER);
        header.add(actionsCenter,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);add(documents,BorderLayout.CENTER);
        addPage(Workbench.DEMO);
    }
    private void menu(Component anchor,String[] titles,Runnable[] runs){
        var popup=new JPopupMenu();
        for(int i=0;i<titles.length;i++){
            int index=i;
            var item=new JMenuItem(Language.tr(titles[i]));item.addActionListener(e->runs[index].run());popup.add(item);
        }
        popup.show(anchor,0,anchor.getHeight());
    }
    Workbench current(){return active;}
    int pageIndex(Workbench page){return pages.indexOf(page);}
    boolean canAddPage(){return pages.size()<LIMIT;}
    void title(Workbench w,String name){
        tabs.rename(w,name);
        if(frame!=null&&w==current())frame.setTitle(name+" — ProPlantUML");
    }
    void addPage(String source){
        if(!canAddPage()){JOptionPane.showMessageDialog(this,"Открыто шесть страниц. Закройте одну из них.");return;}
        var w=new Workbench(frame,this);
        w.setName("page-"+(++pageId));
        pages.add(w);documents.add(w,w.getName());tabs.addPage(w);
        w.toolsLinks();w.page(source==null?Workbench.BLANK:source);Language.update(w);w.language();
        selectPage(w);
    }
    List<Workbench> pages(){return new ArrayList<>(pages);}
    void openPages(List<String> texts){
        if(texts.size()==LIMIT&&pages.size()==1&&current().disposablePage()){
            current().page(texts.getFirst());texts.subList(1,texts.size()).forEach(this::addPage);return;
        }
        if(texts.size()+pages.size()>LIMIT){JOptionPane.showMessageDialog(this,"Недостаточно вкладок. Закройте лишние страницы.");return;}
        texts.forEach(this::addPage);
    }
    void openDiagrams(List<proplantuml.storage.DiagramFile.LanguageDocument> diagrams){
        boolean reuse=diagrams.size()==LIMIT && pages.size()==1 && current().disposablePage();
        if(diagrams.size()+pages.size()>LIMIT && !reuse){
            JOptionPane.showMessageDialog(this,"Недостаточно вкладок. Закройте лишние страницы.");
            return;
        }
        for(var diagram:diagrams){
            if(!reuse)addPage(Workbench.DEMO);
            current().restore(diagram);
            reuse=false;
        }
    }

    public void recover(){
        var recovery=proplantuml.storage.Recovery.local();
        var pending=recovery.pending();
        if(pending.isEmpty())return;
        var list=new JTextArea(7,48);
        list.setEditable(false);list.setLineWrap(true);
        for(var snapshot:pending)list.append(snapshot.path()+"\n");
        int selected=JOptionPane.showOptionDialog(this,new Object[]{Language.tr("После незавершённого сеанса остались локальные версии."),
            Language.tr("Восстановить их в отдельных вкладках? Исходные файлы сохранятся."),new JScrollPane(list)},
            Language.tr("Восстановление"),JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,
            new String[]{Language.tr("Восстановить"),Language.tr("Позже"),Language.tr("Забыть пути")},Language.tr("Восстановить"));
        if(selected==2){pending.forEach(s->recovery.remove(s.key()));return;}
        if(selected!=0)return;
        var failed=new ArrayList<String>();
        for(var snapshot:pending){
            try{
                var restored=snapshot.readDiagram();
                if(!current().disposablePage()){
                    if(pages.size()>=LIMIT){failed.add(snapshot.path().getFileName().toString());continue;}
                    addPage(Workbench.DEMO);
                }
                current().restore(restored);
                recovery.remove(snapshot.key());
            }catch(java.io.IOException|RuntimeException ex){failed.add(snapshot.path().getFileName().toString());}
        }
        if(!failed.isEmpty())JOptionPane.showMessageDialog(this,"Недоступные или изменённые копии · "+failed.size());
    }
    private void library(){
        var pages=pages();pages.remove(current());
        var list=new JComboBox<String>();
        for(var p:pages)list.addItem("Страница "+(pageIndex(p)+1)+" · "+p.name());
        if(pages.isEmpty()){JOptionPane.showMessageDialog(this,"Откройте библиотеку .puml во второй вкладке и выделите фигуры.");return;}
        if(JOptionPane.showConfirmDialog(this,list,"Вставить выделенные фигуры со страницы",2)==0)
            current().importItems(pages.get(list.getSelectedIndex()));
    }
    List<Catalog.Entry> catalogEntries=List.of();
    void catalog(String query){
        record Entry(Workbench w,int line,String id,String name,int page,String title){
            public String toString(){return "  "+id+"    ·    "+name+"    ·    "+title+(page<0?"  (архив)":"");}
        }
        var entries=new ArrayList<Entry>();
        for(var w:pages())if(w.canvas().ready){
            for(var n:w.canvas().scene.model().all())if(n.endpoint())
                entries.add(new Entry(w,n.line(),n.a(),n.label(),pageIndex(w)+1,w.pageLabel()));
        }
        var currentEntries=new java.util.HashSet<java.util.List<String>>();
        for(var e:entries)currentEntries.add(List.of(e.title(),e.id()));
        for(var e:catalogEntries)if(!currentEntries.contains(List.of(e.page(),e.id())))
            entries.add(new Entry(null,-1,e.id(),e.label(),-1,e.page()));
        entries.sort(java.util.Comparator.comparing(Entry::id));
        var data=new DefaultListModel<Entry>();
        var list=new JList<>(data);list.setFixedCellHeight(25);
        var field=new JTextField(query);
        var view=new JPanel(new BorderLayout(0,5));view.add(field,BorderLayout.NORTH);
        view.add(new JScrollPane(list));view.setPreferredSize(new Dimension(560,350));
        Runnable refresh=()->{
            data.clear();String q=field.getText().toLowerCase(java.util.Locale.ROOT);
            for(var e:entries)if(e.toString().toLowerCase(java.util.Locale.ROOT).contains(q))data.addElement(e);
            if(!data.isEmpty())list.setSelectedIndex(0);
        };
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void changedUpdate(javax.swing.event.DocumentEvent e){refresh.run();}
            public void insertUpdate(javax.swing.event.DocumentEvent e){refresh.run();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){refresh.run();}
        });
        refresh.run();
        int result=JOptionPane.showOptionDialog(this,view,Language.tr("Справочник · поиск по имени, алиасу или странице"),
            JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{Language.tr("Перейти"),Language.tr("Вставить сервис"),Language.tr("Закрыть")},Language.tr("Перейти"));
        var e=list.getSelectedValue();
        if(e==null||result<0||result>1)return;
        if(result==0&&e.w()!=null){selectPage(e.w());e.w().jump(e.line());return;}
        try{
            var record=new Catalog.Entry(e.id(),e.name(),e.title());
            if(result==0)current().locate(record);else current().insertService(record);
        }catch(IllegalArgumentException ex){JOptionPane.showMessageDialog(this,ex.getMessage());}
    }
    public void close(boolean all){
        closePage(current(),all);
    }
    private void closePage(Workbench page,boolean all){
        closePage(page,all,()->{});
    }
    private void closePage(Workbench page,boolean all,Runnable next){
        if(page==null||!pages.contains(page))return;
        page.leave(()->{
            int index=pageIndex(page);
            if(index<0)return;
            page.shutdown();pinned.remove(page);pages.remove(index);documents.remove(page);tabs.removePage(page);
            if(pages.isEmpty()){
                active=null;editorActions.removeAll();historyActions.removeAll();
                if(frame!=null)frame.dispose();
                return;
            }
            if(page==active)selectPage(pages.get(Math.min(index,pages.size()-1)));
            if(all)close(true);else next.run();
        });
    }
}
