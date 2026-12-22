package proplantuml.activity;

import java.util.*;
import proplantuml.activity.Model.*;

/** Closed set of bounded drawing attributes in inert inline comments. */
public record Geometry(Map<String,String> values,int length) {
    private static final String PREFIX="/' @proplantuml v1 geom ";
    public static final Geometry EMPTY=new Geometry(Map.of(),0);
    public Geometry{
        values=Map.copyOf(values);
        for(var e:values.entrySet()){
            String value=e.getValue();
            boolean ok=switch(e.getKey()){
                case "w","h" -> value.matches("[0-9]{2,4}")&&Integer.parseInt(value)>=20&&Integer.parseInt(value)<=4000;
                case "group" -> value.matches("[1-9][0-9]{0,8}");
                case "turn" -> value.matches("[123]");
                case "lock" -> value.equals("1");
                case "route" -> Set.of("ortho","curve","avoid","direct").contains(value);
                case "from","to" -> value.matches("[NSEW]");
                case "head","tail" -> Set.of("none","filled","open","triangle","o","*").contains(value);
                case "bend" -> value.matches("-?[0-9]{1,6},-?[0-9]{1,6}(?:;-?[0-9]{1,6},-?[0-9]{1,6}){0,15}")&&points(value).size()<=16;
                case "start","end","note" -> value.matches("[0-9a-f]{2,768}")&&value.length()%2==0;
                default -> false;
            };
            if(!ok)throw new IllegalArgumentException("Проверьте параметры геометрии");
        }
    }
    public String get(String key){return values.getOrDefault(key,"");}
    public int number(String key){return Integer.parseInt(values.getOrDefault(key,"0"));}
    public Geometry with(String key,String value){
        var v=new TreeMap<>(values);
        if(value.isEmpty()||value.equals("0"))v.remove(key);else v.put(key,value);
        return new Geometry(v,0);
    }
    public Geometry text(String key,String text){
        if(text.codePoints().anyMatch(Character::isISOControl)||text.length()>96)throw new IllegalArgumentException("Допустимо до 96 символов в одну строку");
        return with(key,HexFormat.of().formatHex(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    public String text(String key){return new String(HexFormat.of().parseHex(get(key)),java.nio.charset.StandardCharsets.UTF_8);}
    private static List<Pin> points(String raw){
        var points=new ArrayList<Pin>();
        if(!raw.isEmpty())for(String point:raw.split(";")){
            var xy=point.split(",");
            points.add(new Pin(Integer.parseInt(xy[0]),Integer.parseInt(xy[1])));
        }
        return points;
    }
    public List<Pin> bends(){return points(get("bend"));}
    public Geometry waypoint(int index,Pin point,boolean replace){
        var list=bends();
        if(point==null)list.remove(index);
        else if(replace)list.set(index,point);
        else {
            if(list.size()>=16)throw new IllegalArgumentException("Лимит — 16 точек на связь");
            list.add(index,point);
        }
        StringJoiner joined=new StringJoiner(";");
        for(var p:list)joined.add(p.x()+","+p.y());
        return with("route","").with("bend",joined.toString());
    }
    public String marker(){
        if(values.isEmpty())return "";
        var out=new StringJoiner(" ",PREFIX," '/ ");
        new TreeMap<>(values).forEach((k,v)->out.add(k+"="+v));return out.toString();
    }
    static Geometry read(String code,int row){
        if(!code.startsWith(PREFIX))return EMPTY;
        try{
            int end=code.indexOf(" '/ ");
            if(end<0||end>3100)throw new IllegalArgumentException();
            var map=new HashMap<String,String>();
            for(String token:code.substring(PREFIX.length(),end).split(" ")){
                int i=token.indexOf('=');
                if(i<=0||map.put(token.substring(0,i),token.substring(i+1))!=null)throw new IllegalArgumentException();
            }
            return new Geometry(map,end+4);
        }catch(IllegalArgumentException ex){throw new Problem(State.INVALID,row,"Проверьте параметры геометрии");}
    }
}
