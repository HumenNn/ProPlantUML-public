package proplantuml.storage;

import java.io.*;
import proplantuml.core.Source;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.*;

/** No paths are derived from diagram contents. */
public final class FilesLocal {
    private FilesLocal() {}
    public static final int LIMIT=2*1024*1024;
    private static final Charset UTF=StandardCharsets.UTF_8;
    public record Document(String text,String separator,boolean bom,String digest) {
        public byte[] encode(String body) throws IOException {
            String result=(bom?"\ufeff":"")+body.replace("\n",separator);
            ByteBuffer data=UTF.newEncoder().encode(CharBuffer.wrap(result));
            if(data.remaining()>LIMIT)throw new IOException("Документ превышает 2 МиБ");
            byte[] bytes=new byte[data.remaining()];
            data.get(bytes);
            return bytes;
        }
    }

    private static Path checked(Path input) throws IOException {
        String name=input.toString();
        if(name.startsWith("\\\\")||name.startsWith("//")) throw new IOException("Сетевые пути отключены");
        Path path=input.toAbsolutePath().normalize();
        if(path.getParent()==null)throw new IOException("Выберите локальный файл");
        Path cursor=path.getRoot();
        if(cursor.toString().startsWith("\\\\"))throw new IOException("Сетевые пути отключены");
        for(Path part:path) {
            cursor=cursor.resolve(part);
            boolean leaf=cursor.equals(path);
            BasicFileAttributes info;
            try {
                info=Files.readAttributes(cursor,BasicFileAttributes.class,NOFOLLOW_LINKS);
            } catch(NoSuchFileException ex) {
                if(leaf)return path;
                throw ex;
            }
            if(info.isSymbolicLink()||info.isOther())
                throw new IOException("Ссылки и специальные файлы отключены");
            if(leaf?!info.isRegularFile():!info.isDirectory())
                throw new IOException("Выберите обычный файл в локальной папке");
        }
        return path;
    }
    private static byte[] read(Path path) throws IOException {
        try(var in=Files.newInputStream(checked(path),READ,NOFOLLOW_LINKS)) {
            byte[] bytes=in.readNBytes(LIMIT+1);
            if(bytes.length>LIMIT)throw new IOException("Документ больше 2 МиБ");
            return bytes;
        }
    }
    public static String hash(byte[] bytes) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    public static Document open(Path path) throws IOException {
        return open(path,false);
    }

    static Document open(Path path,boolean projectEnvelope) throws IOException {
        byte[] bytes=read(path);
        String raw;
        try {raw=UTF.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException ex){throw new IOException("Требуется исходник в кодировке UTF-8");}
        boolean bom=raw.startsWith("\ufeff");
        if(bom)raw=raw.substring(1);
        String rest=raw.replace("\r\n","");
        if(rest.contains("\r") || raw.contains("\r\n") && rest.contains("\n"))
            throw new IOException("Смешанные окончания строк. Сохраните копию с LF или CRLF.");
        String text=raw.replace("\r\n","\n");
        if((!projectEnvelope || !DiagramFile.isProject(text) && !Pages.hasProjectEnvelope(text)) && !Source.fits(text,1,0,0))
            throw new IOException("Слишком много строк или слишком длинная строка. Лимиты — "
                    +Source.MAX_LINES+" строк по "+Source.MAX_COLUMN+" символов.");
        return new Document(text,raw.contains("\r\n")?"\r\n":"\n",bom,hash(bytes));
    }

    public static String fingerprint(Path file) throws IOException {
        Path path=checked(file);
        return Files.exists(path,NOFOLLOW_LINKS)?hash(read(path)):null;
    }

    /** null means create only. An existing document must still match the approved snapshot. */
    public static void save(Path target,byte[] content,String expected) throws IOException {
        Path path=checked(target);
        if(!Objects.equals(expected,fingerprint(path)))throw conflict();
        Path tmp=Files.createTempFile(path.getParent(),".proplantuml-", ".tmp");
        try {
            try(FileChannel channel=FileChannel.open(tmp,WRITE,NOFOLLOW_LINKS)) {
                ByteBuffer buf=ByteBuffer.wrap(content);
                while(buf.hasRemaining())channel.write(buf);
                channel.force(true);
            }
            if(!Objects.equals(expected,fingerprint(path)))throw conflict();
            if(expected==null)Files.move(tmp,path);
            else Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    private static IOException conflict() {
        return new IOException("Файл изменился на диске. Сохраните копию под другим именем.");
    }
}
