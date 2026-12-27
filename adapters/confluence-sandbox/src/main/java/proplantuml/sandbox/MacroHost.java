package proplantuml.sandbox;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import proplantuml.confluence.ContentCodec;
import proplantuml.confluence.DiagramRepository;
import proplantuml.confluence.MacroWorkflow;
import proplantuml.confluence.MemoryDiagramRepository;
import proplantuml.confluence.ProjectRenderer;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/** Runs one synthetic page on loopback with persistent published revisions. */
public final class MacroHost {
    private static final String ACTOR="sandbox-author";
    private static final DiagramRepository.Container PAGE=new DiagramRepository.Container("sandbox","example-page","diagram");
    private static final DiagramRepository.Key KEY=new DiagramRepository.Key(PAGE,UUID.fromString("655ccfc2-2cde-44cf-a444-851251e30ac2"));
    private static final Pattern REVISION=Pattern.compile("/api/v1/revisions/([1-9][0-9]{0,2})(?:/images/([A-Za-z0-9_-]{1,64}))?");
    private static final int LIMIT=4*1024*1024;
    private static final Map<String,String> ASSETS=Map.of("/", "index.html","/macro.mjs","macro.mjs","/screen.css","screen.css");
    private final ContentCodec codec=new ContentCodec();
    private final LocalVersions versions;
    private final MacroWorkflow macro;
    private final Path assets;
    private final String origin;

    private MacroHost(Path directory,Path assets,String origin){
        this.assets=assets;
        this.origin=origin;
        versions=new LocalVersions(directory,KEY);
        var access=new DiagramRepository.Access(){
            @Override public boolean canRead(String actor,DiagramRepository.Container page){return ACTOR.equals(actor)&&PAGE.equals(page);}
            @Override public boolean canEdit(String actor,DiagramRepository.Container page){return canRead(actor,page);}
        };
        macro=new MacroWorkflow(new MemoryDiagramRepository(access,new ProjectRenderer(),versions));
    }

    private void serve(HttpExchange exchange)throws IOException{
        try(exchange){
            exchange.getResponseHeaders().set("Cache-Control","no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options","nosniff");
            exchange.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; img-src 'self'; frame-ancestors 'none'; form-action 'self'; base-uri 'none'");
            if(!origin.substring("http://".length()).equals(exchange.getRequestHeaders().getFirst("Host"))
                    || "cross-site".equals(exchange.getRequestHeaders().getFirst("Sec-Fetch-Site"))){
                error(exchange,403,"Откройте локальный адрес стенда");return;
            }
            try{
                if(exchange.getRequestMethod().equals("GET"))get(exchange);
                else if(exchange.getRequestMethod().equals("POST") && exchange.getRequestURI().getPath().equals("/api/v1/page"))save(exchange);
                else error(exchange,405,"Операция недоступна");
            }catch(MemoryDiagramRepository.Conflict ex){error(exchange,409,"Страница изменилась. Откройте текущую версию.");
            }catch(MemoryDiagramRepository.Missing ex){error(exchange,404,"Версия не найдена");
            }catch(UncheckedIOException ex){error(exchange,500,"Не удалось прочитать или записать локальный снимок");
            }catch(IllegalArgumentException ex){error(exchange,422,"Проверьте PlantUML, оформление и размер диаграммы");}
        }
    }

    private void get(HttpExchange exchange)throws IOException{
        String path=exchange.getRequestURI().getPath();
        String asset=ASSETS.get(path);
        if(asset!=null){
            String media=asset.endsWith(".html")?"text/html":asset.endsWith(".mjs")?"text/javascript":"text/css";
            respond(exchange,200,media+"; charset=utf-8",Files.readAllBytes(assets.resolve(asset)));return;
        }
        if(path.equals("/api/v1/page")){
            int revision=versions.head(KEY);
            exchange.getResponseHeaders().set("ETag",quoted(revision));
            var content=revision==0?MacroWorkflow.activityTemplate("Согласование заявки"):macro.open(ACTOR,ref(revision,"main"));
            respond(exchange,200,"application/json",codec.encode(content));return;
        }
        var matcher=REVISION.matcher(path);
        if(!matcher.matches()){error(exchange,404,"Адрес не найден");return;}
        int revision=Integer.parseInt(matcher.group(1));
        String sheet=matcher.group(2);
        if(sheet==null){
            exchange.getResponseHeaders().set("ETag",quoted(revision));
            respond(exchange,200,"application/json",codec.encode(macro.open(ACTOR,ref(revision,"main"))));
        }else respond(exchange,200,"image/png",macro.image(ACTOR,ref(revision,sheet)).png());
    }

    private void save(HttpExchange exchange)throws IOException{
        if(!origin.equals(exchange.getRequestHeaders().getFirst("Origin"))){
            error(exchange,403,"Изменения доступны только с локальной страницы");return;
        }
        String base=exchange.getRequestHeaders().getFirst("If-Match");
        if(base==null || !base.matches("\"(?:0|[1-9][0-9]{0,2})\"")){
            error(exchange,428,"Укажите ревизию редактируемой страницы");return;
        }
        String type=exchange.getRequestHeaders().getFirst("Content-Type");
        if(type==null || !type.split(";",2)[0].strip().equalsIgnoreCase("application/json")){
            error(exchange,415,"Требуется JSON");return;
        }
        byte[] body=exchange.getRequestBody().readNBytes(LIMIT+1);
        if(body.length>LIMIT){error(exchange,413,"Диаграмма слишком велика");return;}
        var revision=Integer.parseInt(base.substring(1,base.length()-1));
        proplantuml.confluence.DiagramContent content;
        try{content=codec.decode(body);}
        catch(IOException ex){error(exchange,422,"Неверный формат диаграммы");return;}
        DiagramRepository.Draft draft;
        try{draft=macro.draft(ACTOR,PAGE,revision==0?null:ref(revision,"main"),KEY.diagram(),UUID.randomUUID(),content);}
        catch(IOException ex){error(exchange,422,"Не удалось подготовить превью");return;}
        MacroWorkflow.Reference saved;
        try{saved=macro.publish(ACTOR,PAGE,draft.id(),content.sheets().getFirst().id());}
        catch(RuntimeException failure){
            try{macro.cancel(ACTOR,PAGE,draft.id());}catch(RuntimeException ignored){}
            throw failure;
        }
        exchange.getResponseHeaders().set("ETag",quoted(saved.revision()));
        respond(exchange,200,"application/json",codec.encode(content));
    }

    private static MacroWorkflow.Reference ref(int revision,String sheet){return new MacroWorkflow.Reference(KEY,revision,sheet);}
    private static String quoted(int revision){return "\""+revision+"\"";}
    private static void error(HttpExchange exchange,int code,String message)throws IOException{
        respond(exchange,code,"text/plain; charset=utf-8",message.getBytes(UTF_8));
    }
    private static void respond(HttpExchange exchange,int status,String format,byte[] body)throws IOException{
        exchange.getResponseHeaders().set("Content-Type",format);
        exchange.sendResponseHeaders(status,body.length);
        exchange.getResponseBody().write(body);
    }

    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("Expected DIRECTORY PORT ASSETS");
        var directory=Files.createDirectories(Path.of(args[0])).toRealPath();
        var assets=Path.of(args[2]).toRealPath();
        try(var lockFile=FileChannel.open(directory.resolve(".sandbox.lock"),CREATE,WRITE);
            var lock=lockFile.tryLock()){
            if(lock==null)throw new IOException("Sandbox directory is already in use");
            int port=Integer.parseInt(args[1]);
            var http=HttpServer.create(new InetSocketAddress("127.0.0.1",port),16);
            var pool=Executors.newFixedThreadPool(4);
            var stopped=new java.util.concurrent.CountDownLatch(1);
            final String origin="http://127.0.0.1:"+http.getAddress().getPort();
            var host=new MacroHost(directory,assets,origin);
            http.setExecutor(pool);
            http.createContext("/",host::serve);
            Runtime.getRuntime().addShutdownHook(new Thread(()->{
                http.stop(0);
                pool.shutdownNow();
                stopped.countDown();
            }));
            http.start();
            System.out.println("Confluence sandbox listening on "+origin);
            stopped.await();
        }
    }
}
