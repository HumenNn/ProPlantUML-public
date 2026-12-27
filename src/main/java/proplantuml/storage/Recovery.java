package proplantuml.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.prefs.*;

/** Only an explicitly enabled version stream writes a recovery reference. No source in preferences. */
public final class Recovery {
    private static final String KEY="proplantuml/recovery";
    private final Preferences store;
    private String key;
    public record Snapshot(String key,Path path,String hash){
        public FilesLocal.Document read() throws IOException{
            var doc=FilesLocal.open(path);
            if(!doc.digest().equals(hash))throw new IOException("Содержимое копии изменилось");
            return doc;
        }
        public DiagramFile.LanguageDocument readDiagram() throws IOException{
            var doc=FilesLocal.open(path,true);
            if(!doc.digest().equals(hash))throw new IOException("Содержимое копии изменилось");
            return DiagramFile.decode(doc);
        }
    }
    public static Recovery local(){
        try{return new Recovery(Preferences.userRoot().node(KEY));}
        catch(SecurityException ex){return new Recovery(null);}
    }
    public Recovery(Preferences prefs){store=prefs;}
    public boolean mark(Path file,byte[] content){
        if(store==null)return false;
        try{
            if(key==null)key="snapshot-"+UUID.randomUUID();
            store.put(key,ProcessHandle.current().pid()+"\n"+FilesLocal.hash(content)+"\n"+file.toAbsolutePath());
            store.flush();return true;
        }catch(BackingStoreException|RuntimeException ex){return false;}
    }
    public void clear(){if(key!=null){remove(key);key=null;}}
    public void remove(String id){
        if(store==null)return;
        try{store.remove(id);store.flush();}catch(BackingStoreException|RuntimeException ignored){}
    }
    public List<Snapshot> pending(){
        if(store==null)return List.of();
        try{return find(store,ProcessHandle.current().pid());}
        catch(BackingStoreException|RuntimeException ex){return List.of();}
    }
    public static List<Snapshot> find(Preferences store,long current) throws BackingStoreException {
        var result=new ArrayList<Snapshot>();
        for(String id:store.keys()){
            if(!id.matches("snapshot-[0-9a-f-]{36}"))continue;
            String[] fields=store.get(id,"").split("\n",3);
            if(fields.length!=3||!fields[1].matches("[a-f0-9]{64}"))continue;
            try{
                long owner=Long.parseLong(fields[0]);
                if(owner==current||owner<=0||ProcessHandle.of(owner).isPresent())continue;
                Path file=Path.of(fields[2]);
                if(file.isAbsolute()&&file.getFileName()!=null&&file.getFileName().toString().matches(".+\\.puml\\.[0-9]{8}-[0-9]{6}-[0-9]{3}\\.puml"))
                    result.add(new Snapshot(id,file,fields[1]));
                if(result.size()==6)break;
            }catch(RuntimeException ignored){}
        }
        return result;
    }
}
