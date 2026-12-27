package proplantuml.layout;

import java.util.*;
import java.awt.geom.Rectangle2D;
import proplantuml.activity.Model;
import proplantuml.activity.Model.*;
import proplantuml.activity.Parser;
import proplantuml.activity.Stencil;
import proplantuml.layout.Scene.*;

final class ComponentLayout {
    private final Layout layout;
    private final Model model;
    private final List<Box> boxes;
    private final List<Edge> edges;
    private final List<Rectangle2D> fixed;

    ComponentLayout(Layout layout){
        this.layout=layout;
        model=layout.model;boxes=layout.boxes;edges=layout.edges;fixed=layout.fixed;
    }

    static Box shapeBox(Node n,double x,double y){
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
        var rows=Layout.wrap(n.label(),s.symbolic()?168:textWidth);
        if(s.symbolic() && n.label().equals(s.title))
            rows=List.of();
        if(rows.size()>1 && !s.symbolic())h+=19*(rows.size()-1);
        return new Box(n,Style.COMPONENT,x,y,w,h,rows);
    }
    private Box scaledBox(Node n,double x,double y){
        Box b=shapeBox(n,x,y);
        double scale=Math.max(1,layout.scale(n));
        var g=model.line(n.line()).geom();
        if(b.stencil().symbolic())scale=1;
        double w=g.number("w")==0?b.w()*scale:g.number("w");
        double h=g.number("h")==0?b.h()*scale:g.number("h");
        if(g.number("turn")%2==1)return new Box(n,b.style(),x,y,h,w,b.lines());
        return new Box(n,b.style(),x,y,w,h,b.lines());
    }
    void build() {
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
                    }else box=scaledBox(n,layout.freeX(p.x(),p.y(),box.w(),box.h()),p.y());
                }
                boxes.add(box);byId.put(n.a(),box);count++;
            } else {
                Box a=byId.get(n.a()),b=byId.get(n.b());
                if(a==b) {
                    layout.edge(List.of(new Pt(a.x(),a.top()),new Pt(a.x(),a.top()-50),new Pt(a.x()+150,a.top()-50),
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
                        layout.edge(path,n.label(),null,n,n.dashed(model));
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
                        layout.edge(List.of(start,new Pt(b.x(),start.y()),end),n.label(),null,n,n.dashed(model));
                    }else layout.edge(List.of(start,end),n.label(),null,n,n.dashed(model));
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
