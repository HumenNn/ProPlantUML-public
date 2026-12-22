package proplantuml.desktop;

import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.activity.Changes.Slot;
import proplantuml.layout.*;
import proplantuml.layout.Scene.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import static proplantuml.desktop.Painter.*;

final class Board extends JComponent {
    interface Actions {
        void select(Node n);
        void edit(Node n);
        void menu(Node n,Slot slot,int x,int y);
        void move(Node n,Slot slot);
        void relocate(Node n,Pin pin);
        void scaleChanged(double zoom);
        void note(String message);
        void insert(Changes.Plan plan);
    }
    final Actions actions;
    final CanvasOps ops=new CanvasOps(this);
    private Scene folded;
    private Scene visibleScene(){return folded==null?scene:folded;}
    void fold(){
        if(folded!=null){folded=null;viewChanged();return;}
        var group=ops.selected();
        if(group.size()<2)return;
        var hidden=new java.util.HashSet<>(ops.ids);
        hidden.remove(group.getFirst().node().a());
        var layers=scene.layers().stream().filter(l->{
            var n=l.node();
            return n==null||n.kind()!=Kind.COMPONENT&&n.kind()!=Kind.LINK||
                !hidden.contains(n.a())&&(!n.relation()||!hidden.contains(n.b()));
        }).toList();
        folded=new Scene(scene.model(),layers.stream().map(Layer::box).filter(java.util.Objects::nonNull).toList(),
            layers.stream().map(Layer::edge).filter(java.util.Objects::nonNull).toList(),scene.bounds(),scene.overlap(),scene.bands(),layers);
        ops.ids.clear();focusLayer(null);viewChanged();actions.note("Группа свёрнута до первой фигуры. Щёлкните на холсте, чтобы развернуть.");
    }
    private boolean marquee,resize;
    private Node connecting,bending;
    private int waypoint;
    private boolean replacePoint;
    private void startBend(Edge edge,Point p){
        var n=edge.relation();
        if(n.a().equals(n.b())){actions.note("Изгиб доступен между разными объектами");return;}
        var geom=ops.geo(n);
        var pins=geom.bends();double x=worldX(p.x),y=worldY(p.y);
        waypoint=0;replacePoint=false;
        if(geom.get("route").isEmpty()){
            double best=Double.MAX_VALUE;
            for(int i=1;i<edge.path().size();i++){
                var a=edge.path().get(i-1);var b=edge.path().get(i);
                double d=Line2D.ptSegDist(a.x(),a.y(),b.x(),b.y(),x,y);
                if(d<best){best=d;waypoint=Math.min(i-1,pins.size());}
            }
            for(int i=0;i<pins.size();i++)if(Math.hypot(pins.get(i).x()-x,pins.get(i).y()-y)*zoom<=9){
                waypoint=i;replacePoint=true;break;
            }
        }
        anchor=last=p;bending=n;
    }
    private Rectangle2D area(Point a,Point b){
        Rectangle2D r=new Rectangle2D.Double();r.setFrameFromDiagonal(worldX(a.x),worldY(a.y),worldX(b.x),worldY(b.y));return r;
    }
    private double miniScale(){return Math.min(154/scene.bounds().getWidth(),94/scene.bounds().getHeight());}
    private void mini(Graphics2D g){
        double k=miniScale();var bounds=scene.bounds();
        var copy=(Graphics2D)g.create();copy.translate(12,getHeight()-112);
        copy.setColor(theme.surface);copy.fillRect(0,0,162,102);copy.setColor(theme.border);copy.drawRect(0,0,162,102);
        copy.clipRect(1,1,160,100);copy.translate(4,4);copy.scale(k,k);copy.translate(-bounds.getX(),-bounds.getY());
        copy.setColor(theme.muted);for(Box b:scene.boxes())copy.fill(b.rect());
        copy.setColor(theme.accent);copy.setStroke(new BasicStroke((float)(2/k)));copy.draw(viewport());copy.dispose();
    }
    private final JButton returnToModel=new JButton("Вернуться к модели");
    private double zoom=1,ox,oy,startX,startY;
    private Point anchor,last;
    private Box dragging;
    private Node rowDrag;
    private Edge hover;
    boolean ready;private boolean pan,space,fit=true;
    Theme theme=Theme.LIGHT;
    Scene scene;
    Node selection;
    boolean reorder,styling;
    Appearance.Key selectedKey;
    Runnable selectionChanged=()->{};
    void focusLayer(Layer layer){
        selectedKey=layer==null?null:layer.key();
        selection=layer==null?null:layer.node();
        selectionChanged.run();repaint();
    }
    void selectRow(int row){
        Node n=scene.model().at(row).orElse(null);
        focusLayer(n==null?null:scene.layers().stream().filter(l->l.node()==n && (l.box()==null||!l.box().auxiliary())).findFirst().orElse(null));
    }
    Stencil placing;
    private Point ghost;
    private Placement.Target target;
    void begin(Stencil s){
        cancel();
        folded=null;
        if(!ready){actions.note("Сначала исправьте исходный текст");return;}
        requestFocusInWindow();placing=s;
        firePropertyChange("placing",null,s);
        actions.note(s.title+" · выберите место на схеме · Esc для отмены");
        updateReturnButton();
    }
    Pin at(Point p){return new Pin((int)Math.round(worldX(p.x)),(int)Math.round(worldY(p.y)));}
    void preview(Point p){
        if(!ready || placing==null)return;
        ghost=null;target=null;
        if(contains(p))try{
            target=Placement.target(scene,placing,at(p),selection,15/zoom);ghost=p;
            String detail=target.from()!=null?target.from().a()+" → "+target.to().a():
                    target.slot()!=null?target.slot().description():target.sequence()?"Вставить по порядку":
                    placing.wire()?"Отдельная линия · для связи нужны две фигуры":"Отпустите на холсте";
            actions.note(placing.title+" · "+detail);
        }catch(IllegalArgumentException ex){actions.note(ex.getMessage());}
        repaint();
    }
    void drop(Point p){
        if(placing==null)return;
        preview(p);
        if(!ready || ghost==null){cancel();return;}
        try{
            var plan=Placement.drop(scene,placing,at(p),target);
            if(!target.sequence() && target.slot()==null)fit=false;
            cancel();actions.insert(plan);
        }catch(IllegalArgumentException ex){cancel();actions.note(ex.getMessage());}
    }
    private void drawPreview(Graphics2D g){
        if(ghost==null||target==null||placing==null)return;
        g.setColor(theme.accent);g.setStroke(new BasicStroke((float)(2.5/zoom)));
        if(target.slot()!=null)for(var e:scene.edges())if(target.slot().equals(e.slot())){
            var p=e.path();for(int i=1;i<p.size();i++)g.draw(new Line2D.Double(p.get(i-1).x(),p.get(i-1).y(),p.get(i).x(),p.get(i).y()));
        }
        if(target.from()!=null){
            Box a=null,b=null;
            for(Box box:scene.boxes())if(!box.auxiliary()){
                if(box.node()==target.from())a=box;if(box.node()==target.to())b=box;
            }
            if(a!=null && b!=null){
                g.draw(a.rect());g.draw(b.rect());g.draw(new Line2D.Double(a.x(),a.y(),b.x(),b.y()));
            }
        }else{
            Pin p=at(ghost);
            Node node=new Node(Kind.COMPONENT,0,0,-1,placing.title,"",placing.key(),java.util.List.of(),java.util.List.of());
            Box box=Layout.shapeBox(node,p.x(),p.y());
            var overlay=(Graphics2D)g.create();
            overlay.setComposite(AlphaComposite.SrcOver.derive(.72f));
            new Symbols(new Painter.Canvas(overlay),theme,box.left(),box.top(),box.w(),box.h(),false,true).draw(placing,box.lines());
            overlay.dispose();
        }
    }
    String notice="Рассчитываем схему…";

    Board(Actions actions){
        this.actions=actions;
        setFocusable(true);
        returnToModel.setFont(Layout.FONT.deriveFont(Font.BOLD,13f));
        returnToModel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        returnToModel.setToolTipText("Переместить рабочую область к схеме");
        returnToModel.addActionListener(e->returnToModel());
        returnToModel.setVisible(false);
        add(returnToModel);
        applyTheme(theme);
        var mouse=new Gestures();
        addMouseListener(mouse);addMouseMotionListener(mouse);addMouseWheelListener(mouse);
        addComponentListener(new ComponentAdapter(){
            public void componentResized(ComponentEvent e){if(fit)fit();else viewChanged();}
        });
        addKeyListener(new KeyAdapter(){
            public void keyPressed(KeyEvent e){
                if(e.getKeyCode()==KeyEvent.VK_SPACE)space=true;
                if(e.getKeyCode()==KeyEvent.VK_ESCAPE){ops.ids.clear();cancel();}
            }
            public void keyReleased(KeyEvent e){if(e.getKeyCode()==KeyEvent.VK_SPACE)space=false;}
        });
        addFocusListener(new FocusAdapter(){
            public void focusLost(FocusEvent e){space=false;cancel();}
        });
    }

    void cancel(){
        if(placing!=null){
            var old=placing;placing=null;target=null;ghost=null;
            firePropertyChange("placing",old,null);actions.note("Готово");
        }
        connectorBox=null;marquee=resize=false;connecting=bending=null;dragging=null;anchor=null;last=null;rowDrag=null;pan=false;hover=null;
        viewChanged();
    }
    void pending(String text,boolean reset){
        cancel();ready=false;notice=text;
        if(reset){folded=null;ops.ids.clear();scene=null;fit=true;focusLayer(null);}
        viewChanged();
    }
    void publish(Scene next,int line) {
        cancel();folded=null;scene=next;ready=true;Layer retained=selectedKey!=null && selectedKey.row()==line?
                next.selectable().stream().filter(l->l.key().equals(selectedKey)).findFirst().orElse(null):null;
        if(retained==null)selectRow(line);else focusLayer(retained);
        ops.ids.retainAll(next.model().graph().stream().filter(Node::endpoint).map(Node::a).toList());
        if(fit)fit();else viewChanged();
    }
    void reveal(int row){
        folded=null;selectRow(row);
        for(var l:scene.selectable())if(l.key().row()==row){
            focusLayer(l);
            var p=l.box()==null?l.edge().handle():new Pt(l.box().x(),l.box().y());
            fit=false;centerView(p.x(),l.box()!=null&&l.box().style()==Style.FRAGMENT?l.box().top()+15:p.y());viewChanged();return;
        }
    }
    void fit(){
        fit=true;
        if(scene==null||getWidth()<=0||getHeight()<=0)return;
        var b=scene.bounds();
        zoom=Math.min(1.25,Math.max(.035,Math.min((getWidth()-16)/b.getWidth(),(getHeight()-16)/b.getHeight())));
        centerView(b.getCenterX(),b.getCenterY());
        actions.scaleChanged(zoom);viewChanged();
    }
    void zoom(double factor){zoom(factor,getWidth()/2,getHeight()/2);}
    private void zoom(double factor,int x,int y) {
        fit=false;
        double z=Math.min(4,Math.max(.035,zoom*factor));
        ox=x-(x-ox)*z/zoom;oy=y-(y-oy)*z/zoom;zoom=z;
        actions.scaleChanged(z);viewChanged();
    }
    void applyTheme(Theme palette){
        theme=palette;
        returnToModel.setBackground(theme.label);
        returnToModel.setForeground(theme.accent);
        returnToModel.setOpaque(true);
        returnToModel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(theme.accent,1,true),
                BorderFactory.createEmptyBorder(8,12,8,12)));
        revalidate();
        repaint();
    }

    @Override public void doLayout(){
        var size=returnToModel.getPreferredSize();
        returnToModel.setBounds(Math.max(0,getWidth()-size.width-16),
                Math.max(0,getHeight()-size.height-16),size.width,size.height);
        updateReturnButton();
    }

    private void viewChanged(){
        updateReturnButton();
        repaint();
    }

    private void updateReturnButton(){
        boolean hasModel=scene!=null && (!scene.boxes().isEmpty() || !scene.edges().isEmpty());
        returnToModel.setVisible(hasModel && placing==null && getWidth()>0 && getHeight()>0 && !modelInView());
    }

    private Rectangle2D viewport(){
        return new Rectangle2D.Double(worldX(0),worldY(0),getWidth()/zoom,getHeight()/zoom);
    }

    private boolean modelInView(){
        var area=viewport();
        for(Layer layer:visibleScene().layers()){
            Box box=layer.box();
            if(box!=null){
                var rect=box.rect();
                if(box.frame() && layer.style().fill().equals("-")){
                    // A transparent frame can surround the viewport while its outline is offscreen.
                    if(area.intersects(rect) && !rect.contains(area))return true;
                }else if(area.intersects(rect))return true;
                if(box.style()==Style.COMPONENT && box.stencil().symbolic() && !box.lines().isEmpty()){
                    var width=box.lines().stream().mapToDouble(Layout::width).max().orElse(0)*layer.style().scale();
                    var height=20*box.lines().size()*layer.style().scale();
                    if(area.intersects(box.x()-width/2,box.bottom(),width,height))return true;
                }
                continue;
            }
            Edge edge=layer.edge();
            var path=edge.path();
            for(int i=1;i<path.size();i++){
                Pt a=path.get(i-1),b=path.get(i);
                if(area.intersectsLine(a.x(),a.y(),b.x(),b.y()))return true;
            }
            if(!edge.label().isEmpty()){
                var scale=layer.style().scale();
                var width=Layout.width(edge.label())*scale+16;
                var height=20*scale;
                if(area.intersects(edge.caption().x()-width/2,edge.caption().y()-height/2,width,height))return true;
            }
        }
        double top=scene.bounds().getMinY()+8;
        for(Band band:scene.bands()){
            var rect=new Rectangle2D.Double(band.left(),top,band.width(),scene.bounds().getHeight()-20);
            if(area.intersects(rect) && !rect.contains(area) || area.intersects(band.left(),top,band.width(),35))return true;
        }
        return false;
    }

    private void centerView(double x,double y){
        ox=getWidth()/2.0-zoom*x;
        oy=getHeight()/2.0-zoom*y;
    }

    private void returnToModel(){
        if(scene==null || getWidth()<=0 || getHeight()<=0)return;
        Pt target=ModelFocus.target(visibleScene(),viewport());
        if(target==null)return;
        fit=false;
        centerView(target.x(),target.y());
        requestFocusInWindow();
        viewChanged();
    }

    private double worldX(int x){return (x-ox)/zoom;}
    private double worldY(int y){return (y-oy)/zoom;}
    private Layer hit(Point p,boolean boxes,boolean edges){
        if(scene==null)return null;
        double x=worldX(p.x),y=worldY(p.y);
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
    private Box hitBox(Point p){var l=hit(p,true,false);return l==null?null:l.box();}
    private Edge hitEdge(Point p){var l=hit(p,false,true);return l==null?null:l.edge();}
    private Box connectorBox;

    private Point connectorPoint(Box box){
        return new Point((int)Math.round(ox+(box.left()+box.w())*zoom),
                (int)Math.round(oy+box.y()*zoom));
    }

    private boolean overConnector(Point point){
        return connectorBox!=null&&connectorPoint(connectorBox).distance(point)<=8;
    }

    private void drawGap(Graphics2D g,Rectangle2D moving){
        double horizontal=Double.POSITIVE_INFINITY,vertical=Double.POSITIVE_INFINITY;
        Line2D xGap=null,yGap=null;
        for(Box box:scene.boxes()){
            if(box==dragging||ops.ids.contains(box.node().a())||box.auxiliary())continue;
            var other=box.rect();
            double top=Math.max(moving.getMinY(),other.getMinY());
            double bottom=Math.min(moving.getMaxY(),other.getMaxY());
            double left=Math.max(moving.getMinX(),other.getMinX());
            double right=Math.min(moving.getMaxX(),other.getMaxX());
            if(top<bottom&&left>right&&left-right<horizontal){
                horizontal=left-right;
                double y=(top+bottom)/2;
                xGap=new Line2D.Double(right,y,left,y);
            }
            if(left<right&&top>bottom&&top-bottom<vertical){
                vertical=top-bottom;
                double x=(left+right)/2;
                yGap=new Line2D.Double(x,bottom,x,top);
            }
        }
        for(var line:new Line2D[]{xGap,yGap}){
            if(line==null)continue;
            double gap=line.getP1().distance(line.getP2());
            if(gap*zoom<24||gap*zoom>600)continue;
            g.draw(line);
            var label=(Graphics2D)g.create();
            label.translate((line.getX1()+line.getX2())/2,(line.getY1()+line.getY2())/2);
            label.scale(1/zoom,1/zoom);
            label.setFont(Layout.FONT.deriveFont(12f));
            String value=Long.toString(Math.round(gap));
            int width=label.getFontMetrics().stringWidth(value)+10;
            label.setColor(theme.label);
            label.fillRoundRect(-width/2,-10,width,20,6,6);
            label.setColor(theme.accent);
            label.drawString(value,5-width/2,4);
            label.dispose();
        }
    }

    private class Gestures extends MouseAdapter {
        public void mouseWheelMoved(MouseWheelEvent e){
            if(e.isControlDown()||e.isMetaDown())zoom(Math.pow(1.12,-e.getPreciseWheelRotation()),e.getX(),e.getY());
            else {fit=false;if(e.isShiftDown())ox-=e.getPreciseWheelRotation()*29;else oy-=e.getPreciseWheelRotation()*29;viewChanged();}
        }
        public void mouseMoved(MouseEvent e){
            if(!ready)return;
            if(placing!=null){preview(e.getPoint());return;}
            if(overConnector(e.getPoint())){
                actions.note(Language.tr("Потяните маркер к другой фигуре для создания связи"));
                setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
                return;
            }
            var layer=hit(e.getPoint(),true,true);
            var b=layer==null?null:layer.box();
            connectorBox=b!=null&&b.node().endpoint()&&b.h()*zoom>=32?b:null;
            hover=layer==null?null:layer.edge();
            setCursor(Cursor.getPredefinedCursor(b!=null||hover!=null?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));
            repaint();
        }
        public void mouseExited(MouseEvent e){connectorBox=null;hover=null;ghost=null;repaint();}
        public void mousePressed(MouseEvent e){
            requestFocusInWindow();
            if(scene==null)return;
            if(folded!=null){fold();return;}
            if(placing!=null){if(SwingUtilities.isLeftMouseButton(e))drop(e.getPoint());else cancel();return;}
            var p=e.getPoint();
            var layer=hit(p,true,true);
            var b=layer==null?null:layer.box();
            Edge edge=layer==null?null:layer.edge();
            boolean right=e.isPopupTrigger()||SwingUtilities.isRightMouseButton(e);
            if(ops.map&&new Rectangle(12,getHeight()-112,162,102).contains(p)){
                fit=false;centerView(scene.bounds().getX()+(p.x-16)/miniScale(),scene.bounds().getY()+(p.y-getHeight()+108)/miniScale());viewChanged();return;
            }
            if(ready&&!right&&!space&&SwingUtilities.isLeftMouseButton(e)){
                if(overConnector(p)){
                    anchor=last=p;
                    connecting=connectorBox.node();
                    connectorBox=null;
                    return;
                }
                if(b==null&&edge==null&&e.isShiftDown()){anchor=last=p;marquee=true;return;}
                if(b!=null&&b.node().endpoint()&&e.isAltDown()){anchor=last=p;connecting=b.node();return;}
                if(edge!=null&&edge.relation()!=null&&edge.relation().kind()==Kind.LINK&&e.isAltDown()){
                    startBend(edge,p);return;
                }
                if(b==null&&edge==null)ops.ids.clear();
            }
            if(!right && (space||SwingUtilities.isMiddleMouseButton(e)||b==null&&edge==null)){
                anchor=p;startX=ox;startY=oy;pan=true;return;
            }
            if(!ready)return;
            Node n=b==null?(edge==null?null:edge.relation()):b.node();
            Slot slot=edge==null?null:edge.slot();
            boolean multi=e.isControlDown()||e.isMetaDown();
            if(n!=null&&n.kind()==Kind.COMPONENT){
                if(multi||!ops.ids.contains(n.a()))ops.pick(n,multi);
                if(!right&&Math.abs(worldX(p.x)-b.left()-b.w())*zoom<11&&Math.abs(worldY(p.y)-b.bottom())*zoom<11)resize=true;
            }else ops.ids.clear();
            focusLayer(layer);
            if(n!=null)actions.select(n);
            if(multi&&!right){resize=false;return;}
            if(right){actions.menu(n,slot,p.x,p.y);return;}
            if(n==null){
                if(!styling && slot!=null)actions.menu(null,slot,p.x,p.y);
                return;
            }
            if(e.getClickCount()>1){actions.edit(n);return;}
            if(n.kind()==Kind.START||n.kind()==Kind.STOP)return;
            anchor=last=p;
            if((reorder || e.isShiftDown()) && !n.endpoint() && !n.relation() || n.kind()==Kind.PARTICIPANT || n.kind()==Kind.MESSAGE)rowDrag=n;
            else if(n.pinnedKind()||n.kind()==Kind.COMPONENT)dragging=b;
        }
        public void mouseDragged(MouseEvent e){
            if(anchor==null)return;
            last=e.getPoint();
            if(pan){
                fit=false;ox=startX+last.x-anchor.x;oy=startY+last.y-anchor.y;
                viewChanged();
            }else{
                if(rowDrag!=null)hover=hitEdge(last);
                repaint();
            }
        }
        public void mouseReleased(MouseEvent e){
            if(anchor==null)return;
            Box b=dragging;
            Node from=rowDrag;
            double dx=e.getX()-anchor.x,dy=e.getY()-anchor.y;
            boolean moved=ready&&!pan&&Math.hypot(dx,dy)>4;
            boolean sizing=resize;
            if(marquee){
                var r=area(anchor,e.getPoint());ops.ids.clear();
                for(Box box:scene.boxes())if(box.node().kind()==Kind.COMPONENT&&r.contains(box.rect())&&!ops.ids.contains(box.node().a()))ops.pick(box.node(),true);
                actions.note("Выделено фигур · "+ops.ids.size());cancel();return;
            }
            if(connecting!=null||bending!=null){
                Node fromLink=connecting,link=bending;cancel();
                if(!moved&&!(link!=null&&replacePoint))return;
                try{
                    if(link!=null){
                        var point=moved?at(e.getPoint()):null;
                        var original=ops.geo(link);
                        if(!original.get("route").isEmpty())original=original.with("bend","");
                        var geo=original.waypoint(waypoint,point,replacePoint);
                        actions.insert(new Changes(scene.model()).geometry(java.util.Map.of(link,geo)));
                    }else{var dest=hitBox(e.getPoint());if(dest!=null)ops.connect(fromLink,dest.node());}
                }catch(IllegalArgumentException ex){actions.note(ex.getMessage());}
                return;
            }
            cancel();
            if(!moved)return;
            if(b!=null) {
                try{
                    if(b.node().kind()==Kind.COMPONENT){
                        fit=false;
                        if(sizing){
                            var geo=ops.geo(b.node());
                            int w=(int)Math.clamp(Math.round(b.w()+2*dx/zoom),20,4000);
                            int h=(int)Math.clamp(Math.round(b.h()+2*dy/zoom),20,4000);
                            boolean odd=geo.number("turn")%2!=0;
                            actions.insert(new Changes(scene.model()).geometry(java.util.Map.of(b.node(),geo.with("w",""+(odd?h:w)).with("h",""+(odd?w:h)))));
                        }else ops.move(snap(b.x()+dx/zoom)-b.x(),snap(b.y()+dy/zoom)-b.y());
                        return;
                    }
                    Pin pin=new Pin((int)Math.round(b.x()+dx/zoom),(int)Math.round(b.y()+dy/zoom));
                    fit=false;actions.relocate(b.node(),pin);
                }catch(IllegalArgumentException ex){actions.note(ex.getMessage());}
            } else if(from!=null) {
                var dest=hitBox(e.getPoint());
                Edge target=hitEdge(e.getPoint());
                Slot slot=null;
                if(scene.model().profile()==Profile.SEQUENCE) {
                    var items=scene.model().roots().stream().filter(n->n.kind()==from.kind()).toList();
                    int index=0;
                    if(from.endpoint()) {
                        for(Box item:scene.boxes())if(item.style()==Style.HEAD && item.x()<worldX(e.getX()))index++;
                    } else {
                        for(Edge item:scene.edges())if(item.path().getFirst().y()<worldY(e.getY()))index++;
                    }
                    int row=index>=items.size()?items.getLast().last()+1:scene.model().attached(items.get(index).line());
                    slot=new Slot(row,"",false,"Позиция "+(index+1));
                } else if(dest!=null && dest.node().kind()!=Kind.START)slot=new Changes(scene.model()).before(dest.node());
                else if(target!=null)slot=target.slot();
                if(slot!=null) actions.move(from,slot);
                else actions.note("Для переноса отпустите блок на стрелке или на следующем шаге");
            }
        }
    }

    private double snap(double value){return ops.grid?24*Math.round(value/24):value;}
    protected void paintComponent(Graphics graphics) {
        var g=(Graphics2D)graphics.create();
        quality(g);g.setColor(theme.paper);g.fillRect(0,0,getWidth(),getHeight());
        int step=Math.max(14,(int)(24*zoom));
        g.setColor(theme.grid);
        double pitch=ops.grid?24*zoom*Math.max(1,Math.ceil(12/(24*zoom))):step;
        for(double x=ox%pitch;x<getWidth();x+=pitch)for(double y=oy%pitch;y<getHeight();y+=pitch)
            g.fillRect((int)Math.round(x),(int)Math.round(y),2,2);
        AffineTransform initial=g.getTransform();
        if(scene!=null){
            g.translate(ox,oy);g.scale(zoom,zoom);
            Painter.draw(g,visibleScene(),selection,true,theme);
            g.setColor(theme.accent);g.setStroke(new BasicStroke((float)(1.5/zoom)));
            for(var e:scene.edges())if(e.relation()!=null&&e.relation().kind()==Kind.LINK&&
                    (e.relation()==selection||e==hover||e.relation()==bending)){
                var geo=ops.geo(e.relation());
                if(geo.get("route").isEmpty())for(var p:geo.bends()){
                    double radius=4/zoom;
                    g.fill(new Ellipse2D.Double(p.x()-radius,p.y()-radius,2*radius,2*radius));
                }
            }
            if(marquee)g.draw(area(anchor,last));
            if(connecting!=null||bending!=null)g.draw(new Line2D.Double(worldX(anchor.x),worldY(anchor.y),worldX(last.x),worldY(last.y)));
            for(Box b:ops.selected()){
                g.draw(b.rect());double d=9/zoom;
                g.fill(new Rectangle2D.Double(b.left()+b.w()-d,b.bottom()-d,d,d));
            }
            if(dragging!=null && last!=null && anchor.distance(last)>4){
                var r=dragging.rect();
                double dx=(last.x-anchor.x)/zoom,dy=(last.y-anchor.y)/zoom;
                dx=snap(dragging.x()+dx)-dragging.x();dy=snap(dragging.y()+dy)-dragging.y();
                if(resize)r.setRect(r.getX()-dx,r.getY()-dy,r.getWidth()+2*dx,r.getHeight()+2*dy);
                else{
                    r.setRect(r.getX()+dx,r.getY()+dy,r.getWidth(),r.getHeight());
                    for(Box b:scene.boxes()){
                        if(b==dragging||ops.ids.contains(b.node().a()))continue;
                        if(Math.abs(b.x()-r.getCenterX())*zoom<5)g.draw(new Line2D.Double(b.x(),b.y(),b.x(),r.getCenterY()));
                        if(Math.abs(b.y()-r.getCenterY())*zoom<5)g.draw(new Line2D.Double(b.x(),b.y(),r.getCenterX(),b.y()));
                    }
                    if(ops.ids.size()<=1)drawGap(g,r);
                    for(Box b:ops.selected())if(b!=dragging)g.draw(new Rectangle2D.Double(b.left()+dx,b.top()+dy,b.w(),b.h()));
                }
                g.setColor(theme.drag);g.fill(r);
                g.setColor(theme.accent);g.setStroke(new BasicStroke(2));g.draw(r);
            }
            if(styling && selectedKey!=null){
                for(var layer:scene.layers())if(layer.key().equals(selectedKey)){
                    g.setColor(theme.accent);g.setStroke(new BasicStroke((float)(1.6/zoom)));
                    if(layer.box()!=null){
                        if(layer.box().auxiliary())continue;
                        var r=layer.box().rect();double d=4/zoom;
                        g.draw(new Rectangle2D.Double(r.getX()-d,r.getY()-d,r.getWidth()+2*d,r.getHeight()+2*d));
                    }else{
                        for(Pt p:layer.edge().path()){
                            double d=4/zoom;
                            g.draw(new Ellipse2D.Double(p.x()-d,p.y()-d,2*d,2*d));
                        }
                    }
                }
            }
            drawPreview(g);
            g.setTransform(initial);if(ops.map)mini(g);
            if(ready&&connectorBox!=null&&anchor==null&&placing==null&&folded==null){
                Point point=connectorPoint(connectorBox);
                g.setColor(theme.accent);
                g.fillOval(point.x-7,point.y-7,14,14);
                g.setColor(theme.surface);
                g.drawLine(point.x-3,point.y,point.x+3,point.y);
                g.drawLine(point.x,point.y-3,point.x,point.y+3);
            }
            if(scene.boxes().isEmpty() && placing==null){
                g.setColor(theme.muted);g.setFont(Layout.FONT);
                center(g,"Перетащите фигуру из библиотеки",getWidth()/2.0,getHeight()/2.0);
            }
            if(hover!=null&&hover.slot()!=null && ready && (!styling||rowDrag!=null)){
                Pt p=hover.handle();
                int x=(int)(p.x()*zoom+ox),y=(int)(p.y()*zoom+oy);
                g.setColor(theme.accent);g.fillOval(x-11,y-11,22,22);g.setColor(theme.surface);
                g.setStroke(new BasicStroke(2));g.drawLine(x-5,y,x+5,y);g.drawLine(x,y-5,x,y+5);
            }
            if(rowDrag!=null&&last!=null && anchor.distance(last)>4){
                g.setColor(theme.accent);g.fillRoundRect(last.x+12,last.y-20,155,28,8,8);
                g.setColor(theme.surface);g.drawString("Изменить порядок",last.x+23,last.y-2);
            }
        }
        if(!ready && !notice.isEmpty()) {
            g.setColor(theme.veil);g.fillRect(0,0,getWidth(),getHeight());
            g.setColor(theme.ink);g.setFont(Layout.FONT.deriveFont(Font.BOLD));
            center(g,notice,getWidth()/2.0,getHeight()/2.0);
        }
        g.dispose();
    }
}
