package proplantuml.layout;

import proplantuml.activity.Model;
import proplantuml.activity.Model.*;
import proplantuml.activity.Appearance.*;
import proplantuml.activity.Changes.Slot;
import proplantuml.layout.Scene.*;
import java.util.*;
import java.awt.geom.*;
import java.awt.Font;
import java.awt.font.FontRenderContext;

import static proplantuml.activity.Model.Kind.*;

/** Builds one scene from the selected profile and its optional component drawings. */
public final class Layout {
    public static final Font FONT=new Font("SansSerif",Font.PLAIN,14);
    private static final FontRenderContext FRC=new FontRenderContext(null,true,true);
    public static double width(String s){return FONT.getStringBounds(s,FRC).getWidth();}
    final List<Box> boxes=new ArrayList<>();
    final List<Edge> edges=new ArrayList<>();
    final List<Rectangle2D> fixed=new ArrayList<>();
    final List<Band> bands=new ArrayList<>();

    final Model model;
    private Layout(Model model){this.model=model;}
    public static Scene create(Model model){return new Layout(model).build();}
    public static Box shapeBox(Node node,double x,double y){return ComponentLayout.shapeBox(node,x,y);}
    public static double[] kubeOutline(){return ComponentLayout.kubeOutline();}

    private Scene build(){
        switch(model.profile()){
            case ACTIVITY -> new ActivityLayout(this).build();
            case SEQUENCE -> new SequenceLayout(this).build();
            case COMPONENT -> {}
        }
        if(!model.graph().isEmpty())new ComponentLayout(this).build();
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

    static List<String> wrap(String s,double max) {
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

    // Prefer a small horizontal displacement within the same rank.
    double freeX(double x,double y,double w,double h) {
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

    void edge(List<Pt> path,String label,Slot slot,Node relation,boolean dashed) {
        Key key;
        if(relation!=null)key=new Key(relation.line(),Part.SHAPE);
        else{
            int row=slot.row();
            while(model.line(row).comment())row++;
            key=new Key(row,slot.openElse()?Part.OTHER:Part.FLOW);
        }
        edge(path,label,slot,relation,dashed,key);
    }
    void edge(List<Pt> path,String label,Slot slot,Node relation,boolean dashed,Key key){
        Pt a=path.getFirst(),b=path.get(1);
        if(path.size()>2 && a.x()==b.x() && relation==null){a=b;b=path.get(2);}
        double rise=relation==null?0:Math.max(13,scale(relation)*9+4);
        Pt caption=new Pt((a.x()+b.x())/2,(a.y()+b.y())/2-rise);
        edges.add(new Edge(List.copyOf(path),label,caption,slot,relation,dashed,key));
    }

    double scale(Node node){return model.line(node.line()).style(Part.SHAPE).scale();}
}
