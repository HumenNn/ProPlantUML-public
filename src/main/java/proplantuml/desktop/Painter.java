package proplantuml.desktop;

import proplantuml.activity.Model.*;
import proplantuml.activity.Appearance;
import proplantuml.layout.*;
import proplantuml.layout.Scene.*;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

public final class Painter {
    private Painter() {}
    static void quality(Graphics2D g){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }
    static void center(Graphics2D g,String s,double x,double y){
        var fm=g.getFontMetrics();
        g.drawString(s,(float)(x-fm.stringWidth(s)/2.0),(float)(y+(fm.getAscent()-fm.getDescent())/2.0));
    }
    /** The interactive view, PNG and SVG all consume the same drawing commands. */
    interface Drawing {
        void rotate(int degrees,double x,double y);
        void setColor(Color color);
        void setStroke(BasicStroke stroke);
        void setFont(Font font);
        int width(String text);
        void fill(Shape shape);
        void draw(Shape shape);
        void center(String text,double x,double y);
    }
    record Canvas(Graphics2D graphics) implements Drawing {
        public void rotate(int degrees,double x,double y){graphics.rotate(Math.toRadians(degrees),x,y);}
        public void setColor(Color color){graphics.setColor(color);}
        public void setStroke(BasicStroke stroke){graphics.setStroke(stroke);}
        public void setFont(Font font){graphics.setFont(font);}
        public int width(String text){return graphics.getFontMetrics().stringWidth(text);}
        public void fill(Shape shape){graphics.fill(shape);}
        public void draw(Shape shape){graphics.draw(shape);}
        public void center(String text,double x,double y){Painter.center(graphics,text,x,y);}
    }
    private static Shape diamond(Box b) {
        Path2D p=new Path2D.Double();
        p.moveTo(b.x(),b.top());p.lineTo(b.left()+b.w(),b.y());p.lineTo(b.x(),b.bottom());
        p.lineTo(b.left(),b.y());p.closePath();return p;
    }
    static Color color(String value,Color fallback){return value.equals("-")?fallback:Color.decode(value);}
    static Color contrast(Color background){
        int light=background.getRed()*299+background.getGreen()*587+background.getBlue()*114;
        return light>=144000?Theme.LIGHT.ink:Color.WHITE;
    }
    static Color lettering(Appearance a,Color fallback){
        return color(a.text(),a.fill().equals("-")?fallback:contrast(Color.decode(a.fill())));
    }
    static BasicStroke stroke(Appearance a,BasicStroke base){
        if(a.width()==0 && a.dash()==Appearance.Dash.AUTO)return base;
        float w=a.width()==0?base.getLineWidth():a.width();
        float[] pattern=switch(a.dash()){
            case AUTO -> base.getDashArray();
            case SOLID -> null;
            case DASHED -> new float[]{5*w,3*w};
            case DOTTED -> new float[]{.1f,2.4f*w};
            case DASH_DOT -> new float[]{5*w,2*w,.1f,2*w};
        };
        return new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND,10,pattern,0);
    }
    private static void box(Theme theme,Drawing g,Box b,boolean selected,boolean pinned,Appearance style){
        double x=b.left(),y=b.top(),w=b.w(),h=b.h();
        if(b.style()==Style.FRAGMENT||b.style()==Style.OPERAND){
            boolean branch=b.style()==Style.OPERAND;
            g.setColor(selected?theme.accent:color(style.stroke(),theme.wire));
            g.setStroke(branch?dash():new BasicStroke(selected?2.7f:1.5f));
            if(branch)g.draw(new Line2D.Double(x,y,x+w,y));else g.draw(b.rect());
            g.setFont(Layout.FONT.deriveFont(Font.BOLD,13f));
            if(!branch){
                var tab=new Path2D.Double();
                tab.moveTo(x,y);tab.lineTo(x+65,y);tab.lineTo(x+65,y+15);tab.lineTo(x+54,y+26);tab.lineTo(x,y+26);tab.closePath();
                g.setColor(color(style.fill(),theme.label));g.fill(tab);g.setColor(theme.wire);g.draw(tab);
                g.setColor(theme.accent);g.center(b.node().a(),x+29,y+13);
            }
            String label=b.node().label();
            if(!label.isEmpty()){
                if(!label.startsWith("["))label="["+label+"]";
                double start=x+(branch?12:76);
                g.setFont(Layout.FONT.deriveFont(Font.PLAIN,13f));double length=g.width(label);
                g.setColor(theme.paper);g.fill(new Rectangle2D.Double(start-3,y+3,length+6,21));
                g.setColor(color(style.text(),theme.ink));g.center(label,start+length/2,y+14);
            }
            return;
        }
        if(b.style()==Style.COMPONENT || b.style()==Style.HEAD && !b.node().b().equals("participant")){
            if(selected){
                g.setColor(theme.accent);g.setStroke(dash());
                g.draw(new Rectangle2D.Double(x-5,y-5,w+10,h+10));
            }
            new Symbols(g,theme,x,y,w,h,false,selected,style).draw(b.stencil(),b.lines());
            return;
        }
        Shape shape=new RoundRectangle2D.Double(x,y,w,h,17,17);
        Color fill=theme.card,stroke=theme.stroke;
        switch(b.style()){
            case HEAD,COMPONENT -> {stroke=theme.accent;fill=theme.label;}
            case START,STOP -> {shape=new Ellipse2D.Double(x,y,w,h);fill=stroke=theme.ink;}
            case DECISION -> {shape=diamond(b);fill=theme.decision;stroke=theme.outline;}
            case JOIN -> {shape=diamond(b);fill=theme.decision;stroke=theme.wire;}
            case BAR -> fill=stroke=theme.ink;
            case LANE -> {
                g.setStroke(stroke(style,dash()));g.setColor(color(style.stroke(),theme.muted));
                g.draw(new Line2D.Double(b.x(),b.top(),b.x(),b.bottom()));return;
            }
            default -> {}
        }
        if(selected){
            g.setColor(new Color(0x3300A696,true));g.setStroke(new BasicStroke(8));g.draw(shape);
        }
        g.setColor(color(style.fill(),fill));g.fill(shape);g.setColor(color(style.stroke(),stroke));
        g.setStroke(stroke(style,new BasicStroke(1.55f)));g.draw(shape);
        if(b.style()==Style.STOP){
            g.setColor(theme.paper);g.setStroke(new BasicStroke(3));
            g.draw(new Ellipse2D.Double(x+3,y+3,w-6,h-6));
        }
        boolean title=b.style()==Style.HEAD||b.style()==Style.COMPONENT;
        if(title) {
            g.setFont(Layout.FONT.deriveFont(Font.BOLD,10f));g.setColor(lettering(style,theme.accent));
            g.center(b.node().b().toUpperCase(java.util.Locale.ROOT)+"  ·  "+b.node().a(),b.x(),y+15);
        }
        double textX=b.x();
        if(b.style()==Style.ACTION && b.node().activityResource()!=null){
            new Symbols(g,theme,x+12,b.y()-12,24,24,true,false).draw(b.node().activityResource(),java.util.List.of());
            textX+=15;
        }
        g.setFont(Layout.FONT.deriveFont((float)(14*style.scale())));g.setColor(lettering(style,theme.ink));
        double lineY=b.y()-9.5*style.scale()*(b.lines().size()-1)+(title?8:0);
        for(String row:b.lines()){g.center(row,textX,lineY);lineY+=19*style.scale();}
        if(pinned){g.setColor(theme.accent);g.fill(new Ellipse2D.Double(x+w-11,y+3,8,8));}
    }
    private static BasicStroke dash(){
        return new BasicStroke(1.5f,BasicStroke.CAP_BUTT,BasicStroke.JOIN_ROUND,10,new float[]{6,5},0);
    }
    static void connector(Drawing g,java.util.List<Pt> pts,String arrow,Color ink,Color paper,boolean icon,
                          boolean selected,boolean dashed){
        connector(g,pts,arrow,ink,paper,icon,selected,dashed,Appearance.DEFAULT);
    }
    static void connector(Drawing g,java.util.List<Pt> pts,String arrow,Color ink,Color paper,boolean icon,
                          boolean selected,boolean dashed,Appearance style){
        g.setColor(ink);
        g.setStroke(stroke(style,dashed?dash():new BasicStroke(selected?2.6f:1.55f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND)));
        Path2D path=new Path2D.Double();
        Pt start=pts.getFirst();path.moveTo(start.x(),start.y());
        for(Pt p:pts)path.lineTo(p.x(),p.y());
        g.draw(path);
        g.setStroke(new BasicStroke(icon?1.2f:1.55f));
        if(arrow.endsWith(">"))end(g,pts.getLast(),pts.get(pts.size()-2),arrow.contains("|")?"triangle":
                arrow.endsWith(">>")||arrow.contains(".")?"open":"filled",ink,paper,icon);
        if(arrow.equals("o..>")){
            double r=icon?2.5:5;
            Shape circle=new Ellipse2D.Double(start.x()-r,start.y()-r,r*2,r*2);
            g.setColor(paper);g.fill(circle);g.setColor(ink);g.draw(circle);
        }else if(arrow.startsWith("<") || arrow.startsWith("o") || arrow.startsWith("*"))
            end(g,start,pts.get(1),arrow.startsWith("<")?"filled":arrow.substring(0,1),ink,paper,icon);
    }
    private static void end(Drawing g,Pt b,Pt a,String style,Color ink,Color paper,boolean icon){
        double angle=Math.atan2(b.y()-a.y(),b.x()-a.x());
        boolean diamond=style.equals("*")||style.equals("o");
        double len=icon?7:style.equals("triangle")?15:11;
        Path2D tip=new Path2D.Double();
        tip.moveTo(b.x()-len*Math.cos(angle-.46),b.y()-len*Math.sin(angle-.46));
        tip.lineTo(b.x(),b.y());tip.lineTo(b.x()-len*Math.cos(angle+.46),b.y()-len*Math.sin(angle+.46));
        if(diamond)tip.lineTo(b.x()-len*1.8*Math.cos(angle),b.y()-len*1.8*Math.sin(angle));
        if(!style.equals("open")){
            tip.closePath();g.setColor(style.equals("triangle")||style.equals("o")?paper:ink);g.fill(tip);
        }
        g.setColor(ink);g.draw(tip);
    }
    static void draw(Graphics2D g,Scene scene,Node selection,boolean editor,Theme theme) {
        quality(g);
        paint(new Canvas(g),scene,selection,editor,theme);
    }
    static void paint(Drawing g,Scene scene,Node selection,boolean editor,Theme theme) {
        for(Band band:scene.bands()){
            var bounds=scene.bounds();
            double top=bounds.getMinY()+8;
            g.setColor(theme.border);g.setStroke(new BasicStroke(1.3f));
            g.draw(new Rectangle2D.Double(band.left(),top,band.width(),bounds.getHeight()-20));
            g.setColor(theme.card);
            g.fill(new Rectangle2D.Double(band.left(),top,band.width(),35));
            g.setFont(Layout.FONT.deriveFont(Font.BOLD));g.setColor(theme.ink);
            g.center(band.name(),band.left()+band.width()/2,top+17);
        }
        for(var association:scene.associations()){
            boolean active=selection==association.from() || selection==association.to();
            connector(g,association.path(),"..>",active?theme.accent:theme.muted,theme.card,false,active,true);
        }
        for(Layer layer:scene.layers()){
            Box b=layer.box();
            var style=layer.style();
            boolean active=selection!=null && layer.node()==selection;
            if(b!=null){
                int turns=b.style()==Style.COMPONENT?scene.model().line(b.node().line()).geom().number("turn"):0;
                if(turns!=0)g.rotate(90*turns,b.x(),b.y());
                if(turns%2==1)b=new Box(b.node(),b.style(),b.x(),b.y(),b.h(),b.w(),b.lines());
                box(theme,g,b,active && !b.auxiliary(),editor&&!b.auxiliary()&&scene.model().line(b.node().line()).pin()!=null,style);
                if(turns!=0)g.rotate(-90*turns,b.x(),b.y());
                continue;
            }
            Edge e=layer.edge();
            // Implicit Activity edges use an open UML arrowhead.
            boolean activityFlow=e.relation()==null;
            String arrow=activityFlow?"--":e.relation().arrow(scene.model());
            Color ink=color(style.stroke(),theme.wire);
            if(active)connector(g,e.path(),"--",theme.accent,theme.card,false,true,false);
            var geo=scene.model().line(e.key().row()).geom();
            boolean custom=!geo.get("head").isEmpty()||!geo.get("tail").isEmpty();
            String effective=arrow;
            if(custom){
                if(!geo.get("head").isEmpty()&&effective.endsWith(">"))effective=effective.substring(0,effective.indexOf(">"))+"-";
                if(!geo.get("tail").isEmpty())effective="-"+effective.substring(1);
            }
            connector(g,e.path(),effective,ink,theme.card,false,false,e.dashed(),style);
            for(boolean first:new boolean[]{true,false}){
                var path=e.path();
                Pt port=first?path.getFirst():path.getLast(),next=first?path.get(1):path.get(path.size()-2);
                String tip=geo.get(first?"tail":"head");
                if(activityFlow&&!first&&tip.isEmpty())tip="open";
                if(!tip.isEmpty()&&!tip.equals("none"))end(g,port,next,tip,ink,theme.card,false);
                String text=geo.text(first?"start":"end");
                if(!text.isEmpty()){
                    g.setFont(Layout.FONT.deriveFont(12f));g.setColor(ink);
                    g.center(text,port.x(),port.y()-15);
                }
            }
            if(e.label().isEmpty())continue;
            var p=e.caption();
            float size=style.size()!=0?style.size():e.relation()!=null?14:12;
            g.setFont(Layout.FONT.deriveFont(e.relation()!=null?Font.PLAIN:Font.BOLD,size));
            double width=g.width(e.label())+16,h=size+8;
            g.setColor(color(style.fill(),e.relation()==null?theme.label:theme.surface));
            g.fill(new RoundRectangle2D.Double(p.x()-width/2,p.y()-h/2,width,h,10,10));
            g.setColor(lettering(style,e.relation()==null?theme.accent:theme.ink));
            g.center(e.label(),p.x(),p.y());
        }
    }

    public static BufferedImage render(Scene scene,int scale) {
        Rectangle2D bounds=scene.bounds();
        long width=(long)Math.ceil(bounds.getWidth()*scale),height=(long)Math.ceil(bounds.getHeight()*scale);
        if(width<1||height<1||width>8192||height>8192||width*height>16_000_000)
            throw new IllegalArgumentException("Схема слишком велика для PNG. Уменьшите масштаб или сбросьте позиции.");
        var image=new BufferedImage((int)width,(int)height,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        try {
            g.setColor(Color.WHITE);g.fillRect(0,0,(int)width,(int)height);
            g.scale(scale,scale);g.translate(-bounds.getX(),-bounds.getY());draw(g,scene,null,false,Theme.LIGHT);
        } finally {g.dispose();}
        return image;
    }
    public static byte[] png(Scene scene,int scale) throws IOException {
        var buffer=new ByteArrayOutputStream();
        try(var output=new MemoryCacheImageOutputStream(buffer)){
            if(!ImageIO.write(render(scene,scale),"png",output))throw new IOException("Нет кодировщика PNG");
        }
        return buffer.toByteArray();
    }
}
