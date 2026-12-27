package proplantuml.layout;

import proplantuml.activity.Model;
import proplantuml.activity.Model.*;
import proplantuml.activity.Changes;
import proplantuml.activity.Appearance.Key;
import proplantuml.activity.Appearance.Part;
import proplantuml.activity.Changes.Slot;
import proplantuml.layout.Scene.*;
import java.util.*;
import java.awt.geom.*;

import static proplantuml.activity.Model.Kind.*;

import static proplantuml.layout.Layout.width;

final class ActivityLayout {
    private final Layout layout;
    private final Model model;
    private final Changes changes;
    private final List<Box> boxes;
    private final List<Edge> edges;
    private final List<Rectangle2D> fixed;
    private final List<Band> bands;
    private final Map<Integer,Band> placements=new HashMap<>();
    private final Map<Integer,Size> sizes=new HashMap<>();
    private record Size(double w,double h,double span,List<String> lines) {}
    private record Tail(Pt p,String label,Double via) {}
    private record Run(Tail tail,double bottom) {}

    private static final int GAP=52;

    ActivityLayout(Layout layout){
        this.layout=layout;
        model=layout.model;boxes=layout.boxes;edges=layout.edges;fixed=layout.fixed;bands=layout.bands;
        changes=new Changes(model);
    }

    void build(){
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

    private double measure(List<Node> list) {
        double span=144;
        for(Node n:list) {
            List<String> lines=Layout.wrap(n.label(),n.group()?162:218);
            double text=lines.stream().mapToDouble(Layout::width).max().orElse(0);
            double w=Math.max(164,text+40),h=lines.size()*19+30;
            if(n.activityResource()!=null) w+=30;
            if(n.kind()==START || n.kind()==STOP) w=h=24;
            if(n.kind()==IF || n.kind()==WHILE){ w=Math.max(212,text*1.65+60);h=66+32*(lines.size()-1); }
            if(n.kind()==FORK){w=160;h=8;}
            double scale=layout.scale(n);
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
            Box box=new Box(n,style,pin==null?layout.freeX(x,top+size.h/2,size.w,size.h):pin.x(),pin==null?top+size.h/2:pin.y(),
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
                        layout.edge(List.of(last,new Pt(lx,y),new Pt(outer,y),new Pt(outer,box.y()),
                                new Pt(box.left(),box.y())),left.tail.label,endSlot(n,false),null,false);
                    }
                    bottom=Math.max(branchY,left.bottom+34)+30;
                    double bypass=x+size.span/2+12;
                    layout.edge(List.of(new Pt(box.left()+box.w(),box.y()),new Pt(bypass,box.y()),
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
        layout.edge(path,t.label,endSlot(n,right),null,false);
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
        layout.edge(path,from.label,slot,null,false);
    }

}
