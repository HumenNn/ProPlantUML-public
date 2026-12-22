package proplantuml.layout;

import java.util.*;
import java.awt.geom.Line2D;
import proplantuml.layout.Scene.*;

/** Local bounded optimization. Never trade a crossing for a new obstacle. */
final class Crossings {
    private int budget=1_000_000;
    private final List<Box> boxes;
    private final List<Edge> edges;
    Crossings(List<Box> boxes,List<Edge> edges){this.boxes=boxes;this.edges=edges;}
    private int score(List<Pt> path,Edge self){
        int score=0;
        for(int i=1;i<path.size();i++){
            Pt a=path.get(i-1),b=path.get(i);
            for(var box:boxes){
                if(--budget<=0)return Integer.MAX_VALUE;
                if(box.overlay()||box.auxiliary())continue;
                if(box.node().a().equals(self.relation().a())||box.node().a().equals(self.relation().b()))continue;
                if(box.rect().intersectsLine(a.x(),a.y(),b.x(),b.y()))return Integer.MAX_VALUE;
            }
            for(Edge other:edges){
                if(--budget<=0)return Integer.MAX_VALUE;
                if(other==self)continue;
                for(int j=1;j<other.path().size();j++){
                    if(--budget<=0)return Integer.MAX_VALUE;
                    Pt c=other.path().get(j-1),d=other.path().get(j);
                    if(!a.equals(c)&&!a.equals(d)&&!b.equals(c)&&!b.equals(d)&&
                        Line2D.linesIntersect(a.x(),a.y(),b.x(),b.y(),c.x(),c.y(),d.x(),d.y()))score++;
                }
            }
        }
        return score;
    }
    Edge improve(Edge edge){
        if(budget<=0)return edge;
        int best=score(edge.path(),edge);
        if(best==0||best==Integer.MAX_VALUE)return edge;
        var a=edge.path().getFirst();var b=edge.path().getLast();
        Edge result=edge;
        for(int k=0;k<16&&best>0&&budget>0;k++){
            double gap=36+64*(k/4);
            double x=k%4==0?Math.min(a.x(),b.x())-gap:Math.max(a.x(),b.x())+gap;
            double y=k%4==2?Math.min(a.y(),b.y())-gap:Math.max(a.y(),b.y())+gap;
            Pt c=k%4<2?new Pt(x,a.y()):new Pt(a.x(),y);
            Pt d=k%4<2?new Pt(x,b.y()):new Pt(b.x(),y);
            if(c.equals(d))continue;
            var path=List.of(a,c,d,b);
            boolean cuts=false;
            for(var box:boxes)if(box.node().a().equals(edge.relation().a())||box.node().a().equals(edge.relation().b())){
                var r=box.rect();r.setRect(r.getX()+2,r.getY()+2,r.getWidth()-4,r.getHeight()-4);
                for(int i=1;i<4;i++){
                    var p=path.get(i-1);var q=path.get(i);
                    if(r.intersectsLine(p.x(),p.y(),q.x(),q.y()))cuts=true;
                }
            }
            if(cuts)continue;
            int candidate=score(path,edge);
            if(candidate<best){
                best=candidate;
                result=new Edge(path,edge.label(),new Pt((c.x()+d.x())/2,(c.y()+d.y())/2-14),edge.slot(),edge.relation(),edge.dashed(),edge.key());
            }
        }
        return result;
    }
}
