package proplantuml.layout;

import proplantuml.layout.Scene.*;

/** Shares the same hit regions across pointer interactions. */
public final class HitTesting {
    private HitTesting(){}

    public static Layer at(Scene scene,double x,double y,double zoom,boolean boxes,boolean edges){
        if(scene==null)return null;
        for(Layer layer:scene.layers().reversed()){
            Box b=layer.box();
            if(b!=null){
                if(!boxes || b.auxiliary() || !b.rect().contains(x,y))continue;
                if(b.style()==Style.DECISION && Math.abs(x-b.x())/b.w()+Math.abs(y-b.y())/b.h()>.51)continue;
                if(b.frame() && x>b.left()+8 && x<b.left()+b.w()-8 && y>b.top()+(b.style()==Style.FRAGMENT||b.style()==Style.OPERAND?28:b.h()*.16) && y<b.bottom()-8)continue;
                return layer;
            }
            if(!edges)continue;
            Edge e=layer.edge();
            double scale=layer.style().scale();
            if(!e.label().isEmpty() && Math.abs(x-e.caption().x())<Layout.width(e.label())*scale/2+8
                    && Math.abs(y-e.caption().y())<12*scale)return layer;
            if(e.distance(x,y)<Math.max(layer.style().width()/2.0,8/zoom))return layer;
        }
        return null;
    }
}
