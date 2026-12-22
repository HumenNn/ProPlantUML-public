package proplantuml.layout;

import proplantuml.activity.Model;
import proplantuml.activity.Model.*;
import proplantuml.activity.Parser;
import proplantuml.activity.Stencil;
import proplantuml.activity.Appearance.*;
import proplantuml.activity.Appearance;
import proplantuml.activity.Changes;
import proplantuml.activity.Changes.Slot;
import proplantuml.layout.Scene.*;
import java.util.*;
import java.awt.geom.*;
import java.awt.Font;
import java.awt.font.FontRenderContext;

import static proplantuml.activity.Model.Kind.*;

/** Measure subtrees first, place them second. Every editable edge owns a source insertion slot. */
public final class Layout {
    public static final Font FONT=new Font("SansSerif",Font.PLAIN,14);
    private static final FontRenderContext FRC=new FontRenderContext(null,true,true);
    public static double width(String s){return FONT.getStringBounds(s,FRC).getWidth();}
    private static final int GAP=52;
    private final Map<Integer,Size> sizes=new HashMap<>();
    private final List<Box> boxes=new ArrayList<>();
    private final List<Edge> edges=new ArrayList<>();
    private final List<Rectangle2D> fixed=new ArrayList<>();
    private final List<Band> bands=new ArrayList<>();
    private final Map<Integer,Band> placements=new HashMap<>();
    private final Model model;
    private final Changes changes;
    private record Size(double w,double h,double span,List<String> lines) {}
    private record Tail(Pt p,String label,Double via) {}
    private record Run(Tail tail,double bottom) {}

    private Layout(Model model){this.model=model;changes=new Changes(model);}
    public static Scene create(Model model){return new Layout(model).build();}
    private Scene build() {
        switch(model.profile()) {
            case ACTIVITY -> {
                double span=measure(model.roots());
                for(Node n:model.all()) {
                    if(n.kind()==COMPONENT || n.kind()==LINK)continue;
                    Pin pin=model.line(n.line()).pin();
                    Size size=sizes.get(n.line());
                    if(pin!=null)fixed.add(new Rectangle2D.Double(pin.x()-size.w/2-14,pin.y()-size.h/2-14,
                            size.w+28,size.h+28));
                }
                if(model.lines().stream().anyMatch(Line::lane)) {
                    Set<String> names=new LinkedHashSet<>();
                    for(Node root:model.roots())names.add(model.ownerAt(root.line()));
                    double laneWidth=span+96;
                    for(String name:names)laneWidth=Math.max(laneWidth,width(name)+52);
                    for(String name:names) {
                        Band band=new Band(name.isBlank()?"Без исполнителя":name,bands.size()*laneWidth,laneWidth);
                        bands.add(band);
                        for(Node root:model.roots())if(model.ownerAt(root.line()).equals(name)){
                            placements.put(root.line(),band);
                            for(int i=root.line();i<=root.last();i++){
                                Pin pin=model.line(i).pin();
                                Size sz=sizes.get(i);
                                if(pin!=null && (pin.x()-sz.w/2<band.left() || pin.x()+sz.w/2>band.left()+laneWidth))
                                    throw new Problem(State.INVALID,i,"Координата вне дорожки. Уберите метку xy");
                            }
                        }
                    }
                }
                place(model.roots(),span/2+40,40,null);
                if(!fixed.isEmpty())edges.replaceAll(new Routing(boxes)::route);
            }
            case SEQUENCE -> sequence();
            case COMPONENT -> {}
        }
        if(!model.graph().isEmpty())components();
        var crossings=new Crossings(boxes,edges);
        for(int i=0;i<edges.size();i++){
            var e=edges.get(i);
            if(e.relation()!=null&&e.relation().kind()==LINK&&!e.relation().a().equals(e.relation().b())
                    &&model.line(e.relation().line()).geom().get("route").equals("avoid"))
                edges.set(i,crossings.improve(e));
        }
        boxes.sort(Comparator.comparing(b->!b.frame()));
        Rectangle2D bounds=null;
        boolean overlap=false;
        for(int i=0;i<boxes.size();i++) {
            Box box=boxes.get(i);
            if(bounds==null)bounds=box.rect();else bounds.add(box.rect());
            if(box.style()==Style.COMPONENT && box.stencil().symbolic() && !box.lines().isEmpty()){
                bounds.add(box.x()-85*scale(box.node()),box.bottom()+20*scale(box.node())*box.lines().size());
                bounds.add(box.x()+85*scale(box.node()),box.bottom()+20*scale(box.node())*box.lines().size());
            }
            if(box.style()==Style.LANE || box.overlay())continue;
            for(int j=0;j<i;j++) {
                Box b=boxes.get(j);
                if(!b.overlay() && b.style()!=Style.LANE && box.left()<b.left()+b.w() && b.left()<box.left()+box.w()
                        && box.top()<b.bottom() && b.top()<box.bottom())overlap=true;
            }
        }
        if(bounds==null)bounds=new Rectangle2D.Double(0,0,640,480);
        for(Edge e:edges) {
            var geo=model.line(e.key().row()).geom();
            for(String key:List.of("start","end"))if(!geo.get(key).isEmpty()){
                var port=key.equals("start")?e.path().getFirst():e.path().getLast();
                double margin=width(geo.text(key))/2+18;
                bounds.add(port.x()-margin,port.y()-30);bounds.add(port.x()+margin,port.y()+30);
            }
            for(Pt p:e.path())bounds.add(p.x(),p.y());
            double scale=model.line(e.key().row()).style(e.key().part()).scale();
            double half=width(e.label())*scale/2+8;
            bounds.add(e.caption().x()-half,e.caption().y()-14*scale);
            bounds.add(e.caption().x()+half,e.caption().y()+14*scale);
        }
        bounds.setRect(bounds.getX()-36,bounds.getY()-32,bounds.getWidth()+72,bounds.getHeight()+64);
        if(!bands.isEmpty()) {
            double top=bounds.getY()-40;
            bounds.add(0,top);
            bounds.add(bands.size()*bands.getFirst().width(),top);
        }
        return new Scene(model,List.copyOf(boxes),List.copyOf(edges),bounds,overlap,List.copyOf(bands),Scene.stack(model,boxes,edges));
    }

    private static List<String> wrap(String s,double max) {
        List<String> out=new ArrayList<>();
        for(String paragraph:s.split("\\\\n",-1)) {
            StringBuilder row=new StringBuilder();
            double len=0;
            for(String word:paragraph.split(" +")) {
                double w=width(word);
                if(len>0 && len+width(" ")+w>max) {out.add(row.toString());row.setLength(0);len=0;}
                if(len>0){row.append(' ');len+=width(" ");}
                if(w<=max){row.append(word);len+=w;}
                else for(int i=0;i<word.length();) {
                    int cp=word.codePointAt(i);
                    double cw=width(Character.toString(cp));
                    if(len+cw>max){out.add(row.toString());row.setLength(0);len=0;}
                    row.appendCodePoint(cp);len+=cw;i+=Character.charCount(cp);
                }
            }
            out.add(row.toString());
        }
        return List.copyOf(out);
    }

    private double measure(List<Node> list) {
        double span=144;
        for(Node n:list) {
            List<String> lines=wrap(n.label(),n.group()?162:218);
            double text=lines.stream().mapToDouble(Layout::width).max().orElse(0);
            double w=Math.max(164,text+40),h=lines.size()*19+30;
            if(n.kind()==START || n.kind()==STOP) w=h=24;
            if(n.kind()==IF || n.kind()==WHILE){ w=Math.max(212,text*1.65+60);h=66+32*(lines.size()-1); }
            if(n.kind()==FORK){w=160;h=8;}
            double scale=scale(n);
            if(n.kind()!=START && n.kind()!=STOP && n.kind()!=FORK){w*=Math.max(1,scale);h*=Math.max(1,scale);}
            double total=w;
            if(n.group())total=Math.max(w,measure(n.left())+measure(n.right())+76);
            sizes.put(n.line(),new Size(w,h,total,lines));
            span=Math.max(span,total);
        }
        return span;
    }

    private double span(List<Node> list) {
        return list.stream().mapToDouble(n->sizes.get(n.line()).span).max().orElse(144);
    }
    private Slot endSlot(Node n,boolean right) {
        int row=right||n.middle()<0?n.last():n.middle();
        var children=right?n.right():n.left();
        String indent=children.isEmpty()?model.line(n.line()).indent()+"  ":model.line(children.getLast().line()).indent();
        return new Slot(row,indent,right&&n.middle()<0,"Ветка строки "+(n.line()+1)+(right?" · справа":" · слева"));
    }

    // Prefer a small horizontal displacement within the same rank.
    private double freeX(double x,double y,double w,double h) {
        if(fixed.isEmpty())return x;
        var occupied=new ArrayList<Rectangle2D>(fixed);
        for(Box b:boxes) if(b.bottom()>=y-h/2 && b.top()<=y+h/2)occupied.add(b.rect());
        double left=x,right=x;
        for(int pass=0;pass<16;pass++) {
            double prevLeft=left,prevRight=right;
            for(var obstacle:occupied) {
                if(obstacle.intersects(left-w/2,y-h/2,w,h))left=obstacle.getMinX()-w/2-8;
                if(obstacle.intersects(right-w/2,y-h/2,w,h))right=obstacle.getMaxX()+w/2+8;
            }
            if(prevLeft==left && prevRight==right)break;
        }
        return x-left<=right-x?left:right;
    }

    private Run place(List<Node> nodes,double x,double top,Tail input) {
        Tail tail=input;
        double bottom=top-GAP;
        for(Node n:nodes) {
            Band band=placements.get(n.line());
            if(band!=null)x=band.left()+band.width()/2;
            Size size=sizes.get(n.line());
            Style style=switch(n.kind()){
                case START -> Style.START;
                case STOP -> Style.STOP;
                case IF,WHILE -> Style.DECISION;
                case FORK -> Style.BAR;
                default -> Style.ACTION;
            };
            Pin pin=model.line(n.line()).pin();
            Box box=new Box(n,style,pin==null?freeX(x,top+size.h/2,size.w,size.h):pin.x(),pin==null?top+size.h/2:pin.y(),
                    size.w,size.h,size.lines);
            boxes.add(box);
            if(tail!=null)connect(tail,new Pt(box.x(),box.top()),changes.before(n));
            bottom=top+size.h;
            tail=n.kind()==STOP?null:new Tail(new Pt(box.x(),box.bottom()),"",null);
            if(n.group()) {
                double lx=x-(span(n.right())+76)/2,rx=x+(span(n.left())+76)/2;
                double branchY=bottom+74;
                double split=box.bottom()+26;
                Run left=place(n.left(),lx,branchY,new Tail(tail.p,n.a(),split));
                if(n.kind()==WHILE) {
                    double outer=x-size.span/2-18;
                    if(left.tail!=null) {
                        Pt last=left.tail.p;
                        double y=Math.max(branchY,left.bottom+34);
                        edge(List.of(last,new Pt(lx,y),new Pt(outer,y),new Pt(outer,box.y()),
                                new Pt(box.left(),box.y())),left.tail.label,endSlot(n,false),null,false);
                    }
                    bottom=Math.max(branchY,left.bottom+34)+30;
                    double bypass=x+size.span/2+12;
                    edge(List.of(new Pt(box.left()+box.w(),box.y()),new Pt(bypass,box.y()),
                            new Pt(bypass,bottom),new Pt(x,bottom)),n.b(),null,null,false,new Key(n.last(),Part.OTHER));
                    boxes.add(new Box(n,Style.JOIN,x,bottom,14,14,List.of()));
                    tail=new Tail(new Pt(x,bottom+7),"",null);
                    bottom+=7;
                } else {
                    Run right=place(n.right(),rx,branchY,new Tail(tail.p,n.b(),split));
                    bottom=Math.max(branchY,Math.max(left.bottom,right.bottom))+54;
                    tail=null;
                    if(left.tail!=null||right.tail!=null) {
                        boolean fork=n.kind()==FORK;
                        boolean merge=left.tail!=null&&right.tail!=null;
                        double h=fork?8:merge?18:6;
                        boxes.add(new Box(n,fork?Style.BAR:Style.JOIN,x,bottom,fork?160:h,h,List.of()));
                        if(left.tail!=null)finish(left.tail,lx,x,bottom,h,n,false);
                        if(right.tail!=null)finish(right.tail,rx,x,bottom,h,n,true);
                        bottom+=h/2;
                        tail=new Tail(new Pt(x,bottom),"",null);
                    }
                }
            }
            top=bottom+GAP;
        }
        return new Run(tail,bottom);
    }

    private void finish(Tail t,double side,double x,double y,double h,Node n,boolean right) {
        var path=new ArrayList<Pt>();
        path.add(t.p);
        if(t.via!=null) {path.add(new Pt(t.p.x(),t.via));path.add(new Pt(side,t.via));}
        double dx=right?1:-1;
        double targetX=x+dx*(n.kind()==FORK?60:h/2);
        if(n.kind()==FORK) {
            path.add(new Pt(side,y-22));path.add(new Pt(targetX,y-22));path.add(new Pt(targetX,y-h/2));
        } else {
            path.add(new Pt(t.via==null?t.p.x():side,y));path.add(new Pt(targetX,y));
        }
        edge(path,t.label,endSlot(n,right),null,false);
    }

    private void connect(Tail from,Pt to,Slot slot) {
        Pt p=from.p;
        List<Pt> path=new ArrayList<>();
        path.add(p);
        if(to.y()<p.y()+12) {
            double side=Math.max(to.x(),p.x())+196;
            path.add(new Pt(p.x(),p.y()+18));path.add(new Pt(side,p.y()+18));
            path.add(new Pt(side,to.y()-18));path.add(new Pt(to.x(),to.y()-18));
        } else if(Math.abs(to.x()-p.x())>.5) {
            double y=from.via!=null?from.via:(p.y()+to.y())/2;
            path.add(new Pt(p.x(),y));
            path.add(new Pt(to.x(),y));
        }
        path.add(to);
        edge(path,from.label,slot,null,false);
    }

    private void edge(List<Pt> path,String label,Slot slot,Node relation,boolean dashed) {
        Key key;
        if(relation!=null)key=new Key(relation.line(),Part.SHAPE);
        else{
            int row=slot.row();
            while(model.line(row).comment())row++;
            key=new Key(row,slot.openElse()?Part.OTHER:Part.FLOW);
        }
        edge(path,label,slot,relation,dashed,key);
    }
    private void edge(List<Pt> path,String label,Slot slot,Node relation,boolean dashed,Key key){
        Pt a=path.getFirst(),b=path.get(1);
        if(path.size()>2 && a.x()==b.x() && relation==null){a=b;b=path.get(2);}
        double rise=relation==null?0:Math.max(13,scale(relation)*9+4);
        Pt caption=new Pt((a.x()+b.x())/2,(a.y()+b.y())/2-rise);
        edges.add(new Edge(List.copyOf(path),label,caption,slot,relation,dashed,key));
    }

    private double scale(Node node){return model.line(node.line()).style(Part.SHAPE).scale();}
    private void sequence() {
        List<Node> people=model.roots().stream().filter(Node::endpoint).toList();
        var xById=new HashMap<String,Double>();
        double step=228;
        for(Node n:model.roots())step=Math.max(step,width(n.label())*scale(n)+66);
        double headScale=people.stream().mapToDouble(this::scale).max().orElse(1);
        double headBottom=85+Math.max(0,headScale-1)*36;
        double x=step/2,y=headBottom+55;
        for(Node n:people) {
            xById.put(n.a(),x);
            double w=Math.max(172,width(n.label())*scale(n)+34);
            boolean actor=Set.of("actor","boundary","entity","control").contains(n.b());
            boxes.add(new Box(n,Style.HEAD,x,headBottom/2+(actor?0:12),actor?Math.max(82,width(n.label())*scale(n)+14):w,actor?headBottom+1:headBottom-23,List.of(n.label())));
            x+=step;
        }
        record Open(Node node,double y,double left,double width){}
        int depth=0,maxDepth=0;
        for(var n:model.roots()){
            if(n.kind()==FRAGMENT)maxDepth=Math.max(maxDepth,++depth);
            if(n.kind()==END)depth--;
        }
        double right=x-step+65;
        for(var n:model.roots()){
            if(n.kind()==MESSAGE&&n.a().equals(n.b()))right=Math.max(right,xById.get(n.a())+Math.max(86,width(n.label())*scale(n)+32)+22);
            if(n.kind()==OPERAND||n.kind()==FRAGMENT)right=Math.max(right,step/2+width(n.label())+125);
        }
        var stack=new ArrayDeque<Open>();
        for(Node n:model.roots()){
            if(n.kind()==FRAGMENT){
                double margin=(maxDepth-stack.size())*14;
                double left=step/2-50-margin;
                double span=right+margin-left;
                stack.push(new Open(n,y-18,left,span));y+=54;continue;
            }
            if(n.kind()==OPERAND){
                var frame=stack.peek();
                boxes.add(new Box(n,Style.OPERAND,frame.left()+frame.width()/2,y-7,frame.width(),32,List.of(n.label())));
                y+=50;continue;
            }
            if(n.kind()==END){
                var frame=stack.pop();double height=y-frame.y()-20;
                boxes.add(new Box(frame.node(),Style.FRAGMENT,frame.left()+frame.width()/2,frame.y()+height/2,frame.width(),height,List.of(frame.node().label())));
                y+=28;continue;
            }
            if(!n.relation())continue;
            double from=xById.get(n.a()),to=xById.get(n.b());
            if(from==to) {
                double far=from+Math.max(86,width(n.label())*scale(n)+32);
                edge(List.of(new Pt(from,y),new Pt(far,y),new Pt(far,y+30),new Pt(to,y+30)),
                        n.label(),null,n,n.dashed(model));
                y+=30;
            } else edge(List.of(new Pt(from,y),new Pt(to,y)),n.label(),null,n,n.dashed(model));
            y+=Math.max(68,scale(n)*26+20);
        }
        for(Node n:people)boxes.add(new Box(n,Style.LANE,xById.get(n.a()),(y+headBottom)/2,1,y-headBottom,List.of()));
    }

    public static Box shapeBox(Node n,double x,double y){
        Stencil s=Stencil.of(n.b());
        double w=162,h=72;
        switch(s.glyph){
            case EVENT -> {w=50;h=50;}
            case GATEWAY -> {w=72;h=72;}
            case KUBE -> {w=148;h=120;}
            case BADGE,WINDOW,TASK_BOX,CHOREO -> {w=192;h=98;}
            case DOT,BULLSEYE,CROSS_CIRCLE,PLUS_CIRCLE,HIST,DEEP,RING,X_MARK -> {w=36;h=36;}
            case FACE,PLUS_MARK,MINUS_MARK -> {w=64;h=64;}
            case SMALL_BOX -> {w=28;h=28;}
            case CHAIN,CURVED,DOUBLE,WIRE,SELF,FOUND,LOST,STEP,DURATION_LINE -> {w=164;h=51;}
            case PLUG,SOCKET,LOLLIPOP,CELLS -> {w=108;h=40;}
            case THIN,VBAR,CURL,SQUARE_BRACKET -> {w=24;h=126;}
            case BAR -> {w=150;h=10;}
            case LIFE -> {w=155;h=220;}
            case STICK,BOUND,CONTROL_RING,ENTITY_RING -> {w=118;h=106;}
            case TRI_RIGHT,RHOMBUS,TRI,INVERT,PENTA,BURST,PLUS,UP,DOWN,BOLT,HOURGLASS,PICTURE -> {w=134;h=112;}
            case CLASS_BOX,OBJECT_BOX,ACTIVE,TEMPLATE_BOX,STATE_BOX,GRID,ROWS -> {w=184;h=114;}
            case CUBOID,MODULE,FILE_BOX,TAB,DB,OVAL,DASH_OVAL,BUBBLES -> {w=192;h=96;}
            case PLAIN,BRACED -> {w=150;h=38;}
            case SWIM,HSWIM,FRAME,DASH_FRAME,FRAGMENT -> {w=350;h=238;}
            default -> {}
        }
        if(s==Stencil.CIRCLE||s==Stencil.SQUARE||s==Stencil.CUBE||s==Stencil.CONNECTOR)w=h=116;
        if(s==Stencil.CYLINDER){w=134;h=110;}
        double textWidth=w*switch(s.glyph){
            case RHOMBUS,TRI_RIGHT,TUBE,STORE,FRAGMENT -> .55;
            case CLASS_BOX,OBJECT_BOX,TEMPLATE_BOX -> .84;
            default -> .78;
        };
        var rows=wrap(n.label(),s.symbolic()?168:textWidth);
        if(s.symbolic() && n.label().equals(s.title))
            rows=List.of();
        if(rows.size()>1 && !s.symbolic())h+=19*(rows.size()-1);
        return new Box(n,Style.COMPONENT,x,y,w,h,rows);
    }
    private Box scaledBox(Node n,double x,double y){
        Box b=shapeBox(n,x,y);
        double scale=Math.max(1,scale(n));
        var g=model.line(n.line()).geom();
        if(b.stencil().symbolic())scale=1;
        double w=g.number("w")==0?b.w()*scale:g.number("w");
        double h=g.number("h")==0?b.h()*scale:g.number("h");
        if(g.number("turn")%2==1)return new Box(n,b.style(),x,y,h,w,b.lines());
        return new Box(n,b.style(),x,y,w,h,b.lines());
    }
    private void components() {
        Map<String,Pin> pins=new HashMap<>();
        for(Line line:model.lines()) {
            var m=Parser.POS.matcher(line.code());
            if(m.matches())pins.put(m.group(1),new Pin(Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3))));
        }
        var graph=model.graph();
        for(Node n:graph)if(n.endpoint()&&pins.containsKey(n.a())){
            Pin p=pins.get(n.a());
            Box b=scaledBox(n,p.x(),p.y());
            if(!b.frame())fixed.add(new Rectangle2D.Double(b.left()-12,b.top()-12,b.w()+24,b.h()+24));
        }
        Map<String,Box> byId=new HashMap<>();
        Routing router=null;
        int count=0;
        for(Node n:graph) {
            if(n.endpoint()) {
                Pin p=pins.getOrDefault(n.a(),new Pin(150+(count%3)*390,100+count/3*290));
                Box box=scaledBox(n,p.x(),p.y());
                if(!pins.containsKey(n.a())){
                    if(model.profile()!=Profile.COMPONENT){
                        double end=boxes.stream().mapToDouble(b->b.left()+b.w()).max().orElse(0);
                        box=scaledBox(n,end+box.w()/2+44,p.y());
                    }else box=scaledBox(n,freeX(p.x(),p.y(),box.w(),box.h()),p.y());
                }
                boxes.add(box);byId.put(n.a(),box);count++;
            } else {
                Box a=byId.get(n.a()),b=byId.get(n.b());
                if(a==b) {
                    edge(List.of(new Pt(a.x(),a.top()),new Pt(a.x(),a.top()-50),new Pt(a.x()+150,a.top()-50),
                            new Pt(a.x()+150,a.y()),new Pt(a.x()+a.w()/2,a.y())),n.label(),null,n,n.dashed(model));
                }else{
                    double dx=b.x()-a.x(),dy=anchorY(b)-anchorY(a);
                    Pt start=border(a,dx,dy),end=border(b,-dx,-dy);
                    var g=model.line(n.line()).geom();
                    start=side(a,g.get("from"),start);end=side(b,g.get("to"),end);
                    if(!g.get("bend").isEmpty()||!g.get("route").isEmpty()){
                        var path=new ArrayList<Pt>();path.add(start);
                        double x=(start.x()+end.x())/2,y=(start.y()+end.y())/2;
                        if(!g.get("bend").isEmpty()){
                            var first=g.bends().getFirst();x=first.x();y=first.y();
                        }else if(g.get("route").equals("curve"))y-=70;
                        if(g.get("route").equals("curve")){
                            for(int k=1;k<24;k++){
                                double t=k/24.0,u=1-t;
                                path.add(new Pt(u*u*start.x()+2*u*t*x+t*t*end.x(),u*u*start.y()+2*u*t*y+t*t*end.y()));
                            }
                        }else if(g.get("route").equals("ortho")){
                            if(g.get("from").isEmpty())start=side(a,dx>=0?"E":"W",start);
                            if(g.get("to").isEmpty())end=side(b,dx>=0?"W":"E",end);
                            path.set(0,start);
                            path.add(new Pt(x,start.y()));path.add(new Pt(x,end.y()));
                        }else if(!g.get("bend").isEmpty()){
                            var waypoints=g.bends();
                            if(g.get("from").isEmpty())path.set(0,border(a,x-a.x(),y-anchorY(a)));
                            if(g.get("to").isEmpty())end=border(b,waypoints.getLast().x()-b.x(),waypoints.getLast().y()-anchorY(b));
                            for(var p:waypoints)path.add(new Pt(p.x(),p.y()));
                        }
                        path.add(end);
                        edge(path,n.label(),null,n,n.dashed(model));
                        int i=edges.size()-1;
                        if(g.get("route").equals("avoid")){
                            if(router==null)router=new Routing(boxes);
                            edges.set(i,router.route(edges.get(i)));
                        }else if(path.size()>2){
                            var e=edges.get(i);
                            var mid=g.get("route").equals("ortho")?new Pt(x,(start.y()+end.y())/2):path.get(path.size()/2);
                            edges.set(i,new Edge(e.path(),e.label(),new Pt(mid.x(),mid.y()-15),e.slot(),n,e.dashed(),e.key()));
                        }
                    }else if(n.arrow(model).equals("->") && Math.abs(dx)>a.w()/2 && Math.abs(dy)>b.h()/2){
                        start=border(a,dx,0);
                        end=border(b,0,-dy);
                        edge(List.of(start,new Pt(b.x(),start.y()),end),n.label(),null,n,n.dashed(model));
                    }else edge(List.of(start,end),n.label(),null,n,n.dashed(model));
                }
            }
        }
    }
    private Pt side(Box b,String side,Pt fallback){
        return switch(side){
            case "N"->border(b,0,-1);case "S"->border(b,0,1);
            case "W"->border(b,-1,0);case "E"->border(b,1,0);
            default->fallback;
        };
    }
    public static double[] kubeOutline(){
        return new double[]{50,1,89,20,99,62,72,97,28,97,1,62,11,20};
    }
    private double anchorY(Box b){
        return b.stencil().glyph==Stencil.Glyph.KUBE?b.top()+Math.min(b.w(),b.h())*.34:b.y();
    }
    private Pt border(Box b,double dx,double dy){
        if(b.stencil().glyph==Stencil.Glyph.KUBE){
            // Intersect a ray from the badge centre with each edge of its heptagon.
            double[] p=kubeOutline();
            double extent=Math.min(b.w(),b.h())*.0068;
            double length=Double.POSITIVE_INFINITY;
            for(int i=0;i<p.length;i+=2){
                int j=(i+2)%p.length;
                double x=p[i]-50,y=p[i+1]-50,ex=p[j]-p[i],ey=p[j+1]-p[i+1];
                double cross=dx*ey-dy*ex;
                if(cross>0)length=Math.min(length,(x*ey-y*ex)/cross);
            }
            if(!Double.isFinite(length))length=0;
            return new Pt(b.x()+extent*length*dx,anchorY(b)+extent*length*dy);
        }
        double x=Math.abs(dx)*2/b.w(),y=Math.abs(dy)*2/b.h();
        double scale=switch(b.stencil().glyph){
            case EVENT,OVAL,DOUBLE_OVAL,DASH_OVAL,RING,DOT,BULLSEYE -> Math.hypot(x,y);
            case RHOMBUS,GATEWAY -> x+y;
            default -> Math.max(x,y);
        };
        return scale==0?new Pt(b.x(),b.y()):new Pt(b.x()+dx/scale,b.y()+dy/scale);
    }
}
