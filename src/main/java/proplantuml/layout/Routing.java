package proplantuml.layout;

import java.util.ArrayList;
import java.util.List;
import java.awt.geom.Rectangle2D;
import proplantuml.layout.Scene.*;

/** Bounded detours around manually displaced Activity nodes. Never changes edge endpoints. */
final class Routing {
    private final List<Rectangle2D> obstacles=new ArrayList<>();
    private int budget=2_000_000;

    Routing(List<Box> boxes) {
        for(Box b:boxes)if(!b.frame() && b.w()>12 && b.h()>12)
            obstacles.add(new Rectangle2D.Double(b.left()+1,b.top()+1,b.w()-2,b.h()-2));
    }

    private boolean clear(List<Pt> path) {
        for(int i=1;i<path.size();i++) {
            Pt a=path.get(i-1),b=path.get(i);
            for(Rectangle2D r:obstacles) {
                if(--budget<0 || r.intersectsLine(a.x(),a.y(),b.x(),b.y()))return false;
            }
        }
        return true;
    }

    private static Pt port(Pt a,Pt next){
        double dx=next.x()-a.x(),dy=next.y()-a.y();
        if(Math.abs(dx)>Math.abs(dy))return new Pt(a.x()+Math.signum(dx)*14,a.y());
        return new Pt(a.x(),a.y()+Math.signum(dy)*14);
    }

    Edge route(Edge edge) {
        var path=edge.path();
        if(budget<=0 || clear(path))return edge;
        Pt a=path.getFirst(),b=path.getLast();
        Pt start=port(a,path.get(1)),end=port(b,path.get(path.size()-2));
        for(int attempt=0;attempt<24 && budget>0;attempt++) {
            double gap=18+(attempt/4)*56;
            double x=attempt%4==0?Math.min(start.x(),end.x())-gap:Math.max(start.x(),end.x())+gap;
            double y=attempt%4==2?Math.min(start.y(),end.y())-gap:Math.max(start.y(),end.y())+gap;
            Pt c=attempt%4<2?new Pt(x,start.y()):new Pt(start.x(),y);
            Pt d=attempt%4<2?new Pt(x,end.y()):new Pt(end.x(),y);
            var candidate=List.of(a,start,c,d,end,b);
            if(clear(candidate)){
                Pt caption=new Pt((start.x()+c.x())/2,(start.y()+c.y())/2);
                return new Edge(candidate,edge.label(),caption,edge.slot(),edge.relation(),edge.dashed(),edge.key());
            }
        }
        return edge;
    }
}
