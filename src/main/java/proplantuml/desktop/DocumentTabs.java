package proplantuml.desktop;

import java.awt.*;
import java.awt.event.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.plaf.basic.BasicHTML;

/** Only the document tabs scroll. The toolbar outside the viewport keeps its width. */
final class DocumentTabs extends JPanel {
    private final Map<Workbench,Tab> entries=new LinkedHashMap<>();
    private final JPanel row=new JPanel(new FlowLayout(FlowLayout.LEFT,4,0));
    private final JViewport viewport=new JViewport();
    private final JPanel controls=new JPanel(new GridLayout(1,2,2,0));
    final JButton newPage=Workbench.toolbarButton("+",()->{});
    private final JButton left=Workbench.toolbarButton("‹",()->scroll(-step()));
    private final JButton right=Workbench.toolbarButton("›",()->scroll(step()));
    private final Consumer<Workbench> select;
    private final Consumer<Workbench> close;
    private Theme theme=Theme.LIGHT;
    private Workbench active;
    private Workbench pendingReveal;
    private int extent;

    private final Workspace workspace;

    DocumentTabs(Workspace workspace,Consumer<Workbench> select,Consumer<Workbench> close,Runnable add){
        super(new BorderLayout(3,0));
        this.workspace=workspace;this.select=select;this.close=close;
        setBorder(BorderFactory.createEmptyBorder(12,0,12,0));
        setOpaque(false);row.setOpaque(false);viewport.setOpaque(false);
        viewport.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        viewport.setView(row);
        viewport.addMouseWheelListener(e->{
            if(maxScroll()==0)return;
            scroll((int)Math.round(e.getPreciseWheelRotation()*36));
            e.consume();
        });
        row.add(newPage);
        newPage.addActionListener(e->add.run());
        controls.setOpaque(false);controls.add(left);controls.add(right);
        controls.setVisible(false);
        add(viewport);add(controls,BorderLayout.EAST);
        language();
    }

    void addPage(Workbench page){
        Tab tab=new Tab(page);
        entries.put(page,tab);
        row.add(tab,row.getComponentCount()-1);
        tab.style(false);
        revalidate();
    }

    void move(Workbench page,int index){
        row.setComponentZOrder(entries.get(page),index);
        reveal(page);
    }

    void removePage(Workbench page){
        var removed=entries.remove(page);
        if(removed!=null)row.remove(removed);
        if(pendingReveal==page)pendingReveal=null;
        revalidate();repaint();
    }

    void resetAlias(Workbench page){
        Tab tab=entries.get(page);
        if(tab!=null)tab.alias="";
    }

    String caption(Workbench page){return entries.get(page).title.getText();}

    void rename(Workbench page,String name){
        var tab=entries.get(page);
        if(tab!=null){tab.rename(name);revalidate();repaint();}
    }

    void language(){
        describe(newPage,Language.tr("Новая страница"));
        describe(left,Language.tr("Прокрутить вкладки влево"));
        describe(right,Language.tr("Прокрутить вкладки вправо"));
    }

    private static void describe(JButton button,String text){
        button.setToolTipText(text);
        button.getAccessibleContext().setAccessibleName(text);
    }

    void applyTheme(Theme t,Workbench current){
        theme=t;active=current;
        for(var e:entries.entrySet())e.getValue().style(e.getKey()==active);
        repaint();
    }

    void reveal(Workbench page){
        pendingReveal=page;
        revalidate();repaint();
    }

    @Override public void doLayout(){
        var padding=getInsets();
        controls.setVisible(row.getPreferredSize().width>getWidth()-padding.left-padding.right);
        super.doLayout();
        viewport.doLayout();row.doLayout();
        int width=viewport.getExtentSize().width;
        if(width!=extent&&pendingReveal==null)pendingReveal=active;
        extent=width;
        if(pendingReveal!=null){
            var tab=entries.get(pendingReveal);
            if(tab!=null){
                int end=tab.getX()+tab.getWidth();
                if(row.getComponentZOrder(tab)==row.getComponentCount()-2)
                    end=newPage.getX()+newPage.getWidth();
                int start=viewport.getViewPosition().x;
                if(tab.getX()<start)setScroll(tab.getX());
                else if(end>start+width)setScroll(Math.min(tab.getX(),end-width));
            }
            pendingReveal=null;
        }
        setScroll(viewport.getViewPosition().x);
    }

    private int step(){return Math.max(48,viewport.getWidth()/2);}
    private int maxScroll(){return Math.max(0,row.getWidth()-viewport.getExtentSize().width);}
    private void scroll(int distance){setScroll(viewport.getViewPosition().x+distance);}
    private void setScroll(int position){
        int x=Math.clamp(position,0,maxScroll());
        viewport.setViewPosition(new Point(x,0));
        left.setEnabled(x>0);right.setEnabled(x<maxScroll());
    }

    private final class Tab extends JPanel {
        private final JToggleButton title=new JToggleButton(){
            @Override public Dimension getPreferredSize(){
                var natural=super.getPreferredSize();
                return new Dimension(Math.min(156,natural.width),28);
            }
        };
        private final JButton dismiss=new JButton("×");

        private final Workbench page;
        private String alias="";

        private void item(JPopupMenu menu,String text,Runnable action){
            var entry=new JMenuItem(Language.tr(text));
            entry.addActionListener(event->action.run());
            menu.add(entry);
        }

        private void popup(MouseEvent event){
            var menu=new JPopupMenu();
            item(menu,workspace.pinned(page)?"Открепить":"Закрепить",()->workspace.pin(page));
            item(menu,"Название вкладки…",()->{
                String input=JOptionPane.showInputDialog(this,
                        Language.tr("Имя только для вкладки. Очистите для сброса."),alias);
                if(input==null)return;
                String value=input.strip();
                if(value.length()>80||value.codePoints().anyMatch(Character::isISOControl)){
                    JOptionPane.showMessageDialog(this,Language.tr("До 80 символов в одну строку"));
                    return;
                }
                alias=value;
                DocumentTabs.this.rename(page,page.name());
            });
            item(menu,"Переместить влево",()->workspace.move(page,workspace.pageIndex(page)-1));
            item(menu,"Переместить вправо",()->workspace.move(page,workspace.pageIndex(page)+1));
            menu.addSeparator();
            item(menu,"Закрыть остальные незакреплённые",()->workspace.closeOthers(page));
            item(menu,"Закрыть вкладку",()->close.accept(page));
            menu.show(title,event.getX(),event.getY());
        }

        Tab(Workbench page){
            super(new BorderLayout());
            this.page=page;
            var mouse=new MouseAdapter(){
                private Point start;
                @Override public void mousePressed(MouseEvent e){
                    start=SwingUtilities.isLeftMouseButton(e)?e.getPoint():null;
                    if(e.isPopupTrigger())popup(e);
                }
                @Override public void mouseReleased(MouseEvent e){
                    if(e.isPopupTrigger())popup(e);
                    else if(SwingUtilities.isMiddleMouseButton(e))close.accept(page);
                    else if(start!=null&&start.distance(e.getPoint())>6){
                        Point point=SwingUtilities.convertPoint(title,e.getPoint(),row);
                        if(point.y>=0&&point.y<row.getHeight()){
                            int index=0;
                            for(Component c:row.getComponents()){
                                if(c!=Tab.this&&c!=newPage&&point.x>c.getX()+c.getWidth()/2)index++;
                            }
                            workspace.move(page,index);
                            select.accept(page);
                        }
                    }
                    start=null;
                }
            };
            title.addMouseListener(mouse);
            title.putClientProperty("html.disable",true);
            title.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,13));
            title.setHorizontalAlignment(SwingConstants.LEFT);
            title.setBorder(BorderFactory.createEmptyBorder(0,8,0,5));
            title.setContentAreaFilled(false);title.setOpaque(false);
            title.addActionListener(e->{
                title.setSelected(true);
                select.accept(page);
            });
            dismiss.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,14));
            dismiss.setContentAreaFilled(false);
            dismiss.setBorder(BorderFactory.createEmptyBorder(0,0,0,1));
            dismiss.setPreferredSize(new Dimension(24,28));
            dismiss.setRolloverEnabled(true);
            dismiss.getModel().addChangeListener(e->dismiss.setForeground(
                    dismiss.getModel().isRollover()?theme.ink:theme.muted));
            dismiss.addActionListener(e->close.accept(page));
            add(title,BorderLayout.CENTER);add(dismiss,BorderLayout.EAST);
            rename(page.name());
        }

        void rename(String name){
            String caption=alias.isEmpty()?name:(name.startsWith("●  ")?"●  ":"")+alias;
            title.setText((workspace.pinned(page)?"◆  ":"")+caption);
            title.setToolTipText(BasicHTML.isHTMLString(name)?" "+name:name);
            describe(dismiss,Language.tr("Закрыть вкладку")+" — "+name);
        }

        void style(boolean selected){
            title.setSelected(selected);title.setForeground(theme.ink);
            dismiss.setForeground(theme.muted);
            setBackground(selected?theme.label:theme.surface);
            setBorder(BorderFactory.createMatteBorder(1,1,2,1,selected?theme.accent:theme.border));
        }
    }
}
