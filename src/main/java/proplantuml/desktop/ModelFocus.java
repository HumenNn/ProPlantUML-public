package proplantuml.desktop;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import proplantuml.activity.Model.Kind;
import proplantuml.activity.Model.Profile;
import proplantuml.layout.Scene;
import proplantuml.layout.Scene.Box;
import proplantuml.layout.Scene.Pt;
import proplantuml.layout.Scene.Style;

/** Chooses a group and a camera position without changing the model or the scale. */
final class ModelFocus {
    private static final double NEARBY_GAP=140;

    private ModelFocus(){}

    static Pt target(Scene scene,Rectangle2D viewport){
        var figures=scene.boxes().stream().filter(box->!box.auxiliary() && !box.frame()).toList();
        if(figures.isEmpty())figures=scene.boxes().stream().filter(box->!box.auxiliary()).toList();
        if(figures.isEmpty())return scene.edges().isEmpty()?null:scene.edges().getFirst().handle();

        int[] parents=new int[figures.size()];
        var endpoints=new HashMap<Endpoint,Integer>();
        var byPosition=new ArrayList<Integer>(figures.size());
        Integer firstActivity=null;
        for(int i=0;i<figures.size();i++){
            parents[i]=i;
            byPosition.add(i);
            Box box=figures.get(i);
            if(box.node().endpoint())endpoints.put(new Endpoint(box.node().kind(),box.node().a()),i);
            if(scene.model().profile()==Profile.ACTIVITY && box.style()!=Style.COMPONENT){
                // The editor has one Activity flow, with its own implicit connections.
                if(firstActivity==null)firstActivity=i;
                else join(parents,firstActivity,i);
            }
        }
        for(var edge:scene.edges()){
            var relation=edge.relation();
            if(relation==null)continue;
            Kind kind=relation.kind()==Kind.MESSAGE?Kind.PARTICIPANT:Kind.COMPONENT;
            Integer from=endpoints.get(new Endpoint(kind,relation.a()));
            Integer to=endpoints.get(new Endpoint(kind,relation.b()));
            if(from!=null && to!=null)join(parents,from,to);
        }
        joinNeighbors(figures,byPosition,parents,scene.bounds().getWidth()>=scene.bounds().getHeight());

        Map<Integer,List<Box>> groups=new LinkedHashMap<>();
        for(int i=0;i<figures.size();i++){
            groups.computeIfAbsent(root(parents,i),key->new ArrayList<>()).add(figures.get(i));
        }
        var largest=groups.values().stream().max(Comparator.<List<Box>>comparingInt(List::size)
                .thenComparingDouble(group->-distanceToGroup(group,viewport))).orElseThrow();
        return frameGroup(largest,viewport.getWidth(),viewport.getHeight());
    }

    private record Endpoint(Kind kind,String id){}

    private static int root(int[] parents,int node){
        while(node!=parents[node]){
            parents[node]=parents[parents[node]];
            node=parents[node];
        }
        return node;
    }

    private static void join(int[] parents,int first,int second){
        int a=root(parents,first),b=root(parents,second);
        parents[Math.max(a,b)]=Math.min(a,b);
    }

    private static void joinNeighbors(List<Box> boxes,List<Integer> order,int[] parents,boolean horizontal){
        order.sort(Comparator.comparingDouble(i->horizontal?boxes.get(i).left():boxes.get(i).top()));
        for(int i=0;i<order.size();i++){
            Box a=boxes.get(order.get(i));
            for(int j=i+1;j<order.size();j++){
                Box b=boxes.get(order.get(j));
                double along=horizontal?b.left()-a.left()-a.w():b.top()-a.bottom();
                if(along>NEARBY_GAP)break;
                double across=horizontal?intervalGap(a.top(),a.bottom(),b.top(),b.bottom()):
                        intervalGap(a.left(),a.left()+a.w(),b.left(),b.left()+b.w());
                if(Math.hypot(Math.max(0,along),across)<=NEARBY_GAP)join(parents,order.get(i),order.get(j));
            }
        }
    }

    private static double intervalGap(double aStart,double aEnd,double bStart,double bEnd){
        return Math.max(0,Math.max(aStart-bEnd,bStart-aEnd));
    }

    private static double distanceToGroup(List<Box> group,Rectangle2D viewport){
        return group.stream().mapToDouble(box->Point2D.distanceSq(box.x(),box.y(),
                viewport.getCenterX(),viewport.getCenterY())).min().orElseThrow();
    }

    private static Pt frameGroup(List<Box> group,double width,double height){
        var all=new Window();
        for(Box box:group)all.include(box.x(),focusY(box));
        double columnWidth=width*.42,rowHeight=height*.42;
        if(all.maxX-all.minX<=2*columnWidth && all.maxY-all.minY<=2*rowHeight)return all.center();

        // Each figure belongs to four overlapping windows, all smaller than the viewport.
        // This keeps a widely spread connected group from returning to a gap between its figures.
        var windows=new LinkedHashMap<Cell,Window>();
        for(Box box:group){
            double y=focusY(box);
            long column=(long)Math.floor(box.x()/columnWidth),row=(long)Math.floor(y/rowHeight);
            for(long xCell=column-1;xCell<=column;xCell++)
                for(long yCell=row-1;yCell<=row;yCell++)
                    windows.computeIfAbsent(new Cell(xCell,yCell),key->new Window()).include(box.x(),y);
        }
        Pt middle=all.center();
        var best=windows.values().stream().max(Comparator.<Window>comparingInt(window->window.count)
                .thenComparingDouble(window->-window.distanceTo(middle))).orElseThrow();
        return best.center();
    }

    private static double focusY(Box box){return box.frame()?box.top():box.y();}

    private record Cell(long column,long row){}

    private static final class Window {
        int count;
        double minX=Double.POSITIVE_INFINITY,maxX=Double.NEGATIVE_INFINITY;
        double minY=Double.POSITIVE_INFINITY,maxY=Double.NEGATIVE_INFINITY;

        void include(double x,double y){
            count++;
            minX=Math.min(minX,x);
            maxX=Math.max(maxX,x);
            minY=Math.min(minY,y);
            maxY=Math.max(maxY,y);
        }

        Pt center(){return new Pt((minX+maxX)/2,(minY+maxY)/2);}

        double distanceTo(Pt point){
            Pt center=center();
            return Point2D.distanceSq(center.x(),center.y(),point.x(),point.y());
        }
    }
}
