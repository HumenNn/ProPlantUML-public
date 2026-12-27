package proplantuml.desktop;

import java.util.*;
import java.util.function.*;
import javax.swing.*;
import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.layout.Scene.Box;
import proplantuml.layout.Connections;
import proplantuml.layout.Scene;

/** Clipboard and multi-selection are local to the editor. Only explicit commands edit source. */
final class CanvasOps {
    final Board board;
    java.util.function.BiConsumer<Node,Node> associate=(a,b)->{};
    Runnable associations=()->{};
    java.util.function.Predicate<Node> hasAssociation=node->false;
    final Set<String> ids=new LinkedHashSet<>();
    boolean grid,map;
    private Appearance paint;
    private record Copy(Node n,Geometry g,Appearance style,int x,int y,String arrow){}
    private List<Copy> clip=List.of();
    private int shift;
    CanvasOps(Board b){board=b;}
    Model model(){return board.scene.model();}
    Geometry geo(Node n){return model().line(n.line()).geom();}
    List<Box> selected(){
        return board.scene.boxes().stream().filter(b->b.node().kind()==Kind.COMPONENT&&ids.contains(b.node().a())).toList();
    }
    void pick(Node n,boolean toggle){
        if(!toggle)ids.clear();
        if(n==null||n.kind()!=Kind.COMPONENT)return;
        boolean remove=toggle&&ids.contains(n.a());
        int group=geo(n).number("group");
        for(Node b:model().graph())if(b==n||group!=0&&b.endpoint()&&geo(b).number("group")==group){
            if(remove)ids.remove(b.a());else ids.add(b.a());
        }
    }
    private void commit(Changes.Plan plan){board.actions.insert(plan);}
    private void guard(Runnable run){
        if(!board.ready)return;
        try{run.run();}catch(IllegalArgumentException ex){board.actions.note(ex.getMessage());}
    }
    void move(double dx,double dy){
        var pins=new LinkedHashMap<Node,Pin>();
        for(Box b:selected())pins.put(b.node(),new Pin((int)Math.round(b.x()+dx),(int)Math.round(b.y()+dy)));
        if(!pins.isEmpty())commit(new Changes(model()).positions(pins));
    }
    void selectShapes(Box reference){
        ids.clear();
        for(Box box:board.scene.boxes()){
            if(box.node().kind()!=Kind.COMPONENT)continue;
            if(reference==null||box.stencil()==reference.stencil())ids.add(box.node().a());
        }
        board.actions.note(Language.tr("Выделено фигур")+" · "+ids.size());
        board.selectionChanged.run();
        board.repaint();
    }

    void tile(){
        var boxes=selected();
        if(boxes.size()<2)throw new IllegalArgumentException(Language.tr("Выберите несколько фигур"));
        int columns=(int)Math.ceil(Math.sqrt(boxes.size()));
        double left=boxes.stream().mapToDouble(Box::left).min().orElseThrow();
        double top=boxes.stream().mapToDouble(Box::top).min().orElseThrow();
        double width=boxes.stream().mapToDouble(Box::w).max().orElseThrow();
        double height=boxes.stream().mapToDouble(Box::h).max().orElseThrow();
        var pins=new LinkedHashMap<Node,Pin>();
        for(int i=0;i<boxes.size();i++){
            int x=(int)Math.round(left+width/2+(i%columns)*(width+40));
            int y=(int)Math.round(top+height/2+(i/columns)*(height+40));
            pins.put(boxes.get(i).node(),new Pin(x,y));
        }
        commit(new Changes(model()).positions(pins));
    }

    void arrange(int mode){
        var boxes=new ArrayList<>(selected());
        boolean horizontal=mode%2==0;
        ToDoubleFunction<Box> center=horizontal?Box::x:Box::y,size=horizontal?Box::w:Box::h;
        if(boxes.size()<(mode>=4?3:2))throw new IllegalArgumentException("Выделите несколько фигур рамкой");
        boxes.sort(Comparator.comparingDouble(center));
        double left=center.applyAsDouble(boxes.getFirst())-size.applyAsDouble(boxes.getFirst())/2;
        double right=center.applyAsDouble(boxes.getLast())+size.applyAsDouble(boxes.getLast())/2;
        double gap=(right-left-boxes.stream().mapToDouble(size).sum())/(boxes.size()-1);
        var pins=new LinkedHashMap<Node,Pin>();
        double cursor=left;
        for(var b:boxes){
            double extent=size.applyAsDouble(b);
            double coord=mode>=4?cursor+extent/2:mode>=2?(left+right)/2:left+extent/2;
            pins.put(b.node(),new Pin((int)Math.round(horizontal?coord:b.x()),(int)Math.round(horizontal?b.y():coord)));
            cursor+=extent+gap;
        }
        commit(new Changes(model()).positions(pins));
    }
    void change(UnaryOperator<Geometry> fn){
        var values=new LinkedHashMap<Node,Geometry>();
        for(Box b:selected())values.put(b.node(),fn.apply(geo(b.node())));
        if(!values.isEmpty())commit(new Changes(model()).geometry(values));
    }
    void group(boolean join){
        if(join&&ids.size()<2)throw new IllegalArgumentException("Выделите две или более фигур");
        var taken=new HashSet<Integer>();
        for(Node n:model().graph())taken.add(geo(n).number("group"));
        int i=1;while(taken.contains(i))i++;
        String id=join?""+i:"";
        change(g->g.with("group",id));
    }
    void copy(){
        var values=new ArrayList<Copy>();
        for(Box b:selected()){
            Node n=b.node();
            values.add(new Copy(n,geo(n).with("group","").with("lock",""),model().line(n.line()).style(Appearance.Part.SHAPE),
                (int)b.x(),(int)b.y(),""));
        }
        if(values.isEmpty())throw new IllegalArgumentException("Выберите свободные фигуры");
        for(Node n:model().graph())if(n.relation()&&ids.contains(n.a())&&ids.contains(n.b()))
            values.add(new Copy(n,geo(n).with("bend",""),model().line(n.line()).style(Appearance.Part.FLOW),0,0,n.arrow(model())));
        clip=List.copyOf(values);shift=0;
        board.actions.note("Скопировано фигур · "+ids.size());
    }
    void take(CanvasOps other){other.copy();clip=other.clip;shift=0;paste();}
    void paste(){
        if(clip.isEmpty())return;
        var used=new HashSet<String>();
        for(Node n:model().all())if(n.endpoint())used.add(n.a());
        var names=new HashMap<String,String>();
        var text=new StringBuilder();
        String prefix=model().profile()==Profile.COMPONENT?"":Parser.DRAW;
        int count=1;shift+=36;
        for(Copy c:clip){
            Node n=c.n;
            text.append(prefix).append(c.g.marker()).append(c.style.marker(n.endpoint()?Appearance.Part.SHAPE:Appearance.Part.FLOW));
            if(n.endpoint()){
                while(used.contains("Copy"+count))count++;
                String id="Copy"+count++;
                names.put(n.a(),id);
                Pin p=new Pin(c.x+shift,c.y+shift);
                text.append(Stencil.of(n.b()).declaration(n.label(),id)).append("\n' @proplantuml v1 pos ").append(id)
                    .append(" ").append(p.x()).append(" ").append(p.y()).append("\n");
            }else text.append(names.get(n.a())).append(" ").append(c.arrow).append(" ").append(names.get(n.b()))
                    .append(n.label().isEmpty()?"":" : "+n.label()).append("\n");
        }
        int row=model().graph().stream().filter(Node::relation).mapToInt(Node::line).findFirst().orElse(model().endRow());
        commit(new Changes(model()).insert(new Changes.Slot(row,"",false,""),text.toString()));
    }
    void shortcut(char cmd){guard(()->{switch(cmd){
        case 'A'->selectShapes(null);case 'C'->copy();case 'V'->paste();case 'D'->{copy();paste();}
        case 'G'->group(true);case 'U'->group(false);
    }});}
    boolean canAssociate(Node from,Node to){
        return board.documentMode==proplantuml.engine.DocumentMode.PROJECT && model().profile()==Profile.ACTIVITY
                && (from.kind()==Kind.ACTION && to.kind()==Kind.COMPONENT || to.kind()==Kind.ACTION && from.kind()==Kind.COMPONENT);
    }
    void connect(Node from,Node to){
        if(canAssociate(from,to)){
            var snapshot=board.scene;
            String[] options=Language.tr(new String[]{"Создать ассоциацию","Встроить ресурс в поток","Отмена"});
            int selected=JOptionPane.showOptionDialog(board,Language.tr("Выберите, как связать действие со свободной фигурой"),
                    Language.tr("Связь"),JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,options,options[0]);
            if(!board.ready || snapshot!=board.scene)return;
            if(selected==0){associate.accept(from,to);return;}
            if(selected!=1)return;
            requireUnlinked(from.kind()==Kind.COMPONENT?from:to);
        }
        var connection=Connections.plan(board.scene,from,to,board.documentMode);
        if(connection.intent()==Connections.Intent.RELATE){commit(connection.plan());return;}
        confirmConnection(connection);
    }
    private void requireUnlinked(Node resource){
        if(hasAssociation.test(resource))throw new IllegalArgumentException("Сначала удалите ассоциации ресурса или добавьте отдельное действие");
    }
    void convert(Node resource,Changes.Slot slot){
        requireUnlinked(resource);
        confirmConnection(Connections.convert(board.scene,resource,slot,board.documentMode));
    }
    private void confirmConnection(Connections.Connection connection){
        var plan=connection.plan();
        if(plan.edits().isEmpty()){board.actions.note("Переход уже существует");return;}
        StringBuilder diff=new StringBuilder();
        for(var e:plan.edits()){
            e.expected().lines().forEach(line->diff.append("− ").append(line).append('\n'));
            e.replacement().lines().forEach(line->diff.append("+ ").append(line).append('\n'));
        }
        var preview=new JTextArea(diff.toString(),8,42);
        preview.setEditable(false);
        String title=connection.intent()==Connections.Intent.CONVERT?"Встроить ресурс в поток":"Изменить порядок выполнения";
        if(JOptionPane.showConfirmDialog(board,new JScrollPane(preview),Language.tr(title),
                JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION)
            commit(plan);
    }
    private void chooseConnection(Node from){
        Scene snapshot=board.scene;
        record Target(Node node){
            @Override public String toString(){return (node.line()+1)+" · "+node.label();}
        }
        var targets=snapshot.boxes().stream().filter(box->!box.auxiliary() && box.node()!=from)
                .map(Box::node).distinct().filter(node->{
                    if(canAssociate(from,node))return true;
                    try{Connections.plan(snapshot,from,node,board.documentMode);return true;}
                    catch(IllegalArgumentException ex){return false;}
                }).map(Target::new).toArray(Target[]::new);
        if(targets.length==0){board.actions.note("На схеме нет доступных целей");return;}
        var picked=(Target)JOptionPane.showInputDialog(board,Language.tr("Выберите цель связи"),
                Language.tr("Соединить с…"),JOptionPane.PLAIN_MESSAGE,null,targets,targets[0]);
        if(picked!=null && snapshot==board.scene && board.ready)connect(from,picked.node());
    }
    private void link(Node n){
        var g=geo(n);
        JPanel form=new JPanel(new java.awt.GridLayout(0,2,6,6));
        String[][] keys={{"","direct","ortho","curve","avoid"},{"","N","E","S","W"},{"","none","filled","open","triangle","o","*"}};
        String[][] labels={{"Авто","Прямая","Ортогональная","Кривая","Обход препятствий"},{"Авто","Сверху","Справа","Снизу","Слева"},
            {"Авто","Нет","Стрелка","Открытая","Треугольник","Ромб","Закрашенный ромб"}};
        String[] params={"route","from","to","tail","head"};
        String[] titles={"Линия","Выход","Вход","Начало","Конец"};
        var choices=new ArrayList<JComboBox<String>>();
        for(int i=0;i<5;i++){
            int k=(i+1)/2;
            var box=new JComboBox<>(Language.tr(labels[k]));box.setSelectedIndex(Arrays.asList(keys[k]).indexOf(g.get(params[i])));
            form.add(new JLabel(Language.tr(titles[i])));form.add(box);choices.add(box);
        }
        var a=new JTextField(g.text("start"),18);var b=new JTextField(g.text("end"),18);
        form.add(new JLabel(Language.tr("Подпись у начала")));form.add(a);form.add(new JLabel(Language.tr("Подпись у конца")));form.add(b);
        var reset=new JCheckBox(Language.tr("Сбросить изгиб"));form.add(reset);
        if(JOptionPane.showConfirmDialog(board,form,Language.tr("Связь · середина редактируется двойным щелчком"),2)!=0)return;
        for(int i=0;i<5;i++)g=g.with(params[i],keys[(i+1)/2][choices.get(i).getSelectedIndex()]);
        if(reset.isSelected()||Set.of("direct","avoid").contains(g.get("route")))g=g.with("bend","");
        if(g.bends().size()>1&&!g.get("route").isEmpty())
            throw new IllegalArgumentException("Для автоматической линии включите сброс изгибов");
        commit(new Changes(model()).geometry(Map.of(n,g.text("start",a.getText()).text("end",b.getText()))));
    }
    private void item(JComponent menu,String title,Runnable run){
        var item=new JMenuItem(Language.tr(title));item.addActionListener(e->guard(run));menu.add(item);
    }
    void menu(JPopupMenu menu,Node n){
        if(board.documentMode==proplantuml.engine.DocumentMode.PROJECT)item(menu,"Ассоциации проекта…",associations);
        if(n!=null && Connections.canStart(n))item(menu,"Соединить с…",()->chooseConnection(n));
        if(n!=null&&n.kind()==Kind.LINK)item(menu,"Маршрут и наконечники…",()->link(n));
        if(n!=null){
            item(menu,"Комментарий…",()->{
                String value=JOptionPane.showInputDialog(board,Language.tr("Комментарий к объекту"),geo(n).text("note"));
                if(value!=null)commit(new Changes(model()).geometry(Map.of(n,geo(n).text("note",value))));
            });
        }
        if(n!=null&&n.kind()==Kind.COMPONENT){
            item(menu,"Выделить фигуры этого типа",()->{
                for(Box box:board.scene.boxes())if(box.node()==n){selectShapes(box);break;}
            });
            item(menu,"Копировать",this::copy);item(menu,"Дублировать",()->{copy();paste();});
            boolean lock=geo(n).number("lock")==1;
            item(menu,lock?"Разблокировать":"Закрепить положение",()->change(g->g.with("lock",lock?"":"1")));
            item(menu,"Повернуть на 90°",()->change(g->g.with("turn",""+((g.number("turn")+1)%4))));
            item(menu,"Скопировать стиль",()->paint=model().line(n.line()).style(Appearance.Part.SHAPE));
            if(paint!=null)item(menu,"Применить стиль",()->{
                var map=new HashMap<Appearance.Key,Appearance>();
                for(Box b:selected()){
                    int row=b.node().line();
                    map.put(new Appearance.Key(row,Appearance.Part.SHAPE),paint.level(model().line(row).style(Appearance.Part.SHAPE).z()));
                }
                commit(new Changes(model()).decorate(map,n.line()));
            });
            if(ids.size()>1){
                if(geo(n).number("group")>0)item(menu,"Свернуть до первой фигуры",board::fold);
                item(menu,"Сгруппировать",()->group(true));item(menu,"Разгруппировать",()->group(false));
                item(menu,"Разложить по сетке",this::tile);
                var align=new JMenu(Language.tr("Выровнять и распределить"));menu.add(align);
                int i=0;
                for(String label:List.of("По левому краю","По верхнему краю","Центры по вертикали","Центры по горизонтали","Равные интервалы по X","Равные интервалы по Y")){
                    int mode=i++;item(align,label,()->arrange(mode));
                }
            }
        }
        if(!clip.isEmpty())item(menu,"Вставить",this::paste);
        if(n==null){
            item(menu,"Выделить все фигуры",()->selectShapes(null));
            item(menu,grid?"Отключить привязку":"Привязать к сетке",()->{grid=!grid;board.repaint();});
            item(menu,map?"Скрыть мини-карту":"Мини-карта",()->{map=!map;board.repaint();});
            item(menu,"Обойти фигуры и уменьшить пересечения",()->{
                var values=new HashMap<Node,Geometry>();
                for(Node edge:model().graph())if(edge.relation()&&geo(edge).get("bend").isEmpty())
                    values.put(edge,geo(edge).with("route","avoid"));
                if(!values.isEmpty())commit(new Changes(model()).geometry(values));
            });
        }
    }
}
