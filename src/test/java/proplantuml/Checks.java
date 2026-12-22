package proplantuml;

import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.core.Source;
import proplantuml.desktop.Painter;
import proplantuml.layout.Layout;
import proplantuml.session.History;
import proplantuml.storage.FilesLocal;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

import static proplantuml.activity.Model.Kind.*;

public final class Checks {
    private static int count;
    static String example(String name)throws IOException{return Files.readString(Path.of("examples",name+".puml")).replace("\r\n","\n");}
    static Model parse(String text){return Parser.parse(new Source(5,text));}
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);count++;}
    interface Operation {void run()throws Exception;}
    static void rejects(Operation op)throws Exception{
        try{op.run();}catch(IllegalArgumentException|IOException e){count++;return;}
        throw new AssertionError("Operation must fail");
    }
    private static List<List<Integer>> paths(List<Node> list,List<List<Integer>> input,List<List<Integer>> done) {
        List<List<Integer>> live=input;
        for(var n:list) {
            if(n.kind()==STOP) { done.addAll(live);live=List.of(); }
            if(n.kind()==ACTION) {
                List<List<Integer>> steps=new ArrayList<>();
                for(var path:live){var step=new ArrayList<>(path);step.add(n.line()+1);steps.add(step);}
                live=steps;
            }
            if(n.kind()==IF){
                var branches=new ArrayList<>(paths(n.left(),live,done));
                branches.addAll(paths(n.right(),live,done));live=branches;
            }
        }
        return live;
    }
    private static void fixtures()throws Exception{
        var rows=Files.readAllLines(Path.of("examples/activity-a1.tsv"));
        for(String row:rows.subList(1,rows.size())){
            String[] columns=row.split("\t");
            String text=FilesLocal.open(Path.of("examples",columns[0])).text();
            try{
                var m=Parser.a1(new Source(5,text));
                check(columns[1].equals("READY"),row);
                int i=2;
                for(var kind:List.of(ACTION,IF,STOP))
                    check(m.all().stream().filter(n->n.kind()==kind).count()==Integer.parseInt(columns[i++]),row);
                var done=new ArrayList<List<Integer>>();
                check(paths(m.roots(),List.of(List.of()),done).isEmpty(),row);
                check(done.size()==Integer.parseInt(columns[5]),row);
                if(columns[0].equals("activity.puml"))check(done.equals(List.of(
                        List.of(4,5,7,9,10),List.of(4,5,7,12),List.of(4,5,15))),"routes");
                var scene=Layout.create(m);
                check(!scene.overlap(),"collision "+row);
                check(Painter.png(scene,1).length>200,"PNG "+row);
            } catch(Problem p){
                check(p.state.name().equals(columns[1]) && p.row+1==Integer.parseInt(columns[6]),row+" "+p.getMessage());
            }
        }
        for(String f:List.of("sequence","components","components-moved")){
            var m=parse(example(f));
            check(Painter.png(Layout.create(m),1).length>200,f);
        }
        rejects(()->parse(example("unsupported")));
        rejects(()->parse(example("conflict")));
        rejects(()->parse("@startuml\nstart\n"+"if (x) then (a)\n".repeat(34)+"stop\n"+"endif\n".repeat(34)+"@enduml"));
        rejects(()->parse("@startuml\nstart\n:"+"a".repeat(8200)+";\nstop\n@enduml"));
        rejects(()->parse("@startuml\nstart\n!include x\nstop\n@enduml"));
        rejects(()->parse("@startuml\nstart\n:<img:test>;\nstop\n@enduml"));
        rejects(()->parse("@startuml\nstart\n:x;\n@enduml"));
        rejects(()->parse("@startuml\nstart\nstop\n:y;\n@enduml"));
        check(parse("@startuml\nstart\n:https://example.invalid/path;\nstop\n@enduml").roots().size()==3,"inert URL");
        for(String directive:List.of("!includeurl https://example.invalid/x","!pragma layout smetana",
                ":<ImG src=x>; ",":[[https://example.invalid/]];",":%getenv(TEST);",":x\u202ey;", "\0start", "'\u2067hidden"))
            rejects(()->parse("@startuml\nstart\n"+directive+"\nstop\n@enduml"));
        rejects(()->parse("@startuml\nstart\n"+":a;\n".repeat(999)+"stop\n@enduml"));
        rejects(()->Painter.png(Layout.create(parse("@startuml\nstart\n/' @proplantuml v1 xy 90000 90000 '/ :A;\nstop\n@enduml")),2));
        check(Source.fits("a".repeat(8192),1,0,0),"line boundary");
        check(Source.fits("a\nb",19999,8191,8191),"split boundary");
        check(!Source.fits("a\nb",20000,0,0),"line count exceeded");
        check(!Source.fits("",2,8192,1),"join exceeded");
        var extended=parse(example("activity-extended"));
        var lanes=Layout.create(extended);
        check(lanes.bands().size()==2,"swimlanes");
        check(Painter.png(lanes,1).length>200,"swimlane PNG");
        rejects(()->new Changes(extended).move(extended.at(3).get(),new Changes(extended).before(extended.at(13).get())));
        rejects(()->parse("@startuml\nstart\nif (x) then (a)\n|team|\n:y;\nendif\nstop\n@enduml"));
        var loop=parse("@startuml\nstart\nwhile (Ещё?) is (да)\n:Запрос;\nendwhile (нет)\nfork\n:A;\nfork again\n:B;\nend fork\nstop\n@enduml");
        check(loop.roots().get(1).kind()==WHILE && loop.roots().get(2).kind()==FORK,"extensions");
        check(Painter.png(Layout.create(loop),1).length>200,"extensions PNG");
    }
    static void changes()throws Exception{
        var m=parse(example("activity"));
        var cmd=new Changes(m);
        var move=cmd.pin(m.at(8).orElseThrow(),new Pin(320,480));
        check(move.result(5).equals(example("activity-moved")),"pin");
        rejects(()->move.result(6));
        rejects(()->new Pin(Integer.MIN_VALUE,1));
        var moved=parse(move.result(5));
        check(moved.roots().equals(m.roots()),"same structure");
        check(new Changes(moved).clear().result(5).equals(m.source().text()),"clean");
        var renamed=parse(new Changes(moved).rename(moved.at(8).get(),"Сопоставить статус с кодом ответа","","").result(5));
        var edit=new Changes(renamed);
        var added=parse(edit.insert(edit.before(renamed.at(9).get()),":Записать результат обработки;").result(5));
        check(added.source().text().equals(example("activity-edited")),"insert");
        var c=new Changes(added);
        var changed=c.move(added.at(9).get(),c.before(added.at(12).get())).result(5);
        check(changed.equals(example("activity-reordered")),"move");
        check(c.delete(added.at(9).get(),0).result(5).equals(renamed.source().text()),"delete");
        rejects(()->c.move(added.at(5).get(),c.before(added.at(9).get())));
        rejects(()->c.rename(added.at(9).get(),"x;\nstop","",""));
        var dup=parse(example("activity-duplicate"));
        var result=new Changes(dup).rename(dup.at(5).get(),"Отказ","","").result(5);
        check(result.contains("  :Записать статус;\nelse (нет)\n  :Отказ;"),"duplicate label");
        check(new Changes(dup).pin(dup.at(2).get(),new Pin(-24,96)).result(5).equals(example("activity-pinned-if")),"pin if");
        check(parse(new Changes(dup).delete(dup.at(2).get(),1).result(5)).roots().size()==3,"keep branch");
        var seq=parse(example("sequence"));
        var seqCmd=new Changes(seq);
        check(seqCmd.move(seq.at(3).get(),seqCmd.before(seq.at(2).get())).result(5).equals(example("sequence-moved")),"reorder participants");
        var comp=parse(example("components"));
        check(new Changes(comp).pin(comp.at(3).get(),new Pin(320,144)).result(5).equals(example("components-moved")),"component position");
        var history=new History();
        history.record(added.source().text(),changed,6,9,false);
        var old=history.step(changed,true);
        check(old.caret()==6 && old.text().equals(added.source().text()),"undo");
        check(history.step(old.text(),false).text().equals(changed),"redo");
        var sample=new Source(1,"A\r\n\uD83D\uDCC4");
        rejects(()->sample.apply(1,List.of(sample.replace(2,2,"x"))));
        rejects(()->sample.apply(1,List.of(sample.replace(4,4,"x"))));
        rejects(()->sample.apply(1,List.of(sample.replace(0,3,""),sample.replace(1,3,"x"))));
        var withComment=parse("@startuml\n' private note\nstart\n:x;\nstop\n@enduml");
        var png=Painter.png(Layout.create(withComment),1);
        String raw=new String(png,StandardCharsets.ISO_8859_1);
        check(!raw.contains("private note")&&!raw.contains("tEXt")&&!raw.contains("zTXt")&&!raw.contains("iTXt"),"metadata");
    }

    private static void files()throws Exception{
        var dir=Files.createTempDirectory("proplantuml-test").toRealPath();
        var p=dir.resolve("тест.puml");
        try{
            for(String sep:List.of("\n","\r\n"))for(String bom:List.of("","\ufeff"))for(String end:List.of("",sep)){
                var bytes=(bom+example("activity").stripTrailing().replace("\n",sep)+end).getBytes(StandardCharsets.UTF_8);
                Files.write(p,bytes);
                var d=FilesLocal.open(p);parse(d.text());
                check(Arrays.equals(bytes,d.encode(d.text())),"lossless");
                FilesLocal.save(p,bytes,d.digest());
                check(Arrays.equals(bytes,Files.readAllBytes(p)),"save");
            }
            rejects(()->FilesLocal.save(p,new byte[]{1},null));
            rejects(()->FilesLocal.open(dir));
            rejects(()->FilesLocal.open(Path.of("\\\\invalid\\share\\a.puml")));
            rejects(()->FilesLocal.save(dir.resolve("missing").resolve("file"),new byte[]{1},null));
            var link=dir.resolve("link");
            try {
                try {Files.createSymbolicLink(link,dir);}
                catch(FileSystemException|UnsupportedOperationException ex) {
                    if(!File.separator.equals("\\"))throw ex;
                    System.out.println("SKIP: symlink creation unavailable");
                }
                if(Files.isSymbolicLink(link)){
                    rejects(()->FilesLocal.open(link.resolve(p.getFileName())));
                    rejects(()->FilesLocal.save(link.resolve("new"),new byte[]{1},null));
                    rejects(()->FilesLocal.open(link));
                }
            } finally {Files.deleteIfExists(link);}
            String hash=FilesLocal.open(p).digest();
            Files.writeString(p,"changed");
            rejects(()->FilesLocal.save(p,new byte[]{1},hash));
            check(Files.readString(p).equals("changed"),"conflict");
            Files.writeString(p,"\n".repeat(20000));rejects(()->FilesLocal.open(p));
            Files.writeString(p,"x".repeat(8193));rejects(()->FilesLocal.open(p));
            Files.writeString(p,"\n".repeat(19999));
            check(FilesLocal.open(p).text().length()==19999,"max lines");
            Files.write(p,new byte[]{(byte)0xff});rejects(()->FilesLocal.open(p));
            Files.write(p,new byte[FilesLocal.LIMIT+1]);rejects(()->FilesLocal.open(p));
            Files.writeString(p,"a\r\nb\n");rejects(()->FilesLocal.open(p));
        } finally {Files.deleteIfExists(p);Files.deleteIfExists(dir);}
    }
    public static void main(String[] args)throws Exception{
        fixtures();changes();files();
        System.out.println("OK: "+count+" checks");
    }
}
