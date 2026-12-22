package proplantuml.desktop;

import java.awt.*;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.*;
import proplantuml.activity.Appearance;
import proplantuml.activity.Appearance.Dash;
import proplantuml.activity.Changes;
import proplantuml.activity.Model;
import proplantuml.layout.Scene;
import proplantuml.layout.Scene.Layer;

/** Per-item controls. Every change goes through the same revision and undo path as a drag. */
final class Inspector extends JPanel {
    private final Tools tools;
    private final Board board;
    private final JPanel body=new JPanel();
    private final JScrollPane scroll=new JScrollPane(body);
    private final JButton close;
    private final JLabel heading=new JLabel("Стиль и уровни");
    private Theme theme=Theme.LIGHT;
    private static final Font FONT=new Font(Font.SANS_SERIF,Font.PLAIN,12);
    static final String[] PASTEL={"-","#FFFFFF","#DFE5EB","#CFE5FF","#C8F1DE","#FFF0BB","#FFD5D2","#E9DAFF"};
    static final String[] INK={"-","#FFFFFF","#192D42","#225CBE","#007A70","#BC6900","#CB354C","#7146B7"};
    Inspector(Tools tools,Runnable hide){
        super(new BorderLayout());this.tools=tools;board=tools.board;
        setPreferredSize(new Dimension(314,1));
        var top=new JPanel(new BorderLayout());top.setOpaque(false);
        top.setBorder(new EmptyBorder(6,14,6,9));
        heading.setFont(FONT.deriveFont(Font.BOLD,15f));
        close=button("×",hide);close.setFont(FONT.deriveFont(21f));
        close.setToolTipText("Закрыть панель оформления");
        top.add(heading);top.add(close,BorderLayout.EAST);add(top,BorderLayout.NORTH);
        body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));body.setBorder(new EmptyBorder(0,14,10,14));
        scroll.setBorder(null);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(32);add(scroll);
    }
    void apply(Theme t){
        theme=t;setBackground(t.surface);body.setBackground(t.surface);
        scroll.getViewport().setBackground(t.surface);scroll.getVerticalScrollBar().updateUI();
        setBorder(new MatteBorder(0,1,0,0,t.border));heading.setForeground(t.ink);
        close.setForeground(t.muted);close.setBackground(t.surface);
        if(isVisible())refresh();
    }
    private JButton button(String name,Runnable action){
        var b=new JButton(Language.tr(name));b.setContentAreaFilled(false);b.setOpaque(true);
        b.setBorder(new EmptyBorder(3,8,3,8));b.setFont(FONT);
        b.setForeground(theme.accent);b.setBackground(theme.label);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e->action.run());return b;
    }
    private JLabel label(String text,boolean bold){
        var l=new JLabel();l.putClientProperty("html.disable",true);l.setText(text);
        l.setForeground(bold?theme.ink:theme.wire);l.setFont(bold?FONT.deriveFont(Font.BOLD):FONT);return l;
    }
    private void row(JComponent c,int height){
        c.setAlignmentX(LEFT_ALIGNMENT);c.setMinimumSize(new Dimension(1,height));
        c.setPreferredSize(new Dimension(245,height));c.setMaximumSize(new Dimension(900,height));body.add(c);
    }
    private JPanel grid(int columns){
        var grid=new JPanel(new GridLayout(0,columns,5,4));grid.setOpaque(false);return grid;
    }
    private boolean current(Layer l){
        return tools.ready && l.key().equals(board.selectedKey) && board.scene.layers().contains(l);
    }
    private void change(Layer l,Appearance style){
        if(!current(l)||l.style().equals(style))return;
        tools.insert(new Changes(board.scene.model()).decorate(Map.of(l.key(),style),l.key().row()));
        board.requestFocusInWindow();
    }
    private void colors(String name,String value,String[] colors,Consumer<String> change){
        var header=new JPanel(new BorderLayout());header.setOpaque(false);
        header.add(label(Language.tr(name),true));header.add(label(value.equals("-")?"Авто":value,false),BorderLayout.EAST);row(header,24);
        JPanel strip=grid(colors.length+1);
        for(String color:colors){
            JButton swatch=new JButton(){
                protected void paintComponent(Graphics graphics){
                    var g=(Graphics2D)graphics.create();Painter.quality(g);
                    int x=getWidth()/2,y=getHeight()/2;
                    g.setColor(Painter.color(color,theme.surface));g.fillOval(x-9,y-9,18,18);
                    g.setColor(theme.border);g.drawOval(x-9,y-9,18,18);
                    if(color.equals("-")){g.setColor(theme.warning);g.drawLine(x-6,y+6,x+6,y-6);}
                    if(value.equals(color)||getModel().isRollover()){
                        g.setColor(theme.accent);g.setStroke(new BasicStroke(1.6f));g.drawOval(x-12,y-12,24,24);
                    }
                    g.dispose();
                }
            };
            swatch.setName(name+" "+color);swatch.setBorder(null);swatch.setRolloverEnabled(true);
            swatch.setToolTipText(color.equals("-")?"Цвет по умолчанию":color);
            swatch.getAccessibleContext().setAccessibleName(swatch.getName());
            swatch.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            swatch.addActionListener(e->change.accept(color));strip.add(swatch);
        }
        var more=button("…",()->{
            Color c=JColorChooser.showDialog(this,name,Painter.color(value,colors==PASTEL?theme.card:theme.ink));
            if(c!=null)change.accept(String.format("#%06X",c.getRGB()&0xffffff));
        });
        more.setBorder(null);more.setToolTipText("Выбрать другой цвет");strip.add(more);row(strip,29);
    }
    private void select(String name,String[] choices,int index,Consumer<Integer> change){
        var row=new JPanel(new BorderLayout());row.setOpaque(false);
        row.setBorder(new EmptyBorder(3,0,3,0));row.add(label(Language.tr(name),false));
        var menu=new JComboBox<>(java.util.Arrays.stream(choices).map(Language::tr).toArray(String[]::new));menu.setName(name);menu.setSelectedIndex(index);
        menu.setPreferredSize(new Dimension(157,27));menu.setFont(FONT);
        menu.setBackground(theme.paper);menu.setForeground(theme.ink);
        menu.addActionListener(e->change.accept(menu.getSelectedIndex()));
        row.add(menu,BorderLayout.EAST);row(row,34);
    }
    private String[] sizes(int start,int end){
        String[] result=new String[end-start+2];result[0]="Авто";
        for(int i=start;i<=end;i++)result[i-start+1]=""+i;return result;
    }
    private void dimensions(Layer layer,boolean position){
        var box=layer.box();
        var node=box.node();
        var geometry=board.ops.geo(node);
        var first=new JTextField(Long.toString(Math.round(position?box.x():box.w())));
        var second=new JTextField(Long.toString(Math.round(position?box.y():box.h())));
        first.getAccessibleContext().setAccessibleName(position?"X":"W");
        second.getAccessibleContext().setAccessibleName(position?"Y":"H");
        var form=grid(3);
        for(var field:new JTextField[]{first,second}){
            field.setBackground(theme.paper);
            field.setForeground(theme.ink);
            field.setCaretColor(theme.accent);
            form.add(field);
        }
        var apply=button("Применить",()->{
            if(!current(layer))return;
            try{
                int a=Integer.parseInt(first.getText().strip());
                int b=Integer.parseInt(second.getText().strip());
                var changes=new Changes(board.scene.model());
                if(position){
                    tools.insert(changes.positions(Map.of(node,new Model.Pin(a,b))));
                }else{
                    if(a<20||a>4000||b<20||b>4000)throw new NumberFormatException();
                    boolean swap=geometry.number("turn")%2!=0;
                    var size=geometry.with("w",String.valueOf(swap?b:a)).with("h",String.valueOf(swap?a:b));
                    tools.insert(changes.geometry(Map.of(node,size)));
                }
            }catch(NumberFormatException ex){
                tools.note(Language.tr("Проверьте числа")+(position?" · −100000…100000":" · 20…4000"));
            }catch(IllegalArgumentException ex){tools.note(ex.getMessage());}
        });
        form.add(apply);
        for(var field:new JTextField[]{first,second})field.addActionListener(e->apply.doClick(0));
        if(position&&geometry.number("lock")==1)
            for(var component:form.getComponents())component.setEnabled(false);
        row(label(Language.tr(position?"Центр фигуры":"Размер фигуры")+(position?" · X, Y":" · W, H"),true),24);
        row(form,30);
    }

    private void controls(Layer l,int index,int count){
        var a=l.style();
        var title=label(l.title(),true);title.setOpaque(true);title.setBackground(theme.paper);
        title.setBorder(new EmptyBorder(0,7,0,7));row(title,30);
        if(l.box()!=null&&l.node().kind()==Model.Kind.COMPONENT){
            dimensions(l,true);
            dimensions(l,false);
            var geometry=board.ops.geo(l.node());
            var actions=grid(2);
            boolean locked=geometry.number("lock")==1;
            actions.add(button(locked?"Разблокировать":"Закрепить положение",()->{
                if(current(l))tools.insert(new Changes(board.scene.model()).geometry(
                        Map.of(l.node(),geometry.with("lock",locked?"":"1"))));
            }));
            actions.add(button("↻ "+geometry.number("turn")*90+"°  +90°",()->{
                int turn=(geometry.number("turn")+1)%4;
                if(current(l))tools.insert(new Changes(board.scene.model()).geometry(
                        Map.of(l.node(),geometry.with("turn",String.valueOf(turn)))));
            }));
            row(actions,32);
        }
        colors(l.edge()==null?"Заливка":"Фон подписи",a.fill(),PASTEL,
                c->change(l,new Appearance(c,a.stroke(),a.text(),a.size(),a.width(),a.dash(),a.z())));
        colors("Линия",a.stroke(),INK,c->change(l,new Appearance(a.fill(),c,a.text(),a.size(),a.width(),a.dash(),a.z())));
        select("Тип линии",new String[]{"Авто","Сплошная","Штриховая","Точечная","Штрихпунктир"},a.dash().ordinal(),
                i->change(l,new Appearance(a.fill(),a.stroke(),a.text(),a.size(),a.width(),Dash.values()[i],a.z())));
        select("Толщина",sizes(1,8),a.width(),
                i->change(l,new Appearance(a.fill(),a.stroke(),a.text(),a.size(),i,a.dash(),a.z())));
        colors("Текст",a.text(),INK,c->change(l,new Appearance(a.fill(),a.stroke(),c,a.size(),a.width(),a.dash(),a.z())));
        select("Размер шрифта",sizes(8,48),a.size()==0?0:a.size()-7,
                i->change(l,new Appearance(a.fill(),a.stroke(),a.text(),i==0?0:i+7,a.width(),a.dash(),a.z())));
        body.add(Box.createVerticalStrut(5));
        row(button("Сбросить оформление",()->change(l,Appearance.DEFAULT.level(a.z()))),26);
        row(label(Language.tr("Порядок наложения"),true),32);
        var actions=grid(2);
        for(var order:new Scene.Order[]{Scene.Order.FRONT,Scene.Order.RAISE,Scene.Order.BACK,Scene.Order.LOWER}){
            String name=switch(order){
                case FRONT->"На передний план";case RAISE->"Выше";
                case BACK->"На задний план";case LOWER->"Ниже";
            };
            var b=button(name,()->{
                if(!current(l))return;
                tools.insert(board.scene.reorder(l.key(),order));board.requestFocusInWindow();
            });
            b.setEnabled(switch(order){case FRONT,RAISE->index>0;case BACK,LOWER->index<count-1;});
            actions.add(b);
        }
        row(actions,58);
    }
    void language(){heading.setText(Language.tr("Стиль и уровни"));if(isVisible())refresh();}
    void refresh(){
        var view=scroll.getViewport();var position=view.getViewPosition();
        body.removeAll();
        var items=board.scene==null?java.util.List.<Layer>of():board.scene.selectable().reversed();
        var active=items.stream().filter(l->l.key().equals(board.selectedKey)).findFirst().orElse(null);
        int index=active==null?-1:items.indexOf(active);
        if(active!=null)controls(active,index,items.size());
        else row(label(Language.tr("Выберите фигуру или линию"),false),36);
        row(label((Language.english?"Top to bottom  ·  ":"Сверху вниз  ·  ")+items.size(),true),32);
        var list=new JList<>(items.toArray(Layer[]::new));list.setName("Уровни");
        list.setFixedCellHeight(27);list.setFixedCellWidth(230);list.setBackground(theme.paper);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((source,item,i,selected,focus)->{
            var l=label((i+1)+"   "+(item.edge()!=null?"↗  ":"□  ")+item.title(),selected);
            l.setOpaque(true);l.setBackground(selected?theme.selection:theme.paper);
            l.setBorder(new EmptyBorder(0,7,0,7));return l;
        });
        list.setSelectedIndex(index);
        var stack=new JScrollPane(list);stack.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        stack.setBorder(null);row(stack,Math.max(54,Math.min(189,items.size()*27)));
        if(index>=0)list.ensureIndexIsVisible(index);
        list.addListSelectionListener(e->{
            if(e.getValueIsAdjusting() || !tools.ready || list.getSelectedIndex()<0)return;
            var l=list.getSelectedValue();board.requestFocusInWindow();
            if(l.node()!=null)tools.select(l.node());
            board.focusLayer(l);
        });
        body.revalidate();body.repaint();view.setViewPosition(position);
    }
}
