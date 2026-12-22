package proplantuml.desktop;

import java.awt.*;
import java.awt.geom.*;
import java.util.List;
import proplantuml.activity.Stencil;
import proplantuml.activity.Appearance;
import proplantuml.layout.Layout;
import proplantuml.layout.Scene.*;
import static proplantuml.activity.Stencil.Glyph.*;

/** Normalized vector paths shared by the library, the board and both exporters. */
final class Symbols {
    final Painter.Drawing g;
    final Theme theme;
    final double x,y,w,h;
    final boolean icon;
    final Color pen,fill,ink;
    final Appearance style;
    final BasicStroke stroke;
    Symbols(Painter.Drawing g,Theme t,double x,double y,double w,double h,boolean icon,boolean selected){
        this(g,t,x,y,w,h,icon,selected,Appearance.DEFAULT);
    }
    Symbols(Painter.Drawing g,Theme t,double x,double y,double w,double h,boolean icon,boolean selected,Appearance style){
        this.style=style;
        this.g=g;theme=t;this.x=x;this.y=y;this.w=w;this.h=h;this.icon=icon;
        pen=Painter.color(style.stroke(),icon?t.wire:t.ink);
        ink=Painter.lettering(style,t.ink);
        fill=Painter.color(style.fill(),icon?t.label:t.card);
        stroke=Painter.stroke(style,new BasicStroke(icon?1.35f:1.55f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    }
    static void icon(Graphics2D graphics,Theme t,Stencil s,int cx,int cy,int side){
        Painter.quality(graphics);
        double ratio=switch(s.glyph){
            case GATEWAY,EVENT,KUBE,FACE,DOT,RING,X_MARK,BULLSEYE,SMALL_BOX,HIST,DEEP,PLUS_CIRCLE,CROSS_CIRCLE,HOURGLASS,STICK,BOUND,
                    ENTITY_RING,CONTROL_RING,BURST,PLUS,UP,DOWN,PICTURE,INVERT,TRI,REEL,BOLT -> 1;
            case VBAR,THIN,CURL,SQUARE_BRACKET -> .32;
            case BAR -> 5;
            case LIFE -> .86;
            case WIRE,FOUND,LOST,SOCKET,LOLLIPOP,PLUG,CELLS -> 1.8;
            default -> 1.36;
        };
        if(s==Stencil.CIRCLE || s==Stencil.SQUARE || s==Stencil.CUBE || s==Stencil.CONNECTOR)ratio=1;
        double w=Math.min(side*1.3,side*ratio),h=w/ratio;
        new Symbols(new Painter.Canvas(graphics),t,cx-w/2,cy-h/2,w,h,true,false).draw(s,List.of());
    }
    double X(double v){return x+v*w/100;}
    double Y(double v){return y+v*h/100;}
    Shape rect(double a,double b,double c,double d){return new Rectangle2D.Double(X(a),Y(b),w*c/100,h*d/100);}
    Shape oval(double a,double b,double c,double d){return new Ellipse2D.Double(X(a),Y(b),w*c/100,h*d/100);}
    Path2D path(double... p){
        Path2D r=new Path2D.Double();r.moveTo(X(p[0]),Y(p[1]));
        for(int i=2;i<p.length;i+=2)r.lineTo(X(p[i]),Y(p[i+1]));
        return r;
    }
    Shape polygon(double... points){var p=path(points);p.closePath();return p;}
    void line(double... points){g.draw(path(points));}
    void solid(Shape shape){g.setColor(pen);g.fill(shape);}
    void shape(Shape shape){g.setColor(fill);g.fill(shape);g.setColor(pen);g.draw(shape);}
    void dash(){g.setStroke(Painter.stroke(style,new BasicStroke(icon?1.2f:1.6f,0,1,10,icon?new float[]{3,2}:new float[]{6,4},0)));}
    void text(String value,double cx,double cy,int size,boolean bold){
        g.setColor(ink);g.setFont(Layout.FONT.deriveFont(bold?Font.BOLD:Font.PLAIN,(float)size));g.center(value,X(cx),Y(cy));
    }
    void draw(Stencil s,List<String> lines){
        g.setStroke(stroke);g.setColor(pen);
        var k=s.glyph;
        double middle=50;
        boolean caption=true;
        switch(k){
            case EVENT -> {Notation.event(this,s);caption=false;}
            case GATEWAY -> {Notation.gateway(this,s);caption=false;}
            case KUBE -> {Notation.kube(this,s);middle=85;}
            case TASK_BOX -> {Notation.task(this,s);middle=52;}
            case CHOREO -> {shape(new RoundRectangle2D.Double(x,y,w,h,10,10));line(0,22,100,22);line(0,78,100,78);}
            case DFD_STORAGE -> {line(0,0,100,0);line(0,100,100,100);line(13,0,13,100);}
            case DOUBLE_BOX -> {shape(rect(0,0,100,100));g.draw(rect(5,9,90,82));}
            case DOUBLE_OVAL -> {shape(oval(0,0,100,100));g.draw(oval(5,9,90,82));}
            case WINDOW -> {shape(rect(0,0,100,100));line(0,20,100,20);for(int i=5;i<=19;i+=7)solid(oval(i,7,3,6));middle=61;}
            case BADGE -> {
                shape(new RoundRectangle2D.Double(x,y,w,h,12,12));
                g.setColor(theme.label);g.fill(new RoundRectangle2D.Double(X(5),Y(7),w*.9,h*.36,8,8));
                g.setColor(theme.accent);g.setFont(Layout.FONT.deriveFont(Font.BOLD,icon?10f:12f));
                g.center(s.tag,X(50),Y(25));middle=68;
                if(icon){g.setColor(pen);line(21,63,79,63);line(21,79,60,79);}
            }
            case TRI_RIGHT -> {shape(polygon(0,0,100,100,0,100));middle=79;}
            case SLANT_BACK -> shape(polygon(0,0,84,0,100,100,16,100));
            case PLUS_MARK,MINUS_MARK -> {line(0,50,100,50);if(k==PLUS_MARK)line(50,0,50,100);caption=false;}
            case FACE -> {
                shape(oval(0,0,100,100));solid(oval(27,30,9,10));solid(oval(64,30,9,10));
                g.draw(new Arc2D.Double(X(21),Y(29),w*.58,h*.50,200,140,Arc2D.OPEN));caption=false;
            }
            case CHAIN -> {g.draw(oval(0,21,56,58));g.draw(oval(44,21,56,58));caption=false;}
            case CURVED -> {
                var curve=path(0,90);curve.curveTo(X(38),Y(90),X(62),Y(10),X(100),Y(10));g.draw(curve);
                if(s==Stencil.CURVED_ARROW)solid(polygon(100,10,85,-2,85,24));caption=false;
            }
            case DOUBLE -> {line(0,38,100,38);line(0,62,100,62);caption=false;}
            case BOX,SMALL_BOX,THIN -> {shape(rect(0,0,100,100));caption=k==BOX;}
            case DASH_BOX -> {dash();shape(rect(0,0,100,100));}
            case OVAL,DASH_OVAL -> {if(k==DASH_OVAL)dash();shape(oval(0,0,100,100));}
            case ROUND,RAKE,PILL,STATE_BOX,LOOP_BOX -> {
                double d=k==PILL?h:Math.min(22,h*.35);
                shape(new RoundRectangle2D.Double(x,y,w,h,d,d));
                if(k==RAKE){line(76,92,76,80,92,80,92,92);line(84,74,84,92);}
                if(k==STATE_BOX){line(0,32,100,32);middle=16;}
                if(k==LOOP_BOX){line(27,30,12,30,12,10,62,10);line(20,19,12,30,20,41);}
            }
            case RHOMBUS,SPLIT_DIAMOND -> {
                shape(polygon(0,50,50,0,100,50,50,100));
                if(k==SPLIT_DIAMOND){line(0,50,100,50);middle=34;}
            }
            case TRI -> {shape(polygon(0,100,50,0,100,100));middle=73;}
            case INVERT -> {shape(polygon(0,0,50,100,100,0));middle=28;}
            case TRAP -> shape(polygon(0,0,100,0,84,100,16,100));
            case SLANT -> shape(polygon(16,0,100,0,84,100,0,100));
            case HEX -> shape(polygon(15,0,85,0,100,50,85,100,15,100,0,50));
            case OCTA -> shape(polygon(18,0,82,0,100,24,100,76,82,100,18,100,0,76,0,24));
            case PENTA -> {shape(polygon(0,0,100,0,100,70,50,100,0,70));middle=39;}
            case CUT -> shape(polygon(0,24,17,0,100,0,100,100,0,100));
            case BURST -> shape(polygon(50,0,64,33,100,37,73,61,81,98,50,79,19,98,27,61,0,37,36,33));
            case PLUS -> shape(polygon(33,0,67,0,67,33,100,33,100,67,67,67,67,100,33,100,33,67,0,67,0,33,33,33));
            case RIGHT -> shape(polygon(0,24,67,24,67,0,100,50,67,100,67,76,0,76));
            case LEFT -> shape(polygon(100,24,33,24,33,0,0,50,33,100,33,76,100,76));
            case UP -> shape(polygon(50,0,100,37,75,37,75,100,25,100,25,37,0,37));
            case DOWN -> shape(polygon(50,100,100,63,75,63,75,0,25,0,25,63,0,63));
            case BOTH -> shape(polygon(0,50,25,0,25,24,75,24,75,0,100,50,75,100,75,76,25,76,25,100));
            case CHEV,RECEIVE,SEND -> shape(polygon(0,0,k==RECEIVE?100:83,0,100,50,k==RECEIVE?100:83,100,0,100,k==SEND?0:17,50));
            case BUBBLES -> {
                var p=path(13,73);p.curveTo(X(-9),Y(66),X(1),Y(23),X(19),Y(28));
                p.curveTo(X(18),Y(2),X(51),Y(-10),X(59),Y(14));
                p.curveTo(X(78),Y(-1),X(91),Y(20),X(86),Y(35));
                p.curveTo(X(107),Y(30),X(103),Y(82),X(85),Y(80));
                p.curveTo(X(80),Y(105),X(58),Y(100),X(52),Y(91));
                p.curveTo(X(41),Y(106),X(16),Y(100),X(13),Y(73));shape(p);
            }
            case TAB -> {shape(polygon(0,0,36,0,44,19,100,19,100,100,0,100));line(0,19,44,19);middle=60;}
            case PAPER,FILE_BOX -> {
                double a=k==FILE_BOX?74:0,b=k==FILE_BOX?8:0,c=k==FILE_BOX?93:100,d=k==FILE_BOX?39:100;
                if(k==FILE_BOX)shape(rect(0,0,100,100));
                double u=c-(c-a)*.26,v=b+(d-b)*.28;
                shape(polygon(a,b,u,b,c,v,c,d,a,d));line(u,b,u,v,c,v);middle=58;
            }
            case DB,TUBE,STORE,WAIT,SCREEN -> {
                if(k==DB){
                    var p=path(0,13,0,87);p.curveTo(x,Y(105),X(100),Y(105),X(100),Y(87));
                    p.lineTo(X(100),Y(13));shape(p);shape(oval(0,0,100,26));middle=57;
                }else {
                    var p=path(85,0);
                    if(k==STORE)p.curveTo(X(68),y,X(68),Y(100),X(85),Y(100));
                    else p.curveTo(X(105),y,X(105),Y(100),X(85),Y(100));
                    if(k==WAIT){p.lineTo(x,Y(100));p.lineTo(x,y);}
                    else if(k==SCREEN){p.lineTo(X(16),Y(100));p.lineTo(x,Y(50));p.lineTo(X(16),y);}
                    else {p.lineTo(X(15),Y(100));p.curveTo(X(-5),Y(100),X(-5),y,X(15),y);}
                    p.closePath();shape(p);if(k==TUBE)shape(oval(70,0,30,100));
                }
            }
            case CUBOID -> {
                shape(polygon(0,18,13,0,100,0,100,82,87,100,0,100));
                line(0,18,87,18,100,0);line(87,18,87,100);middle=59;
            }
            case WAVE,PAPERS,RIBBON -> {
                int layers=k==PAPERS?3:1;
                for(int i=layers-1;i>=0;i--){
                    double a=i*6,b=6*(layers-1-i),r=a+100-6*(layers-1);
                    var p=path(a,b+9);
                    if(k==RIBBON)p.curveTo(X(35),Y(34),X(65),Y(-16),X(r),Y(9));
                    else {p.lineTo(X(a),Y(b));p.lineTo(X(r),Y(b));}
                    p.lineTo(X(r),Y(87-i*6));p.curveTo(X(66),Y(61-i*6),X(35),Y(113-i*6),X(a),Y(87-i*6));p.closePath();shape(p);
                }
            }
            case SPEECH -> {shape(polygon(0,0,100,0,100,78,42,78,17,100,22,78,0,78));middle=40;}
            case MAIL -> {shape(rect(0,0,100,100));line(0,0,50,56,100,0);middle=77;}
            case GRID,ROWS -> {
                shape(rect(0,0,100,100));line(0,28,100,28);line(0,52,100,52);line(0,76,100,76);
                if(k==GRID){line(33,28,33,100);line(67,28,67,100);}middle=14;
            }
            case PICTURE -> {shape(rect(0,0,100,100));g.draw(oval(61,14,18,18));line(0,81,30,44,57,76,78,53,100,81);caption=false;}
            case STICK -> {
                shape(oval(38,1,24,25));line(50,26,50,57,28,icon?98:78);line(50,57,72,icon?98:78);line(20,37,80,37);middle=91;
            }
            case PLAIN,BRACED -> {if(icon)text(k==PLAIN?"T":"{x}",50,50,17,true);}
            case CURL -> {
                var p=path(100,0);p.curveTo(x,y,X(100),Y(45),x,Y(50));p.curveTo(X(100),Y(55),x,Y(100),X(100),Y(100));
                g.draw(p);caption=false;
            }
            case SQUARE_BRACKET -> {line(100,0,0,0,0,100,100,100);caption=false;}
            case FRAME,DASH_FRAME,HSWIM,SWIM,FRAGMENT -> {
                if(!style.fill().equals("-")){g.setColor(fill);g.fill(rect(0,0,100,100));g.setColor(pen);}
                if(icon && (s==Stencil.KUBE_CLUSTER || s==Stencil.NAMESPACE))text(s==Stencil.KUBE_CLUSTER?"cluster":"ns",50,50,10,true);
                g.setColor(pen);
                if(k==DASH_FRAME)dash();
                g.draw(rect(0,0,100,100));g.setStroke(stroke);
                if(k==FRAGMENT || s==Stencil.INTERACTION){
                    if(icon){
                        g.setFont(Layout.FONT.deriveFont(Font.BOLD,10f));g.setColor(ink);
                        g.center(s.shortName(),X(50),Y(31));g.setColor(pen);line(0,56,84,56,100,41);
                    }else shape(polygon(0,0,36,0,36,9,32,15,0,15));
                    if(!icon)text(k==FRAME?"sd":s.key().replace("_fragment",""),17,7,12,true);
                    if(s==Stencil.ALT||s==Stencil.PAR){dash();line(0,icon?78:52,100,icon?78:52);}
                }else if(k==SWIM)line(0,16,100,16);
                else if(k==HSWIM)line(14,0,14,100);
                middle=8;
            }
            case SUB,ACTIVE -> {shape(rect(0,0,100,100));line(9,0,9,100);line(91,0,91,100);if(k==ACTIVE){line(9,32,91,32);line(9,66,91,66);middle=16;}}
            case INPUT -> {shape(polygon(0,26,100,0,100,100,0,100));middle=58;}
            case MEMORY -> {shape(rect(0,0,100,100));line(12,0,12,100);line(0,21,100,21);middle=61;}
            case REEL -> {shape(oval(3,0,94,96));line(50,96,100,96);}
            case CROSS_CIRCLE,PLUS_CIRCLE,RING,BULLSEYE,HIST,DEEP -> {
                shape(oval(0,0,100,100));
                if(k==CROSS_CIRCLE){line(15,15,85,85);line(15,85,85,15);}
                if(k==PLUS_CIRCLE){line(0,50,100,50);line(50,0,50,100);}
                if(k==BULLSEYE)solid(oval(16,16,68,68));
                if(k==HIST||k==DEEP)text(k==HIST?"H":"H*",50,50,icon?11:15,true);
                caption=false;
            }
            case HOURGLASS -> {shape(polygon(0,0,100,0,0,100,100,100));caption=false;}
            case PARALLEL_BARS -> {solid(rect(0,0,100,10));solid(rect(0,90,100,10));line(20,10,20,90);line(80,10,80,90);caption=false;}
            case DOT -> {solid(oval(0,0,100,100));caption=false;}
            case BAR,VBAR -> {solid(rect(0,0,100,100));caption=false;}
            case CLASS_BOX,OBJECT_BOX,TEMPLATE_BOX -> {
                shape(rect(0,0,100,100));
                if(k==TEMPLATE_BOX){dash();shape(rect(80,-9,21,18));g.setStroke(stroke);if(!icon)text("T",90,0,11,false);}
                String kind=switch(s){
                    case CLASS,OBJECT,TEMPLATE -> "";
                    case ABSTRACT_CLASS -> "abstract";
                    case ENUM -> "enumeration";
                    default -> s.key().replace('_',' ');
                };
                if(icon && !kind.isEmpty()){
                    String code=s.shortName();
                    text(code,50,16,code.length()>7?8:9,true);
                }
                int count=Math.max(3,lines.size());
                double first=100.0/count;
                line(0,first,100,first);
                if(k!=OBJECT_BOX)line(0,first*2,100,first*2);
                if(k==OBJECT_BOX)line(25,first*.75,75,first*.75);
                if(!icon && !kind.isEmpty())text("«"+kind+"»",50,first*.24,10,false);
                for(int i=0;i<lines.size();i++)text(lines.get(i),50,first*(i+(i==0 && !kind.isEmpty()?.68:.5)),style.size()==0?13:style.size(),i==0);
                return;
            }
            case MODULE -> {shape(rect(6,0,94,100));shape(rect(0,18,16,18));shape(rect(0,61,16,18));}
            case BOUND,CONTROL_RING,ENTITY_RING -> {
                shape(oval(24,12,58,60));
                if(k==BOUND){line(3,10,3,78);line(3,42,24,42);}
                if(k==CONTROL_RING)line(67,0,48,12,67,25);
                if(k==ENTITY_RING)line(14,73,91,73);middle=89;
            }
            case STACK -> {shape(rect(10,0,90,86));shape(rect(5,7,90,86));shape(rect(0,14,90,86));middle=54;}
            case LIFE -> {shape(rect(0,0,100,24));dash();line(50,24,50,100);middle=12;}
            case X_MARK -> {line(0,0,100,100);line(0,100,100,0);caption=false;}
            case SOCKET,LOLLIPOP,PLUG -> {
                if(k!=SOCKET){line(0,50,38,50);shape(oval(38,24,20,52));}
                if(k!=LOLLIPOP){line(65,50,100,50);g.draw(new Arc2D.Double(X(31),Y(5),w*.34,h*.9,-90,180,Arc2D.OPEN));}
                caption=false;
            }
            case PIN_IN,PIN_OUT -> {shape(rect(6,0,88,100));shape(rect(k==PIN_IN?0:88,37,12,26));}
            case CELLS -> {shape(rect(0,0,100,100));for(int i=25;i<100;i+=25)line(i,0,i,100);caption=false;}
            case BOLT -> {shape(polygon(55,0,90,0,58,38,84,38,17,100,41,57,15,57));caption=false;}
            case STEP -> {line(0,85,22,85,22,15,67,15,67,85,100,85);caption=false;}
            case WIRE,SELF,FOUND,LOST,DURATION_LINE -> {
                List<Pt> pts=k==SELF?List.of(new Pt(x,Y(6)),new Pt(X(95),Y(6)),new Pt(X(95),Y(94)),new Pt(x,Y(94))):
                        List.of(new Pt(x,Y(55)),new Pt(X(100),Y(55)));
                String arrow=k==DURATION_LINE?"<-->":k==WIRE?s.syntax:"-->";
                Painter.connector(g,pts,arrow,pen,fill,icon,false,arrow.contains(".")||s==Stencil.RETURN,style);
                if(!s.arrowLabel().isEmpty() && (s==Stencil.ER_ONE||s==Stencil.ER_MANY||s==Stencil.ER_BOTH))text(s.arrowLabel(),50,16,icon?8:12,false);
                if(k==FOUND||k==LOST)solid(oval(k==FOUND?0:92,36,8,38));caption=false;
            }
        }
        if(icon){
            if(s==Stencil.PORT || s==Stencil.PARAMETER || s==Stencil.QUALIFIER || s==Stencil.GATE)
                text(s==Stencil.PARAMETER?"arg":s==Stencil.QUALIFIER?"key":s.key(),50,50,9,true);
            if(s==Stencil.INPUT_PIN || s==Stencil.OUTPUT_PIN)text(s.shortName(),50,50,10,true);
            if(s==Stencil.COLLABORATION_USE)text(": use",50,50,10,true);
            if(s==Stencil.DEVICE || s==Stencil.EXECUTION_ENVIRONMENT)text(s==Stencil.DEVICE?"dev":"env",45,56,10,true);
            if(s==Stencil.PROFILE || s==Stencil.MODEL)text(s.key(),50,60,9,true);
            if(s==Stencil.STRUCTURED_CLASSIFIER){g.draw(rect(12,35,28,46));g.draw(rect(60,35,28,46));line(40,58,60,58);}
            if(s==Stencil.DATA_INPUT || s==Stencil.DATA_OUTPUT || s==Stencil.DATA_COLLECTION)
                text(s==Stencil.DATA_INPUT?"in":s==Stencil.DATA_OUTPUT?"out":"III",50,64,11,true);
            return;
        }
        if(lines.isEmpty())return;
        double cy=caption?Y(middle):y+h+(12+9.5*(lines.size()-1))*style.scale();
        double cx=k==FRAGMENT||s==Stencil.INTERACTION?X(67):k==TUBE||k==STORE?X(38):k==TRI_RIGHT?X(32):X(50);
        g.setFont(Layout.FONT.deriveFont((float)(14*style.scale())));g.setColor(caption && k!=KUBE?ink:Painter.color(style.text(),theme.ink));
        for(int i=0;i<lines.size();i++){
            String label=lines.get(i);
            g.center(k==BRACED?"{"+label+"}":label,cx,cy+19*style.scale()*(i-(lines.size()-1)/2.0));
        }
    }
}
