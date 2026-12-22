package proplantuml.desktop;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import proplantuml.activity.Parser;
import proplantuml.core.Source;
import proplantuml.layout.*;
import proplantuml.storage.FilesLocal;
import static proplantuml.desktop.Workbench.Export.*;

final class ExportChecks {
    private static Scene scene(String text){
        return Layout.create(Parser.parse(new Source(1,text)));
    }
    static void run() throws Exception {
        var xml=DocumentBuilderFactory.newDefaultNSInstance();
        xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        xml.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD,"");
        xml.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        var reader=xml.newDocumentBuilder();
        var dir=Files.createTempDirectory("diagram-exports").toRealPath();
        var file=dir.resolve("позиции.puml");
        try{
            for(String name:List.of("activity","activity-moved","activity-extended","sequence","components-moved")){
                var doc=FilesLocal.open(Path.of("examples",name+".puml"));
                var before=scene(doc.text());
                var svg=SVG.bytes(before,doc);
                var root=reader.parse(new ByteArrayInputStream(svg)).getDocumentElement();
                if(!"http://www.w3.org/2000/svg".equals(root.getNamespaceURI()) ||
                        root.getElementsByTagName("text").getLength()==0 ||
                        root.getElementsByTagName("path").getLength()==0 ||
                        new String(svg,StandardCharsets.UTF_8).contains("@proplantuml"))
                    throw new AssertionError(name);
                Files.write(Path.of("build",name+".svg"),svg);
                FilesLocal.save(file,SOURCE.bytes(before,doc),null);
                var restored=scene(FilesLocal.open(file).text());
                if(!restored.boxes().equals(before.boxes()) || !restored.edges().equals(before.edges())
                        || !Arrays.equals(svg,SVG.bytes(restored,doc)))throw new AssertionError("Lost geometry "+name);
                Files.delete(file);
                if(new String(CLEAN.bytes(before,doc),StandardCharsets.UTF_8).contains("@proplantuml"))
                    throw new AssertionError("Position leak");
            }
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        var diagram=scene("@startuml\n' private\nstart\n:<script/> & Ю;\nstop\n@enduml");
        var bytes=Svg.render(diagram);
        var svg=reader.parse(new ByteArrayInputStream(bytes));
        if(svg.getElementsByTagName("script").getLength()!=0 ||
                !svg.getDocumentElement().getTextContent().contains("<script/> & Ю") ||
                new String(bytes,StandardCharsets.UTF_8).contains("private"))
            throw new AssertionError("Unsafe SVG");
        var activityScene=scene(Workbench.DEMO);
        String activity=new String(Svg.render(activityScene),StandardCharsets.UTF_8);
        String wire="#"+Integer.toHexString(Theme.LIGHT.wire.getRGB()).substring(2);
        var openTip=java.util.regex.Pattern.compile("<path d=\"M [^MLZ\"]+L [^MLZ\"]+L [^MLZ\"]+\" fill=\"none\" stroke=\""+wire+"\"");
        if(openTip.matcher(activity).results().count()<activityScene.edges().size() ||
                activity.contains("\" fill=\""+wire+"\""))
            throw new AssertionError("Activity flow must use open arrowheads");
        for(String row:List.of("700 100 right","-250 100 left","150 450 down","150 -200 up")){
            var data=row.split(" ");
            String src="@startuml\n[A] as A\n[B] as B\n A --> B : a -> b\nA ..> B\nA -> A\n"
                    +"' @proplantuml v1 pos B "+data[0]+" "+data[1]+"\n@enduml";
            var original=scene(src);
            var hints=original.directionalSource();
            if(!hints.contains(" A -"+data[2]+"-> B : a -> b\nA ."+data[2]+".> B\nA -> A\n") ||
                    !original.edges().equals(scene(hints).edges()) || !src.equals(original.model().source().text()))
                throw new AssertionError("Direction mismatch: "+data[2]);
        }
        System.out.println("OK: SVG, XML escaping, saved positions, clean source and four directions");
    }

}
