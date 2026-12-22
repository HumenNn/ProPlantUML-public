package proplantuml.layout;

import java.util.List;
import java.util.HashMap;
import java.util.ArrayList;
import proplantuml.core.Source;
import proplantuml.activity.Parser;
import proplantuml.activity.Stencil;
import java.awt.geom.*;
import proplantuml.activity.Model;
import proplantuml.activity.Changes;
import proplantuml.activity.Appearance;
import proplantuml.activity.Appearance.*;
import proplantuml.activity.Model.Node;
import proplantuml.activity.Changes.Slot;

public record Scene(Model model,List<Box> boxes,List<Edge> edges,Rectangle2D bounds,boolean overlap,List<Band> bands,List<Layer> layers) {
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
    public Changes.Plan reorder(Key key,Order order){
        var items=new ArrayList<>(selectable());
        Layer current=items.stream().filter(l->l.key().equals(key)).findFirst().orElseThrow();
        int i=items.indexOf(current);
        items.remove(i);
        int index=switch(order){
            case BACK->0;case LOWER->Math.max(0,i-1);case RAISE->Math.min(items.size(),i+1);case FRONT->items.size();
        };
        var edits=new HashMap<Key,Appearance>();
        if(index!=i){
            int low=index==0?items.getFirst().level()-2048:items.get(index-1).level();
            int high=index==items.size()?items.getLast().level()+2048:items.get(index).level();
            int middle=(int)(((long)low+high)/2);
            if(low<middle && middle<high && Math.abs((long)middle)<=1_000_000_000)
                edits.put(key,current.style().level(middle));
            else{
                items.add(index,current);
                int rank=0;
                for(var layer:items)edits.put(layer.key(),layer.style().level(rank+=1024));
            }
        }
        return new Changes(model).decorate(edits,key.row());
    }

    /** Optional Component export: give other renderers relative hints without changing the open document. */
    public String directionalSource(){
        if(model.profile()!=Model.Profile.COMPONENT)throw new IllegalArgumentException("Только для Component");
        var byId=new HashMap<String,Box>();
        for(Box box:boxes)byId.put(box.node().a(),box);
        var source=model.source();
        var edits=new ArrayList<Source.Edit>();
        for(Node n:model.roots()){
            if(!n.relation() || n.a().equals(n.b()) || !List.of("-->","->","..>").contains(n.arrow(model)))continue;
            var from=byId.get(n.a());
            var to=byId.get(n.b());
            double dx=to.x()-from.x(),dy=to.y()-from.y();
            String side=Math.abs(dx)>Math.abs(dy)?(dx>0?"right":"left"):(dy>0?"down":"up");
            var line=model.line(n.line());
            String code=line.code();
            int start=n.a().length();
            while(Character.isWhitespace(code.charAt(start)))start++;
            int end=code.indexOf('>',start)+1;
            String arrow=n.dashed(model)?"."+side+".>":"-"+side+"->";
            edits.add(source.replace(line.codeStart()+start,line.codeStart()+end,arrow));
        }
        String text=source.apply(source.revision(),edits);
        var check=Parser.parse(new Source(source.revision(),text));
        if(!check.roots().equals(model.roots()))throw new IllegalArgumentException("Изменились связи");
        return text;
    }

    public record Band(String name,double left,double width) {}
    public enum Style { ACTION, DECISION, START, STOP, JOIN, BAR, HEAD, COMPONENT, LANE, FRAGMENT, OPERAND }
    public record Box(Node node,Style style,double x,double y,double w,double h,List<String> lines) {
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
        public boolean auxiliary(){return style==Style.JOIN||style==Style.LANE;}
    }
    public record Pt(double x,double y) {}
    public record Edge(List<Pt> path,String label,Pt caption,Slot slot,Node relation,boolean dashed,Key key) {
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
