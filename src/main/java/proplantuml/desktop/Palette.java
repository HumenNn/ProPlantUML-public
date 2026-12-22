package proplantuml.desktop;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import proplantuml.activity.Stencil;
import proplantuml.activity.Stencil.Group;
import proplantuml.desktop.PaletteSettings.Tab;

/** Internal mouse capture only. No clipboard, file imports or serialized drag data. */
final class Palette extends JPanel {
    private final Board board;
    private final JTextField filter=new JTextField(){
        protected void paintComponent(Graphics g){
            super.paintComponent(g);
            if(getText().isEmpty() && !hasFocus()){
                g.setColor(theme.muted);g.drawString(Language.tr("Поиск фигур…"),8,getHeight()/2+5);
            }
        }
    };
    private final JPanel contents=new JPanel();
    private final JScrollPane scroll=new JScrollPane(contents);
    private final EnumSet<Group> open=EnumSet.of(Group.BASIC,Group.ACTIVITY);
    private final Map<Stencil,Tile> tiles=new EnumMap<>(Stencil.class);
    private final JLabel title=new JLabel("Фигуры");
    private final JLabel hint=new JLabel("Перетащите на схему",SwingConstants.CENTER);
    private final JButton close=new JButton("×");
    private final JButton reset=new JButton("×");
    private final JPanel search=new JPanel(new BorderLayout());
    private Theme theme=Theme.LIGHT;
    final PaletteSettings settings;
    private final Map<Tab,JButton> tabs=new EnumMap<>(Tab.class);
    private final JPanel nav=new JPanel(new GridBagLayout());
    private final JButton configure=new JButton("Настройки");
    private Tab section=Tab.ALL;
    private Tile dragging;
    private Point press, pointer;
    private boolean moved;
    private final javax.swing.Timer autoScroll=new javax.swing.Timer(75,e->scrollDuringDrag());

    private Tab section(Group group){
        return switch(group){
            case BASIC,FLOW -> Tab.BASIC;
            case UML,LINKS,ACTIVITY -> Tab.UML;
            case UML25,BEHAVIOR,INTERACTIONS -> Tab.UML25;
            case EVENTS,TASKS,GATES,POOLS -> Tab.BPMN;
            case WORKLOAD,NETWORK,CLUSTER -> Tab.KUBERNETES;
            case INTEGRATION,ARCH,DATA_MODEL -> Tab.IT;
            case DECISIONS,REQUIREMENTS,SERVICE_MAP -> Tab.BUSINESS;
        };
    }

    Palette(Board board,Runnable toggle){
        this(board,toggle,PaletteSettings.local());
    }

    Palette(Board board,Runnable toggle,PaletteSettings settings){
        super(new BorderLayout());
        this.board=board;
        this.settings=settings;
        setPreferredSize(new Dimension(314,1));
        var heading=new JPanel(new BorderLayout());heading.setOpaque(false);
        heading.setPreferredSize(new Dimension(1,44));
        title.setFont(new Font(Font.SANS_SERIF,Font.BOLD,15));title.setBorder(new EmptyBorder(0,14,0,0));
        var controls=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
        controls.setOpaque(false);
        configure.setFont(title.getFont().deriveFont(Font.PLAIN,12f));
        configure.setContentAreaFilled(false);
        configure.setBorder(new EmptyBorder(9,8,9,8));
        configure.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        configure.setToolTipText("Настроить видимость вкладок");
        configure.addActionListener(e->chooseTabs());
        controls.add(configure);
        controls.add(close);
        heading.add(title);
        heading.add(controls,BorderLayout.EAST);
        board.addKeyListener(new KeyAdapter(){
            @Override public void keyPressed(KeyEvent e){
                if(e.getKeyCode()==KeyEvent.VK_ESCAPE)cancelDrag();
            }
        });
        for(var b:new JButton[]{close,reset}){
            b.setFont(title.getFont().deriveFont(Font.PLAIN,21f));b.setContentAreaFilled(false);b.setFocusable(false);
            b.setBorder(new EmptyBorder(0,10,0,10));b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        close.setToolTipText("Закрыть панель фигур");close.addActionListener(e->toggle.run());
        reset.setToolTipText("Очистить поиск");reset.addActionListener(e->{filter.setText("");filter.requestFocusInWindow();});
        filter.setToolTipText("Поиск по названию фигуры на русском или английском");
        filter.getAccessibleContext().setAccessibleName("Поиск фигур");
        filter.setBorder(new EmptyBorder(6,7,6,0));
        filter.setFont(title.getFont().deriveFont(Font.PLAIN,13f));
        filter.setOpaque(false);
        filter.getDocument().addDocumentListener(new DocumentListener(){
            public void changedUpdate(DocumentEvent e){refresh(true);}
            public void insertUpdate(DocumentEvent e){refresh(true);}
            public void removeUpdate(DocumentEvent e){refresh(true);}
        });
        search.add(filter);search.add(reset,BorderLayout.EAST);
        var wrap=new JPanel(new BorderLayout());wrap.setOpaque(false);wrap.setBorder(new EmptyBorder(0,10,10,10));
        wrap.add(search);
        nav.setOpaque(false);
        nav.setBorder(new EmptyBorder(8,0,0,0));
        for(Tab category:Tab.values()){
            var tab=new JButton(category.label);
            tab.setFont(title.getFont().deriveFont(11f));tab.setContentAreaFilled(false);tab.setOpaque(true);
            tab.setFocusable(false);tab.setBorder(new EmptyBorder(6,4,6,4));
            tab.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            tab.addActionListener(e->select(category));
            tabs.put(category,tab);
        }
        tabs.get(Tab.FAVORITES).setToolTipText("Перетащите сюда фигуру, чтобы добавить её в избранное");
        tabs.get(Tab.KUBERNETES).setToolTipText("Kubernetes");
        tabs.get(Tab.IT).setToolTipText("Интеграции, C4, ERD и потоки данных");
        tabs.get(Tab.BUSINESS).setToolTipText("DMN, требования, процессы и клиентский путь");
        rebuildTabs();
        wrap.add(nav,BorderLayout.SOUTH);
        var top=new JPanel(new BorderLayout());top.setOpaque(false);
        top.add(heading);top.add(wrap,BorderLayout.SOUTH);add(top,BorderLayout.NORTH);
        contents.setLayout(new BoxLayout(contents,BoxLayout.Y_AXIS));
        scroll.setBorder(null);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(32);add(scroll);
        hint.setFont(title.getFont().deriveFont(Font.PLAIN,12f));hint.setBorder(new EmptyBorder(9,0,10,0));add(hint,BorderLayout.SOUTH);
        for(var s:Stencil.values())tiles.put(s,new Tile(s));
    }
    void showGroup(Group group){select(section(group));}

    private void select(Tab category){
        cancelDrag();
        board.cancel();
        section=settings.visible(category)?category:Tab.ALL;
        open.clear();
        if(section==Tab.ALL)open.add(Group.BASIC);
        for(Group group:Group.values()){
            if(section(group)==section || group==Group.ACTIVITY && section==Tab.ALL)open.add(group);
        }
        filter.setText("");
        refresh(true);
    }

    private void rebuildTabs(){
        nav.removeAll();
        var constraints=new GridBagConstraints();
        constraints.fill=GridBagConstraints.HORIZONTAL;
        constraints.anchor=GridBagConstraints.WEST;
        constraints.weightx=1;
        constraints.insets=new Insets(0,0,2,2);
        // Keep the drop target and primary tabs in the first row.
        int index=0;
        for(var entry:tabs.entrySet()){
            if(!settings.visible(entry.getKey()))continue;
            constraints.gridx=index%5;
            constraints.gridy=index/5;
            nav.add(entry.getValue(),constraints);
            index++;
        }
        nav.revalidate();
        nav.repaint();
    }

    private void chooseTabs(){
        cancelDrag();
        board.cancel();
        var panel=new JPanel(new GridLayout(0,1,0,4));
        var choices=new EnumMap<Tab,JCheckBox>(Tab.class);
        panel.add(new JLabel("Показывать разделы во вкладках и поиске"));
        for(Tab tab:Tab.values()){
            if(!tab.optional())continue;
            var option=new JCheckBox(tab==Tab.KUBERNETES?"Kubernetes":tab.label,settings.visible(tab));
            option.setOpaque(false);
            choices.put(tab,option);
            panel.add(option);
        }
        if(JOptionPane.showConfirmDialog(this,panel,"Настройки фигур",JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE)!=JOptionPane.OK_OPTION)return;
        var hidden=EnumSet.noneOf(Tab.class);
        choices.forEach((tab,option)->{if(!option.isSelected())hidden.add(tab);});
        hideTabs(hidden);
    }

    void hideTabs(EnumSet<Tab> hidden){
        settings.hide(hidden);
        rebuildTabs();
        if(!settings.visible(section))select(Tab.ALL);
        else refresh(false);
    }

    void cancelDrag(){
        dragging=null;
        press=null;
        pointer=null;
        moved=false;
        autoScroll.stop();
        paintTabs();
        contents.repaint();
        restoreHint();
    }

    void apply(Theme t){
        theme=t;setBackground(t.surface);setBorder(new MatteBorder(0,1,0,0,t.border));
        contents.setBackground(t.surface);scroll.getViewport().setBackground(t.surface);
        scroll.getVerticalScrollBar().updateUI();
        title.setForeground(t.ink);close.setForeground(t.muted);hint.setForeground(t.muted);reset.setForeground(t.muted);
        configure.setForeground(t.accent);
        search.setBackground(t.paper);search.setBorder(BorderFactory.createLineBorder(t.border,1,true));
        filter.setForeground(t.ink);filter.setCaretColor(t.ink);filter.setSelectionColor(t.selection);
        refresh(false);
    }
    static String norm(String text){return text.toLowerCase(Locale.ROOT).replace('ё','е').replace('_',' ').strip();}
    private boolean matches(Stencil s,String q){
        String keys=s.title+" "+s.key()+" "+s.group.title+" "+(s.syntax.equals("rectangle")?"":s.syntax)+" "+switch(s){
            case PICTURE_FRAME -> "image";
            case ACTOR -> "актер пользователь";
            case DATABASE -> "бд хранилище";
            case USECASE -> "use case прецедент";
            case GENERALIZATION -> "обобщение inheritance";
            case DECISION -> "решение if";
            case ACTION -> "шаг activity";
            case INITIAL -> "старт start";
            case FINAL -> "конец stop end";
            case NOTE -> "примечание";
            case PARALLEL -> "fork join";
            default -> "";
        };
        keys+=" "+s.tag+" "+switch(section(s.group)){
            case BPMN -> "бпмн bpmn 2.0";
            case KUBERNETES -> "кубернетис кубернетес kubernetes k8s";
            default -> "";
        };
        String haystack=norm(keys);
        for(String word:q.split(" +"))if(!haystack.contains(word))return false;
        return true;
    }
    private void paintTabs(){
        Tab active=!filter.getText().isBlank() && section!=Tab.FAVORITES?Tab.ALL:section;
        JButton favoriteTab=tabs.get(Tab.FAVORITES);
        boolean over=moved && pointer!=null && bounds(favoriteTab).contains(pointer);
        tabs.forEach((tab,button)->{
            button.setBackground(tab==Tab.FAVORITES && over?theme.selection:tab==active?theme.label:theme.surface);
            button.setForeground(tab==active || tab==Tab.FAVORITES && over?theme.accent:theme.wire);
        });
    }

    private void restoreHint(){
        hint.setText(Language.tr(section==Tab.FAVORITES?"Перетащите для сортировки или на схему":"Перетащите на схему или в «Избранное»"));
    }

    void language(){
        title.setText(Language.tr("Фигуры"));tabs.forEach((tab,b)->b.setText(Language.tr(tab.label)));
        refresh(false);
    }
    private void refresh(boolean toTop){
        String q=norm(filter.getText());
        reset.setVisible(!q.isBlank());
        paintTabs();
        contents.removeAll();
        int count=0;
        if(section==Tab.FAVORITES){
            var figures=settings.favorites().stream().filter(s->matches(s,q)).toList();
            count=figures.size();
            if(count>0)addGrid(figures);
        }else for(var group:Group.values()){
            Tab groupTab=section(group);
            if(!settings.visible(groupTab) || q.isEmpty() && section!=Tab.ALL && groupTab!=section)continue;
            var matches=tiles.keySet().stream().filter(s->s.group==group && matches(s,q)).toList();
            if(matches.isEmpty())continue;
            count+=matches.size();
            boolean expanded=!q.isEmpty()||open.contains(group);
            var head=new JButton((expanded?"▾  ":"▸  ")+(Language.english?Language.readable(group):group.title)+"  "+matches.size());
            head.setHorizontalAlignment(SwingConstants.LEFT);head.setFont(title.getFont().deriveFont(group==Group.INTERACTIONS?11f:12f));
            head.setMaximumSize(new Dimension(1000,34));head.setPreferredSize(new Dimension(210,34));
            head.setMinimumSize(new Dimension(80,34));head.setAlignmentX(LEFT_ALIGNMENT);
            head.setContentAreaFilled(false);head.setOpaque(true);head.setBackground(theme.paper);head.setForeground(theme.ink);
            head.setBorder(new EmptyBorder(0,10,0,0));head.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            head.addActionListener(e->{
                if(!q.isEmpty()){section=groupTab;open.clear();open.add(group);filter.setText("");}
                else{if(!open.remove(group))open.add(group);refresh(false);}
            });
            contents.add(head);
            if(!expanded)continue;
            addGrid(matches);
        }
        if(count==0){
            String message=section==Tab.FAVORITES && q.isEmpty()?
                    "<html>Перетащите фигуру из другой вкладки<br>на кнопку «Избранное».</html>":
                    q.isEmpty()?"Включите разделы в настройках":"Совпадений нет";
            var empty=new JLabel(message,SwingConstants.CENTER);
            empty.setForeground(theme.muted);
            empty.setFont(title.getFont().deriveFont(Font.PLAIN,12f));
            empty.setBorder(new EmptyBorder(18,8,18,8));
            empty.setAlignmentX(LEFT_ALIGNMENT);
            empty.setMaximumSize(new Dimension(1000,64));
            contents.add(empty);
        }
        restoreHint();
        contents.revalidate();contents.repaint();
        if(toTop)scroll.getViewport().setViewPosition(new Point());
    }

    private void addGrid(java.util.List<Stencil> figures){
        int columns=3, rows=(figures.size()+columns-1)/columns,height=rows*88+12;
        var grid=new JPanel(new GridLayout(rows,columns,1,1));
        grid.setAlignmentX(LEFT_ALIGNMENT);grid.setOpaque(false);
        grid.setBorder(new EmptyBorder(6,6,6,6));
        grid.setMaximumSize(new Dimension(1000,height));grid.setMinimumSize(new Dimension(180,height));
        grid.setPreferredSize(new Dimension(210,height));
        for(var figure:figures)grid.add(tiles.get(figure));
        for(int i=figures.size();i<columns*rows;i++)grid.add(Box.createGlue());
        contents.add(grid);
    }

    private Rectangle bounds(JComponent component){
        return SwingUtilities.convertRectangle(component.getParent(),component.getBounds(),this);
    }

    private int favoriteGap(Point point){
        var favorites=settings.favorites();
        if(!bounds(scroll.getViewport()).contains(point))return -1;
        for(int i=0;i<favorites.size();i++){
            Tile tile=tiles.get(favorites.get(i));
            if(!SwingUtilities.isDescendingFrom(tile,contents))continue;
            var cell=bounds(tile);
            if(point.y<cell.y || point.y<cell.y+cell.height && point.x<cell.getCenterX())return i;
        }
        return favorites.size();
    }

    private void scrollDuringDrag(){
        if(!moved || pointer==null || section!=Tab.FAVORITES)return;
        var viewport=bounds(scroll.getViewport());
        if(!viewport.contains(pointer))return;
        var scrollbar=scroll.getVerticalScrollBar();
        if(pointer.y<viewport.y+24)scrollbar.setValue(scrollbar.getValue()-20);
        else if(pointer.y>viewport.y+viewport.height-24)scrollbar.setValue(scrollbar.getValue()+20);
        contents.repaint();
    }

    private void track(Tile tile,Point position){
        if(dragging!=tile)return;
        moved|=press.distance(position)>=4;
        if(!moved)return;
        pointer=SwingUtilities.convertPoint(tile,position,this);
        if(section==Tab.FAVORITES && !autoScroll.isRunning())autoScroll.start();
        board.preview(SwingUtilities.convertPoint(tile,position,board));
        paintTabs();
        contents.repaint();
    }

    private void release(Tile tile,Point position){
        if(dragging!=tile)return;
        Point local=SwingUtilities.convertPoint(tile,position,this);
        Point canvas=SwingUtilities.convertPoint(tile,position,board);
        boolean drop=moved || !tile.contains(position);
        cancelDrag();
        if(!drop)return;
        if(bounds(tabs.get(Tab.FAVORITES)).contains(local)){
            settings.add(tile.stencil);
            select(Tab.FAVORITES);
            return;
        }
        int gap=section==Tab.FAVORITES?favoriteGap(local):-1;
        if(gap<0){
            board.drop(canvas);
            return;
        }
        settings.reorder(tile.stencil,gap);
        board.cancel();
        refresh(false);
    }

    private void contextMenu(Tile tile,MouseEvent event){
        cancelDrag();
        board.cancel();
        var menu=new JPopupMenu();
        var figure=tile.stencil;
        boolean saved=settings.favorite(figure);
        addMenuItem(menu,saved?"Убрать из избранного":"Добавить в избранное",()->{
            if(saved)settings.remove(figure);
            else settings.add(figure);
            refresh(false);
        });
        if(section==Tab.FAVORITES){
            var favorites=settings.favorites();
            int index=favorites.indexOf(figure);
            if(index>0)addMenuItem(menu,"В начало",()->{settings.reorder(figure,0);refresh(false);});
            if(index<favorites.size()-1)addMenuItem(menu,"В конец",()->{
                settings.reorder(figure,favorites.size());refresh(false);
            });
        }
        menu.show(tile,event.getX(),event.getY());
    }

    private void addMenuItem(JPopupMenu menu,String name,Runnable action){
        var item=new JMenuItem(name);
        item.addActionListener(e->{board.cancel();action.run();});
        menu.add(item);
    }

    private class Tile extends JComponent {
        final Stencil stencil;
        boolean hover;
        Tile(Stencil s){
            stencil=s;setName(s.key());setToolTipText(s.title+" · "+s.key().replace('_',' '));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            var mouse=new MouseAdapter(){
                public void mouseEntered(MouseEvent e){hover=true;hint.setText(Language.english?Language.readable(s):s.title);repaint();}
                public void mouseExited(MouseEvent e){hover=false;restoreHint();repaint();}
                public void mousePressed(MouseEvent e){
                    if(e.isPopupTrigger()){contextMenu(Tile.this,e);return;}
                    if(!SwingUtilities.isLeftMouseButton(e))return;
                    cancelDrag();
                    board.requestFocusInWindow();
                    dragging=Tile.this;
                    press=e.getPoint();
                    board.begin(s);
                }
                public void mouseDragged(MouseEvent e){track(Tile.this,e.getPoint());}
                public void mouseReleased(MouseEvent e){
                    if(e.isPopupTrigger()){contextMenu(Tile.this,e);return;}
                    if(SwingUtilities.isLeftMouseButton(e))release(Tile.this,e.getPoint());
                }
            };
            addMouseListener(mouse);addMouseMotionListener(mouse);
        }
        protected void paintComponent(Graphics graphics){
            Graphics2D g=(Graphics2D)graphics.create();
            if(hover || board.placing==stencil){
                g.setColor(theme.selection);g.fillRoundRect(1,1,getWidth()-2,getHeight()-2,10,10);
            }
            int center=getWidth()/2;
            Symbols.icon(g,theme,stencil,center,26,40);
            g.setColor(hover||board.placing==stencil?theme.accent:theme.ink);
            String name=Language.english?Language.readable(stencil):switch(stencil){
                case PROVIDED -> "Реализуемый интерфейс";
                case REQUIRED -> "Требуемый интерфейс";
                case HPA -> "Автомасштаб HPA";
                default -> stencil.title;
            };
            int width=getWidth()-4;
            for(int size=11;size>=9;size--){
                g.setFont(title.getFont().deriveFont(Font.PLAIN,(float)size));
                FontMetrics fm=g.getFontMetrics();
                if(fm.stringWidth(name)<=width){
                    g.drawString(name,center-fm.stringWidth(name)/2,64);break;
                }
                int at=0,best=Integer.MAX_VALUE;
                for(int i=1;i<name.length();i++){
                    String left=name.substring(0,i).strip(),right=name.substring(i).strip();
                    int w=Math.max(fm.stringWidth(left),fm.stringWidth(right));
                    if(size>9 && (w>width || !Character.isWhitespace(name.charAt(i)) && name.charAt(i-1)!='-'))continue;
                    int score=w+Math.max(0,w-width)*width+(Character.isWhitespace(name.charAt(i))||name.charAt(i-1)=='-'?0:width);
                    if(score<best){at=i;best=score;}
                }
                if(at==0)continue;
                int y=60;
                for(String part:new String[]{name.substring(0,at).strip(),name.substring(at).strip()}){
                    while(part.length()>2 && fm.stringWidth(part)>width)part=part.substring(0,part.length()-2)+"…";
                    g.drawString(part,center-fm.stringWidth(part)/2,y);y+=13;
                }
                break;
            }
            if(section!=Tab.FAVORITES && settings.favorite(stencil)){
                g.setFont(title.getFont().deriveFont(Font.PLAIN,12f));
                g.setColor(theme.accent);
                g.drawString("★",getWidth()-16,15);
            }
            if(section==Tab.FAVORITES && moved && pointer!=null){
                int gap=favoriteGap(pointer);
                var favorites=settings.favorites();
                if(gap>=0 && gap<favorites.size() && favorites.get(gap)==stencil){
                    g.setColor(theme.accent);
                    g.fillRoundRect(0,5,3,getHeight()-10,3,3);
                }else if(gap==favorites.size() && favorites.getLast()==stencil){
                    g.setColor(theme.accent);
                    g.fillRoundRect(getWidth()-3,5,3,getHeight()-10,3,3);
                }
            }
            g.dispose();
        }
    }
}
