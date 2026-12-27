package proplantuml.sandbox;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.regex.Pattern;
import proplantuml.confluence.ContentCodec;
import proplantuml.confluence.DiagramRepository.Key;
import proplantuml.confluence.DiagramRepository.Preview;
import proplantuml.confluence.DiagramRepository.Version;
import proplantuml.confluence.MemoryDiagramRepository.Conflict;
import proplantuml.confluence.PublishedVersions;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/** A single synthetic page. Access to the directory is locked by the sandbox process. */
final class LocalVersions implements PublishedVersions {
    private static final Pattern REVISION=Pattern.compile("r([1-9][0-9]{0,8})");
    private final Path directory;
    private final Key owner;
    private final ContentCodec codec=new ContentCodec();

    LocalVersions(Path directory,Key owner){this.directory=directory;this.owner=owner;}

    @Override public synchronized int head(Key key){
        scope(key);
        try(var entries=Files.list(directory)){
            return entries.filter(path->Files.isDirectory(path,java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    .map(path->REVISION.matcher(path.getFileName().toString())).filter(m->m.matches())
                    .mapToInt(m->Integer.parseInt(m.group(1))).max().orElse(0);
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }

    @Override public synchronized Version read(Key key,int revision){
        scope(key);
        Path path=directory.resolve("r"+revision);
        if(!Files.isDirectory(path,java.nio.file.LinkOption.NOFOLLOW_LINKS))return null;
        try{
            var content=codec.decode(bounded(path.resolve("content.json"),4*1024*1024));
            var images=new HashMap<String,Preview>();
            for(var sheet:content.sheets())
                images.put(sheet.id(),new Preview(bounded(path.resolve(sheet.id()+".png"),12*1024*1024)));
            return new Version(key,revision,revision-1,content,images);
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }

    @Override public synchronized void append(Version version){
        scope(version.key());
        if(head(version.key())!=version.parent() || version.revision()!=version.parent()+1)throw new Conflict();
        if(version.revision()>300)throw new IllegalStateException("Local version limit reached");
        try{
            Path staged=Files.createTempDirectory(directory,"draft-");
            try{
                write(staged.resolve("content.json"),codec.encode(version.content()));
                for(var sheet:version.content().sheets())
                    write(staged.resolve(sheet.id()+".png"),version.previews().get(sheet.id()).png());
                Files.move(staged,directory.resolve("r"+version.revision()),StandardCopyOption.ATOMIC_MOVE);
            }finally{
                if(Files.isDirectory(staged)){
                    try(var entries=Files.list(staged)){
                        for(var path:entries.toList())Files.deleteIfExists(path);
                    }
                    Files.deleteIfExists(staged);
                }
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }

    private void scope(Key key){
        if(!owner.equals(key))throw new SecurityException("Unknown sandbox page");
    }

    private static byte[] bounded(Path path,int limit)throws IOException{
        try(var input=Files.newInputStream(path,java.nio.file.LinkOption.NOFOLLOW_LINKS)){
            byte[] data=input.readNBytes(limit+1);
            if(data.length>limit)throw new IOException("Snapshot entry too large");
            return data;
        }
    }

    private static void write(Path path,byte[] content)throws IOException{
        try(var channel=FileChannel.open(path,CREATE_NEW,WRITE)){
            var payload=java.nio.ByteBuffer.wrap(content);
            while(payload.hasRemaining())channel.write(payload);
            channel.force(true);
        }
    }
}
