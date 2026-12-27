package proplantuml.activity;

import proplantuml.activity.Model.*;
import java.util.*;
import java.util.regex.*;
import static proplantuml.activity.Model.State.*;

import static proplantuml.activity.ParseNodes.*;

/** The existing v1 positional and drawing annotations are isolated here. */
final class LegacyMetadata {
    private LegacyMetadata(){}
    private static final Pattern PIN = Pattern.compile("^/' @proplantuml v1 xy (-?\\d{1,6}) (-?\\d{1,6}) '/ +");
    public static final Pattern POS = Pattern.compile("' @proplantuml v1 pos (\\w+) (-?\\d{1,6}) (-?\\d{1,6})");
    public static final String DRAW="' @proplantuml v1 draw ";

    static Line readLine(int i,int offset,String raw,String indent,String code,boolean strictA1){
        boolean drawing=!strictA1 && code.startsWith(DRAW);
        int drawingPrefix=0;
        if(drawing){
            String rest=code.substring(DRAW.length()).stripLeading();
            drawingPrefix=code.length()-rest.length();code=rest;
        }
        var geom=Geometry.read(code,i);
        code=code.substring(geom.length());
        var decoration=Appearance.read(code,i);
        code=code.substring(decoration.length());
        Pin pin=null;
        Matcher match=PIN.matcher(code);
        if (!drawing && match.find()) {
            pin=position(i,match.group(1),match.group(2));
            code=code.substring(match.end());
            if (!(code.startsWith(":") || code.startsWith("if") || code.startsWith("while")))
                throw new Problem(UNSUPPORTED,i,"Метка должна относиться к действию или решению");
        } else if (code.startsWith("/'")) throw new Problem(UNSUPPORTED,i,"Неизвестная метка или блочный комментарий");
        return new Line(i,offset,raw,indent,code,pin,decoration,geom,drawingPrefix);
    }

    static Model finish(Model main,SourceScanner.Scan scan){
        var drawings=scan.drawings();
        var lines=scan.lines();
        var tokens=scan.tokens();
        if(!drawings.isEmpty() && main.profile()==Profile.COMPONENT)
            throw bad(INVALID,drawings.getFirst(),"Для свободной схемы используйте обычные объявления");
        List<Node> extras=drawings.isEmpty()?List.of():GraphReader.components(drawings);
        Model model=new Model(main.source(),main.profile(),lines,main.roots(),extras);
        Set<String> names=new HashSet<>(), pins=new HashSet<>();
        for(Node n:model.graph())if(n.endpoint())names.add(n.a());
        for(Line l:lines)if(l.code().startsWith("' @proplantuml")){
            var m=POS.matcher(l.code());
            if(!m.matches() || !names.contains(m.group(1)) || !pins.add(m.group(1)))
                throw bad(INVALID,l,"Некорректная или повторная позиция фигуры");
            position(l.index(),m.group(2),m.group(3));
        }
        for(Line l:drawings)if(l.index()<=tokens.getFirst().index() || l.index()>=tokens.getLast().index())
            throw bad(INVALID,l,"Фигура должна находиться внутри диаграммы");
        return model;
    }
    private static Pin position(int row,String x,String y) {
        try { return new Pin(Integer.parseInt(x),Integer.parseInt(y)); }
        catch (IllegalArgumentException ex) { throw new Problem(INVALID,row,"Некорректные координаты"); }
    }
}
