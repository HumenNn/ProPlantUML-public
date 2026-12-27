package proplantuml.confluence;

import java.util.HashMap;
import java.util.Map;
import proplantuml.confluence.DiagramRepository.Key;
import proplantuml.confluence.DiagramRepository.Version;

/** Published snapshots are independent of editor drafts and the host's UI. */
public interface PublishedVersions {
    int head(Key key);
    Version read(Key key,int revision);
    void append(Version version);

    static PublishedVersions inMemory(){
        return new PublishedVersions(){
            private final Map<Key,Map<Integer,Version>> entries=new HashMap<>();

            @Override public synchronized int head(Key key){
                return entries.getOrDefault(key,Map.of()).size();
            }

            @Override public synchronized Version read(Key key,int revision){
                return entries.getOrDefault(key,Map.of()).get(revision);
            }

            @Override public synchronized void append(Version version){
                if(head(version.key())!=version.parent() || version.revision()!=version.parent()+1)
                    throw new MemoryDiagramRepository.Conflict();
                entries.computeIfAbsent(version.key(),unused->new HashMap<>()).put(version.revision(),version);
            }
        };
    }
}
