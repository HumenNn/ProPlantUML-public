package proplantuml.layout;

import java.util.*;
import proplantuml.activity.Model;
import proplantuml.activity.Model.Node;
import proplantuml.layout.Scene.*;
import static proplantuml.activity.Model.Kind.*;
import static proplantuml.layout.Layout.width;

final class SequenceLayout {
    private final Layout layout;
    private final Model model;
    private final List<Box> boxes;

    SequenceLayout(Layout layout){
        this.layout=layout;
        model=layout.model;boxes=layout.boxes;
    }

    void build() {
        List<Node> people=model.roots().stream().filter(Node::endpoint).toList();
        var xById=new HashMap<String,Double>();
        double step=228;
        for(Node n:model.roots())step=Math.max(step,width(n.label())*layout.scale(n)+66);
        double headScale=people.stream().mapToDouble(layout::scale).max().orElse(1);
        double headBottom=85+Math.max(0,headScale-1)*36;
        double x=step/2,y=headBottom+55;
        for(Node n:people) {
            xById.put(n.a(),x);
            double w=Math.max(172,width(n.label())*layout.scale(n)+34);
            boolean actor=Set.of("actor","boundary","entity","control").contains(n.b());
            boxes.add(new Box(n,Style.HEAD,x,headBottom/2+(actor?0:12),actor?Math.max(82,width(n.label())*layout.scale(n)+14):w,actor?headBottom+1:headBottom-23,List.of(n.label())));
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
            if(n.kind()==MESSAGE&&n.a().equals(n.b()))right=Math.max(right,xById.get(n.a())+Math.max(86,width(n.label())*layout.scale(n)+32)+22);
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
                double far=from+Math.max(86,width(n.label())*layout.scale(n)+32);
                layout.edge(List.of(new Pt(from,y),new Pt(far,y),new Pt(far,y+30),new Pt(to,y+30)),
                        n.label(),null,n,n.dashed(model));
                y+=30;
            } else layout.edge(List.of(new Pt(from,y),new Pt(to,y)),n.label(),null,n,n.dashed(model));
            y+=Math.max(68,layout.scale(n)*26+20);
        }
        for(Node n:people)boxes.add(new Box(n,Style.LANE,xById.get(n.a()),(y+headBottom)/2,1,y-headBottom,List.of()));
    }

}
