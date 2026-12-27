package proplantuml.layout;

import java.util.List;
import java.util.ArrayList;
import proplantuml.engine.Presentation;
import proplantuml.activity.Stencil;
import java.awt.geom.*;
import proplantuml.activity.Model;
import proplantuml.activity.Changes;
import proplantuml.activity.Appearance;
import proplantuml.activity.Appearance.*;
import proplantuml.activity.Model.Node;
import proplantuml.activity.Changes.Slot;

public record Scene(Model model,List<Box> boxes,List<Edge> edges,Rectangle2D bounds,boolean overlap,List<Band> bands,List<Layer> layers,
                    List<Association> associations) {
    public Scene {
        boxes=List.copyOf(boxes);
        edges=List.copyOf(edges);
        bounds=(Rectangle2D)bounds.clone();
        bands=List.copyOf(bands);
        layers=List.copyOf(layers);
        associations=List.copyOf(associations);
    }

    @Override public Rectangle2D bounds(){return (Rectangle2D)bounds.clone();}

    public Scene(Model model,List<Box> boxes,List<Edge> edges,Rectangle2D bounds,boolean overlap,
                 List<Band> bands,List<Layer> layers){
        this(model,boxes,edges,bounds,overlap,bands,layers,List.of());
    }

    public record Association(Presentation.Link link,Node from,Node to,List<Pt> path) {}

    public Scene withPresentation(Presentation presentation){
        var byNode=new java.util.IdentityHashMap<Node,Box>();
        for(var box:boxes)if(!box.auxiliary())byNode.put(box.node(),box);
        var visible=new ArrayList<Association>();
        for(var link:presentation.links()){
            var from=presentation.endpoint(model,link.from());
            var to=presentation.endpoint(model,link.to());
            Box a=byNode.get(from), b=byNode.get(to);
            if(a==null || b==null)continue;
            double direction=b.x()>=a.x()?1:-1;
            var first=new Pt(a.x()+direction*a.w()/2,a.y());
            var last=new Pt(b.x()-direction*b.w()/2,b.y());
            if(Math.abs(b.x()-a.x())<(a.w()+b.w())/2){
                direction=b.y()>=a.y()?1:-1;
                first=new Pt(a.x(),a.y()+direction*a.h()/2);
                last=new Pt(b.x(),b.y()-direction*b.h()/2);
            }
            visible.add(new Association(link,from,to,List.of(first,last)));
        }
        return new Scene(model,boxes,edges,bounds,overlap,bands,layers,List.copyOf(visible));
    }
    public record Layer(Key key,Box box,Edge edge,Appearance style,int level){
        public Node node(){return box!=null?box.node():edge.relation();}
        public String title(){
            if(edge!=null){
                String ends=node()==null?"Переход · "+(key.row()+1):node().a()+" → "+node().b();
                return edge.label().isEmpty()?ends:ends+" · "+edge.label();
            }
            if(!node().label().isBlank())return node().label().split("\\\\n",2)[0];
            return switch(node().kind()){case START->"Начало";case STOP->"Конец";default->"Ветвление";};
        }
    }
    static List<Layer> stack(Model model,List<Box> boxes,List<Edge> edges){
        List<Layer> result=new ArrayList<>();
        for(Box b:boxes){
            Key key=new Key(b.node().line(),Part.SHAPE);
            Appearance style=model.line(key.row()).style(key.part());
            int base=b.style()==Style.LANE?-60000:b.frame()?-30000:30000;
            result.add(new Layer(key,b,null,style,style.z()==null?(base+key.row())*1024:style.z()));
        }
        for(Edge e:edges){
            Key key=e.key();
            Appearance style=model.line(key.row()).style(key.part());
            int base=key.row()*1024+(key.part()==Part.OTHER?512:0);
            result.add(new Layer(key,null,e,style,style.z()==null?base:style.z()));
        }
        result.sort(java.util.Comparator.comparingInt(Layer::level));
        return List.copyOf(result);
    }
    public List<Layer> selectable(){
        var seen=new java.util.HashSet<Key>();
        return layers.stream().filter(l->(l.box()==null || !l.box().auxiliary()) && seen.add(l.key())).toList();
    }
    public enum Order { BACK, LOWER, RAISE, FRONT }
    public Changes.Plan reorder(Key key,Order order){return SceneChanges.reorder(this,key,order);}
    public String directionalSource(){return SceneChanges.directionalSource(this);}

    public record Band(String name,double left,double width) {}
    public enum Style { ACTION, DECISION, START, STOP, JOIN, BAR, HEAD, COMPONENT, LANE, FRAGMENT, OPERAND }
    public record Box(Node node,Style style,double x,double y,double w,double h,List<String> lines) {
        public Box {lines=List.copyOf(lines);}
        public Stencil stencil(){return Stencil.of(node.b());}
        public boolean overlay(){return frame() || style==Style.COMPONENT && switch(stencil().glyph){
            case SMALL_BOX,THIN,LOLLIPOP,PLUG,SOCKET,CELLS,X_MARK -> true;
            default -> false;
        };}
        public boolean frame(){return style==Style.FRAGMENT||style==Style.OPERAND||style==Style.COMPONENT && stencil().frame();}
        public double left(){return x-w/2;}
        public double top(){return y-h/2;}
        public double bottom(){return y+h/2;}
        public Rectangle2D rect(){return new Rectangle2D.Double(left(),top(),w,h);}
        public boolean auxiliary(){return style==Style.JOIN||style==Style.LANE||node.implicitParticipant();}
    }
    public record Pt(double x,double y) {}
    public record Edge(List<Pt> path,String label,Pt caption,Slot slot,Node relation,boolean dashed,Key key) {
        public Edge {path=List.copyOf(path);}
        public Pt handle() {
            int best=1;
            double length=-1;
            for(int i=1;i<path.size();i++) {
                Pt a=path.get(i-1),b=path.get(i);
                double l=Math.hypot(a.x-b.x,a.y-b.y);
                if(l>length) {length=l;best=i;}
            }
            Pt a=path.get(best-1),b=path.get(best);
            return new Pt((a.x+b.x)/2,(a.y+b.y)/2);
        }
        public double distance(double x,double y) {
            double d=Double.MAX_VALUE;
            for(int i=1;i<path.size();i++) {
                Pt a=path.get(i-1),b=path.get(i);
                d=Math.min(d,Line2D.ptSegDist(a.x,a.y,b.x,b.y,x,y));
            }
            return d;
        }
    }
}
