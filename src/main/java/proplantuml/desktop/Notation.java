package proplantuml.desktop;

import java.awt.*;
import proplantuml.layout.Layout;
import java.awt.geom.*;
import proplantuml.activity.Stencil;
import static proplantuml.activity.Stencil.*;

/** Additional notation drawn with the same vector primitives as the UML library. */
final class Notation {
    private Notation(){}
    static void event(Symbols d,Stencil s){
        String key=s.name();
        boolean end=key.startsWith("END_"),boundary=key.startsWith("BOUNDARY_");
        boolean dark=end||key.startsWith("THROW_");
        if(end)d.g.setStroke(Painter.stroke(d.style,new BasicStroke(d.icon?3.4f:4.5f)));
        if(boundary)d.dash();
        d.shape(d.oval(1,1,98,98));
        if(!end && !key.startsWith("START_"))d.g.draw(d.oval(10,10,80,80));
        d.g.setStroke(new BasicStroke(d.icon?1.2f:1.75f));
        String type=key.substring(key.indexOf('_')+1);
        switch(type){
            case "MESSAGE" -> {
                if(dark)d.solid(d.rect(24,33,52,34));else d.g.draw(d.rect(24,33,52,34));
                if(dark)d.g.setColor(d.fill);
                d.line(24,33,50,53,76,33);
            }
            case "TIMER" -> {
                d.g.draw(d.oval(21,21,58,58));d.line(50,27,50,50,66,59);
                for(int i=0;i<12;i++){
                    double a=i*Math.PI/6,dx=Math.cos(a),dy=Math.sin(a);
                    d.line(50+25*dx,50+25*dy,50+29*dx,50+29*dy);
                }
            }
            case "SIGNAL" -> mark(d,d.polygon(50,22,78,72,22,72),dark);
            case "ERROR" -> mark(d,d.polygon(24,73,43,27,55,50,76,24,57,73,44,49),dark);
            case "ESCALATION" -> mark(d,d.polygon(26,74,50,23,74,74,50,53),dark);
            case "LINK" -> mark(d,d.polygon(20,41,52,41,52,27,80,50,52,73,52,59,20,59),dark);
            case "COMPENSATE" -> {mark(d,d.polygon(23,50,50,31,50,69),dark);mark(d,d.polygon(50,50,77,31,77,69),dark);}
            case "CONDITION" -> {d.g.draw(d.rect(32,23,36,54));for(int i=33;i<75;i+=10)d.line(38,i,62,i);}
            case "MULTIPLE" -> d.g.draw(d.polygon(50,21,79,43,68,74,32,74,21,43));
            case "TERMINATE" -> d.solid(d.oval(21,21,58,58));
            case "CANCEL" -> {d.g.setStroke(new BasicStroke(4));d.line(30,30,70,70);d.line(30,70,70,30);}
        }
    }
    private static void mark(Symbols d,Shape shape,boolean filled){if(filled)d.solid(shape);else d.g.draw(shape);}
    static void gateway(Symbols d,Stencil s){
        d.shape(d.polygon(0,50,50,0,100,50,50,100));
        d.g.setStroke(new BasicStroke(d.icon?2f:3f));
        switch(s){
            case EXCLUSIVE -> {d.line(32,32,68,68);d.line(32,68,68,32);}
            case INCLUSIVE -> d.g.draw(d.oval(27,27,46,46));
            case EVENT_BASED -> {
                d.g.setStroke(new BasicStroke(1.3f));d.g.draw(d.oval(20,20,60,60));d.g.draw(d.oval(26,26,48,48));
                d.g.draw(d.polygon(50,32,67,44,61,64,39,64,33,44));
            }
            default -> {
                d.line(50,26,50,74);d.line(26,50,74,50);
                if(s==COMPLEX_GATE){d.line(33,33,67,67);d.line(33,67,67,33);}
                if(s==PARALLEL_EVENT)d.g.draw(d.oval(20,20,60,60));
            }
        }
    }
    static void task(Symbols d,Stencil s){
        double r=d.icon?9:20;
        if(s==CALL_TASK)d.g.setStroke(Painter.stroke(d.style,new BasicStroke(3.5f)));
        d.shape(new RoundRectangle2D.Double(d.x,d.y,d.w,d.h,r,r));
        d.g.setStroke(new BasicStroke(d.icon?1.25f:1.6f));
        if(s==TRANSACTION)d.g.draw(new RoundRectangle2D.Double(d.x+4,d.y+4,d.w-8,d.h-8,r-4,r-4));
        double size=d.icon?16:21;
        var m=new Symbols(d.g,d.theme,d.x+(d.icon?4:9),d.y+(d.icon?4:8),size,size,d.icon,false,d.style);
        switch(s){
            case USER_TASK -> {m.g.draw(m.oval(33,0,34,41));m.line(33,44,9,65,9,98,91,98,91,65,67,44);m.line(30,72,30,98);m.line(70,72,70,98);}
            case SERVICE_TASK -> {
                m.g.draw(m.oval(18,18,64,64));m.g.draw(m.oval(38,38,24,24));
                for(int i=0;i<8;i++){double a=i*Math.PI/4,u=Math.cos(a),v=Math.sin(a);m.line(50+32*u,50+32*v,50+48*u,50+48*v);}
            }
            case SEND_TASK,RECEIVE_TASK -> {mark(m,m.rect(0,10,100,71),s==SEND_TASK);if(s==SEND_TASK)m.g.setColor(m.fill);m.line(0,10,50,54,100,10);}
            case SCRIPT_TASK -> {m.g.draw(m.polygon(20,0,99,0,80,100,0,100));for(int i=22;i<90;i+=23)m.line(29,i,72,i);}
            case RULE_TASK -> {m.g.draw(m.rect(0,0,100,90));m.line(0,26,100,26);m.line(0,58,100,58);m.line(33,26,33,90);}
            case MANUAL_TASK -> m.line(0,35,28,5,50,5,36,26,94,26,100,40,69,40,97,46,96,59,67,59,90,66,83,80,62,80,73,92,20,92,0,72,0,35);
            case COLLAPSED_TASK -> {d.g.draw(d.rect(44,68,12,25));d.line(50,72,50,90);d.line(46,81,54,81);}
            case PARALLEL_TASK -> {for(int i=45;i<=55;i+=5)d.line(i,73,i,94);}
            case SEQUENTIAL_TASK -> {for(int i=73;i<=94;i+=9)d.line(44,i,56,i);}
            case AD_HOC -> d.text("~",50,80,d.icon?15:23,true);
            case LOOP_TASK -> {d.g.draw(new Arc2D.Double(d.X(44),d.Y(71),d.w*.12,d.h*.22,20,285,Arc2D.OPEN));d.line(48,85,54,92,49,96);}
            case COMPENSATION_TASK -> {d.line(50,71,43,81,50,91,50,71);d.line(57,71,50,81,57,91,57,71);}
            default -> {}
        }
    }
    static void kube(Symbols d,Stencil s){
        double size=d.icon?d.h:Math.min(d.h*.68,d.w*.68);
        var b=new Symbols(d.g,d.theme,d.X(50)-size/2,d.y,size,size,d.icon,false,d.style);
        var shield=b.polygon(Layout.kubeOutline());
        Color background=Painter.color(d.style.fill(),new Color(0x326CE5));
        b.g.setColor(background);b.g.fill(shield);
        b.g.setColor(Painter.color(d.style.stroke(),new Color(0x2053BE)));b.g.draw(shield);
        b.g.setColor(Painter.contrast(background));b.g.setStroke(new BasicStroke(d.icon?1.25f:2.1f,1,1));
        switch(s){
            case CONTAINER_K -> {
                b.g.draw(b.rect(24,22,52,32));for(int i=33;i<76;i+=11)b.line(i,24,i,52);
            }
            case JOB -> {b.g.draw(b.rect(29,18,42,40));b.line(36,37,47,47,65,27);}
            case SCHEDULER,CRON_JOB -> {b.g.draw(b.oval(28,15,44,44));b.line(50,22,50,37,63,42);}
            case DEPLOYMENT -> {
                b.g.draw(new Arc2D.Double(b.X(27),b.Y(15),size*.46,size*.45,40,287,Arc2D.OPEN));
                b.line(67,14,68,24,57,25);b.g.fill(b.polygon(45,28,45,48,60,38));
            }
            case STATEFUL_SET -> {for(int i=0;i<3;i++){b.g.draw(b.rect(24+i*19,29,14,25));b.line(29+i*19,21,34+i*19,21);}}
            case DAEMON_SET -> {b.g.draw(b.oval(39,12,22,22));b.g.draw(b.oval(25,39,22,22));b.g.draw(b.oval(53,39,22,22));}
            case HPA -> {b.line(25,37,75,37);b.line(39,24,25,37,39,50);b.line(61,24,75,37,61,50);}
            case POD -> {
                b.line(50,14,72,25,72,49,50,61,28,49,28,25,50,14);b.line(28,25,50,37,72,25);b.line(50,37,50,61);
            }
            case REPLICA_SET,REPLICATION_CONTROLLER -> {
                for(int i=0;i<3;i++)b.g.draw(b.rect(27+i*8,30-i*7,33,29));
            }
            case INGRESS,GATEWAY_K -> {b.line(47,17,71,17,71,56,47,56);b.line(21,37,58,37);b.line(44,23,58,37,44,51);}
            case NETWORK_POLICY -> {b.g.draw(b.polygon(29,16,71,16,71,42,50,60,29,42));b.line(39,34,47,42,61,27);}
            case DNS -> {b.g.draw(b.oval(27,14,46,46));b.g.draw(b.oval(41,14,18,46));b.line(27,37,73,37);}
            case PROXY -> {b.line(24,27,73,27,61,16);b.line(76,46,27,46,39,57);}
            case ENDPOINT_SLICE -> {for(int i=0;i<3;i++)b.g.draw(b.oval(22+20*i,31,15,15));}
            case LOAD_BALANCER -> {b.line(50,15,50,34,26,54);b.line(50,34,74,54);b.line(26,41,26,54,39,54);b.line(61,54,74,54,74,41);}
            case WORKER_NODE,API_SERVER -> {for(int i=0;i<2;i++){b.g.draw(b.rect(27,18+i*24,46,17));b.line(34,26+i*24,40,26+i*24);}}
            case SERVICE_ACCOUNT -> {b.g.draw(b.oval(40,13,20,20));b.line(29,58,31,44,49,39,69,44,71,58,29,58);}
            case PERSISTENT_VOLUME,VOLUME,VOLUME_CLAIM,STORAGE_CLASS,ETCD -> {
                b.g.draw(b.oval(28,17,44,15));b.line(28,25,28,54,50,60,72,54,72,25);b.line(28,38,50,44,72,38);
            }
            case ROLE,CLUSTER_ROLE,SECRET,ROLE_BINDING,CLUSTER_BINDING -> {
                b.g.draw(b.rect(31,32,38,26));b.g.draw(new Arc2D.Double(b.X(38),b.Y(13),size*.24,size*.36,0,180,Arc2D.OPEN));b.line(50,42,50,49);
            }
            case CONFIG_MAP,CUSTOM_RESOURCE,RESOURCE_QUOTA -> {b.g.draw(b.rect(32,14,36,45));for(int i=25;i<=50;i+=10)b.line(39,i,61,i);}
            default -> {b.g.draw(b.rect(44,14,12,12));b.line(50,26,50,37,27,37,27,47);b.line(50,37,73,37,73,47);
                b.g.draw(b.rect(21,47,12,12));b.g.draw(b.rect(67,47,12,12));}
        }
        b.g.setFont(Layout.FONT.deriveFont(Font.BOLD,d.icon?(s.tag.length()>4?7.5f:9f):14f));
        b.g.center(s.tag,b.X(50),b.Y(77));
    }
}
