package proplantuml.activity;

import java.util.*;
import java.util.regex.*;

/** Inline, bounded metadata. An absent value follows the theme and the stencil's own notation. */
public record Appearance(String fill,String stroke,String text,int size,int width,Dash dash,Integer z) {
    public enum Dash { AUTO, SOLID, DASHED, DOTTED, DASH_DOT }
    public enum Part { SHAPE, FLOW, OTHER }
    public record Key(int row,Part part) {}
    private static final Pattern RGB=Pattern.compile("-|#[0-9a-fA-F]{6}");
    public static final Appearance DEFAULT=new Appearance("-","-","-",0,0,Dash.AUTO,null);
    private static final String PREFIX="/' @proplantuml v1 style ";
    public Appearance {
        for(String c:List.of(fill,stroke,text))if(!RGB.matcher(c).matches())
            throw new IllegalArgumentException("Цвет должен иметь формат #RRGGBB");
        if(size!=0 && (size<8||size>48) || width<0 || width>8 || z!=null && Math.abs((long)z)>1_000_000_000)
            throw new IllegalArgumentException("Недопустимый размер или уровень");
    }
    public Appearance level(Integer value){return new Appearance(fill,stroke,text,size,width,dash,value);}
    public double scale(){return size==0?1:size/14.0;}
    public String marker(Part part){
        if(equals(DEFAULT))return "";
        return PREFIX+part+" "+fill+" "+stroke+" "+text+" "+size+" "+width+" "+dash+" "+(z==null?"-":z)+" '/ ";
    }
    public record Prefix(Map<Part,Appearance> styles,int length){}
    public static Prefix read(String code,int row){
        if(!code.startsWith(PREFIX))return new Prefix(Map.of(),0);
        var styles=new EnumMap<Part,Appearance>(Part.class);
        int start=0;
        try{
            while(code.startsWith(PREFIX,start)){
                int end=code.indexOf(" '/ ",start);
                if(end<0||end-start>115)throw new IllegalArgumentException();
                String[] v=code.substring(start+PREFIX.length(),end).split(" ");
                if(v.length!=8)throw new IllegalArgumentException();
                var style=new Appearance(v[1],v[2],v[3],Integer.parseInt(v[4]),Integer.parseInt(v[5]),
                        Dash.valueOf(v[6]),v[7].equals("-")?null:Integer.valueOf(v[7]));
                if(styles.put(Part.valueOf(v[0]),style)!=null)throw new IllegalArgumentException();
                start=end+4;
            }
        }catch(IllegalArgumentException ex){
            throw new Model.Problem(Model.State.INVALID,row,"Проверьте параметры оформления");
        }
        return new Prefix(Map.copyOf(styles),start);
    }
}
